package com.company.santa.dto;

import jakarta.validation.constraints.Size;

public record CreateEventRequest(@Size(max = 150, message = "Event name must be at most 150 characters") String name) {
}
