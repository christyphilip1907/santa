package com.company.santa.dto;

import java.time.Instant;

/**
 * The logged-in employee's delegation for the latest event.
 * {@code open=false} when no event exists yet; {@code canDelegate=false} (with {@code message}) when
 * the employee is not a participant. {@code delegate} is null when no delegation has been set.
 */
public record MyDelegationResponse(
        boolean open,
        boolean canDelegate,
        String message,
        Long eventId,
        String eventName,
        DelegateOption delegate,
        String note,
        Instant updatedAt) {
}
