package com.dswan.mtg.dto;

import com.dswan.mtg.domain.cards.DeckZone;
import com.dswan.mtg.domain.model.HasDeckColors;
import com.dswan.mtg.domain.model.HasDeckType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record DeckSummaryView(
        UUID id,
        String name,
        String type,
        Map<DeckZone, Long> zoneCounts,
        Long checkedCount,
        Long proxyCount,
        @JsonProperty("deckColorsCode") String deckColors,
        String badgeClass
) implements HasDeckColors, HasDeckType {

    @Override
    @JsonIgnore
    public List<String> getDeckColors() {
        return deckColors == null ? List.of() : List.of(deckColors.split(""));
    }

    @Override
    @JsonIgnore
    public String getDeckType() {
        return type;
    }

    public Long commandZoneCount() {
        return zoneCounts.getOrDefault(DeckZone.COMMAND_ZONE, 0L);
    }

    public Long companionZoneCount() {
        return zoneCounts.getOrDefault(DeckZone.COMPANION_ZONE, 0L);
    }

    public Long mainboardCount() {
        return zoneCounts.getOrDefault(DeckZone.MAINBOARD, 0L);
    }

    public Long sideboardCount() {
        return zoneCounts.getOrDefault(DeckZone.SIDEBOARD, 0L);
    }

    public Long totalCards() {
        return zoneCounts.values().stream().mapToLong(Long::longValue).sum();
    }

    public String computeBadgeClass(DeckSummaryView deck) {
        boolean isCommander = deck.type().equalsIgnoreCase("Commander");

        long main = deck.mainboardCount();
        long commandZone = deck.commandZoneCount();
        long companionZone = deck.companionZoneCount();
        long side = deck.sideboardCount();
        long total = deck.totalCards();

        long playable = main + commandZone + companionZone;

        // Commander legality
        if (isCommander) {
            if (playable != 100 || side != 0) {
                return "bg-danger";
            }
        } else {
            // Non-Commander legality
            if (playable < 60 || side > 15) {
                return "bg-danger";
            }
        }
        if (deck.checkedCount() == 0) {
            return "bg-secondary";
        }
        if (deck.checkedCount().equals(total)) {
            return deck.proxyCount() > 0
                    ? "bg-primary"
                    : "bg-success";
        }
        return "bg-info";
    }
}
