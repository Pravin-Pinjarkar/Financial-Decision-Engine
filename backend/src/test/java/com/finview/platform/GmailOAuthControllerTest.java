package com.finview.platform;

import com.finview.platform.controller.GmailOAuthController;
import com.finview.platform.security.FinviewJwtAuthenticationFilter;
import com.finview.platform.security.FinviewJwtService;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeTokenRequest;
import com.google.api.client.googleapis.auth.oauth2.GoogleOAuthConstants;
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GmailOAuthControllerTest {

    @Test
    void authorizeAndCallbackExchangeCodeWithExactProductionRedirectUri() throws Exception {
        AtomicReference<String> capturedRedirectUri = new AtomicReference<>();
        GmailOAuthController controller = new GmailOAuthController((clientId, clientSecret, code, redirectUri) -> {
            capturedRedirectUri.set(redirectUri);
            GoogleTokenResponse response = new GoogleTokenResponse();
            response.setRefreshToken("1//test-refresh-token-value");
            return response;
        });

        var configureMethod = GmailOAuthController.class.getDeclaredMethod(
                "configureForTest", String.class, String.class, String.class);
        configureMethod.setAccessible(true);
        configureMethod.invoke(controller, "test-client-id", "test-client-secret", "");

        FinviewJwtService jwtService = new FinviewJwtService("TestJwtSecretKeyForFinviewPlatform2026LongEnough32Bytes", 3600000L);
        FinviewJwtAuthenticationFilter jwtFilter = new FinviewJwtAuthenticationFilter(jwtService);

        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .addFilters(jwtFilter)
                .build();

        MvcResult authResult = mockMvc.perform(get("/api/oauth2/gmail/authorize")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "finview-backend-uwcy.onrender.com"))
                .andExpect(status().isFound())
                .andReturn();

        String location = authResult.getResponse().getHeader("Location");
        assertNotNull(location);
        assertTrue(location.contains("accounts.google.com/o/oauth2/auth"));
        assertTrue(location.contains("access_type=offline"));
        assertTrue(location.contains("prompt=consent"));
        String decodedLocation = URLDecoder.decode(location, StandardCharsets.UTF_8);
        assertTrue(decodedLocation.contains("redirect_uri=https://finview-backend-uwcy.onrender.com/api/oauth2/gmail/callback"));
        assertTrue(decodedLocation.contains("scope=https://www.googleapis.com/auth/gmail.send"));

        String query = URI.create(location).getQuery();
        String state = null;
        for (String param : query.split("&")) {
            if (param.startsWith("state=")) {
                state = URLDecoder.decode(param.substring("state=".length()), StandardCharsets.UTF_8);
            }
        }
        assertNotNull(state);

        mockMvc.perform(get("/api/oauth2/gmail/callback")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "finview-backend-uwcy.onrender.com")
                        .param("code", "4/0A-auth-code")
                        .param("state", state))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(content().string(containsString("1//test-refresh-token-value")));

        assertEquals("https://finview-backend-uwcy.onrender.com/api/oauth2/gmail/callback", capturedRedirectUri.get());

        // Reusing or invalid state is rejected
        mockMvc.perform(get("/api/oauth2/gmail/callback")
                        .param("code", "4/0A-auth-code")
                        .param("state", state))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("Invalid or Expired State")));
    }

    @Test
    void callbackReportsSafeGoogleOAuthErrorDetailsOnTokenResponseException() throws Exception {
        MockHttpTransport mockTransport = new MockHttpTransport.Builder()
                .setLowLevelHttpResponse(new MockLowLevelHttpResponse()
                        .setStatusCode(401)
                        .setContentType("application/json")
                        .setContent("{\"error\":\"invalid_client\",\"error_description\":\"Unauthorized\"}"))
                .build();

        GmailOAuthController controller = new GmailOAuthController((clientId, clientSecret, code, redirectUri) ->
                new GoogleAuthorizationCodeTokenRequest(
                        mockTransport,
                        GsonFactory.getDefaultInstance(),
                        GoogleOAuthConstants.TOKEN_SERVER_URL,
                        clientId,
                        clientSecret,
                        code,
                        redirectUri)
                        .execute());

        var configureMethod = GmailOAuthController.class.getDeclaredMethod(
                "configureForTest", String.class, String.class, String.class);
        configureMethod.setAccessible(true);
        configureMethod.invoke(controller, "test-client-id", "super-secret-value", "");

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

        MvcResult authResult = mockMvc.perform(get("/api/oauth2/gmail/authorize")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "finview-backend-uwcy.onrender.com"))
                .andExpect(status().isFound())
                .andReturn();

        String query = URI.create(authResult.getResponse().getHeader("Location")).getQuery();
        String state = null;
        for (String param : query.split("&")) {
            if (param.startsWith("state=")) {
                state = URLDecoder.decode(param.substring("state=".length()), StandardCharsets.UTF_8);
            }
        }
        assertNotNull(state);

        // Even without X-Forwarded-* headers on callback, stored redirect_uri is preserved and safe error is rendered
        MvcResult callbackResult = mockMvc.perform(get("/api/oauth2/gmail/callback")
                        .param("code", "4/0A-auth-code")
                        .param("state", state))
                .andExpect(status().isBadGateway())
                .andExpect(content().string(containsString("invalid_client")))
                .andExpect(content().string(containsString("HTTP 401")))
                .andReturn();

        String body = callbackResult.getResponse().getContentAsString();
        assertFalse(body.contains("super-secret-value"));
    }

    @Test
    void jwtFilterSkipsGmailOAuthEndpoints() {
        FinviewJwtService jwtService = new FinviewJwtService("TestJwtSecretKeyForFinviewPlatform2026LongEnough32Bytes", 3600000L);
        var filter = new FinviewJwtAuthenticationFilter(jwtService) {
            public boolean checkSkip(MockHttpServletRequest req) {
                return shouldNotFilter(req);
            }
        };
        assertTrue(filter.checkSkip(new MockHttpServletRequest("GET", "/api/oauth2/gmail/authorize")));
        assertTrue(filter.checkSkip(new MockHttpServletRequest("GET", "/api/oauth2/gmail/callback")));
    }

    @WebMvcTest(controllers = GmailOAuthController.class)
    @Import({
            com.finview.platform.security.FinviewSecurityConfig.class,
            FinviewJwtAuthenticationFilter.class,
            FinviewJwtService.class
    })
    @TestPropertySource(properties = {
            "GMAIL_CLIENT_ID=test-client-id",
            "GMAIL_CLIENT_SECRET=test-client-secret"
    })
    static class SecurityChainIntegrationTest {

        @Autowired
        private MockMvc securityMockMvc;

        @Test
        void gmailOAuthEndpointsArePermittedWithoutJwtByRealSecurityFilterChain() throws Exception {
            securityMockMvc.perform(get("/api/oauth2/gmail/authorize")
                            .header("X-Forwarded-Proto", "https")
                            .header("X-Forwarded-Host", "finview-backend-uwcy.onrender.com"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", containsString("accounts.google.com/o/oauth2/auth")));

            securityMockMvc.perform(get("/api/oauth2/gmail/callback"))
                    .andExpect(status().isBadRequest());
        }
    }
}
