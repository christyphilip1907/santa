package com.company.santa.service;

import com.company.santa.domain.Event;
import com.company.santa.domain.EventStatus;
import com.company.santa.domain.MsgStatus;
import com.company.santa.dto.AssignmentResponse;
import com.company.santa.dto.EventResponse;
import com.company.santa.dto.EventSummary;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.Year;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class EventService {

    private final EventRepository eventRepository;
    private final AssignmentRepository assignmentRepository;

    /**
     * Creates a new DRAFT event so employees can start adding wishlist items before the draw.
     */
    @Transactional
    public EventResponse createDraft(String name) {
        return toResponse(createDraftEntity(name));
    }

    /**
     * Only one DRAFT event may exist at a time.
     */
    @Transactional
    public Event createDraftEntity(String name) {
        eventRepository.findFirstByStatusOrderByIdDesc(EventStatus.DRAFT).ifPresent(existing -> {
            throw new ConflictException("A draft event already exists: \"" + existing.getName() + "\".");
        });
        String eventName = (name == null || name.isBlank()) ? "Secret Santa " + Year.now() : name.trim();
        return eventRepository.save(Event.builder()
                .name(eventName)
                .status(EventStatus.DRAFT)
                .createdAt(Instant.now())
                .build());
    }

    @Transactional(readOnly = true)
    public Optional<EventResponse> latest() {
        return eventRepository.findTopByOrderByIdDesc().map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Optional<Event> latestEntity() {
        return eventRepository.findTopByOrderByIdDesc();
    }

    @Transactional(readOnly = true)
    public List<EventSummary> all() {
        return eventRepository.findAllSummaries();
    }

    @Transactional(readOnly = true)
    public EventResponse toResponse(Long eventId) {
        return toResponse(eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found.")));
    }

    private EventResponse toResponse(Event event) {
        List<AssignmentResponse> assignments = assignmentRepository.findDetailedByEventId(event.getId()).stream()
                .map(AssignmentResponse::from)
                .toList();
        Map<MsgStatus, Long> counts = new EnumMap<>(MsgStatus.class);
        for (MsgStatus status : MsgStatus.values()) {
            counts.put(status, 0L);
        }
        assignments.forEach(a -> counts.merge(a.msgStatus(), 1L, Long::sum));
        return new EventResponse(event.getId(), event.getName(), event.getStatus(), event.getCreatedAt(),
                assignments, counts);
    }
}
