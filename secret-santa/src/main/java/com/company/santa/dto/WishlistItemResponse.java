package com.company.santa.dto;

import com.company.santa.domain.WishlistCategories;
import com.company.santa.domain.WishlistItem;

import java.util.List;

public record WishlistItemResponse(
        Long id,
        String preference1,
        String preference2,
        String preference3,
        List<String> categories,
        String otherCategory) {

    public static WishlistItemResponse from(WishlistItem item) {
        return new WishlistItemResponse(item.getId(), item.getPreference1(), item.getPreference2(),
                item.getPreference3(), WishlistCategories.split(item.getCategories()), item.getOtherCategory());
    }
}
