package com.dswan.mtg.controller;

import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.service.CardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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
}
