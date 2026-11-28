package com.company.santa.dto;

import java.util.List;

public record ReceiverResponse(
        boolean assigned,
        String message,
        Long eventId,
        String eventName,
        PersonResponse receiver,
        List<WishlistItemResponse> wishlist) {

    public static ReceiverResponse notAssigned(String message) {
        return new ReceiverResponse(false, message, null, null, null, List.of());
    }
}
