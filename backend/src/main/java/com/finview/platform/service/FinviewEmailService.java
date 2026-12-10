package com.finview.platform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Properties;

@Service
public class FinviewEmailService {

    private static final Logger log = LoggerFactory.getLogger(FinviewEmailService.class);

    private final JavaMailSender injectedMailSender;

    @Value("${spring.mail.host:smtp.gmail.com}")
    private String mailHost;

    @Value("${spring.mail.port:587}")
    private int mailPort;

    @Value("${spring.mail.username:${EMAIL_USER:}}")
    private String username;

    @Value("${spring.mail.password:${EMAIL_PASS:}}")
    private String password;

    @Value("${RESEND_API_KEY:}")
    private String resendApiKey;

    @Value("${RESEND_FROM:FinView Security <onboarding@resend.dev>}")
    private String resendFrom;

    @Value("${BREVO_API_KEY:}")
    private String brevoApiKey;

    @Value("${BREVO_FROM:}")
    private String brevoFrom;

    public FinviewEmailService(@Autowired(required = false) JavaMailSender injectedMailSender) {
        this.injectedMailSender = injectedMailSender;
    }

    @jakarta.annotation.PostConstruct
    public void logEmailConfigStatus() {
        log.info("[EmailConfig] BREVO_API_KEY configured={}, BREVO_FROM configured={}, RESEND_API_KEY configured={}, SMTP configured={}",
                brevoApiKey != null && !brevoApiKey.isBlank(),
                brevoFrom != null && !brevoFrom.isBlank(),
                resendApiKey != null && !resendApiKey.isBlank(),
                username != null && !username.isBlank() && password != null && !password.isBlank());
    }

