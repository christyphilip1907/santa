package com.company.santa.service;

import com.company.santa.domain.Assignment;
import com.company.santa.domain.Employee;
import com.company.santa.domain.Event;
import com.company.santa.domain.EventStatus;
import com.company.santa.domain.MsgStatus;
import com.company.santa.domain.WishlistItem;
import com.company.santa.domain.WorkGroup;
import com.company.santa.dto.EventResponse;
import com.company.santa.dto.PersonResponse;
import com.company.santa.dto.ReceiverResponse;
import com.company.santa.dto.WishlistItemResponse;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import com.company.santa.repository.WishlistRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

@Service
@RequiredArgsConstructor
public class AssignmentService {

    private final EventRepository eventRepository;
    private final EmployeeRepository employeeRepository;
    private final AssignmentRepository assignmentRepository;
    private final WishlistRepository wishlistRepository;
    private final EventService eventService;
    private final SecureRandom random = new SecureRandom();

    public record Pairing(Employee giver, Employee receiver) {
    }

    /**
     * Pure draw algorithm. Participants are split by work group, each group is shuffled with the
     * given random source and arranged in a circle: everybody gives to the next person and the last
     * gives to the first. This guarantees that nobody draws themselves, everybody gives and receives
     * exactly once, and groups are never mixed.
     */
    public static List<Pairing> createPairs(Collection<Employee> participants, Random random) {
        if (participants == null || participants.size() < 2) {
            throw new BadRequestException("At least 2 participants are needed for a draw. Upload the employee CSV first.");
        }
        Map<WorkGroup, List<Employee>> byGroup = new EnumMap<>(WorkGroup.class);
        for (Employee e : participants) {
            byGroup.computeIfAbsent(e.getWorkGroup(), g -> new ArrayList<>()).add(e);
        }
        List<String> problems = new ArrayList<>();
        byGroup.forEach((group, members) -> {
            if (members.size() < 2) {
                problems.add("Group " + group + " has only " + members.size() + " participant ("
                        + members.get(0).getName() + "). Each group needs at least 2 participants.");
            }
        });
        if (!problems.isEmpty()) {
            throw new BadRequestException(String.join(" ", problems));
        }

        List<Pairing> pairs = new ArrayList<>(participants.size());
        byGroup.values().forEach(members -> {
            List<Employee> circle = new ArrayList<>(members);
            Collections.shuffle(circle, random);
            for (int i = 0; i < circle.size(); i++) {
                pairs.add(new Pairing(circle.get(i), circle.get((i + 1) % circle.size())));
            }
        });
        return pairs;
    }

    /**
     * Generates (or re-shuffles) the draw for the current DRAFT event, creating one if needed.
     * Only the assignments are replaced; wishlist items are never deleted.
     */
    @Transactional
    public EventResponse generate() {
        Event event = eventRepository.findFirstByStatusOrderByIdDesc(EventStatus.DRAFT)
                .orElseGet(() -> eventService.createDraftEntity(null));
        Long eventId = event.getId();

        List<Pairing> pairs = createPairs(employeeRepository.findByParticipantTrueOrderByIdAsc(), random);

        assignmentRepository.deleteAllForEvent(eventId);

        Event eventRef = eventRepository.getReferenceById(eventId);
        List<Assignment> assignments = pairs.stream()
                .map(p -> Assignment.builder()
                        .event(eventRef)
                        .giver(employeeRepository.getReferenceById(p.giver().getId()))
                        .receiver(employeeRepository.getReferenceById(p.receiver().getId()))
                        .msgStatus(MsgStatus.PENDING)
                        .build())
                .toList();
        assignmentRepository.saveAll(assignments);
        assignmentRepository.flush();
        return eventService.toResponse(eventId);
    }

    /**
     * Locks the current DRAFT event (status CONFIRMED). Returns the event id so the caller can
     * trigger the asynchronous e-mail delivery after this transaction has committed.
     */
    @Transactional
    public Long confirm() {
        Event event = eventRepository.findFirstByStatusOrderByIdDesc(EventStatus.DRAFT)
                .orElseThrow(() -> new ConflictException(
                        "There is no draft draw to confirm. The latest event has already been confirmed."));
        if (assignmentRepository.countByEventId(event.getId()) == 0) {
            throw new BadRequestException("Generate the draw before confirming it.");
        }
        if (eventRepository.markConfirmed(event.getId()) == 0) {
            throw new ConflictException("This event has already been confirmed.");
        }
        return event.getId();
    }

    /**
     * The receiver and their wishlist for the latest event, visible only once it is CONFIRMED.
     */
    @Transactional(readOnly = true)
    public ReceiverResponse myReceiver(Long employeeId) {
        Event event = eventRepository.findTopByOrderByIdDesc().orElse(null);
        if (event == null || event.getStatus() != EventStatus.CONFIRMED) {
            return ReceiverResponse.notAssigned("You have not been assigned yet. Check back after the draw!");
        }
        return assignmentRepository.findByEventIdAndGiverId(event.getId(), employeeId)
                .map(a -> {
                    Employee receiver = a.getReceiver();
                    List<WishlistItemResponse> wishlist = wishlistRepository
                            .findByEventIdAndEmployeeId(event.getId(), receiver.getId()).stream()
                            .sorted(Comparator.comparing(WishlistItem::getId))
                            .map(WishlistItemResponse::from)
                            .toList();
                    return new ReceiverResponse(true, null, event.getId(), event.getName(),
                            PersonResponse.from(receiver), wishlist);
                })
                .orElseGet(() -> ReceiverResponse.notAssigned("You are not part of the draw for " + event.getName() + "."));
    }
}
