package com.finview.platform.service;

import jakarta.annotation.PostConstruct;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Properties;

@Service
public class FinviewEmailService {

    private static final Logger log = LoggerFactory.getLogger(FinviewEmailService.class);

    private final JavaMailSender injectedMailSender;

    @Value("${spring.mail.host:${MAIL_HOST:smtp.gmail.com}}")
    private String mailHost;

    @Value("${spring.mail.port:${MAIL_PORT:587}}")
    private int mailPort;

    @Value("${spring.mail.username:${EMAIL_USER:}}")
    private String username;

    @Value("${spring.mail.password:${EMAIL_PASS:}}")
    private String password;

    public FinviewEmailService(@Autowired(required = false) JavaMailSender injectedMailSender) {
        this.injectedMailSender = injectedMailSender;
    }

    @PostConstruct
    public void logEmailConfigStatus() {
        log.info("[EmailConfig] Gmail SMTP host={}, port={}, EMAIL_USER configured={}, EMAIL_PASS configured={}",
                mailHost,
                mailPort,
                username != null && !username.isBlank(),
                password != null && !password.isBlank());
    }

    private String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        int at = email.indexOf('@');
        if (at <= 1) return "***" + email.substring(at);
        return email.charAt(0) + "***" + email.substring(at);
    }

    private String corrId() {
        String id = MDC.get("correlationId");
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
     * Dispatches an institutional two-factor verification OTP to the specified user's email address
     * using the configured Gmail SMTP server.
     */
    public boolean sendOtpEmail(String toEmail, String otpCode) {
        String maskedTo = maskEmail(toEmail);
        log.info("[FINVIEW 2FA SECURITY GATEWAY] Dispatching sign-in OTP via Gmail SMTP host={} port={} recipient={} ts={}",
                mailHost, mailPort, maskedTo, Instant.now());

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
                        If you did not initiate this authentication request, please notify your institution's security administrator immediately.
                      </p>
                    </div>
                    <div style="background-color: #f8fafc; border-top: 1px solid #e2e8f0; padding: 16px 32px; text-align: center;">
                      <span style="color: #94a3b8; font-size: 11px;">Protected by FinView Identity &amp; Access Governance</span>
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(toEmail, otpCode);

            if (sendViaSmtp(toEmail, "FinView Security - Your 2FA Verification Token", htmlBody, "2FA")) {
                log.info("Live 2FA OTP email successfully dispatched via Gmail SMTP to {}", maskedTo);
                return true;
            }
            return false;
        } catch (Exception ex) {
            log.warn("Could not dispatch live 2FA SMTP email to {}: {}", maskedTo, ex.getMessage());
            return false;
        }
    }

    /**
     * Dispatches a Forgot Password OTP email via Gmail SMTP.
     */
    public boolean sendPasswordResetOtpEmail(String toEmail, String otpCode) {
        String cid = corrId();
        String maskedTo = maskEmail(toEmail);
        log.info("[EmailFlow] Gmail SMTP sending started correlationId={} recipient={}", cid, maskedTo);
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
                        A password reset request was received for your FINVIEW account (<strong>%s</strong>). Enter the 6-digit verification code below to continue:
                      </p>
                      <div style="background-color: #f8fafc; border: 2px dashed #B87333; border-radius: 12px; padding: 20px; text-align: center; margin-bottom: 24px;">
                        <span style="font-size: 36px; font-weight: 800; letter-spacing: 10px; color: #101827; font-family: monospace; display: block; margin-left: 10px;">%s</span>
                        <span style="display: block; color: #64748b; font-size: 11px; margin-top: 8px;">Expires in 5 minutes • Single use only</span>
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

            String subject = "FINVIEW Security: Password Reset Verification Code";
            if (sendViaSmtp(toEmail, subject, htmlBody, cid)) {
                log.info("[EmailFlow] Gmail SMTP sending succeeded correlationId={} recipient={}", cid, maskedTo);
                return true;
            }
            log.error("[EmailFlow] Gmail SMTP sending failed correlationId={} recipient={}", cid, maskedTo);
            return false;
        } catch (Exception ex) {
            log.error("[EmailFlow] Gmail SMTP sending failed correlationId={} recipient={} error={}", cid, maskedTo, ex.getMessage());
            return false;
        }
    }

    private boolean sendViaSmtp(String toEmail, String subject, String htmlBody, String cid) {
        if ((username == null || username.isBlank() || password == null || password.isBlank()) && injectedMailSender == null) {
            log.warn("[EmailFlow] SMTP credentials (EMAIL_USER / EMAIL_PASS) are not configured correlationId={}", cid);
            return false;
        }
        try {
            sendWithSender(buildSmtpSender(0, false), toEmail, subject, htmlBody);
            return true;
        } catch (Exception primaryEx) {
            log.warn("[EmailFlow] Primary Gmail SMTP ({}:{}) failed correlationId={}: {}. Trying SSL port 465 fallback.",
                    mailHost, mailPort, cid, primaryEx.getMessage());
            try {
                sendWithSender(buildSmtpSender(465, true), toEmail, subject, htmlBody);
                return true;
            } catch (Exception fallbackEx) {
                log.error("[EmailFlow] Gmail SMTP fallback (port 465) also failed correlationId={}: {}", cid, fallbackEx.getMessage());
                return false;
            }
        }
    }

    private void sendWithSender(JavaMailSender sender, String toEmail, String subject, String htmlBody) throws Exception {
        MimeMessage message = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        String fromSender = (username != null && !username.isBlank()) ? username.trim() : "noreply@fview.website";
        helper.setFrom(fromSender, "FINVIEW Security Gateway");
        helper.setTo(toEmail);
        helper.setSubject(subject);
        helper.setText(htmlBody, true);
        sender.send(message);
    }
}
