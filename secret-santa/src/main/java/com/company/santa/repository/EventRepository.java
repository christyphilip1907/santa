package com.company.santa.repository;

import com.company.santa.domain.Event;
import com.company.santa.domain.EventStatus;
import com.company.santa.dto.EventSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {

    Optional<Event> findTopByOrderByIdDesc();

    /** All events, newest first, with their number of assignments. */
    @Query("select new com.company.santa.dto.EventSummary(e.id, e.name, e.status, e.createdAt, "
            + "(select count(a) from Assignment a where a.event = e)) "
            + "from Event e order by e.id desc")
    List<EventSummary> findAllSummaries();

    Optional<Event> findFirstByStatusOrderByIdDesc(EventStatus status);

    boolean existsByStatus(EventStatus status);

    /**
     * Atomically flips DRAFT to CONFIRMED. Returns 0 when the event was already confirmed,
     * which protects against two concurrent "Confirm & send" clicks.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Event e set e.status = com.company.santa.domain.EventStatus.CONFIRMED "
            + "where e.id = :eventId and e.status = com.company.santa.domain.EventStatus.DRAFT")
    int markConfirmed(@Param("eventId") Long eventId);
}
