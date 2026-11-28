package com.company.santa.repository;

import com.company.santa.domain.WishlistItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WishlistRepository extends JpaRepository<WishlistItem, Long> {

    /** Used by the Excel initial load to replace the wishlist of the employees in the file. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from WishlistItem w where w.event.id = :eventId and w.employee.id in :employeeIds")
    int deleteForEmployees(@Param("eventId") Long eventId, @Param("employeeIds") Collection<Long> employeeIds);

    List<WishlistItem> findByEventIdAndEmployeeId(Long eventId, Long employeeId);

    Optional<WishlistItem> findByIdAndEmployeeId(Long id, Long employeeId);

    long countByEventId(Long eventId);
}
