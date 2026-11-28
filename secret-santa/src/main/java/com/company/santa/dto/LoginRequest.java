package com.company.santa.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Employee ID is required") @Size(max = 50) String empCode,
        @NotBlank(message = "Password is required") @Size(max = 100) String password) {
}
