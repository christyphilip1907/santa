package com.company.santa.repository;

import com.company.santa.domain.GiftDelegation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface GiftDelegationRepository extends JpaRepository<GiftDelegation, Long> {

    @Query("select d from GiftDelegation d join fetch d.delegate "
            + "where d.event.id = :eventId and d.employee.id = :employeeId")
    Optional<GiftDelegation> findByEventIdAndEmployeeId(@Param("eventId") Long eventId,
                                                        @Param("employeeId") Long employeeId);

    @Query("select d from GiftDelegation d join fetch d.employee e join fetch d.delegate "
            + "where d.event.id = :eventId order by e.name, e.empCode")
    List<GiftDelegation> findDetailedByEventId(@Param("eventId") Long eventId);
}
