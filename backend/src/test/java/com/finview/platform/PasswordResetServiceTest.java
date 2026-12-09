package com.finview.platform;

import com.finview.platform.model.FinviewRole;
import com.finview.platform.model.FinviewUserDocument;
import com.finview.platform.repository.BankRepository;
import com.finview.platform.repository.FinviewUserRepository;
import com.finview.platform.security.FinviewJwtService;
import com.finview.platform.service.FinviewAuditService;
import com.finview.platform.service.FinviewAuthService;
import com.finview.platform.service.FinviewEmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    @Mock
    private FinviewUserRepository userRepo;
    @Mock
    private BankRepository bankRepo;
    @Mock
    private FinviewJwtService jwtService;
    @Mock
    private FinviewAuditService auditService;
    @Mock
    private FinviewEmailService emailService;

    private PasswordEncoder passwordEncoder;
    private FinviewAuthService authService;
    private FinviewUserDocument testUser;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        authService = new FinviewAuthService(
                userRepo, bankRepo, passwordEncoder, jwtService, auditService, emailService);
        testUser = FinviewUserDocument.builder()
                .id("USR-TEST-01")
                .email("customer@finview.test")
                .passwordHash(passwordEncoder.encode("OldPass@123"))
                .displayName("Test Customer")
                .role(FinviewRole.CUSTOMER)
                .bankId("BANK-A")
                .bankName("FinView Bank A")
                .active(true)
                .build();
    }

    @Test
    void sendOtpRejectsUnknownEmail() {
        when(userRepo.findByEmailIgnoreCase("unknown@finview.test")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> authService.sendPasswordResetOtp("unknown@finview.test"));
        verify(emailService, never()).sendPasswordResetOtpEmail(anyString(), anyString());
    }

    @Test
    void sendOtpThrowsAndClearsCooldownWhenEmailDeliveryFails() {
        when(userRepo.findByEmailIgnoreCase("customer@finview.test")).thenReturn(Optional.of(testUser));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.sendPasswordResetOtpEmail(anyString(), anyString())).thenReturn(false);

        assertThrows(IllegalStateException.class,
                () -> authService.sendPasswordResetOtp("customer@finview.test"));
        assertNull(testUser.getResetOtpHash());
        assertNull(testUser.getResetOtpSentAt());
    }

    @Test
    void sendOtpEnforcesCooldownAndHashesOtp() {
        when(userRepo.findByEmailIgnoreCase("customer@finview.test")).thenReturn(Optional.of(testUser));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.sendPasswordResetOtpEmail(anyString(), anyString())).thenReturn(true);

        var res = authService.sendPasswordResetOtp("  Customer@FinView.Test  ");
        assertTrue(res.sent());
        assertEquals(60, res.resendCooldownSeconds());

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtpEmail(eq("customer@finview.test"), otpCaptor.capture());
        String otp = otpCaptor.getValue();
        assertTrue(otp.matches("\\d{6}"));
        assertNotEquals(otp, testUser.getResetOtpHash());
        assertTrue(passwordEncoder.matches(otp, testUser.getResetOtpHash()));
        assertNotNull(testUser.getResetOtpExpiresAt());

        // Immediate resend blocked by 60s cooldown
        assertThrows(FinviewAuthService.TooManyRequestsException.class,
                () -> authService.sendPasswordResetOtp("customer@finview.test"));
    }

    @Test
    void verifyOtpLocksAfterFiveFailedAttemptsAndRejectsExpiredOtp() {
        when(userRepo.findByEmailIgnoreCase("customer@finview.test")).thenReturn(Optional.of(testUser));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        testUser.setResetOtpHash(passwordEncoder.encode("123456"));
        testUser.setResetOtpExpiresAt(Instant.now().plus(10, ChronoUnit.MINUTES));
        testUser.setResetOtpAttempts(0);

        for (int i = 0; i < 5; i++) {
            assertThrows(BadCredentialsException.class, () ->
                    authService.verifyPasswordResetOtp(
                            new FinviewAuthService.PasswordResetVerifyRequest("customer@finview.test", "000000")));
        }
        assertNull(testUser.getResetOtpHash(), "OTP hash should be cleared after 5 failed attempts");

        // Expired OTP check
        testUser.setResetOtpHash(passwordEncoder.encode("654321"));
        testUser.setResetOtpExpiresAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        testUser.setResetOtpAttempts(0);
        assertThrows(IllegalArgumentException.class, () ->
                authService.verifyPasswordResetOtp(
                        new FinviewAuthService.PasswordResetVerifyRequest("customer@finview.test", "654321")));
        assertNull(testUser.getResetOtpHash());
    }

    @Test
    void fullResetFlowUpdatesPasswordAndPreventsTokenReuse() {
        when(userRepo.findByEmailIgnoreCase("customer@finview.test")).thenReturn(Optional.of(testUser));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.sendPasswordResetOtpEmail(anyString(), anyString())).thenReturn(true);

        authService.sendPasswordResetOtp("customer@finview.test");
        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtpEmail(eq("customer@finview.test"), otpCaptor.capture());

        var verifyRes = authService.verifyPasswordResetOtp(
                new FinviewAuthService.PasswordResetVerifyRequest("customer@finview.test", otpCaptor.getValue()));
        assertTrue(verifyRes.verified());
        assertNotNull(verifyRes.resetToken());
        assertNull(testUser.getResetOtpHash());

        // Weak password rejected
        assertThrows(IllegalArgumentException.class, () ->
                authService.confirmPasswordReset(new FinviewAuthService.PasswordResetConfirmRequest(
                        "customer@finview.test", verifyRes.resetToken(), "weak", "weak")));

        // Mismatch rejected
        assertThrows(IllegalArgumentException.class, () ->
                authService.confirmPasswordReset(new FinviewAuthService.PasswordResetConfirmRequest(
                        "customer@finview.test", verifyRes.resetToken(), "NewPass@2026", "OtherPass@2026")));

        // Valid reset succeeds
        var confirmRes = authService.confirmPasswordReset(new FinviewAuthService.PasswordResetConfirmRequest(
                "customer@finview.test", verifyRes.resetToken(), "NewPass@2026", "NewPass@2026"));
        assertEquals(true, confirmRes.get("success"));
        assertTrue(passwordEncoder.matches("NewPass@2026", testUser.getPasswordHash()));
        assertFalse(passwordEncoder.matches("OldPass@123", testUser.getPasswordHash()));
        assertNull(testUser.getResetTokenHash());

        // Token reuse rejected
        assertThrows(IllegalArgumentException.class, () ->
                authService.confirmPasswordReset(new FinviewAuthService.PasswordResetConfirmRequest(
                        "customer@finview.test", verifyRes.resetToken(), "Another@2026", "Another@2026")));
    }
}
