package com.finview.platform.controller;

import com.google.api.client.auth.oauth2.TokenErrorResponse;
import com.google.api.client.auth.oauth2.TokenResponseException;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeRequestUrl;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeTokenRequest;
import com.google.api.client.googleapis.auth.oauth2.GoogleOAuthConstants;
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.http.HttpResponseException;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.gmail.GmailScopes;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One-time Google OAuth 2.0 authorization and callback controller for Gmail REST API setup.
 *
 * <p>Exact production redirect URI:
 * {@code https://finview-backend-uwcy.onrender.com/api/oauth2/gmail/callback}
 */
@RestController
@RequestMapping("/api/oauth2/gmail")
@Slf4j
public class GmailOAuthController {

    public static final String CALLBACK_PATH = "/api/oauth2/gmail/callback";
    private static final long STATE_TTL_SECONDS = 600L;
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 15_000;

    private record PendingAuthState(Instant expiresAt, String redirectUri) {}

    @FunctionalInterface
    public interface TokenExchanger {
        GoogleTokenResponse exchange(String clientId, String clientSecret, String code, String redirectUri)
                throws GeneralSecurityException, IOException;
    }

    @Value("${GMAIL_CLIENT_ID:}")
    private String gmailClientId;

    @Value("${GMAIL_CLIENT_SECRET:}")
    private String gmailClientSecret;

    @Value("${GMAIL_OAUTH_REDIRECT_URI:}")
    private String configuredRedirectUri;

    private final TokenExchanger tokenExchanger;
    private final ConcurrentHashMap<String, PendingAuthState> pendingStates = new ConcurrentHashMap<>();

    @Autowired
    public GmailOAuthController() {
        this(GmailOAuthController::exchangeCodeWithGoogle);
    }

    public GmailOAuthController(TokenExchanger tokenExchanger) {
        this.tokenExchanger = tokenExchanger != null
                ? tokenExchanger
                : GmailOAuthController::exchangeCodeWithGoogle;
    }

    void configureForTest(String clientId, String clientSecret, String redirectUri) {
        this.gmailClientId = clientId;
        this.gmailClientSecret = clientSecret;
        this.configuredRedirectUri = redirectUri;
    }

    @GetMapping("/authorize")
    public ResponseEntity<?> authorize(HttpServletRequest request) {
        if (!isConfigured(gmailClientId) || !isConfigured(gmailClientSecret)) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "error", "GMAIL_OAUTH_CONFIG_MISSING",
                    "message", "GMAIL_CLIENT_ID and GMAIL_CLIENT_SECRET must be configured on the server."
            ));
        }

        purgeExpiredStates();
        String redirectUri = resolveRedirectUri(request);
        String state = UUID.randomUUID().toString();
        pendingStates.put(state, new PendingAuthState(Instant.now().plusSeconds(STATE_TTL_SECONDS), redirectUri));

        String authUrl = new GoogleAuthorizationCodeRequestUrl(
                gmailClientId.trim(),
                redirectUri,
                List.of(GmailScopes.GMAIL_SEND))
                .setAccessType("offline")
                .set("prompt", "consent")
                .setState(state)
                .build();

        log.info("GMAIL_OAUTH_AUTHORIZE_REDIRECTED redirectUri={}", redirectUri);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(authUrl))
                .build();
    }

    @GetMapping(value = "/callback", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error,
            HttpServletRequest request) {

        if (isConfigured(error)) {
            log.warn("GMAIL_OAUTH_CALLBACK_DENIED error={}", error);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderHtml("Authorization Denied",
                            "Google OAuth returned an error: " + HtmlUtils.htmlEscape(error)));
        }

        if (!isConfigured(code)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderHtml("Missing Authorization Code",
                            "No authorization code was provided in the callback request."));
        }

        PendingAuthState authState = isConfigured(state) ? consumeValidState(state) : null;
        if (authState == null) {
            log.warn("GMAIL_OAUTH_CALLBACK_INVALID_STATE");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderHtml("Invalid or Expired State",
                            "Please restart the authorization flow from /api/oauth2/gmail/authorize."));
        }

        if (!isConfigured(gmailClientId) || !isConfigured(gmailClientSecret)) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderHtml("Server OAuth Configuration Missing",
                            "GMAIL_CLIENT_ID and GMAIL_CLIENT_SECRET must be set on the server."));
        }

        String redirectUri = isConfigured(authState.redirectUri())
                ? authState.redirectUri()
                : resolveRedirectUri(request);
        try {
            GoogleTokenResponse tokenResponse = tokenExchanger.exchange(
                    gmailClientId.trim(),
                    gmailClientSecret.trim(),
                    code.trim(),
                    redirectUri);

            String refreshToken = tokenResponse != null ? tokenResponse.getRefreshToken() : null;
            if (!isConfigured(refreshToken)) {
                log.warn("GMAIL_OAUTH_CALLBACK_NO_REFRESH_TOKEN redirectUri={}", redirectUri);
                return ResponseEntity.status(HttpStatus.OK)
                        .contentType(MediaType.TEXT_HTML)
                        .body(renderHtml("Authorization Completed (No Refresh Token Returned)",
                                "Google did not return a new refresh token. Revoke previous app access in your Google Account security settings or retry /api/oauth2/gmail/authorize with prompt=consent."));
            }

            log.info("GMAIL_OAUTH_CALLBACK_SUCCESS redirectUri={} refreshTokenIssued=true", redirectUri);
            HttpHeaders headers = new HttpHeaders();
            headers.setCacheControl("no-store, no-cache, must-revalidate");
            return ResponseEntity.ok()
                    .headers(headers)
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderSuccessHtml(refreshToken));
        } catch (TokenResponseException ex) {
            TokenErrorResponse details = ex.getDetails();
            String oauthError = details != null && isConfigured(details.getError()) ? details.getError() : "token_error";
            String oauthDesc = details != null && isConfigured(details.getErrorDescription())
                    ? sanitizeErrorText(details.getErrorDescription())
                    : "none";
            log.error("GMAIL_OAUTH_CALLBACK_EXCHANGE_FAILED redirectUri={} statusCode={} oauthError={} description={}",
                    redirectUri, ex.getStatusCode(), oauthError, oauthDesc);
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderHtml("Token Exchange Failed (" + oauthError + ")",
                            "Google OAuth returned HTTP " + ex.getStatusCode() + " (" + oauthError + ": " + oauthDesc
                                    + "). Verify GMAIL_CLIENT_ID, GMAIL_CLIENT_SECRET, and Authorized Redirect URI."));
        } catch (HttpResponseException ex) {
            log.error("GMAIL_OAUTH_CALLBACK_EXCHANGE_FAILED redirectUri={} statusCode={} exceptionClass={}",
                    redirectUri, ex.getStatusCode(), ex.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderHtml("Token Exchange Failed (HTTP " + ex.getStatusCode() + ")",
                            "Google OAuth returned HTTP " + ex.getStatusCode()
                                    + ". Verify GMAIL_CLIENT_ID, GMAIL_CLIENT_SECRET, and Authorized Redirect URI."));
        } catch (Exception ex) {
            log.error("GMAIL_OAUTH_CALLBACK_EXCHANGE_FAILED redirectUri={} exceptionClass={} detail={}",
                    redirectUri, ex.getClass().getSimpleName(), sanitizeErrorText(ex.getMessage()));
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderHtml("Token Exchange Failed",
                            "Failed to exchange the authorization code with Google OAuth (" + ex.getClass().getSimpleName()
                                    + "). Verify your GMAIL_CLIENT_ID, GMAIL_CLIENT_SECRET, and Authorized Redirect URI."));
        }
    }

    private String resolveRedirectUri(HttpServletRequest request) {
        if (isConfigured(configuredRedirectUri)) {
            return configuredRedirectUri.trim();
        }
        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        String forwardedHost = request.getHeader("X-Forwarded-Host");
        String scheme = isConfigured(forwardedProto) ? forwardedProto.split(",")[0].trim() : request.getScheme();
        String host = isConfigured(forwardedHost) ? forwardedHost.split(",")[0].trim() : request.getHeader("Host");
        if (!isConfigured(host)) {
            int port = request.getServerPort();
            boolean standardPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                    || ("https".equalsIgnoreCase(scheme) && port == 443);
            host = request.getServerName() + (standardPort ? "" : ":" + port);
        }
        return scheme + "://" + host + CALLBACK_PATH;
    }

    private PendingAuthState consumeValidState(String state) {
        purgeExpiredStates();
        PendingAuthState authState = pendingStates.remove(state);
        if (authState == null || !authState.expiresAt().isAfter(Instant.now())) {
            return null;
        }
        return authState;
    }

    private void purgeExpiredStates() {
        Instant now = Instant.now();
        pendingStates.entrySet().removeIf(entry -> entry.getValue().expiresAt().isBefore(now));
    }

    private static GoogleTokenResponse exchangeCodeWithGoogle(
            String clientId,
            String clientSecret,
            String code,
            String redirectUri) throws GeneralSecurityException, IOException {
        GoogleAuthorizationCodeTokenRequest tokenRequest = new GoogleAuthorizationCodeTokenRequest(
                GoogleNetHttpTransport.newTrustedTransport(),
                GsonFactory.getDefaultInstance(),
                GoogleOAuthConstants.TOKEN_SERVER_URL,
                clientId,
                clientSecret,
                code,
                redirectUri);
        tokenRequest.setRequestInitializer(httpRequest -> {
            httpRequest.setConnectTimeout(CONNECT_TIMEOUT_MS);
            httpRequest.setReadTimeout(READ_TIMEOUT_MS);
        });
        return tokenRequest.execute();
    }

    private static String sanitizeErrorText(String value) {
        if (value == null) {
            return "unknown";
        }
        String singleLine = value.replaceAll("[\\r\\n]+", " ").trim();
        return singleLine.length() > 200 ? singleLine.substring(0, 200) : singleLine;
    }

    private static boolean isConfigured(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static String renderHtml(String title, String message) {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head><meta charset="UTF-8"><title>%s</title></head>
                <body style="font-family: Arial, sans-serif; max-width: 640px; margin: 48px auto; padding: 24px; color: #0f172a;">
                  <h2>%s</h2>
                  <p style="color: #334155; line-height: 1.6;">%s</p>
                </body>
                </html>
                """.formatted(HtmlUtils.htmlEscape(title), HtmlUtils.htmlEscape(title), HtmlUtils.htmlEscape(message));
    }

    private static String renderSuccessHtml(String refreshToken) {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head><meta charset="UTF-8"><title>Gmail OAuth Connected</title></head>
                <body style="font-family: Arial, sans-serif; max-width: 680px; margin: 48px auto; padding: 24px; color: #0f172a;">
                  <h2>Gmail API OAuth 2.0 Authorization Succeeded</h2>
                  <p style="color: #334155; line-height: 1.6;">
                    Copy the refresh token below into your Render environment variable <code>GMAIL_REFRESH_TOKEN</code> and redeploy. Do not share or commit this token.
                  </p>
                  <pre style="background: #f1f5f9; padding: 16px; border-radius: 8px; overflow-x: auto; border: 1px solid #cbd5e1;">%s</pre>
                </body>
                </html>
                """.formatted(HtmlUtils.htmlEscape(refreshToken));
    }
}
