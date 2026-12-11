package com.finview.platform.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleOAuthConstants;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpRequestInitializer;
import com.google.api.client.http.HttpResponseException;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.model.Message;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.UserCredentials;
import jakarta.annotation.PostConstruct;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.net.ssl.SSLException;
import java.util.Base64;
import java.util.Properties;
import java.util.UUID;

/**
 * Email delivery service using the official Gmail REST API over HTTPS
 * ({@code POST https://gmail.googleapis.com/gmail/v1/users/me/messages/send})
 * with OAuth 2.0 refresh-token credentials.
 */
@Service
@Slf4j
public class FinviewEmailService {

    private static final String APPLICATION_NAME = "FINVIEW Financial Decision Platform";
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 15_000;
    private static final String MDC_FAILURE_CATEGORY_KEY = "smtpFailureCategory";

    @FunctionalInterface
    public interface GmailClientSupplier {
        Gmail create(String clientId, String clientSecret, String refreshToken)
                throws GeneralSecurityException, IOException;
    }

    @Value("${GMAIL_CLIENT_ID:}")
    private String gmailClientId;

    @Value("${GMAIL_CLIENT_SECRET:}")
    private String gmailClientSecret;

    @Value("${GMAIL_REFRESH_TOKEN:}")
    private String gmailRefreshToken;

    @Value("${EMAIL_USER:${MAIL_USERNAME:}}")
    private String emailUser;

    private final GmailClientSupplier gmailClientSupplier;

    @Autowired
    public FinviewEmailService() {
        this(FinviewEmailService::buildDefaultGmailClient);
    }

    public FinviewEmailService(GmailClientSupplier gmailClientSupplier) {
        this.gmailClientSupplier = gmailClientSupplier != null
                ? gmailClientSupplier
                : FinviewEmailService::buildDefaultGmailClient;
    }

    public FinviewEmailService(
            GmailClientSupplier gmailClientSupplier,
            String clientId,
            String clientSecret,
            String refreshToken,
            String senderEmail) {
        this(gmailClientSupplier);
        this.gmailClientId = clientId;
        this.gmailClientSecret = clientSecret;
        this.gmailRefreshToken = refreshToken;
        this.emailUser = senderEmail;
    }

    /**
     * Package-private helper for unit tests to inject configuration without Spring reflection.
     */
    void configureForTest(String clientId, String clientSecret, String refreshToken, String senderEmail) {
        this.gmailClientId = clientId;
        this.gmailClientSecret = clientSecret;
        this.gmailRefreshToken = refreshToken;
        this.emailUser = senderEmail;
    }

    @PostConstruct
    public void logEmailConfigStatus() {
        log.info(
                "FINVIEW_EMAIL_CONFIG transport=GMAIL_REST_API gmailClientIdConfigured={} gmailClientSecretConfigured={} gmailRefreshTokenConfigured={} emailUserConfigured={}",
                isConfigured(gmailClientId),
                isConfigured(gmailClientSecret),
                isConfigured(gmailRefreshToken),
                isConfigured(emailUser));
    }

    public boolean sendOtpEmail(String toEmail, String otpCode) {
        String subject = "FINVIEW | Your Sign-In Verification Code";
        String heading = "Verify Your Sign-In";
        String leadText = "We received a request to sign in to your FINVIEW account.\n\n"
                + "Enter the verification code below to securely complete your sign-in.";
        String securityNotice = "If you did not attempt to sign in, please ignore this email or contact FINVIEW support.";
        String plainBody = buildOtpEmailPlainText(heading, leadText, otpCode, securityNotice);
        String htmlBody = buildOtpEmailHtml("SIGN-IN VERIFICATION", heading,
                "We received a request to sign in to your FINVIEW account.<br><br>Enter the verification code below to securely complete your sign-in.",
                otpCode, securityNotice);
        return sendViaGmailApi(toEmail, subject, plainBody, htmlBody, "SIGN_IN_OTP");
    }

