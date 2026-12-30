package com.dswan.mtg.controller;

import com.dswan.mtg.domain.cards.Deck;
import com.dswan.mtg.domain.entity.UserLandGroupReportDto;
import com.dswan.mtg.domain.entity.UserProxyReportDto;
import com.dswan.mtg.domain.model.DeckStateForm;
import com.dswan.mtg.dto.DeckSummaryView;
import com.dswan.mtg.dto.MissingCardsPageResponse;
import com.dswan.mtg.dto.UncheckedCardView;
import com.dswan.mtg.dto.UserDetailsDto;
import com.dswan.mtg.service.DeckBuilderService;
import com.dswan.mtg.service.DeckService;
import com.dswan.mtg.service.UncheckedCardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

@RestController
@RequestMapping("/api/v1/decks")
@RequiredArgsConstructor
public class DeckController {

    private static final int MAX_SETS_PER_PAGE = 100;

    private final DeckService deckService;
    private final DeckBuilderService deckBuilderService;
    private final UncheckedCardService uncheckedCardService;

    @GetMapping
    public ResponseEntity<List<Deck>> getDecksForUser(@RequestParam(required = false) Long userId,
                                                      @AuthenticationPrincipal UserDetailsDto details) {
        Long authenticatedUserId = details.getUser().getId();
        if (userId != null && !authenticatedUserId.equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        List<Deck> decks = deckService.getDecksForUser(authenticatedUserId);
        return ResponseEntity.ok(decks);
    }

    @GetMapping("/summaries")
    public ResponseEntity<List<DeckSummaryView>> getDeckSummaries(@AuthenticationPrincipal UserDetailsDto details) {
        Long authenticatedUserId = details.getUser().getId();
        return ResponseEntity.ok(deckService.getDecksSummaryForUser(authenticatedUserId));
    }

    @GetMapping("/audits/lands")
    public ResponseEntity<List<UserLandGroupReportDto>> getLandAudit(@AuthenticationPrincipal UserDetailsDto details) {
        Long authenticatedUserId = details.getUser().getId();
        return ResponseEntity.ok(deckService.getLandAuditForUser(authenticatedUserId));
    }

    @GetMapping("/audits/proxies")
    public ResponseEntity<List<UserProxyReportDto>> getProxyAudit(@AuthenticationPrincipal UserDetailsDto details) {
        Long authenticatedUserId = details.getUser().getId();
        return ResponseEntity.ok(deckService.getProxyAuditForUser(authenticatedUserId));
    }

    @GetMapping("/missing")
    public ResponseEntity<MissingCardsPageResponse> getMissingCards(
            @RequestParam(required = false) List<String> type,
            @RequestParam(required = false) List<UUID> deckIds,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int numSets,
            @AuthenticationPrincipal UserDetailsDto details) {
        Long authenticatedUserId = details.getUser().getId();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(numSets, 1), MAX_SETS_PER_PAGE);
        AtomicReference<Integer> pagesRef = new AtomicReference<>(0);
        Map<String, List<UncheckedCardView>> grouped = uncheckedCardService.getUncheckedCardsGroupedBySet(
                authenticatedUserId, type, deckIds, safePage, safeSize, pagesRef);
        return ResponseEntity.ok(new MissingCardsPageResponse(grouped, pagesRef.get()));
    }

