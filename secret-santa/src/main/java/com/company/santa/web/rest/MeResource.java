package com.company.santa.web.rest;

import com.company.santa.config.AuthUser;
import com.company.santa.dto.DelegateOption;
import com.company.santa.dto.DelegationRequest;
import com.company.santa.dto.MyDelegationResponse;
import com.company.santa.dto.ReceiverResponse;
import com.company.santa.dto.WishlistItemRequest;
import com.company.santa.dto.WishlistItemResponse;
import com.company.santa.dto.WishlistResponse;
import com.company.santa.service.AssignmentService;
import com.company.santa.service.DelegationService;
import com.company.santa.service.WishlistService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MeResource {

    private final AssignmentService assignmentService;
    private final WishlistService wishlistService;
    private final DelegationService delegationService;

    @GetMapping("/receiver")
    public ReceiverResponse receiver(@AuthenticationPrincipal AuthUser user) {
        return assignmentService.myReceiver(user.id());
    }

    @GetMapping("/wishlist")
    public WishlistResponse wishlist(@AuthenticationPrincipal AuthUser user) {
        return wishlistService.list(user.id());
    }

    @PostMapping("/wishlist")
    public ResponseEntity<WishlistItemResponse> addItem(@AuthenticationPrincipal AuthUser user,
                                                        @Valid @RequestBody WishlistItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(wishlistService.create(user.id(), request));
    }

    @PutMapping("/wishlist/{id}")
    public WishlistItemResponse updateItem(@AuthenticationPrincipal AuthUser user,
                                           @PathVariable Long id,
                                           @Valid @RequestBody WishlistItemRequest request) {
        return wishlistService.update(user.id(), id, request);
    }

    @DeleteMapping("/wishlist/{id}")
    public ResponseEntity<Void> deleteItem(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        wishlistService.delete(user.id(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/delegation")
    public MyDelegationResponse delegation(@AuthenticationPrincipal AuthUser user) {
        return delegationService.my(user.id());
    }

    @GetMapping("/delegation/candidates")
    public List<DelegateOption> delegationCandidates(@AuthenticationPrincipal AuthUser user) {
        return delegationService.candidates(user.id());
    }

    @PutMapping("/delegation")
    public MyDelegationResponse saveDelegation(@AuthenticationPrincipal AuthUser user,
                                               @Valid @RequestBody DelegationRequest request) {
        return delegationService.save(user.id(), request);
    }

    @DeleteMapping("/delegation")
    public ResponseEntity<Void> removeDelegation(@AuthenticationPrincipal AuthUser user) {
        delegationService.remove(user.id());
        return ResponseEntity.noContent().build();
    }
}
