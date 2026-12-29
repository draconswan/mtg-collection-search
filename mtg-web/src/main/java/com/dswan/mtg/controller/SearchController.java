package com.dswan.mtg.controller;

import com.dswan.mtg.client.DeckApiClient;
import com.dswan.mtg.domain.ParsedCardLine;
import com.dswan.mtg.domain.cards.*;
import com.dswan.mtg.dto.UserDetailsDto;
import com.dswan.mtg.service.CardProcessingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Controller
@Slf4j
@RequestMapping("/search")
public class SearchController {
    private final CardProcessingService cardProcessingService;
    private final DeckApiClient deckApiClient;

    public SearchController(CardProcessingService cardProcessingService, DeckApiClient deckApiClient) {
        this.cardProcessingService = cardProcessingService;
        this.deckApiClient = deckApiClient;
    }

    @GetMapping("/input")
    public String showInputForm(Model model) {
        model.addAttribute("pageTitle", "Card List");
        return "search/card-input";
    }

    @PostMapping("/checklist")
    public String showChecklist(@RequestParam("cardNames") String cardNamesRaw,
                                @RequestParam(required = false) List<String> gameTypes,
                                @RequestParam(required = false) String deckId,
                                @AuthenticationPrincipal UserDetailsDto userDetails,
                                Model model) {
        List<String> selectedGameTypes = (gameTypes == null || gameTypes.isEmpty()) ? List.of("paper") : gameTypes.stream().map(String::toLowerCase).toList();
        List<ParsedCardLine> parsedLines = cardProcessingService.parseLines(cardNamesRaw);
        List<String> cardNames = parsedLines.stream()
                .map(ParsedCardLine::name)
                .toList();
        Map<String, Integer> neededQuantities = new LinkedHashMap<>();
        for (ParsedCardLine line : parsedLines) {
            int qty = Math.max(1, line.quantity());
            neededQuantities.merge(line.name().toLowerCase(Locale.ROOT), qty, Integer::sum);
        }
        List<Card> allCards = cardProcessingService.findAllPrintingsForNames(cardNames)
                .stream()
                .map(card -> {
                    card.populateFromJSON();
                    int needed = resolveNeededQuantity(card, neededQuantities);
                    card.setQuantity(needed);
                    return card;
                })
                .toList();
        Object groupedBySet = cardProcessingService.buildChecklist(allCards, selectedGameTypes, userDetails.getUser().getSortType());
        if (deckId != null && !deckId.isBlank()) {
            Deck deck = deckApiClient.getDeck(deckId);
            if (deck != null) {
                model.addAttribute("deckId", deck.getId());
                model.addAttribute("deckName", deck.getName());
            }
        }
        model.addAttribute("cardSets", groupedBySet);
        model.addAttribute("cardTypes", CardType.values());
        model.addAttribute("pageTitle", "Search Checklist");
        return "search/checklist";
    }

    @PostMapping("/decklist")
    public String showDecklist(@RequestParam("cardNames") String cardNamesRaw,
                               Model model) {
        model.addAttribute("deckView", cardProcessingService.buildDecklist(cardNamesRaw));
        return "decks/decklist";
    }

    private static int resolveNeededQuantity(Card card, Map<String, Integer> neededQuantities) {
        if (card.getName() == null) {
            return 1;
        }
        String fullName = card.getName().toLowerCase(Locale.ROOT);
        Integer qty = neededQuantities.get(fullName);
        if (qty != null) {
            return qty;
        }
        int splitIdx = fullName.indexOf(" // ");
        if (splitIdx > 0) {
            qty = neededQuantities.get(fullName.substring(0, splitIdx));
            if (qty != null) {
                return qty;
            }
        }
        return 1;
    }
}