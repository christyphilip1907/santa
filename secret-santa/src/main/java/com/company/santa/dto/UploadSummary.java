package com.company.santa.dto;

import java.util.List;

/**
 * Result of a CSV upload. {@code deactivated} counts employees that were participants before
 * but are not in the new file. {@code draftDrawCleared} is true when an existing draft draw was
 * discarded because the participant list changed.
 */
public record UploadSummary(
        int totalRows,
        int created,
        int updated,
        int deactivated,
        boolean draftDrawCleared,
        List<RowError> errors) {
}
