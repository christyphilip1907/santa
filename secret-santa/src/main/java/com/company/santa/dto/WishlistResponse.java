package com.company.santa.dto;

import com.company.santa.domain.EventStatus;

import java.util.List;

public record WishlistResponse(
        boolean open,
        Long eventId,
        String eventName,
        EventStatus eventStatus,
        List<String> categoryOptions,
        List<WishlistItemResponse> items) {
}
