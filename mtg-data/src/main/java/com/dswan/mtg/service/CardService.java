package com.dswan.mtg.service;

import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.domain.cards.DeckFormat;
import com.dswan.mtg.entity.CardEntity;
import com.dswan.mtg.mapper.CardMapper;
import com.dswan.mtg.repository.CardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CardService {
    public static final List<String> SET_TYPE_FILTER = List.of("memorabilia");

    private final CardRepository cardRepository;

    public List<Card> findCards(String cardName) {
        return findCards(cardName, null, null);
    }

    public List<Card> findAllPrintingsForName(String name) {
        if (name == null || name.isBlank()) {
            return List.of();
        }
        return cardRepository.findAllPrintingsForCardName(name).stream()
                .map(CardMapper::toDomain)
                .toList();
    }

    public List<Card> findAllPrintingsForNames(List<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        return names.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(cardRepository::findAllPrintingsForCardName)
                .flatMap(List::stream)
                .map(CardMapper::toDomain)
                .toList();
    }

    public List<Card> findCards(String cardName, String format, String allowedColors) {
        if (cardName == null || cardName.isBlank()) {
            return List.of();
        }
        String legalityKey = toScryfallLegalityKey(format);
        boolean enforceColors = (format == null || format.isBlank())
                || DeckFormat.enforcesColorIdentity(format);
        String effectiveColors = enforceColors ? allowedColors : null;
        String escapedName = escapeLikePattern(cardName.trim());
        List<CardEntity> allPrintingsForCardName = cardRepository.findAllPrintingsByPartialName(escapedName);
        return allPrintingsForCardName.stream()
                .filter(cardEntity -> !SET_TYPE_FILTER.contains(cardEntity.getSetType()))
                .filter(cardEntity -> matchesColorIdentity(cardEntity.getColor(), effectiveColors))
                .collect(Collectors.toMap(
                        cardEntity -> cardEntity.getName().toLowerCase(),
                        cardEntity -> cardEntity,
                        (existing, replacement) -> existing,
                        LinkedHashMap::new
                ))
                .values()
                .stream()
                .map(CardMapper::toDomain)
                .filter(card -> matchesFormatLegality(card, legalityKey))
                .toList();
    }

    public List<Card> getPrintingsForCard(UUID cardId) {
        CardEntity card = cardRepository.findById(cardId)
                .orElseThrow(() -> new IllegalArgumentException(
                        String.format(CardRepository.CARD_WITH_ID_NOT_FOUND, cardId)));
        if (card.getOracleId() == null || card.getOracleId().isBlank()) {
            return List.of(CardMapper.toDomain(card));
        }
        return cardRepository.findDistinctPrintingsByOracleId(card.getOracleId()).stream()
                .filter(cardEntity -> !SET_TYPE_FILTER.contains(cardEntity.getSetType()))
                .sorted(Comparator
                        .comparing(CardEntity::getReleasedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(CardEntity::getSetCode, Comparator.nullsLast(String::compareToIgnoreCase))
                        .thenComparing(CardEntity::getCollectorNumber, Comparator.nullsLast(String::compareToIgnoreCase)))
                .map(CardMapper::toDomain)
                .toList();
    }

    static String escapeLikePattern(String input) {
        if (input == null) {
            return "";
        }
        return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    static String toScryfallLegalityKey(String format) {
        if (format == null || format.isBlank()) {
            return null;
        }
        String normalized = format.toLowerCase().replaceAll("[\\s_-]+", "");
        return switch (normalized) {
            case "default" -> null;
            case "pennydreadful", "penny" -> "penny";
            default -> normalized;
        };
    }

    static boolean matchesColorIdentity(String cardColor, String allowedColors) {
        if (allowedColors == null) {
            return true;
        }
        String normalizedCard = cardColor == null ? "" : cardColor.toUpperCase();
        // Colorless cards fit within any color identity
        if (normalizedCard.isEmpty()) {
            return true;
        }
        String normalizedAllowed = allowedColors.toUpperCase();
        if (normalizedAllowed.isEmpty() || "C".equals(normalizedAllowed)) {
            return false;
        }
        for (int i = 0; i < normalizedCard.length(); i++) {
            if (normalizedAllowed.indexOf(normalizedCard.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }

    static boolean matchesFormatLegality(Card card, String legalityKey) {
        if (legalityKey == null) {
            return true;
        }
        Map<String, String> legalities = card.getLegalities();
        // Fall back to allowing cards if legalities haven't been ingested yet
        if (legalities == null || legalities.isEmpty()) {
            return true;
        }
        String status = legalities.get(legalityKey);
        return "legal".equalsIgnoreCase(status) || "restricted".equalsIgnoreCase(status);
    }
}
