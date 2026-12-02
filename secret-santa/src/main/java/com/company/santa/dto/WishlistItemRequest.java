package com.company.santa.dto;

import jakarta.validation.constraints.Size;

import java.util.List;

public record WishlistItemRequest(
        String preference1,

        String preference2,

        String preference3,

        @Size(max = 20, message = "Too many categories")
        List<String> categories,

        String otherCategory) {
}
