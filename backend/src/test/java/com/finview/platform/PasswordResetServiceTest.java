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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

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
    private FinviewAuditService auditService;
    @Mock
    private FinviewEmailService emailService;

    private FinviewJwtService jwtService;
    private PasswordEncoder passwordEncoder;
    private FinviewAuthService authService;
    private FinviewUserDocument testUser;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new FinviewJwtService("Test-FinView-256Bit-JWT-Secret-Key-For-Unit-Tests-2026", 28800000L);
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
    void unknownEmailReceivesGenericResponseWithoutEnumeration() {
        when(userRepo.findByEmailIgnoreCase("unknown@finview.test")).thenReturn(Optional.empty());
        var res = authService.forgotPassword("unknown@finview.test", "127.0.0.1");
        assertTrue(res.sent());
        assertTrue(res.message().contains("If an account is registered"));
        verify(emailService, never()).sendPasswordResetOtpEmail(anyString(), anyString());
    }

    @Test
    void existingUserForgotPasswordHashesOtpEnforcesCooldownAndHandlesEmailFailure() {
        when(userRepo.findByEmailIgnoreCase("customer@finview.test")).thenReturn(Optional.of(testUser));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.sendPasswordResetOtpEmail(anyString(), anyString())).thenReturn(true);

        var res = authService.forgotPassword("  Customer@FinView.Test ", "10.0.0.1");
        assertTrue(res.sent());
        assertEquals(60, res.resendCooldownSeconds());

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtpEmail(eq("customer@finview.test"), otpCaptor.capture());
        String otp = otpCaptor.getValue();
        assertTrue(otp.matches("\\d{6}"));
        assertNotEquals(otp, testUser.getResetOtpHash());
        assertTrue(passwordEncoder.matches(otp, testUser.getResetOtpHash()));

        // Resend cooldown enforced
        assertThrows(FinviewAuthService.TooManyRequestsException.class,
                () -> authService.forgotPassword("customer@finview.test", "10.0.0.1"));

        // Email failure clears OTP & cooldown and throws safe message
        testUser.setResetOtpSentAt(null);
        when(emailService.sendPasswordResetOtpEmail(anyString(), anyString())).thenReturn(false);
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> authService.forgotPassword("customer@finview.test", "10.0.0.1"));
        assertFalse(ex.getMessage().toLowerCase().contains("smtp"));
        assertNull(testUser.getResetOtpHash());
        assertNull(testUser.getResetOtpSentAt());
    }

    @Test
    void invalidExpiredShortPasswordAndAttemptLimitsRejected() {
        when(userRepo.findByEmailIgnoreCase("customer@finview.test")).thenReturn(Optional.of(testUser));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        testUser.setResetOtpHash(passwordEncoder.encode("123456"));
        testUser.setResetOtpExpiresAt(Instant.now().plus(10, ChronoUnit.MINUTES));
        testUser.setResetOtpAttempts(0);

        // Short password < 8 chars rejected
        assertThrows(IllegalArgumentException.class, () ->
                authService.resetPassword(new FinviewAuthService.ResetPasswordRequest(
                        "customer@finview.test", "123456", "Ab1@x")));

        // 5 wrong OTP attempts lock out and clear hash
        for (int i = 0; i < 5; i++) {
            assertThrows(BadCredentialsException.class, () ->
                    authService.resetPassword(new FinviewAuthService.ResetPasswordRequest(
                            "customer@finview.test", "000000", "NewPass@2026")));
        }
        assertNull(testUser.getResetOtpHash());

        // Expired OTP rejected
        testUser.setResetOtpHash(passwordEncoder.encode("654321"));
        testUser.setResetOtpExpiresAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        testUser.setResetOtpAttempts(0);
        assertThrows(IllegalArgumentException.class, () ->
                authService.resetPassword(new FinviewAuthService.ResetPasswordRequest(
                        "customer@finview.test", "654321", "NewPass@2026")));
        assertNull(testUser.getResetOtpHash());
    }

    @Test
    void validOtpSurvivesRestartUpdatesPasswordAllowsLoginAndRejectsReuse() {
        when(userRepo.findByEmailIgnoreCase("customer@finview.test")).thenReturn(Optional.of(testUser));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.sendPasswordResetOtpEmail(anyString(), anyString())).thenReturn(true);

        authService.forgotPassword("customer@finview.test", "10.0.0.2");
        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtpEmail(eq("customer@finview.test"), otpCaptor.capture());
        String otp = otpCaptor.getValue();

        // Simulate application restart by creating a new FinviewAuthService backed by same persisted user
        FinviewAuthService restartedService = new FinviewAuthService(
                userRepo, bankRepo, passwordEncoder, jwtService, auditService, emailService);

        var resetRes = restartedService.resetPassword(
                new FinviewAuthService.ResetPasswordRequest("customer@finview.test", otp, "NewPass@2026"));
        assertEquals(true, resetRes.get("success"));
        assertTrue(passwordEncoder.matches("NewPass@2026", testUser.getPasswordHash()));
        assertNull(testUser.getResetOtpHash());

        // Reused OTP rejected
        assertThrows(IllegalArgumentException.class, () ->
                restartedService.resetPassword(
                        new FinviewAuthService.ResetPasswordRequest("customer@finview.test", otp, "Another@2026")));

        // New password works with login; old password fails
        var loginRes = restartedService.login(new FinviewAuthService.LoginRequest(
                "customer@finview.test", "NewPass@2026", "CUSTOMER", "BANK-A", null));
        assertNotNull(loginRes.token());

        assertThrows(BadCredentialsException.class, () ->
                restartedService.login(new FinviewAuthService.LoginRequest(
                        "customer@finview.test", "OldPass@123", "CUSTOMER", "BANK-A", null)));
    }

    @Test
    void concurrentResetRequestsCannotReuseSingleOtp() throws Exception {
        when(userRepo.findByEmailIgnoreCase("customer@finview.test")).thenReturn(Optional.of(testUser));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        testUser.setResetOtpHash(passwordEncoder.encode("778899"));
        testUser.setResetOtpExpiresAt(Instant.now().plus(10, ChronoUnit.MINUTES));
        testUser.setResetOtpAttempts(0);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicInteger successes = new AtomicInteger(0);
        AtomicInteger failures = new AtomicInteger(0);
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            tasks.add(() -> {
                try {
                    authService.resetPassword(new FinviewAuthService.ResetPasswordRequest(
                            "customer@finview.test", "778899", "Concurrent@2026"));
                    successes.incrementAndGet();
                } catch (Exception ex) {
                    failures.incrementAndGet();
                }
                return null;
            });
        }
        List<Future<Void>> futures = pool.invokeAll(tasks);
        for (Future<Void> f : futures) f.get();
        pool.shutdown();

        assertEquals(1, successes.get());
        assertEquals(1, failures.get());
    }
}
