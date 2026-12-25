package com.dswan.mtg.controller;

import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.domain.cards.Deck;
import com.dswan.mtg.domain.cards.DeckZone;
import com.dswan.mtg.domain.model.DeckStateForm;
import com.dswan.mtg.dto.UserDetailsDto;
import com.dswan.mtg.model.DeckViewModel;
import com.dswan.mtg.service.CardProcessingService;
import com.dswan.mtg.service.DeckBuilderService;
import com.dswan.mtg.service.DeckService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Controller
@AllArgsConstructor
@Slf4j
@RequestMapping("/user")
public class DeckManagementController {
    private final DeckService deckService;
    private final DeckBuilderService deckBuilderService;
    private final CardProcessingService cardProcessingService;

    @GetMapping("/deck/new")
    public String newDeck(Model model) {
        return "redirect:/search/input";
    }

    @GetMapping("/deck/{deckId}")
    public String showSavedDeck(@PathVariable String deckId,
                                @AuthenticationPrincipal UserDetailsDto details,
                                Model model) {
        requireOwnership(deckId, details);
        Deck deck = deckService.getDeck(deckId);
        DeckViewModel vm = DeckViewModel.buildDeckViewModel(deck);
        model.addAttribute("deckView", vm);
        return "decks/decklist";
    }

    @GetMapping("/deck/{deckId}/bulk-edit")
    public String showBulkEdit(@PathVariable String deckId,
                               @AuthenticationPrincipal UserDetailsDto details,
                               Model model) {
        requireOwnership(deckId, details);
        Deck deck = deckService.getDeck(deckId);
        String exported = cardProcessingService.exportDecklist(deck);
        model.addAttribute("deckId", deck.getId());
        model.addAttribute("deckName", deck.getName());
        model.addAttribute("rawDecklist", exported);
        model.addAttribute("originalDecklist", exported);
        return "decks/bulk-edit";
    }

    @PostMapping("/deck/{deckId}/bulk-edit")
    public String applyBulkEdit(@PathVariable String deckId,
                                @RequestParam String rawDecklist,
                                @RequestParam(defaultValue = "false") boolean skipUnrecognized,
                                @AuthenticationPrincipal UserDetailsDto details,
                                Model model) {
        requireOwnership(deckId, details);
        Deck deck = deckService.getDeck(deckId);
        String original = cardProcessingService.exportDecklist(deck);
        CardProcessingService.ParsedDecklistResult resolved = cardProcessingService.resolveDecklistCards(rawDecklist);

        if (!resolved.cardsNotFound().isEmpty() && !skipUnrecognized) {
            model.addAttribute("deckId", deck.getId());
            model.addAttribute("deckName", deck.getName());
            model.addAttribute("rawDecklist", rawDecklist);
            model.addAttribute("originalDecklist", original);
            model.addAttribute("cardsNotFound", resolved.cardsNotFound());
            return "decks/bulk-edit";
        }

        if (resolved.cards().isEmpty()) {
            model.addAttribute("deckId", deck.getId());
            model.addAttribute("deckName", deck.getName());
            model.addAttribute("rawDecklist", rawDecklist);
            model.addAttribute("originalDecklist", original);
            model.addAttribute("error", "No valid cards were found in the pasted list. No changes were saved.");
            return "decks/bulk-edit";
        }

        Map<String, Card> existingByKey = new HashMap<>();
        if (deck.getCards() != null) {
            for (Card existing : deck.getCards()) {
                existingByKey.put(cardZoneKey(existing), existing);
            }
        }
        for (Card incoming : resolved.cards()) {
            Card prev = existingByKey.get(cardZoneKey(incoming));
            if (prev != null) {
                incoming.setChecked(prev.isChecked());
                incoming.setProxy(prev.isProxy());
            }
        }

        deck.setCards(resolved.cards());
        deck.setDeckColors(List.of());
        deck.calculateDeckColors();
        deck.setLastUpdated(ZonedDateTime.now(ZoneOffset.UTC));
        deckService.saveDeck(deck);
        return "redirect:/user/deck/" + deck.getId();
    }

    @PostMapping("/deck/save-deck-state")
    public String saveDeckState(@ModelAttribute DeckStateForm form,
                                @AuthenticationPrincipal UserDetailsDto details) {
        if (form.getDeckId() != null && !form.getDeckId().isBlank()) {
            UUID deckUuid = parseUuidOrNull(form.getDeckId());
            if (deckUuid != null && deckService.deckExists(deckUuid)
                    && !deckService.isDeckOwnedByUser(deckUuid, details.getUser().getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
            }
        }
        Deck deck = deckBuilderService.buildDeck(form);
        Deck saved = deckService.saveDeck(deck);
        return "redirect:/user/deck/" + saved.getId();
    }

    @RequestMapping(value = "/deck/{deckId}/delete", method = {RequestMethod.POST, RequestMethod.DELETE})
    public String deleteDeck(@PathVariable String deckId,
                             @AuthenticationPrincipal UserDetailsDto details) {
        requireOwnership(deckId, details);
        deckService.deleteDeck(deckId);
        return "redirect:/user/decks";
    }

    private void requireOwnership(String deckId, UserDetailsDto details) {
        UUID deckUuid = parseUuidOrNull(deckId);
        if (deckUuid == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid deck ID");
        }
        if (details == null || details.getUser() == null
                || !deckService.isDeckOwnedByUser(deckUuid, details.getUser().getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    private static UUID parseUuidOrNull(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String cardZoneKey(Card card) {
        String zone = DeckZone.fromNullableString(card.getLocation()).name().toLowerCase();
        return card.getId() + "|" + zone;
    }
}
