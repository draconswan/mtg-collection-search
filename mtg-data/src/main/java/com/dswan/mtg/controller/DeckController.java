package com.dswan.mtg.controller;

import com.dswan.mtg.domain.cards.Deck;
import com.dswan.mtg.dto.UserDetailsDto;
import com.dswan.mtg.service.DeckService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/decks")
@RequiredArgsConstructor
public class DeckController {

    private final DeckService deckService;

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
                                                         @RequestParam String zone,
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
