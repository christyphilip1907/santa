package com.company.santa.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "santa")
public record SantaProperties(
        @NotBlank(message = "APP_URL must be set") String appUrl,
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull Admin admin,
        @Valid @NotNull Mail mail) {

    public record Jwt(
            @NotBlank(message = "JWT_SECRET must be set")
            @Size(min = 32, message = "JWT_SECRET must be at least 32 characters")
            String secret,
            @Min(1) long expirationHours) {
    }

    public record Admin(
            @NotBlank(message = "ADMIN_CODE must be set") String code,
            @NotBlank(message = "ADMIN_PASSWORD must be set")
            @Size(min = 8, message = "ADMIN_PASSWORD must be at least 8 characters")
            String password,
            @NotBlank String name,
            @NotBlank String email) {
    }

    public record Mail(
            boolean enabled,
            @NotBlank(message = "MAIL_FROM must be set") String from,
            @Min(0) long delayMs) {
    }
}
