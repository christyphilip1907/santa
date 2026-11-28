package com.company.santa.service;

import com.company.santa.domain.Employee;
import com.company.santa.domain.Event;
import com.company.santa.domain.GiftDelegation;
import com.company.santa.dto.AdminDelegationsResponse;
import com.company.santa.dto.DelegateOption;
import com.company.santa.dto.DelegationRequest;
import com.company.santa.dto.MyDelegationResponse;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import com.company.santa.repository.GiftDelegationRepository;
import com.company.santa.service.DelegationMailService.Person;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Gift collection delegations. Like wishlists, they always belong to the latest event.
 * Employees manage only their own delegation; the full list is visible to admins only.
 */
@Service
@RequiredArgsConstructor
public class DelegationService {

    static final String NOT_OPEN = "Delegation opens once the Secret Santa event has been announced.";
    static final String NOT_PARTICIPANT = "Only participants of the draw can delegate collecting their gift.";

    private final GiftDelegationRepository delegationRepository;
    private final EventRepository eventRepository;
    private final EmployeeRepository employeeRepository;
    private final AssignmentRepository assignmentRepository;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public MyDelegationResponse my(Long employeeId) {
        Event event = eventRepository.findTopByOrderByIdDesc().orElse(null);
        if (event == null) {
            return new MyDelegationResponse(false, false, NOT_OPEN, null, null, null, null, null);
        }
        if (!employee(employeeId).isParticipant()) {
            return new MyDelegationResponse(true, false, NOT_PARTICIPANT, event.getId(), event.getName(),
                    null, null, null);
        }
        return delegationRepository.findByEventIdAndEmployeeId(event.getId(), employeeId)
                .map(d -> new MyDelegationResponse(true, true, null, event.getId(), event.getName(),
                        DelegateOption.from(d.getDelegate()), d.getNote(), d.getUpdatedAt()))
                .orElseGet(() -> new MyDelegationResponse(true, true, null, event.getId(), event.getName(),
                        null, null, null));
    }

    /** Active participants the employee can pick, sorted by name, without the employee themselves. */
    @Transactional(readOnly = true)
    public List<DelegateOption> candidates(Long employeeId) {
        return employeeRepository.findByParticipantTrueOrderByIdAsc().stream()
                .filter(e -> !e.getId().equals(employeeId))
                .sorted(Comparator.comparing(Employee::getName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Employee::getEmpCode))
                .map(DelegateOption::from)
                .toList();
    }

    @Transactional
    public MyDelegationResponse save(Long employeeId, DelegationRequest request) {
        Event event = currentEvent();
        Employee me = employee(employeeId);
        if (!me.isParticipant()) {
            throw new BadRequestException(NOT_PARTICIPANT);
        }
        if (request.delegateId().equals(employeeId)) {
            throw new BadRequestException("You cannot delegate to yourself. Please choose a colleague.");
        }
        Employee delegate = employeeRepository.findById(request.delegateId())
                .filter(Employee::isParticipant)
                .orElseThrow(() -> new BadRequestException("Please choose a colleague from the list."));

        GiftDelegation delegation = delegationRepository.findByEventIdAndEmployeeId(event.getId(), employeeId)
                .orElseGet(() -> GiftDelegation.builder().event(event).employee(me).build());
        Employee previous = delegation.getDelegate();
        String note = WishlistService.blankToNull(request.note());
        boolean changed = previous == null || !previous.getId().equals(delegate.getId())
                || !Objects.equals(delegation.getNote(), note);
        delegation.setDelegate(delegate);
        delegation.setNote(note);
        delegation.setUpdatedAt(Instant.now());
        delegationRepository.save(delegation);
        if (changed) {
            Employee replaced = previous != null && !previous.getId().equals(delegate.getId()) ? previous : null;
            events.publishEvent(new DelegationMailService.DelegationChanged(event.getName(),
                    Person.of(me), Person.of(delegate), Person.of(replaced), note));
        }
        return my(employeeId);
    }

    @Transactional
    public void remove(Long employeeId) {
        Event event = currentEvent();
        delegationRepository.findByEventIdAndEmployeeId(event.getId(), employeeId).ifPresent(delegation -> {
            delegationRepository.delete(delegation);
            events.publishEvent(new DelegationMailService.DelegationChanged(event.getName(),
                    Person.of(delegation.getEmployee()), null, Person.of(delegation.getDelegate()), null));
        });
    }

    /** All delegations of the latest event, or empty when no event exists yet. */
    @Transactional(readOnly = true)
    public Optional<AdminDelegationsResponse> adminList() {
        return eventRepository.findTopByOrderByIdDesc().map(event -> {
            Map<Long, String> giverByReceiver = assignmentRepository.findDetailedByEventId(event.getId()).stream()
                    .collect(Collectors.toMap(a -> a.getReceiver().getId(), a -> a.getGiver().getName()));
            List<AdminDelegationsResponse.Row> rows = delegationRepository.findDetailedByEventId(event.getId())
                    .stream()
                    .map(d -> new AdminDelegationsResponse.Row(
                            d.getId(),
                            d.getEmployee().getEmpCode(),
                            d.getEmployee().getName(),
                            d.getEmployee().getEmail(),
                            d.getDelegate().getEmpCode(),
                            d.getDelegate().getName(),
                            d.getDelegate().getEmail(),
                            giverByReceiver.get(d.getEmployee().getId()),
                            d.getNote(),
                            d.getUpdatedAt()))
                    .toList();
            return new AdminDelegationsResponse(event.getId(), event.getName(), rows);
        });
    }

    private Event currentEvent() {
        return eventRepository.findTopByOrderByIdDesc()
                .orElseThrow(() -> new ConflictException(NOT_OPEN));
    }

    private Employee employee(Long employeeId) {
        return employeeRepository.findById(Objects.requireNonNull(employeeId))
                .orElseThrow(() -> new NotFoundException("Employee not found."));
    }
}
