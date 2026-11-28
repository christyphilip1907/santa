package com.company.santa.dto;

import com.company.santa.domain.Assignment;
import com.company.santa.domain.MsgStatus;
import com.company.santa.domain.WorkGroup;

import java.time.Instant;

public record AssignmentResponse(
        Long id,
        WorkGroup group,
        Long giverId,
        String giverCode,
        String giverName,
        String giverEmail,
        Long receiverId,
        String receiverCode,
        String receiverName,
        MsgStatus msgStatus,
        Instant msgSentAt,
        String error) {

    public static AssignmentResponse from(Assignment a) {
        return new AssignmentResponse(
                a.getId(),
                a.getGiver().getWorkGroup(),
                a.getGiver().getId(),
                a.getGiver().getEmpCode(),
                a.getGiver().getName(),
                a.getGiver().getEmail(),
                a.getReceiver().getId(),
                a.getReceiver().getEmpCode(),
                a.getReceiver().getName(),
                a.getMsgStatus(),
                a.getMsgSentAt(),
                a.getError());
    }
}