    public boolean sendPasswordResetOtpEmail(String toEmail, String otpCode) {
        String subject = "FINVIEW | Your Password Reset Verification Code";
        String heading = "Reset Your Password";
        String leadText = "We received a request to reset the password for your FINVIEW account.\n\n"
                + "Use the verification code below to securely reset your password.";
        String securityNotice = "If you did not request a password reset, you can safely ignore this email. Your password will remain unchanged.";
        String plainBody = buildOtpEmailPlainText(heading, leadText, otpCode, securityNotice);
        String htmlBody = buildOtpEmailHtml("PASSWORD RESET", heading,
                "We received a request to reset the password for your FINVIEW account.<br><br>Use the verification code below to securely reset your password.",
                otpCode, securityNotice);
        return sendViaGmailApi(toEmail, subject, plainBody, htmlBody, "PASSWORD_RESET_OTP");
    }

    private boolean sendViaGmailApi(String toEmail, String subject, String plainBody, String htmlBody, String emailType) {
        String correlationId = corrId();
        String maskedRecipient = maskEmail(toEmail);
        long startNanos = System.nanoTime();
        MDC.remove(MDC_FAILURE_CATEGORY_KEY);

        if (!isConfigured(emailUser)) {
            MDC.put(MDC_FAILURE_CATEGORY_KEY, "EMAIL_SENDER_MISSING");
            log.error("GMAIL_API_SEND_FAILED corrId={} recipient={} type={} category=EMAIL_SENDER_MISSING detail=EMAIL_USER_not_configured",
                    correlationId, maskedRecipient, emailType);
            return false;
        }

        if (!isConfigured(gmailClientId) || !isConfigured(gmailClientSecret) || !isConfigured(gmailRefreshToken)) {
            MDC.put(MDC_FAILURE_CATEGORY_KEY, "GMAIL_OAUTH_MISSING");
            log.error("GMAIL_API_SEND_FAILED corrId={} recipient={} type={} category=GMAIL_OAUTH_MISSING clientIdSet={} clientSecretSet={} refreshTokenSet={}",
                    correlationId, maskedRecipient, emailType,
                    isConfigured(gmailClientId), isConfigured(gmailClientSecret), isConfigured(gmailRefreshToken));
            return false;
        }

        log.info("GMAIL_API_SEND_STARTED corrId={} recipient={} type={}",
                correlationId, maskedRecipient, emailType);

        try {
            Gmail gmail = gmailClientSupplier.create(
                    gmailClientId.trim(),
                    gmailClientSecret.trim(),
                    gmailRefreshToken.trim());

            MimeMessage mimeMessage = buildMimeMessage(emailUser.trim(), toEmail.trim(), subject, plainBody, htmlBody);
            Message gmailMessage = encodeMimeMessage(mimeMessage);

            Message sent = gmail.users().messages().send("me", gmailMessage).execute();
            long elapsedMs = elapsedMillis(startNanos);

            if (sent == null || !isConfigured(sent.getId())) {
                MDC.put(MDC_FAILURE_CATEGORY_KEY, "GMAIL_API_REJECTED");
                log.error("GMAIL_API_SEND_FAILED corrId={} recipient={} type={} category=GMAIL_API_REJECTED elapsedMs={} detail=empty_message_id_returned",
                        correlationId, maskedRecipient, emailType, elapsedMs);
                return false;
            }

            log.info("GMAIL_API_SEND_SUCCESS corrId={} recipient={} type={} messageId={} elapsedMs={}",
                    correlationId, maskedRecipient, emailType, sent.getId(), elapsedMs);
            return true;
        } catch (Exception ex) {
            long elapsedMs = elapsedMillis(startNanos);
            String category = classifyGmailException(ex);
            int statusCode = extractStatusCode(ex);
            MDC.put(MDC_FAILURE_CATEGORY_KEY, category);
            log.error("GMAIL_API_SEND_FAILED corrId={} recipient={} type={} category={} statusCode={} elapsedMs={} exceptionClass={} causeChain={} detail={}",
                    correlationId, maskedRecipient, emailType, category, statusCode, elapsedMs,
                    ex.getClass().getSimpleName(), formatCauseChain(ex), safeMessage(ex));
            return false;
        }
    }

