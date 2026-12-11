package com.finview.platform.controller;

import com.finview.platform.model.BankDocument;
import com.finview.platform.security.FinviewPrincipal;
import com.finview.platform.service.FinviewAuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class FinviewAuthController {

    private static final Logger log = LoggerFactory.getLogger(FinviewAuthController.class);

    private final FinviewAuthService authService;

    public FinviewAuthController(FinviewAuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/banks")
    public List<BankDocument> listBanks() {
        return authService.listBanks();
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody FinviewAuthService.LoginRequest request) {
        log.info("FinView login request received for email='{}', role='{}', bankId='{}'", request.email(),
                request.role(), request.bankId());
        try {
            var response = authService.login(request);
            log.info("FinView login successful for email='{}', assignedRole='{}', bank='{}'", request.email(),
                    response.role(), response.bankId());
            return ResponseEntity.ok(response);
        } catch (BadCredentialsException ex) {
            log.warn("FinView login bad credentials for email='{}': {}", request.email(), ex.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized", "message", ex.getMessage()));
        } catch (AccessDeniedException ex) {
            log.warn("FinView login access denied for email='{}': {}", request.email(), ex.getMessage());
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden", "message", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            log.warn("FinView login bad request for email='{}': {}", request.email(), ex.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody FinviewAuthService.RegisterRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden", "message", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }

    // ══════════════════ 2FA OTP ENDPOINTS ══════════════════

    @PostMapping("/otp/send")
    public ResponseEntity<?> sendOtp(@RequestBody FinviewAuthService.SendOtpRequest request) {
        try {
            var result = authService.sendOtp(request);
            return ResponseEntity.ok(result);
        } catch (BadCredentialsException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized", "message", ex.getMessage()));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden", "message", ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Email Delivery Unavailable", "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }

    @PostMapping("/otp/verify")
    public ResponseEntity<?> verifyOtp(@RequestBody FinviewAuthService.VerifyOtpRequest request) {
        try {
            var response = authService.verifyOtp(request);
            return ResponseEntity.ok(response);
        } catch (BadCredentialsException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized", "message", ex.getMessage()));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden", "message", ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Email Delivery Unavailable", "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }

    // ══════════════════ 2FA BIOMETRIC FACE ID ENDPOINTS ══════════════════

    @GetMapping("/face/status")
    public ResponseEntity<?> getFaceStatus(@RequestParam String email) {
        try {
            return ResponseEntity.ok(authService.getFaceStatus(email));
        } catch (Exception ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }

    @PostMapping("/face/register")
    public ResponseEntity<?> registerFace(@RequestBody FinviewAuthService.RegisterFaceRequest request) {
        try {
            return ResponseEntity.ok(authService.registerFace(request));
        } catch (BadCredentialsException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized", "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }

    @PostMapping("/face/verify")
    public ResponseEntity<?> verifyFace(@RequestBody FinviewAuthService.VerifyFaceRequest request) {
        try {
            var response = authService.verifyFace(request);
            return ResponseEntity.ok(response);
        } catch (BadCredentialsException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized", "message", ex.getMessage()));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden", "message", ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Email Delivery Unavailable", "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(@AuthenticationPrincipal FinviewPrincipal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized", "message", "No active session"));
        }
        return ResponseEntity.ok(Map.of(
                "userId", principal.getUserId(),
                "email", principal.getEmail(),
                "displayName", principal.getDisplayName(),
                "role", principal.getRole().name(),
                "roleLabel", principal.getRole().getLabel(),
                "bankId", principal.getBankId() != null ? principal.getBankId() : "",
                "bankName", principal.getBankName() != null ? principal.getBankName() : "",
                "linkedCustomerId", principal.getLinkedCustomerId() != null ? principal.getLinkedCustomerId() : ""));
    }

    // ══════════════════ PASSWORD RESET (EMAIL OTP) ══════════════════

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(
            @RequestBody FinviewAuthService.PasswordResetSendRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        String corrId = resolveCorrelationId(httpRequest);
        org.slf4j.MDC.put("correlationId", corrId);
        log.info("[AuthFlow] AUTH_CONTROLLER_ENTERED correlationId={} endpoint=/api/auth/forgot-password", corrId);
        try {
            String forwarded = httpRequest != null ? httpRequest.getHeader("X-Forwarded-For") : null;
            String clientIp = (forwarded != null && !forwarded.isBlank())
                    ? forwarded.split(",")[0].trim()
                    : (httpRequest != null ? httpRequest.getRemoteAddr() : null);
            return ResponseEntity.ok(authService.forgotPassword(request != null ? request.email() : null, clientIp));
        } catch (FinviewAuthService.UserNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Not Found", "correlationId", corrId, "message", ex.getMessage()));
        } catch (FinviewAuthService.TooManyRequestsException ex) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("error", "Too Many Requests", "correlationId", corrId, "message", ex.getMessage()));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden", "correlationId", corrId, "message", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "correlationId", corrId, "message", ex.getMessage()));
        } catch (FinviewAuthService.EmailDeliveryException ex) {
            log.error("[AuthFlow] FORGOT_PASSWORD_503 correlationId={} category={} error={}", corrId, ex.getCategory(), ex.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of(
                            "error", "Email Delivery Unavailable",
                            "category", ex.getCategory(),
                            "correlationId", corrId,
                            "message", ex.getMessage()));
        } catch (IllegalStateException ex) {
            log.error("[AuthFlow] FORGOT_PASSWORD_503 correlationId={} error={}", corrId, ex.getMessage(), ex);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Email Delivery Unavailable", "correlationId", corrId, "message", ex.getMessage()));
        } catch (Exception ex) {
            log.error("[AuthFlow] FORGOT_PASSWORD_500 correlationId={} exceptionClass={} error={}",
                    corrId, ex.getClass().getName(), ex.getMessage(), ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Internal Server Error", "correlationId", corrId, "message", "An unexpected error occurred."));
        } finally {
            org.slf4j.MDC.remove("correlationId");
        }
    }

    private String resolveCorrelationId(jakarta.servlet.http.HttpServletRequest httpRequest) {
        if (httpRequest != null) {
            Object attr = httpRequest.getAttribute("finview.correlationId");
            if (attr instanceof String s && !s.isBlank()) {
                return s;
            }
            String hdr = httpRequest.getHeader("X-Correlation-ID");
            if (hdr != null && !hdr.isBlank()) {
                return hdr.trim();
            }
        }
        return java.util.UUID.randomUUID().toString().substring(0, 8);
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody FinviewAuthService.ResetPasswordUnifiedRequest request) {
        try {
            if (request != null && request.resetToken() != null && !request.resetToken().isBlank()) {
                return ResponseEntity.ok(authService.confirmPasswordReset(
                        new FinviewAuthService.PasswordResetConfirmRequest(
                                request.email(), request.resetToken(), request.newPassword(), request.confirmPassword())));
            }
            return ResponseEntity.ok(authService.resetPassword(
                    new FinviewAuthService.ResetPasswordRequest(
                            request != null ? request.email() : null,
                            request != null ? request.otp() : null,
                            request != null ? request.newPassword() : null)));
        } catch (FinviewAuthService.TooManyRequestsException ex) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("error", "Too Many Requests", "message", ex.getMessage()));
        } catch (BadCredentialsException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized", "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }

    @PostMapping("/verify-reset-otp")
    public ResponseEntity<?> verifyResetOtp(@RequestBody FinviewAuthService.PasswordResetVerifyRequest request) {
        return verifyPasswordResetOtp(request);
    }

    @PostMapping("/password-reset/send-otp")
    public ResponseEntity<?> sendPasswordResetOtp(@RequestBody FinviewAuthService.PasswordResetSendRequest request) {
        try {
            return ResponseEntity.ok(authService.sendPasswordResetOtp(request != null ? request.email() : null));
        } catch (FinviewAuthService.UserNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Not Found", "message", ex.getMessage()));
        } catch (FinviewAuthService.TooManyRequestsException ex) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("error", "Too Many Requests", "message", ex.getMessage()));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Forbidden", "message", ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Email Delivery Unavailable", "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }

    @PostMapping("/password-reset/verify-otp")
    public ResponseEntity<?> verifyPasswordResetOtp(@RequestBody FinviewAuthService.PasswordResetVerifyRequest request) {
        try {
            return ResponseEntity.ok(authService.verifyPasswordResetOtp(request));
        } catch (FinviewAuthService.TooManyRequestsException ex) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("error", "Too Many Requests", "message", ex.getMessage()));
        } catch (BadCredentialsException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized", "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }

    @PostMapping("/password-reset/confirm")
    public ResponseEntity<?> confirmPasswordReset(@RequestBody FinviewAuthService.PasswordResetConfirmRequest request) {
        try {
            return ResponseEntity.ok(authService.confirmPasswordReset(request));
        } catch (BadCredentialsException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized", "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", ex.getMessage()));
        }
    }
}
