package com.company.santa.dto;

import com.company.santa.domain.EventStatus;

import java.time.Instant;

/**
 * One line of the event list (without assignments). {@code participants} is the number of assignments.
 */
public record EventSummary(
        Long id,
        String name,
        EventStatus status,
        Instant createdAt,
        long participants) {
}
