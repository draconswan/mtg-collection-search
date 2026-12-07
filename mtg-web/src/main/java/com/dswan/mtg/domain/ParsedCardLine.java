package com.dswan.mtg.domain;

import com.dswan.mtg.domain.cards.DeckZone;

import java.util.Optional;

public record ParsedCardLine(
        int quantity,
        String name,
        DeckZone zone,
        Optional<String> set,
        Optional<String> collectorNumber,
        String rawInput
) {
}