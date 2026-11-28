package com.company.santa.dto;

import java.time.Instant;
import java.util.List;

public record AdminDelegationsResponse(Long eventId, String eventName, List<Row> delegations) {

    /**
     * {@code giverName} is the employee's Secret Santa (who brings the gift), null before the draw.
     */
    public record Row(
            Long id,
            String employeeCode,
            String employeeName,
            String employeeEmail,
            String delegateCode,
            String delegateName,
            String delegateEmail,
            String giverName,
            String note,
            Instant updatedAt) {
    }
}
