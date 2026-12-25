package com.dswan.mtg.controller;

import com.dswan.mtg.domain.cards.CollectionOverview;
import com.dswan.mtg.dto.CollectionPageResponse;
import com.dswan.mtg.dto.UserCollectionSummaryProjection;
import com.dswan.mtg.dto.UserDetailsDto;
import com.dswan.mtg.service.UserCollectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/collection")
@RequiredArgsConstructor
public class CollectionController {

    private static final int MAX_PAGE_SIZE = 200;

    private final UserCollectionService userCollectionService;

    @GetMapping("/overview")
    public ResponseEntity<CollectionOverview> getUserCollectionOverview(
            @RequestParam(required = false) Long userId,
            @AuthenticationPrincipal UserDetailsDto details) {
        Long authenticatedUserId = details.getUser().getId();
        if (userId != null && !authenticatedUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(userCollectionService.getUserCollectionOverview(authenticatedUserId));
    }

    @GetMapping("/details")
    public ResponseEntity<CollectionPageResponse<UserCollectionSummaryProjection>> getUserCollection(
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @AuthenticationPrincipal UserDetailsDto details) {
        Long authenticatedUserId = details.getUser().getId();
        if (userId != null && !authenticatedUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<UserCollectionSummaryProjection> result = userCollectionService.getUserCollectionDetails(authenticatedUserId, safePage, safeSize);
        return ResponseEntity.ok(CollectionPageResponse.from(result));
    }
}
