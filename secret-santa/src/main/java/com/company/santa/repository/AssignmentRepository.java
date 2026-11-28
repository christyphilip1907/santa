package com.company.santa.repository;

import com.company.santa.domain.Assignment;
import com.company.santa.domain.MsgStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    /**
     * Bulk delete used when a draft draw is regenerated. A single SQL DELETE avoids the
     * unique (event_id, giver_id)/(event_id, receiver_id) ordering problems that entity-by-entity
     * deletes followed by inserts can cause. Wishlist items are never touched.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Assignment a where a.event.id = :eventId")
    int deleteAllForEvent(@Param("eventId") Long eventId);

    @Query("select a from Assignment a join fetch a.giver g join fetch a.receiver r "
            + "where a.event.id = :eventId order by g.workGroup, g.name, g.empCode")
    List<Assignment> findDetailedByEventId(@Param("eventId") Long eventId);

    @Query("select a from Assignment a join fetch a.event join fetch a.giver join fetch a.receiver "
            + "where a.id = :id")
    Optional<Assignment> findDetailedById(@Param("id") Long id);

    @Query("select a from Assignment a join fetch a.receiver "
            + "where a.event.id = :eventId and a.giver.id = :giverId")
    Optional<Assignment> findByEventIdAndGiverId(@Param("eventId") Long eventId, @Param("giverId") Long giverId);

    @Query("select a.id from Assignment a where a.event.id = :eventId and a.msgStatus = :status order by a.id")
    List<Long> findIdsByEventIdAndMsgStatus(@Param("eventId") Long eventId, @Param("status") MsgStatus status);

    long countByEventId(Long eventId);
}
