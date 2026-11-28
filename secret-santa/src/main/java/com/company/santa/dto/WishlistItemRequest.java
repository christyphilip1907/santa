package com.company.santa.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record WishlistItemRequest(
        @NotBlank(message = "Preference 1 is required")
        @Size(max = 500, message = "Preference 1 must be at most 500 characters")
        String preference1,

        @Size(max = 500, message = "Preference 2 must be at most 500 characters")
        String preference2,

        @Size(max = 500, message = "Preference 3 must be at most 500 characters")
        String preference3,

        @Size(max = 20, message = "Too many categories")
        List<String> categories,

        @Size(max = 100, message = "Other category must be at most 100 characters")
        String otherCategory) {
}
