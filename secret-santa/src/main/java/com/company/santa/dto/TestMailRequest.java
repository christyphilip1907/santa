package com.company.santa.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TestMailRequest(
        @NotBlank(message = "Please enter an e-mail address")
        @Email(message = "Please enter a valid e-mail address")
        @Size(max = 254) String to) {
}
