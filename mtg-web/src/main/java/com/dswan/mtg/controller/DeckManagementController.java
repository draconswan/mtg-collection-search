package com.dswan.mtg.controller;

import com.dswan.mtg.client.DeckApiClient;
import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.domain.cards.Deck;
import com.dswan.mtg.domain.cards.DeckZone;
import com.dswan.mtg.domain.model.DeckStateForm;
import com.dswan.mtg.model.DeckViewModel;
import com.dswan.mtg.service.CardProcessingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequiredArgsConstructor
@Slf4j
@RequestMapping("/user")
public class DeckManagementController {
    private final DeckApiClient deckApiClient;
    private final CardProcessingService cardProcessingService;

    @GetMapping("/deck/new")
    public String newDeck(Model model) {
        return "redirect:/search/input";
    }

    @GetMapping("/deck/{deckId}")
    public String showSavedDeck(@PathVariable String deckId, Model model) {
        Deck deck = deckApiClient.getDeck(deckId);
        DeckViewModel vm = DeckViewModel.buildDeckViewModel(deck);
        model.addAttribute("deckView", vm);
        return "decks/decklist";
    }

    @GetMapping(value = "/deck/{deckId}/export", produces = MediaType.TEXT_PLAIN_VALUE)
    @ResponseBody
    public ResponseEntity<String> exportDeck(@PathVariable String deckId,
                                             @RequestParam(defaultValue = "bulk") String format) {
        Deck deck = deckApiClient.getDeck(deckId);
        String exported = cardProcessingService.exportDecklist(deck, format);
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_PLAIN)
                .body(exported);
    }

    @GetMapping("/deck/{deckId}/bulk-edit")
    public String showBulkEdit(@PathVariable String deckId, Model model) {
        Deck deck = deckApiClient.getDeck(deckId);
        String exported = cardProcessingService.exportDecklist(deck);
        populateBulkEditModel(model, deck, exported, exported);
        return "decks/bulk-edit";
    }

    @PostMapping("/deck/{deckId}/bulk-edit")
    public String applyBulkEdit(@PathVariable String deckId,
                                @RequestParam String rawDecklist,
                                @RequestParam(defaultValue = "false") boolean skipUnrecognized,
                                Model model) {
        Deck deck = deckApiClient.getDeck(deckId);
        String original = cardProcessingService.exportDecklist(deck);
        CardProcessingService.ParsedDecklistResult resolved = cardProcessingService.resolveDecklistCards(rawDecklist);

        if (!resolved.cardsNotFound().isEmpty() && !skipUnrecognized) {
            populateBulkEditModel(model, deck, rawDecklist, original);
            model.addAttribute("cardsNotFound", resolved.cardsNotFound());
            return "decks/bulk-edit";
        }

        if (resolved.cards().isEmpty()) {
            populateBulkEditModel(model, deck, rawDecklist, original);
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
                incoming.setCheckedQuantity(prev.getCheckedQuantity());
                incoming.setProxy(prev.isProxy());
                incoming.setFoil(prev.isFoil());
            }
        }

        deck.setCards(resolved.cards());
        deck.setDeckColors(List.of());
        deck.calculateDeckColors();
        deck.setLastUpdated(ZonedDateTime.now(ZoneOffset.UTC));
        deckApiClient.saveDeck(deck);
        return "redirect:/user/deck/" + deck.getId();
    }

    @PostMapping("/deck/save-deck-state")
    public String saveDeckState(@ModelAttribute DeckStateForm form) {
        Deck saved = deckApiClient.saveDeckFromForm(form);
        return "redirect:/user/deck/" + saved.getId();
    }

    @RequestMapping(value = "/deck/{deckId}/delete", method = {RequestMethod.POST, RequestMethod.DELETE})
    public String deleteDeck(@PathVariable String deckId) {
        deckApiClient.deleteDeck(deckId);
        return "redirect:/user/decks";
    }

    private static void populateBulkEditModel(Model model, Deck deck, String rawDecklist, String originalDecklist) {
        model.addAttribute("deckId", deck.getId());
        model.addAttribute("deckName", deck.getName());
        model.addAttribute("rawDecklist", rawDecklist);
        model.addAttribute("originalDecklist", originalDecklist);
    }

    private static String cardZoneKey(Card card) {
        String zone = DeckZone.fromNullableString(card.getLocation()).name().toLowerCase();
        return card.getId() + "|" + zone;
    }
}