    private static Gmail buildDefaultGmailClient(String clientId, String clientSecret, String refreshToken)
            throws GeneralSecurityException, IOException {
        return buildGmailClientWithTransport(
                GoogleNetHttpTransport.newTrustedTransport(),
                clientId,
                clientSecret,
                refreshToken);
    }

    /**
     * Builds a {@link Gmail} client using the provided {@link HttpTransport} for both
     * OAuth 2.0 token refresh ({@code https://oauth2.googleapis.com/token}) and Gmail API calls.
     */
    public static Gmail buildGmailClientWithTransport(
            HttpTransport httpTransport,
            String clientId,
            String clientSecret,
            String refreshToken) {
        UserCredentials credentials = UserCredentials.newBuilder()
                .setClientId(clientId)
                .setClientSecret(clientSecret)
                .setRefreshToken(refreshToken)
                .setTokenServerUri(URI.create(GoogleOAuthConstants.TOKEN_SERVER_URL))
                .setHttpTransportFactory(() -> httpTransport)
                .build();

        HttpCredentialsAdapter credentialsAdapter = new HttpCredentialsAdapter(credentials);
        HttpRequestInitializer requestInitializer = request -> {
            credentialsAdapter.initialize(request);
            request.setConnectTimeout(CONNECT_TIMEOUT_MS);
            request.setReadTimeout(READ_TIMEOUT_MS);
        };

        return new Gmail.Builder(httpTransport, GsonFactory.getDefaultInstance(), requestInitializer)
                .setApplicationName(APPLICATION_NAME)
                .build();
    }

    private static MimeMessage buildMimeMessage(
            String fromEmail,
            String toEmail,
            String subject,
            String plainBody,
            String htmlBody) throws MessagingException {
        Session session = Session.getInstance(new Properties(), null);
        MimeMessage email = new MimeMessage(session);
        email.setFrom(new InternetAddress(fromEmail));
        email.addRecipient(jakarta.mail.Message.RecipientType.TO, new InternetAddress(toEmail));
        email.setSubject(subject, StandardCharsets.UTF_8.name());

        MimeBodyPart textPart = new MimeBodyPart();
        textPart.setText(plainBody, StandardCharsets.UTF_8.name());

        MimeBodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(htmlBody, "text/html; charset=UTF-8");

        MimeMultipart multipart = new MimeMultipart("alternative");
        multipart.addBodyPart(textPart);
        multipart.addBodyPart(htmlPart);
        email.setContent(multipart);
        return email;
    }

