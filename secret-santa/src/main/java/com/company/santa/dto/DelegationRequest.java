package com.company.santa.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DelegationRequest(
        @NotNull(message = "Please choose who will collect your gift")
        Long delegateId,

        @Size(max = 500, message = "Note must be at most 500 characters")
        String note) {
}
