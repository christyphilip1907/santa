package com.company.santa.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The fixed wishlist categories. "Other" lets the employee type their own category, which is
 * stored separately in {@code WishlistItem.otherCategory}. Selected categories are stored in a
 * single column separated by {@link #SEPARATOR}; only values from {@link #OPTIONS} are stored there,
 * so the separator can never clash with user input.
 */
public final class WishlistCategories {

    public static final String OTHER = "Other";

    public static final List<String> OPTIONS = List.of(
            "Riding Gear",
            "Shoe",
            "Show pieces or Desk Items",
            "Bags",
            "Watches",
            "Sun glasses",
            "Electronic Accessories",
            OTHER);

    private static final String SEPARATOR = ";";

    private WishlistCategories() {
    }

    /** Finds the canonical option for a value, ignoring case and surrounding/double spaces. */
    public static Optional<String> match(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String normalized = value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return OPTIONS.stream().filter(o -> o.toLowerCase(Locale.ROOT).equals(normalized)).findFirst();
    }

    /** Joins categories in the order of {@link #OPTIONS}, without duplicates. */
    public static String join(List<String> categories) {
        if (categories == null || categories.isEmpty()) {
            return null;
        }
        Set<String> selected = new LinkedHashSet<>(categories);
        List<String> ordered = OPTIONS.stream().filter(selected::contains).toList();
        return ordered.isEmpty() ? null : String.join(SEPARATOR, ordered);
    }

    public static List<String> split(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        Arrays.stream(stored.split(SEPARATOR)).map(String::trim).filter(s -> !s.isEmpty()).forEach(result::add);
        return List.copyOf(result);
    }
}
