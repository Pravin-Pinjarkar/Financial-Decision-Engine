package com.finview.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finview.platform.controller.FinviewAuthController;
import com.finview.platform.model.BankDocument;
import com.finview.platform.model.FinviewRole;
import com.finview.platform.model.FinviewUserDocument;
import com.finview.platform.repository.BankRepository;
import com.finview.platform.repository.FinviewUserRepository;
import com.finview.platform.security.FinviewJwtAuthenticationFilter;
import com.finview.platform.security.FinviewJwtService;
import com.finview.platform.security.FinviewSecurityConfig;
import com.finview.platform.service.FinviewAuditService;
import com.finview.platform.service.FinviewAuthService;
import com.finview.platform.service.FinviewEmailService;
import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.model.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FinviewAuthEndpointsMockMvcTest {

    @RestController
    static class StubProtectedController {
        @GetMapping("/api/finview/dashboard")
        public Map<String, Object> dashboard() {
            return Map.of("ok", true);
        }
    }

    private MockMvc mockMvc;
    private FinviewUserRepository userRepo;
    private BankRepository bankRepo;
    private Gmail.Users.Messages gmailMessages;
    private Gmail.Users.Messages.Send gmailSend;
    private Map<String, FinviewUserDocument> userStore;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() throws Exception {
        userStore = new ConcurrentHashMap<>();
        userRepo = mock(FinviewUserRepository.class);
        bankRepo = mock(BankRepository.class);
        Gmail gmail = mock(Gmail.class);
        Gmail.Users gmailUsers = mock(Gmail.Users.class);
        gmailMessages = mock(Gmail.Users.Messages.class);
        gmailSend = mock(Gmail.Users.Messages.Send.class);
        when(gmail.users()).thenReturn(gmailUsers);
        when(gmailUsers.messages()).thenReturn(gmailMessages);
        when(gmailMessages.send(anyString(), any(Message.class))).thenReturn(gmailSend);
        when(gmailSend.execute()).thenReturn(new Message().setId("msg-mock-1"));

        BankDocument bankA = BankDocument.builder().id("BANK-A").name("First National Bank").code("BANK-A").status("ACTIVE").build();
        when(bankRepo.findById("BANK-A")).thenReturn(Optional.of(bankA));

        when(userRepo.save(any(FinviewUserDocument.class))).thenAnswer(inv -> {
            FinviewUserDocument u = inv.getArgument(0);
            if (u.getId() == null) u.setId("USR-" + (userStore.size() + 1));
            userStore.put(u.getEmail().toLowerCase(), u);
            return u;
        });
        when(userRepo.findByEmailIgnoreCase(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0, String.class).trim().toLowerCase();
            return Optional.ofNullable(userStore.get(key));
        });

        FinviewJwtService jwtService = new FinviewJwtService("TestJwtSecretKeyForFinviewPlatform2026LongEnough32Bytes", 3600000L);
        FinviewEmailService emailService = new FinviewEmailService(
                (id, secret, refresh) -> gmail,
                "test-client-id",
                "test-client-secret",
                "test-refresh-token",
                "noreply@fview.website");
        FinviewAuditService auditService = mock(FinviewAuditService.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        FinviewAuthService authService = new FinviewAuthService(userRepo, bankRepo, encoder, jwtService, auditService, emailService);

        FinviewAuthController authController = new FinviewAuthController(authService);
        FinviewJwtAuthenticationFilter jwtFilter = new FinviewJwtAuthenticationFilter(jwtService);

        mockMvc = MockMvcBuilders
                .standaloneSetup(authController, new StubProtectedController())
                .addFilters(jwtFilter)
                .build();
    }

    @Test
    void allAuthEndpointsWorkEndToEndThroughMockMvc() throws Exception {
        // 1. Register -> 201 Created
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "email", "AuditUser@fview.website",
                                "password", "OldPass@123",
                                "displayName", "Audit User",
                                "role", "TREASURY_OFFICER",
                                "bankId", "BANK-A"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.email").value("audituser@fview.website"));

        // 2. Login -> 200 OK (valid) & 401 (invalid)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "email", "audituser@fview.website",
                                "password", "OldPass@123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "email", "audituser@fview.website",
                                "password", "WrongPass@123"
                        ))))
                .andExpect(status().isUnauthorized());

        // 3. Forgot Password (unregistered) -> 404 "User not found with this email"
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@fview.website\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("User not found with this email"));

        // 4. Forgot Password (registered, with expired/malformed Authorization header) -> 200 OK + SMTP invoked
        mockMvc.perform(post("/api/auth/forgot-password")
                        .header("Authorization", "Bearer expired.malformed.jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"  AuditUser@fview.website  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sent").value(true))
                .andExpect(jsonPath("$.expiresInSeconds").value(300));

        ArgumentCaptor<Message> msgCaptor = ArgumentCaptor.forClass(Message.class);
        verify(gmailMessages, times(1)).send(eq("me"), msgCaptor.capture());
        String rawMime = new String(
                java.util.Base64.getUrlDecoder().decode(msgCaptor.getValue().getRaw()),
                java.nio.charset.StandardCharsets.UTF_8);
        var matcher = java.util.regex.Pattern.compile(">\\s*(\\d{6})\\s*<").matcher(rawMime);
        assertTrue(matcher.find(), "6-digit OTP should be embedded in email HTML");
        String otp = matcher.group(1);

        // 5. Verify OTP -> 200 OK with single-use resetToken
        String verifyJson = mockMvc.perform(post("/api/auth/verify-reset-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "email", "audituser@fview.website",
                                "otp", otp
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.resetToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String resetToken = mapper.readTree(verifyJson).get("resetToken").asText();

        // 6. Reset Password -> 200 OK
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "email", "audituser@fview.website",
                                "resetToken", resetToken,
                                "newPassword", "NewPass@456",
                                "confirmPassword", "NewPass@456"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Password reset successfully. Please sign in."));

        // 7. Old password rejected, new password accepted
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "email", "audituser@fview.website",
                                "password", "OldPass@123"
                        ))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "email", "audituser@fview.website",
                                "password", "NewPass@456"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // 8. Gmail API timeout returns 503 with category
        FinviewUserDocument stored = userStore.get("audituser@fview.website");
        stored.setResetOtpSentAt(null);
        doThrow(new java.net.SocketTimeoutException("Read timed out")).when(gmailSend).execute();
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"audituser@fview.website\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.category").value("GMAIL_API_TIMEOUT"))
                .andExpect(jsonPath("$.message", containsString("Unable to deliver verification email at this time")));
    }
}
