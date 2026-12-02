package com.company.santa.service;

import com.company.santa.domain.Event;
import com.company.santa.domain.WishlistCategories;
import com.company.santa.domain.WishlistItem;
import com.company.santa.dto.WishlistItemRequest;
import com.company.santa.dto.WishlistItemResponse;
import com.company.santa.dto.WishlistResponse;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import com.company.santa.repository.WishlistRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Wishlist items always belong to the latest event. Items of older events are kept for history
 * and are read-only.
 */
@Service
@RequiredArgsConstructor
public class WishlistService {

    private final WishlistRepository wishlistRepository;
    private final EventRepository eventRepository;
    private final EmployeeRepository employeeRepository;

    @Transactional(readOnly = true)
    public WishlistResponse list(Long employeeId) {
        return eventRepository.findTopByOrderByIdDesc()
                .map(event -> new WishlistResponse(true, event.getId(), event.getName(), event.getStatus(),
                        WishlistCategories.OPTIONS, items(event.getId(), employeeId)))
                .orElseGet(() -> new WishlistResponse(false, null, null, null, WishlistCategories.OPTIONS, List.of()));
    }

    @Transactional
    public WishlistItemResponse create(Long employeeId, WishlistItemRequest request) {
        Event event = currentEvent();
        WishlistItem item = WishlistItem.builder()
                .event(event)
                .employee(employeeRepository.getReferenceById(employeeId))
                .build();
        apply(item, request);
        return WishlistItemResponse.from(wishlistRepository.save(item));
    }

    @Transactional
    public WishlistItemResponse update(Long employeeId, Long itemId, WishlistItemRequest request) {
        WishlistItem item = ownCurrentItem(employeeId, itemId);
        apply(item, request);
        return WishlistItemResponse.from(item);
    }

    @Transactional
    public void delete(Long employeeId, Long itemId) {
        wishlistRepository.delete(ownCurrentItem(employeeId, itemId));
    }

    private List<WishlistItemResponse> items(Long eventId, Long employeeId) {
        return wishlistRepository.findByEventIdAndEmployeeId(eventId, employeeId).stream()
                .sorted(Comparator.comparing(WishlistItem::getId))
                .map(WishlistItemResponse::from)
                .toList();
    }

    private Event currentEvent() {
        return eventRepository.findTopByOrderByIdDesc()
                .orElseThrow(() -> new ConflictException("Wishlist is not open yet."));
    }

    private WishlistItem ownCurrentItem(Long employeeId, Long itemId) {
        WishlistItem item = wishlistRepository.findByIdAndEmployeeId(itemId, employeeId)
                .orElseThrow(() -> new NotFoundException("Wishlist item not found."));
        if (!item.getEvent().getId().equals(currentEvent().getId())) {
            throw new ConflictException("Items from past events can no longer be changed.");
        }
        return item;
    }

    private static void apply(WishlistItem item, WishlistItemRequest request) {
        List<String> categories = new ArrayList<>();
        if (request.categories() != null) {
            for (String value : request.categories()) {
                categories.add(WishlistCategories.match(value)
                        .orElseThrow(() -> new BadRequestException("Unknown category '" + value + "'.")));
            }
        }
        String other = blankToNull(request.otherCategory());
        boolean otherSelected = categories.contains(WishlistCategories.OTHER);
        if (otherSelected && other == null) {
            throw new BadRequestException("Please describe the 'Other' category.");
        }
        String preference1 = blankToNull(request.preference1());
        String preference2 = blankToNull(request.preference2());
        String preference3 = blankToNull(request.preference3());
        if (preference1 == null && preference2 == null && preference3 == null && categories.isEmpty()) {
            throw new BadRequestException("Please fill in at least one preference or category.");
        }
        item.setPreference1(preference1);
        item.setPreference2(preference2);
        item.setPreference3(preference3);
        item.setCategories(WishlistCategories.join(categories));
        item.setOtherCategory(otherSelected ? other : null);
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