    @PostMapping
    public ResponseEntity<Deck> saveDeck(@RequestBody Deck deck,
                                         @AuthenticationPrincipal UserDetailsDto details) {
        if (deck.getId() != null && !deck.getId().isBlank()) {
            UUID deckUuid = parseUuidOrNull(deck.getId());
            if (deckUuid == null) {
                return ResponseEntity.badRequest().build();
            }
            if (!isOwnedByCurrentUser(deckUuid, details)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }
        Deck created = deckService.saveDeck(deck);
        return ResponseEntity
                .created(URI.create("/api/v1/decks/" + created.getId()))
                .body(created);
    }

    @PostMapping("/from-form")
    public ResponseEntity<Deck> saveDeckFromForm(@RequestBody DeckStateForm form,
                                                 @AuthenticationPrincipal UserDetailsDto details) {
        if (form.getDeckId() != null && !form.getDeckId().isBlank()) {
            UUID deckUuid = parseUuidOrNull(form.getDeckId());
            if (deckUuid != null && deckService.deckExists(deckUuid)
                    && !isOwnedByCurrentUser(deckUuid, details)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }
        Deck deck = deckBuilderService.buildDeck(form);
        Deck saved = deckService.saveDeck(deck);
        return ResponseEntity
                .created(URI.create("/api/v1/decks/" + saved.getId()))
                .body(saved);
    }

    @GetMapping("/{deckId}")
    public ResponseEntity<Deck> getDeck(@PathVariable String deckId,
                                        @AuthenticationPrincipal UserDetailsDto details) {
        UUID deckUuid = parseUuidOrNull(deckId);
        if (deckUuid == null) {
            return ResponseEntity.badRequest().build();
        }
        if (!isOwnedByCurrentUser(deckUuid, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        Deck deck = deckService.getDeck(deckId);
        return ResponseEntity.ok(deck);
    }

    @DeleteMapping("/{deckId}")
    public ResponseEntity<Void> deleteDeck(@PathVariable String deckId,
                                           @AuthenticationPrincipal UserDetailsDto details) {
        UUID deckUuid = parseUuidOrNull(deckId);
        if (deckUuid == null) {
            return ResponseEntity.badRequest().build();
        }
        if (!isOwnedByCurrentUser(deckUuid, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        deckService.deleteDeck(deckId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{deckId}/remove-card")
    @ResponseBody
    public ResponseEntity<Boolean> removeCard(@PathVariable String deckId,
                                              @RequestParam String cardId,
                                              @RequestParam String zone,
                                              @AuthenticationPrincipal UserDetailsDto details) {
        UUID deckUuid = parseUuidOrNull(deckId);
        if (deckUuid == null || parseUuidOrNull(cardId) == null) {
            return ResponseEntity.badRequest().body(false);
        }
        if (!isOwnedByCurrentUser(deckUuid, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(false);
        }
        Boolean success = deckService.removeCardFromDeck(deckId, cardId, zone);
        return ResponseEntity.ok(success);
    }

    @PostMapping("/{deckId}/add-card")
    @ResponseBody
    public ResponseEntity<Boolean> addCard(@PathVariable String deckId,
                                           @RequestParam String cardId,
                                           @RequestParam String zone,
                                           @AuthenticationPrincipal UserDetailsDto details) {
        UUID deckUuid = parseUuidOrNull(deckId);
        if (deckUuid == null || parseUuidOrNull(cardId) == null) {
            return ResponseEntity.badRequest().body(false);
        }
        if (!isOwnedByCurrentUser(deckUuid, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(false);
        }
        Boolean success = deckService.addCardToDeck(deckId, cardId, zone);
        return ResponseEntity.ok(success);
    }

    @PostMapping("/{deckId}/update-quantity")
    @ResponseBody
    public ResponseEntity<Boolean> updateCardQuantity(@PathVariable String deckId,
                                                      @RequestParam String cardId,
                                                      @RequestParam Integer quantity,
                                                      @RequestParam String zone,
                                                      @AuthenticationPrincipal UserDetailsDto details) {
        UUID deckUuid = parseUuidOrNull(deckId);
        if (deckUuid == null || parseUuidOrNull(cardId) == null || quantity == null || quantity < 1) {
            return ResponseEntity.badRequest().body(false);
        }
        if (!isOwnedByCurrentUser(deckUuid, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(false);
        }
        Boolean success = deckService.updateDeckCardQuantity(deckId, cardId, quantity, zone);
        return ResponseEntity.ok(success);
    }

    @PostMapping("/{deckId}/update-checked")
    @ResponseBody
    public ResponseEntity<Boolean> updateCardChecked(@PathVariable UUID deckId,
                                                     @RequestParam UUID cardId,
                                                     @RequestParam String zone,
                                                     @RequestParam Boolean checked,
                                                     @AuthenticationPrincipal UserDetailsDto details) {
        if (!isOwnedByCurrentUser(deckId, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(false);
        }
        Boolean success = deckService.updateDeckCardChecked(deckId, cardId, zone, checked);
        return ResponseEntity.ok(success);
    }

    @PostMapping("/{deckId}/update-checked-quantity")
    @ResponseBody
    public ResponseEntity<Boolean> updateCardCheckedQuantity(@PathVariable UUID deckId,
                                                             @RequestParam UUID cardId,
                                                             @RequestParam String zone,
                                                             @RequestParam Integer checkedQuantity,
                                                             @AuthenticationPrincipal UserDetailsDto details) {
        if (checkedQuantity == null || checkedQuantity < 0) {
            return ResponseEntity.badRequest().body(false);
        }
        if (!isOwnedByCurrentUser(deckId, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(false);
        }
        Boolean success = deckService.updateDeckCardCheckedQuantity(deckId, cardId, zone, checkedQuantity);
        return ResponseEntity.ok(success);
    }

    @PostMapping("/{deckId}/update-foil")
    @ResponseBody
    public ResponseEntity<Boolean> updateCardFoil(@PathVariable UUID deckId,
                                                  @RequestParam UUID cardId,
                                                  @RequestParam String zone,
                                                  @RequestParam Boolean foil,
                                                  @AuthenticationPrincipal UserDetailsDto details) {
        if (!isOwnedByCurrentUser(deckId, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(false);
        }
        Boolean success = deckService.updateDeckCardFoil(deckId, cardId, zone, foil);
        return ResponseEntity.ok(success);
    }

    @PostMapping("/{deckId}/update-zone")
    public ResponseEntity<?> updateZone(@PathVariable String deckId,
                                        @RequestParam String cardId,
                                        @RequestParam Integer quantity,
                                        @RequestParam String currentZone,
                                        @RequestParam String targetZone,
                                        @AuthenticationPrincipal UserDetailsDto details) {
        UUID deckUuid = parseUuidOrNull(deckId);
        if (deckUuid == null || parseUuidOrNull(cardId) == null || quantity == null || quantity < 1) {
            return ResponseEntity.badRequest().body("Invalid request parameters");
        }
        if (!isOwnedByCurrentUser(deckUuid, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        boolean success = deckService.moveCard(deckId, cardId, quantity, currentZone, targetZone);

        if (success) {
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.status(400).body("Failed to move card");
    }

    @PostMapping("/{deckId}/change-printing")
    public ResponseEntity<?> changePrinting(@PathVariable String deckId,
                                            @RequestParam String currentCardId,
                                            @RequestParam String targetCardId,
                                            @RequestParam Integer quantity,
                                            @RequestParam String zone,
                                            @AuthenticationPrincipal UserDetailsDto details) {
        UUID deckUuid = parseUuidOrNull(deckId);
        if (deckUuid == null || parseUuidOrNull(currentCardId) == null || parseUuidOrNull(targetCardId) == null
                || quantity == null || quantity < 1) {
            return ResponseEntity.badRequest().body("Invalid request parameters");
        }
        if (!isOwnedByCurrentUser(deckUuid, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            deckService.changePrinting(deckId, currentCardId, targetCardId, quantity, zone);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(ex.getMessage());
        }
    }

    @PostMapping("/{deckId}/update-checked-existing")
    public ResponseEntity<Boolean> updateCheckedExisting(@PathVariable UUID deckId,
                                                         @RequestParam UUID cardId,
                                                         @RequestParam(required = false) String zone,
                                                         @RequestParam Integer quantity,
                                                         @AuthenticationPrincipal UserDetailsDto details) {
        if (quantity == null || quantity < 1) {
            return ResponseEntity.badRequest().body(false);
        }
        if (!isOwnedByCurrentUser(deckId, details)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(false);
        }
        boolean success = deckService.updateDeckCardCheckedAny(deckId, cardId, zone, quantity);
        return ResponseEntity.ok(success);
    }

    private boolean isOwnedByCurrentUser(UUID deckId, UserDetailsDto details) {
        return details != null
                && details.getUser() != null
                && deckService.isDeckOwnedByUser(deckId, details.getUser().getId());
    }

    private static UUID parseUuidOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
