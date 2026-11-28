package com.company.santa.service;

import com.company.santa.config.SantaProperties;
import com.company.santa.dto.MailStatusResponse;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;

@Slf4j
@Service
@RequiredArgsConstructor
public class MailService {

    private final JavaMailSender mailSender;
    private final SantaProperties properties;

    public MailStatusResponse status() {
        String host = null;
        Integer port = null;
        String username = null;
        if (mailSender instanceof JavaMailSenderImpl impl) {
            host = impl.getHost();
            port = impl.getPort();
            username = impl.getUsername();
        }
        return new MailStatusResponse(properties.mail().enabled(), host, port,
                username == null || username.isBlank() ? null : username, properties.mail().from());
    }

    /**
     * Connects and logs in to the SMTP server without sending anything. Used before "Confirm &amp; send"
     * so the draw is never locked while e-mail delivery is broken. Does nothing when mail is disabled.
     */
    public void verifyConnection() {
        if (!properties.mail().enabled() || !(mailSender instanceof JavaMailSenderImpl impl)) {
            return;
        }
        try {
            impl.testConnection();
        } catch (MessagingException ex) {
            throw new BadRequestException("Cannot connect to the mail server " + impl.getHost() + ":" + impl.getPort()
                    + " (" + rootMessage(ex) + "). Check the MAIL_* settings, or send a test e-mail first.");
        }
    }

    /** Sends a test e-mail synchronously so the admin gets the real SMTP error back. */
    public void sendTest(String to) {
        if (!properties.mail().enabled()) {
            throw new BadRequestException("E-mail sending is disabled (MAIL_ENABLED=false). The test e-mail was not sent.");
        }
        String html = """
                <div style="font-family: Arial, sans-serif; font-size: 15px;">
                  <h2 style="color: #c62828;">Secret Santa test e-mail</h2>
                  <p>If you can read this, the Secret Santa app can send e-mails.</p>
                  <p style="color: #666; font-size: 13px;">Sent from %s</p>
                </div>
                """.formatted(HtmlUtils.htmlEscape(properties.mail().from()));
        try {
            sendHtml(to, "Secret Santa - test e-mail", html);
        } catch (MailException ex) {
            log.warn("Test e-mail to {} failed: {}", to, rootMessage(ex));
            throw new BadRequestException("Sending failed: " + rootMessage(ex));
        }
    }

    private static String rootMessage(Throwable ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
        return message.replaceAll("\\s+", " ").trim();
    }

    /**
     * Sends an HTML e-mail. When santa.mail.enabled=false the e-mail is only written to the log,
     * which makes it possible to test the whole flow without an SMTP server.
     */
    public void sendHtml(String to, String subject, String html) {
        if (!properties.mail().enabled()) {
            log.info("[MAIL DISABLED] To: {} | Subject: {}\n{}", to, subject, html);
            return;
        }
        MimeMessage message = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(properties.mail().from());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
        } catch (MessagingException ex) {
            throw new MailPreparationException("Could not build e-mail: " + ex.getMessage(), ex);
        }
        mailSender.send(message);
        log.info("E-mail sent to {}", to);
    }
}
