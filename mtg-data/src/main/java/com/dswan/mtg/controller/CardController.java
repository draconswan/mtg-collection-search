package com.dswan.mtg.controller;

import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.service.CardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cards")
@RequiredArgsConstructor
public class CardController {

    private final CardService cardService;

    @GetMapping("/search")
    public ResponseEntity<List<Card>> searchCards(
            @RequestParam String cardName,
            @RequestParam(required = false) String format,
            @RequestParam(required = false) String colors) {
        List<Card> cards = cardService.findCards(cardName, format, colors);
        return ResponseEntity.ok(cards);
    }

    @GetMapping("/printings")
    public ResponseEntity<List<Card>> getPrintingsByName(@RequestParam String name) {
        return ResponseEntity.ok(cardService.findAllPrintingsForName(name));
    }

    @PostMapping("/printings/batch")
    public ResponseEntity<List<Card>> getPrintingsByNames(@RequestBody List<String> names) {
        return ResponseEntity.ok(cardService.findAllPrintingsForNames(names));
    }

    @GetMapping("/{cardId}/printings")
    public ResponseEntity<List<Card>> getCardPrintings(@PathVariable UUID cardId) {
        try {
            return ResponseEntity.ok(cardService.getPrintingsForCard(cardId));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.notFound().build();
        }
    }
}
