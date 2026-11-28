package com.company.santa.service;

import com.company.santa.config.SantaProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MailServiceTest {

    private static MailService service(boolean enabled) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost("127.0.0.1");
        sender.setPort(1); // nothing listens here, so connecting fails fast
        sender.setUsername("santa@company.com");
        sender.getJavaMailProperties().put("mail.smtp.connectiontimeout", "2000");
        SantaProperties properties = new SantaProperties("http://localhost:4200",
                new SantaProperties.Jwt("x".repeat(32), 12),
                new SantaProperties.Admin("admin", "admin-password", "Admin", "admin@company.com"),
                new SantaProperties.Mail(enabled, "santa@company.com", 0));
        return new MailService(sender, properties);
    }

    @Test
    void unreachableSmtpServerBlocksConfirmWithClearMessage() {
        assertThatThrownBy(() -> service(true).verifyConnection())
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Cannot connect to the mail server 127.0.0.1:1");
        assertThatThrownBy(() -> service(true).sendTest("me@company.com"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageStartingWith("Sending failed:");
    }

    @Test
    void disabledMailSkipsConnectionCheckAndReportsStatus() {
        MailService service = service(false);
        assertThatCode(service::verifyConnection).doesNotThrowAnyException();
        assertThat(service.status().enabled()).isFalse();
        assertThat(service.status().host()).isEqualTo("127.0.0.1");
        assertThat(service.status().username()).isEqualTo("santa@company.com");
    }
}