    private static Message encodeMimeMessage(MimeMessage mimeMessage) throws MessagingException, IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        mimeMessage.writeTo(buffer);
        String encodedEmail = Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.toByteArray());
        Message message = new Message();
        message.setRaw(encodedEmail);
        return message;
    }

    static String classifyGmailException(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor instanceof GoogleJsonResponseException jsonEx) {
                int code = jsonEx.getStatusCode();
                if (code == 401) {
                    return "GMAIL_OAUTH_INVALID";
                }
                if (code == 403) {
                    return "GMAIL_API_FORBIDDEN";
                }
                if (code == 429) {
                    return "GMAIL_RATE_LIMITED";
                }
                if (code >= 500) {
                    return "GMAIL_API_SERVER_ERROR";
                }
                return "GMAIL_API_REJECTED";
            }

            if (cursor instanceof HttpResponseException httpEx) {
                String content = httpEx.getContent() != null ? httpEx.getContent().toLowerCase() : "";
                if (content.contains("invalid_grant") || content.contains("token has been expired or revoked")) {
                    return "GMAIL_OAUTH_INVALID_GRANT";
                }
                if (content.contains("invalid_client") || content.contains("unauthorized_client")) {
                    return "GMAIL_OAUTH_INVALID_CLIENT";
                }
                if (content.contains("insufficient") || content.contains("access_denied") || httpEx.getStatusCode() == 403) {
                    return "GMAIL_API_FORBIDDEN";
                }
                if (httpEx.getStatusCode() == 401) {
                    return "GMAIL_OAUTH_INVALID";
                }
                if (httpEx.getStatusCode() == 429) {
                    return "GMAIL_RATE_LIMITED";
                }
                if (httpEx.getStatusCode() >= 500) {
                    return "GMAIL_API_SERVER_ERROR";
                }
            }

            if (cursor instanceof SocketTimeoutException) {
                return "GMAIL_API_TIMEOUT";
            }
            if (cursor instanceof UnknownHostException
                    || cursor instanceof SocketException
                    || cursor instanceof SSLException) {
                return "GMAIL_API_NETWORK_ERROR";
            }

            String msg = cursor.getMessage() != null ? cursor.getMessage().toLowerCase() : "";
            if (msg.contains("invalid_grant") || msg.contains("token has been expired or revoked")) {
                return "GMAIL_OAUTH_INVALID_GRANT";
            }
            if (msg.contains("invalid_client") || msg.contains("unauthorized_client")) {
                return "GMAIL_OAUTH_INVALID_CLIENT";
            }
            if (msg.contains("insufficient") || msg.contains("scope")) {
                return "GMAIL_API_FORBIDDEN";
            }
            if (msg.contains("error getting access token")) {
                return "GMAIL_OAUTH_INVALID";
            }
            if (msg.contains("timed out") || msg.contains("timeout")) {
                return "GMAIL_API_TIMEOUT";
            }
            cursor = cursor.getCause();
        }

        return "GMAIL_API_TRANSPORT_ERROR";
    }

    private static int extractStatusCode(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor instanceof HttpResponseException httpEx) {
                return httpEx.getStatusCode();
            }
            cursor = cursor.getCause();
        }
        return -1;
    }

    private static String formatCauseChain(Throwable ex) {
        StringBuilder sb = new StringBuilder();
        Throwable cursor = ex;
        int depth = 0;
        while (cursor != null && depth < 6) {
            if (depth > 0) {
                sb.append(" -> ");
            }
            sb.append(cursor.getClass().getSimpleName());
            String msg = sanitizeText(cursor.getMessage());
            if (!msg.isEmpty()) {
                sb.append(": ").append(msg);
            }
            if (cursor instanceof HttpResponseException httpEx) {
                sb.append(" [httpStatus=").append(httpEx.getStatusCode());
                String content = sanitizeText(httpEx.getContent());
                if (!content.isEmpty()) {
                    sb.append(", body=").append(content);
                }
                sb.append("]");
            }
            cursor = cursor.getCause();
            depth++;
        }
        return sb.toString();
    }

    private static String safeMessage(Throwable ex) {
        if (ex == null || ex.getMessage() == null) {
            return "unknown";
        }
        String msg = sanitizeText(ex.getMessage());
        return msg.isEmpty() ? "unknown" : msg;
    }

    private static String sanitizeText(String raw) {
        if (raw == null) {
            return "";
        }
        String singleLine = raw.replaceAll("[\\r\\n]+", " ").trim();
        singleLine = singleLine.replaceAll("(?i)(access_token|refresh_token|client_secret|code)=[^&\\s]+", "$1=[REDACTED]");
        singleLine = singleLine.replaceAll("(?i)\"(access_token|refresh_token|client_secret)\"\\s*:\\s*\"[^\"]+\"", "\"$1\":\"[REDACTED]\"");
        return singleLine.length() > 240 ? singleLine.substring(0, 240) : singleLine;
    }

    private static boolean isConfigured(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    private static String corrId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static String maskEmail(String email) {
        if (email == null) {
            return "unknown";
        }
        String trimmed = email.trim();
        int at = trimmed.indexOf('@');
        if (at <= 1) {
            return "***";
        }
        return trimmed.charAt(0) + "***" + trimmed.substring(at);
    }

    private static String buildOtpEmailPlainText(
            String heading,
            String bodyText,
            String otpCode,
            String securityNotice) {
        String safeOtp = otpCode != null ? otpCode.trim() : "";
        return """
                FINVIEW — %s

                Hello,

                %s

                Verification Code: %s

                This code expires in 5 minutes.

                %s

                --
                FINVIEW Security Team
                This is an automated message. Please do not reply.
                """.formatted(heading, bodyText, safeOtp, securityNotice);
    }

    private static String buildOtpEmailHtml(
            String badgeLabel,
            String heading,
            String bodyHtml,
            String otpCode,
            String securityNotice) {
        String safeBadge = HtmlUtils.htmlEscape(badgeLabel);
        String safeHeading = HtmlUtils.htmlEscape(heading);
        String safeOtp = HtmlUtils.htmlEscape(otpCode != null ? otpCode.trim() : "");
        String safeNotice = HtmlUtils.htmlEscape(securityNotice);

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>%s</title>
                </head>
                <body style="margin:0;padding:0;background-color:#f1f5f9;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#0f172a;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f1f5f9;padding:32px 16px;">
                    <tr>
                      <td align="center">
                        <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" style="max-width:560px;background-color:#ffffff;border-radius:14px;overflow:hidden;border:1px solid #e2e8f0;box-shadow:0 8px 24px rgba(15,23,42,0.08);">
                          <tr>
                            <td style="background-color:#0f172a;background-image:linear-gradient(135deg,#0f172a 0%%,#1e3a8a 100%%);padding:28px 32px;text-align:left;">
                              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0">
                                <tr>
                                  <td>
                                    <span style="display:inline-block;font-size:20px;font-weight:800;letter-spacing:2px;color:#ffffff;">FINVIEW</span>
                                    <span style="display:block;font-size:11px;letter-spacing:1.4px;color:#93c5fd;margin-top:4px;text-transform:uppercase;">Financial Decision Intelligence</span>
                                  </td>
                                  <td align="right" valign="middle">
                                    <span style="display:inline-block;padding:6px 12px;border-radius:999px;background-color:rgba(255,255,255,0.12);border:1px solid rgba(147,197,253,0.35);color:#e0f2fe;font-size:11px;font-weight:700;letter-spacing:0.8px;">&#128737; %s</span>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:32px 32px 24px 32px;">
                              <h1 style="margin:0 0 16px 0;font-size:22px;line-height:1.3;font-weight:700;color:#0f172a;">%s</h1>
                              <p style="margin:0 0 12px 0;font-size:15px;line-height:1.6;color:#334155;">Hello,</p>
                              <p style="margin:0 0 24px 0;font-size:15px;line-height:1.6;color:#334155;">%s</p>
                              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" style="margin:0 0 20px 0;">
                                <tr>
                                  <td align="center" style="background-color:#f8fafc;border:1.5px solid #bfdbfe;border-radius:12px;padding:22px 16px;">
                                    <div style="font-size:11px;font-weight:700;letter-spacing:1.5px;text-transform:uppercase;color:#1d4ed8;margin-bottom:8px;">One-Time Verification Code</div>
                                    <div style="font-family:'Courier New',Courier,monospace;font-size:34px;font-weight:800;letter-spacing:8px;color:#0f172a;line-height:1.2;">
                                      >%s<
                                    </div>
                                  </td>
                                </tr>
                              </table>
                              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" style="margin:0 0 22px 0;">
                                <tr>
                                  <td align="center" style="background-color:#eff6ff;border-left:4px solid #2563eb;border-radius:6px;padding:10px 14px;font-size:13px;font-weight:600;color:#1e40af;">
                                    &#9201; This code expires in <strong>5 minutes</strong>.
                                  </td>
                                </tr>
                              </table>
                              <p style="margin:0;font-size:13px;line-height:1.6;color:#475569;background-color:#f8fafc;border-radius:8px;padding:12px 14px;border:1px solid #e2e8f0;">
                                &#128274; %s
                              </p>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:20px 32px;background-color:#f8fafc;border-top:1px solid #e2e8f0;text-align:center;">
                              <p style="margin:0 0 4px 0;font-size:13px;font-weight:700;color:#0f172a;">FINVIEW Security Team</p>
                              <p style="margin:0;font-size:12px;color:#64748b;">This is an automated message. Please do not reply.</p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(safeHeading, safeBadge, safeHeading, bodyHtml, safeOtp, safeNotice)
                .replace(">%s<".formatted(safeOtp), safeOtp);
    }
}
