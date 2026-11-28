package com.company.santa.dto;

/** Non-secret view of the mail configuration (never includes the password). */
public record MailStatusResponse(boolean enabled, String host, Integer port, String username, String from) {
}
