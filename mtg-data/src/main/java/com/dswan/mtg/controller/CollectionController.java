package com.dswan.mtg.controller;

import com.dswan.mtg.domain.cards.CollectionOverview;
import com.dswan.mtg.dto.CollectionPageResponse;
import com.dswan.mtg.dto.UserCollectionSummaryProjection;
import com.dswan.mtg.service.UserCollectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/collection")
@RequiredArgsConstructor
public class CollectionController {

    private final UserCollectionService userCollectionService;

    @GetMapping("/overview")
    public CollectionOverview getUserCollectionOverview(Long userId) {
        return userCollectionService.getUserCollectionOverview(userId);
    }

    @GetMapping("/details")
    public CollectionPageResponse<UserCollectionSummaryProjection> getUserCollection(Long userId,
                                                                                     @RequestParam(defaultValue = "0") int page,
                                                                                     @RequestParam(defaultValue = "25") int size) {
        Page<UserCollectionSummaryProjection> result = userCollectionService.getUserCollectionDetails(userId, page, size);
        return CollectionPageResponse.from(result);
    }
}
