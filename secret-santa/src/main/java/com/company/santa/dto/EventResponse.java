package com.company.santa.dto;

import com.company.santa.domain.EventStatus;
import com.company.santa.domain.MsgStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record EventResponse(
        Long id,
        String name,
        EventStatus status,
        Instant createdAt,
        List<AssignmentResponse> assignments,
        Map<MsgStatus, Long> counts) {
}
