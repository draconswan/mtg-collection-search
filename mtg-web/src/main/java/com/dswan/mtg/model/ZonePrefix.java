package com.dswan.mtg.model;

import com.dswan.mtg.domain.cards.DeckZone;

public record ZonePrefix(DeckZone zone, String remainingText) {
}