package com.company.santa.dto;

import java.util.List;

/**
 * Result of the wishlist Excel upload. {@code employees} is the number of employees whose wishlist
 * was (re)loaded; {@code imported} the number of rows saved.
 */
public record WishlistUploadSummary(
        Long eventId,
        String eventName,
        int totalRows,
        int imported,
        int employees,
        List<RowError> errors) {
}