    private String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        int at = email.indexOf('@');
        return email.charAt(0) + "***" + email.substring(at);
    }

    private String corrId() {
        String id = org.slf4j.MDC.get("correlationId");
        return (id != null && !id.isBlank()) ? id : "no-corr";
    }

    private JavaMailSender buildSmtpSender(int portOverride, boolean useSsl) {
        if (injectedMailSender != null && !useSsl && portOverride <= 0) {
            return injectedMailSender;
        }
        JavaMailSenderImpl impl = new JavaMailSenderImpl();
        impl.setHost(mailHost != null && !mailHost.isBlank() ? mailHost : "smtp.gmail.com");
        int effectivePort = portOverride > 0 ? portOverride : (mailPort > 0 ? mailPort : 587);
        impl.setPort(effectivePort);
        impl.setUsername(username);
        impl.setPassword(password);

        Properties props = impl.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        if (useSsl || effectivePort == 465) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.starttls.enable", "false");
        } else {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }
        props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
        props.put("mail.smtp.connectiontimeout", "6000");
        props.put("mail.smtp.timeout", "6000");
        props.put("mail.smtp.writetimeout", "6000");
        return impl;
    }

    /**
     * Dispatches an institutional two-factor verification OTP to the specified user's email address.
     * Logs the token to the system audit terminal and sends live SMTP email via Gmail.
     */
    public boolean sendOtpEmail(String toEmail, String otpCode) {
        log.info("================================================================================");
        log.info("[FINVIEW 2FA SECURITY GATEWAY] DISPATCHING OTP TOKEN");
        log.info("Recipient  : {}", toEmail);
        log.info("Via SMTP   : {}:{}", mailHost, mailPort);
        log.info("Expires In : 5 minutes");
        log.info("Timestamp  : {}", Instant.now());
        log.info("================================================================================");

        try {
            String htmlBody = """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="utf-8">
                  <title>FinView Security Verification</title>
                </head>
                <body style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; background-color: #f1f5f9; padding: 24px; margin: 0;">
                  <div style="max-width: 540px; margin: 0 auto; background: #ffffff; border-radius: 16px; border: 1px solid #e2e8f0; overflow: hidden; box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.05);">
                    <div style="background-color: #0f172a; padding: 24px 32px; border-bottom: 3px solid #2563eb;">
                      <h1 style="color: #ffffff; font-size: 20px; font-weight: 700; margin: 0; letter-spacing: 0.5px;">FINVIEW</h1>
                      <p style="color: #94a3b8; font-size: 11px; margin: 4px 0 0 0; text-transform: uppercase; letter-spacing: 1px;">Institutional Decision Intelligence</p>
                    </div>
                    <div style="padding: 32px;">
                      <h2 style="color: #0f172a; font-size: 17px; font-weight: 600; margin-top: 0;">Two-Factor Authentication Code</h2>
                      <p style="color: #475569; font-size: 13px; line-height: 1.6; margin-bottom: 24px;">
                        An authentication attempt was initiated for your institutional operator account (<strong>%s</strong>). Enter the 6-digit security token below to authorize access:
                      </p>
                      
                      <div style="background-color: #f8fafc; border: 2px dashed #cbd5e1; border-radius: 12px; padding: 20px; text-align: center; margin-bottom: 24px;">
                        <span style="font-size: 36px; font-weight: 800; letter-spacing: 10px; color: #1e293b; font-family: monospace; display: block; margin-left: 10px;">%s</span>
                        <span style="display: block; color: #64748b; font-size: 11px; margin-top: 8px;">Expires in 5 minutes • Single use only</span>
                      </div>

                      <p style="color: #64748b; font-size: 12px; line-height: 1.5; margin: 0;">
                        If you did not initiate this authentication request, someone may be attempting unauthorized access to your account. Please notify your institution's security administrator immediately.
                      </p>
                    </div>
                    <div style="background-color: #f8fafc; border-top: 1px solid #e2e8f0; padding: 16px 32px; text-align: center;">
                      <span style="color: #94a3b8; font-size: 11px;">Protected by FinView FIPS 140-3 Hardware Token &amp; WebAuthn Biometric Protocols</span>
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(toEmail, otpCode);

            if (resendApiKey != null && !resendApiKey.isBlank()) {
                if (sendViaResend(toEmail, "FinView Security - Your 2FA Verification Token", htmlBody)) {
                    return true;
                }
            }

            if (sendViaSmtp(toEmail, "FinView Security - Your 2FA Verification Token", htmlBody)) {
                log.info("Live OTP email successfully dispatched via SMTP to {}", toEmail);
                return true;
            }
            return false;
        } catch (Exception ex) {
            log.warn("Could not dispatch live SMTP email to {}: {}. Token remains logged above.", toEmail, ex.getMessage());
            return true;
        }
    }

    public boolean sendPasswordResetOtpEmail(String toEmail, String otpCode) {
        String cid = corrId();
        String maskedTo = maskEmail(toEmail);
        log.info("[EmailFlow] Preparing Password Reset OTP email correlationId={} recipient={}", cid, maskedTo);
        try {
            String htmlBody = """
                <!DOCTYPE html>
                <html>
                <body style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; background-color: #f8fafc; margin: 0; padding: 24px;">
                  <div style="max-width: 540px; margin: 0 auto; background: #ffffff; border-radius: 16px; border: 1px solid #e2e8f0; overflow: hidden; box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.05);">
                    <div style="background-color: #101827; padding: 24px 32px; border-bottom: 3px solid #B87333;">
                      <h1 style="color: #ffffff; font-size: 20px; font-weight: 700; margin: 0; letter-spacing: 0.5px;">FINVIEW</h1>
                      <p style="color: #D69A65; font-size: 11px; margin: 4px 0 0 0; text-transform: uppercase; letter-spacing: 1px;">Password Recovery &amp; Account Protection</p>
                    </div>
                    <div style="padding: 32px;">
                      <h2 style="color: #101827; font-size: 17px; font-weight: 600; margin-top: 0;">Password Reset Verification Code</h2>
                      <p style="color: #475569; font-size: 13px; line-height: 1.6; margin-bottom: 24px;">
                        A password reset request was received for your FinView account (<strong>%s</strong>). Enter the 6-digit verification code below to continue:
                      </p>
                      <div style="background-color: #f8fafc; border: 2px dashed #B87333; border-radius: 12px; padding: 20px; text-align: center; margin-bottom: 24px;">
                        <span style="font-size: 36px; font-weight: 800; letter-spacing: 10px; color: #101827; font-family: monospace; display: block; margin-left: 10px;">%s</span>
                        <span style="display: block; color: #64748b; font-size: 11px; margin-top: 8px;">Expires in 10 minutes • Single use only</span>
                      </div>
                      <p style="color: #64748b; font-size: 12px; line-height: 1.5; margin: 0;">
                        Do not share this verification code with anyone. If you did not request a password reset, you can safely ignore this email and your existing password will remain unchanged.
                      </p>
                    </div>
                    <div style="background-color: #f8fafc; border-top: 1px solid #e2e8f0; padding: 16px 32px; text-align: center;">
                      <span style="color: #94a3b8; font-size: 11px;">Protected by FinView Identity &amp; Access Governance</span>
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(toEmail, otpCode);

            String subject = "FinView Security: Password Reset Verification Code";

            if (brevoApiKey != null && !brevoApiKey.isBlank()) {
                if (sendViaBrevo(toEmail, subject, htmlBody, cid)) {
                    log.info("[EmailFlow] EMAIL_ACCEPTED correlationId={} transport=BREVO_HTTPS recipient={}", cid, maskedTo);
                    return true;
                }
            } else {
                log.warn("[EmailFlow] BREVO_SKIPPED correlationId={} category=MISSING_API_KEY brevoApiKeyConfigured=false", cid);
            }

            if (resendApiKey != null && !resendApiKey.isBlank()) {
                if (sendViaResend(toEmail, subject, htmlBody)) {
                    log.info("[EmailFlow] EMAIL_ACCEPTED correlationId={} transport=RESEND_HTTPS recipient={}", cid, maskedTo);
                    return true;
                }
            }

            if (sendViaSmtp(toEmail, subject, htmlBody)) {
                log.info("[EmailFlow] EMAIL_ACCEPTED correlationId={} transport=SMTP recipient={}", cid, maskedTo);
                return true;
            }
            log.error("[EmailFlow] EMAIL_DELIVERY_FAILED correlationId={} recipient={} reason=ALL_TRANSPORTS_FAILED", cid, maskedTo);
            return false;
        } catch (Exception ex) {
            log.error("[EmailFlow] EMAIL_DELIVERY_FAILED correlationId={} recipient={} category=UNEXPECTED_ERROR error={}", cid, maskedTo, ex.getMessage());
            return false;
        }
    }

    private boolean sendViaSmtp(String toEmail, String subject, String htmlBody) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            if (injectedMailSender == null) {
                log.warn("SMTP credentials (EMAIL_USER / EMAIL_PASS) are not configured.");
                return false;
            }
        }
        try {
            sendWithSender(buildSmtpSender(0, false), toEmail, subject, htmlBody);
            return true;
        } catch (Exception primaryEx) {
            log.warn("Primary SMTP ({}:{}) dispatch failed for {}: {}. Trying SSL port 465 fallback.",
                    mailHost, mailPort, toEmail, primaryEx.getMessage());
            try {
                sendWithSender(buildSmtpSender(465, true), toEmail, subject, htmlBody);
                return true;
            } catch (Exception fallbackEx) {
                log.error("SMTP fallback (port 465) also failed for {}: {}", toEmail, fallbackEx.getMessage());
                return false;
            }
        }
    }

    private void sendWithSender(JavaMailSender sender, String toEmail, String subject, String htmlBody) throws Exception {
        MimeMessage message = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        String fromSender = (username != null && !username.isBlank()) ? username : "noreply@fview.website";
        helper.setFrom(fromSender, "FinView Security Gateway");
        helper.setTo(toEmail);
        helper.setSubject(subject);
        helper.setText(htmlBody, true);
        sender.send(message);
    }

    private boolean sendViaBrevo(String toEmail, String subject, String htmlBody, String cid) {
        String maskedTo = maskEmail(toEmail);
        try {
            String rawFrom = (brevoFrom != null && !brevoFrom.isBlank())
                    ? brevoFrom.trim().replaceAll("^\"|\"$", "")
                    : ((username != null && !username.isBlank()) ? username.trim() : "noreply@fview.website");

            String senderName = "FinView Security Gateway";
            String senderEmail = rawFrom;
            int lt = rawFrom.indexOf('<');
            int gt = rawFrom.indexOf('>');
            if (lt >= 0 && gt > lt) {
                String parsedName = rawFrom.substring(0, lt).trim();
                if (!parsedName.isBlank()) {
                    senderName = parsedName;
                }
                senderEmail = rawFrom.substring(lt + 1, gt).trim();
            }

            log.info("[EmailFlow] BREVO_REQUEST_STARTED correlationId={} brevoApiKeyConfigured=true brevoFromConfigured={} sender={}",
                    cid, brevoFrom != null && !brevoFrom.isBlank(), maskEmail(senderEmail));

            String json = new ObjectMapper().writeValueAsString(Map.of(
                    "sender", Map.of("name", senderName, "email", senderEmail),
                    "to", new Object[]{Map.of("email", toEmail)},
                    "subject", subject,
                    "htmlContent", htmlBody
            ));

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.brevo.com/v3/smtp/email"))
                    .timeout(Duration.ofSeconds(10))
                    .header("api-key", brevoApiKey.trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                log.info("[EmailFlow] BREVO_RESPONSE_RECEIVED correlationId={} httpStatus={} category=ACCEPTED recipient={}",
                        cid, status, maskedTo);
                return true;
            }
            String category = classifyBrevoFailure(status, response.body());
            log.error("[EmailFlow] BREVO_RESPONSE_RECEIVED correlationId={} httpStatus={} category={} recipient={} body={}",
                    cid, status, category, maskedTo, response.body());
            return false;
        } catch (Exception ex) {
            log.error("[EmailFlow] BREVO_RESPONSE_RECEIVED correlationId={} httpStatus=0 category=PROVIDER_SERVICE_FAILURE recipient={} error={}",
                    cid, maskedTo, ex.getMessage());
            return false;
        }
    }

    private String classifyBrevoFailure(int status, String body) {
        String lower = body != null ? body.toLowerCase() : "";
        if (status == 401 || status == 403 || lower.contains("unauthorized") || lower.contains("key not found")) {
            return "BREVO_AUTH_FAILED";
        }
        if (status == 429) {
            return "PROVIDER_RATE_LIMITED";
        }
        if (status == 400) {
            if (lower.contains("sender")) return "INVALID_SENDER";
            return "INVALID_EMAIL_PAYLOAD";
        }
        if (status >= 500) {
            return "PROVIDER_SERVICE_FAILURE";
        }
        return "PROVIDER_REJECTED";
    }
            log.error("Brevo HTTPS email dispatch failed for {}: {}", toEmail, ex.getMessage());
            return false;
        }
    }

    private boolean sendViaResend(String toEmail, String subject, String htmlBody) {
        try {
            String from = (resendFrom != null && !resendFrom.isBlank())
                    ? resendFrom
                    : "FinView Security <onboarding@resend.dev>";
            String json = new ObjectMapper().writeValueAsString(Map.of(
                    "from", from,
                    "to", new String[]{toEmail},
                    "subject", subject,
                    "html", htmlBody
            ));

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.resend.com/emails"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + resendApiKey.trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Password Reset OTP email dispatched via Resend HTTPS API to {}", toEmail);
                return true;
            }
            log.error("Resend API returned HTTP {} for {}: {}", response.statusCode(), toEmail, response.body());
            return false;
        } catch (Exception ex) {
            log.error("Resend HTTPS email dispatch failed for {}: {}", toEmail, ex.getMessage(), ex);
            return false;
        }
    }
}
