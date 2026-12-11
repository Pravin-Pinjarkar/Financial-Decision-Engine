package com.finview.platform;

import com.finview.platform.model.FinviewRole;
import com.finview.platform.model.FinviewUserDocument;
import com.finview.platform.repository.BankRepository;
import com.finview.platform.repository.FinviewUserRepository;
import com.finview.platform.security.FinviewJwtAuthenticationFilter;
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
import com.google.api.client.googleapis.json.GoogleJsonError;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException;
import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.model.Message;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FinviewForgotPasswordTest {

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
    private FinviewUserDocument user;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        authService = new FinviewAuthService(userRepo, bankRepo, passwordEncoder, jwtService, auditService, emailService);

        user = new FinviewUserDocument();
        user.setId("USR-TEST-1");
        user.setEmail("customer@fview.website");
        user.setDisplayName("Test Customer");
        user.setRole(FinviewRole.CUSTOMER);
        user.setBankId("BANK-A");
        user.setActive(true);
        user.setPasswordHash(passwordEncoder.encode("OldPass@123"));
    }

    @Test
    void fullForgotPasswordOtpVerifyResetAndLoginFlowWorksEndToEnd() {
        when(userRepo.findByEmailIgnoreCase("customer@fview.website")).thenReturn(Optional.of(user));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.sendPasswordResetOtpEmail(eq("customer@fview.website"), anyString())).thenReturn(true);
        when(jwtService.generateToken(any())).thenReturn("jwt-new-token");

        // 1. Send OTP (5-minute expiry)
        var sendRes = authService.forgotPassword("customer@fview.website", "127.0.0.1");
        assertNotNull(sendRes);
        assertEquals(300, sendRes.expiresInSeconds());
        assertNotNull(user.getResetOtpHash());
        assertNotNull(user.getResetOtpExpiresAt());

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtpEmail(eq("customer@fview.website"), otpCaptor.capture());
        String sentOtp = otpCaptor.getValue();
        assertTrue(sentOtp.matches("\\d{6}"));

        // 2. Resend cooldown enforced
        assertThrows(FinviewAuthService.TooManyRequestsException.class,
                () -> authService.forgotPassword("customer@fview.website", "127.0.0.1"));

        // 3. Invalid OTP increments attempts and rejects
        assertThrows(BadCredentialsException.class,
                () -> authService.verifyPasswordResetOtp(
                        new FinviewAuthService.PasswordResetVerifyRequest("customer@fview.website", "000000")));
        assertEquals(1, user.getResetOtpAttempts());

        // 4. Valid OTP issues single-use resetToken and clears OTP hash
        var verifyRes = authService.verifyPasswordResetOtp(
                new FinviewAuthService.PasswordResetVerifyRequest("customer@fview.website", sentOtp));
        assertTrue(verifyRes.verified());
        assertNotNull(verifyRes.resetToken());
        assertNull(user.getResetOtpHash());

        // 5. Reused OTP is rejected
        assertThrows(IllegalArgumentException.class,
                () -> authService.verifyPasswordResetOtp(
                        new FinviewAuthService.PasswordResetVerifyRequest("customer@fview.website", sentOtp)));

        // 6. Confirm password reset updates BCrypt hash and invalidates resetToken
        var resetRes = authService.confirmPasswordReset(new FinviewAuthService.PasswordResetConfirmRequest(
                "customer@fview.website", verifyRes.resetToken(), "NewPass@123", "NewPass@123"));
        assertEquals(Boolean.TRUE, resetRes.get("success"));
        assertEquals("Password reset successfully. Please sign in.", resetRes.get("message"));
        assertNull(user.getResetTokenHash());
        assertTrue(passwordEncoder.matches("NewPass@123", user.getPasswordHash()));
        assertFalse(passwordEncoder.matches("OldPass@123", user.getPasswordHash()));

        // 7. Old password rejected at sign-in, new password accepted
        assertThrows(BadCredentialsException.class,
                () -> authService.login(new FinviewAuthService.LoginRequest("customer@fview.website", "OldPass@123", null, null, null)));
        var loginRes = authService.login(new FinviewAuthService.LoginRequest("customer@fview.website", "NewPass@123", null, null, null));
        assertNotNull(loginRes);
        assertEquals("jwt-new-token", loginRes.token());
    }

    @Test
    void failedEmailDeliveryRollsBackOtpAndThrowsServiceUnavailable() {
        when(userRepo.findByEmailIgnoreCase("customer@fview.website")).thenReturn(Optional.of(user));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.sendPasswordResetOtpEmail(eq("customer@fview.website"), anyString())).thenReturn(false);

        assertThrows(IllegalStateException.class,
                () -> authService.forgotPassword("customer@fview.website", "127.0.0.1"));
        assertNull(user.getResetOtpHash());
        assertNull(user.getResetOtpSentAt());
    }

    @Test
    void expiredOtpIsRejectedAndCleared() {
        user.setResetOtpHash(passwordEncoder.encode("123456"));
        user.setResetOtpExpiresAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        when(userRepo.findByEmailIgnoreCase("customer@fview.website")).thenReturn(Optional.of(user));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThrows(IllegalArgumentException.class,
                () -> authService.verifyPasswordResetOtp(
                        new FinviewAuthService.PasswordResetVerifyRequest("customer@fview.website", "123456")));
        assertNull(user.getResetOtpHash());
    }

    @Test
    void unregisteredEmailReturnsUserNotFoundMessageWithoutSendingOtp() {
        when(userRepo.findByEmailIgnoreCase("unknown@fview.website")).thenReturn(Optional.empty());

        var ex = assertThrows(FinviewAuthService.UserNotFoundException.class,
                () -> authService.forgotPassword("unknown@fview.website", "127.0.0.1"));
        assertEquals("User not found with this email", ex.getMessage());
        verifyNoInteractions(emailService);
    }

    @Test
    void jwtFilterSkipsPublicForgotPasswordEndpointsAndProtectsPrivateRoutes() {
        var filter = new FinviewJwtAuthenticationFilter(jwtService) {
            public boolean checkSkip(MockHttpServletRequest req) {
                return shouldNotFilter(req);
            }
        };
        assertTrue(filter.checkSkip(new MockHttpServletRequest("POST", "/api/auth/forgot-password")));
        assertTrue(filter.checkSkip(new MockHttpServletRequest("POST", "/api/auth/verify-reset-otp")));
        assertTrue(filter.checkSkip(new MockHttpServletRequest("POST", "/api/auth/reset-password")));
        assertFalse(filter.checkSkip(new MockHttpServletRequest("GET", "/api/finview/dashboard")));
        assertFalse(filter.checkSkip(new MockHttpServletRequest("GET", "/api/cross-border/transactions")));
    }

    @Test
    void gmailApiServiceDispatchesBase64MimeAndClassifiesFailures() throws Exception {
        Gmail mockGmail = mock(Gmail.class);
        Gmail.Users mockUsers = mock(Gmail.Users.class);
        Gmail.Users.Messages mockMessages = mock(Gmail.Users.Messages.class);
        Gmail.Users.Messages.Send mockSend = mock(Gmail.Users.Messages.Send.class);

        when(mockGmail.users()).thenReturn(mockUsers);
        when(mockUsers.messages()).thenReturn(mockMessages);
        when(mockMessages.send(eq("me"), any(Message.class))).thenReturn(mockSend);
        when(mockSend.execute()).thenReturn(new Message().setId("gmail-msg-123"));

        FinviewEmailService realEmailService = new FinviewEmailService(
                (id, secret, refresh) -> mockGmail,
                "client-id",
                "client-secret",
                "refresh-token",
                "sender@fview.website");

        assertTrue(realEmailService.sendPasswordResetOtpEmail("customer@fview.website", "654321"));
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(mockMessages, times(1)).send(eq("me"), captor.capture());
        String decodedMime = new String(Base64.getUrlDecoder().decode(captor.getValue().getRaw()), StandardCharsets.UTF_8);
        assertTrue(decodedMime.contains("customer@fview.website"));
        assertTrue(decodedMime.contains("654321"));

        // Timeout -> GMAIL_API_TIMEOUT
        doThrow(new SocketTimeoutException("Read timed out")).when(mockSend).execute();
        assertFalse(realEmailService.sendPasswordResetOtpEmail("customer@fview.website", "654321"));
        assertEquals("GMAIL_API_TIMEOUT", org.slf4j.MDC.get("smtpFailureCategory"));

        // 401 Unauthorized -> GMAIL_OAUTH_INVALID
        GoogleJsonResponseException unauthorizedEx = new GoogleJsonResponseException(
                new HttpResponseException.Builder(401, "Unauthorized", new HttpHeaders()),
                new GoogleJsonError());
        doThrow(unauthorizedEx).when(mockSend).execute();
        assertFalse(realEmailService.sendPasswordResetOtpEmail("customer@fview.website", "654321"));
        assertEquals("GMAIL_OAUTH_INVALID", org.slf4j.MDC.get("smtpFailureCategory"));

        // 403 Forbidden -> GMAIL_API_FORBIDDEN
        GoogleJsonResponseException forbiddenEx = new GoogleJsonResponseException(
                new HttpResponseException.Builder(403, "Forbidden", new HttpHeaders()),
                new GoogleJsonError());
        doThrow(forbiddenEx).when(mockSend).execute();
        assertFalse(realEmailService.sendPasswordResetOtpEmail("customer@fview.website", "654321"));
        assertEquals("GMAIL_API_FORBIDDEN", org.slf4j.MDC.get("smtpFailureCategory"));

        // Missing OAuth config -> GMAIL_OAUTH_MISSING
        FinviewEmailService unconfiguredService = new FinviewEmailService(
                (id, secret, refresh) -> mockGmail, "", "", "", "sender@fview.website");
        assertFalse(unconfiguredService.sendPasswordResetOtpEmail("customer@fview.website", "654321"));
        assertEquals("GMAIL_OAUTH_MISSING", org.slf4j.MDC.get("smtpFailureCategory"));
        org.slf4j.MDC.clear();
    }
}
