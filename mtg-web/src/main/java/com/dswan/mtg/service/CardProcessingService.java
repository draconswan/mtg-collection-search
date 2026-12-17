package com.dswan.mtg.service;

import com.dswan.mtg.domain.ParsedCardLine;
import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.domain.cards.CardEntry;
import com.dswan.mtg.domain.cards.DeckZone;
import com.dswan.mtg.domain.entity.CardEntity;
import com.dswan.mtg.domain.mapper.CardMapper;
import com.dswan.mtg.domain.user.CollectionSortType;
import com.dswan.mtg.dto.CardSetDTO;
import com.dswan.mtg.dto.CmcGroupDTO;
import com.dswan.mtg.dto.ColorGroupDTO;
import com.dswan.mtg.dto.RarityGroupDTO;
import com.dswan.mtg.model.DeckViewModel;
import com.dswan.mtg.model.ZonePrefix;
import com.dswan.mtg.repository.CardRepository;
import com.dswan.mtg.util.CardColorComparator;
import com.dswan.mtg.util.CardNameNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static com.dswan.mtg.util.CardProcessingUtil.*;
import static com.dswan.mtg.util.DeckProcessingUtil.TYPE_ORDER;

@Service
@Slf4j
public class CardProcessingService {

    public static final List<String> SET_TYPE_FILTER = List.of("memorabilia");

    private final CardRepository cardRepository;

    public CardProcessingService(CardRepository cardRepository) {
        this.cardRepository = cardRepository;
    }

    /**
     * Fetch all printings for a given card name.
     */
    public List<Card> findAllPrintings(String normalizedName) {
        List<CardEntity> allPrintingsForCardName = cardRepository.findAllPrintingsForCardName(normalizedName);
        return allPrintingsForCardName.stream().map(CardMapper::toDomain).toList();
    }

    /**
     * Fetch all printings for a list of card names.
     */
    public List<Card> findAllPrintingsForNames(List<String> names) {
        return names.stream()
                .map(cardRepository::findAllPrintingsForCardName)
                .flatMap(List::stream)
                .map(CardMapper::toDomain)
                .toList();
    }

    public List<ParsedCardLine> parseLines(String rawInput) {
        List<ParsedCardLine> result = new ArrayList<>();
        DeckZone currentZone = DeckZone.MAINBOARD;

        for (String rawLine : rawInput.split("\n")) {
            String line = rawLine.trim();

            if (line.isEmpty() || isComment(line)) {
                continue;
            }

            Optional<DeckZone> headerZone = parseZoneHeader(line);
            if (headerZone.isPresent()) {
                currentZone = headerZone.get();
                continue;
            }

            DeckZone zoneForLine = currentZone;

            ZonePrefix zonePrefix = parseZonePrefix(line);
            if (zonePrefix != null) {
                zoneForLine = zonePrefix.zone();
                line = zonePrefix.remainingText();
            }

            int quantity = extractQuantity(line);
            Optional<String> set = extractSet(line);
            Optional<String> collector = extractCollectorNumber(line);
            String cleaned = cleanName(line);

            if (!cleaned.isEmpty()) {
                result.add(new ParsedCardLine(quantity, cleaned, zoneForLine, set, collector, rawLine));
            }
        }
        return result;
    }

    private static boolean isComment(String line) {
        return line.startsWith("//") || line.startsWith("#");
    }

    private static Optional<DeckZone> parseZoneHeader(String line) {
        String normalized = line.trim()
                .replaceFirst(":$", "")
                .toLowerCase(Locale.ROOT);

        return switch (normalized) {
            case "mainboard", "mb" -> Optional.of(DeckZone.MAINBOARD);

            case "sideboard", "sb" -> Optional.of(DeckZone.SIDEBOARD);

            case "commander", "commander zone", "cmd" -> Optional.of(DeckZone.COMMAND_ZONE);

            case "companion" -> Optional.of(DeckZone.COMPANION_ZONE);

            case "maybeboard", "maybe" -> Optional.of(DeckZone.MAYBE_ZONE);

            default -> Optional.empty();
        };
    }

    private static ZonePrefix parseZonePrefix(String line) {
        int colon = line.indexOf(':');

        if (colon <= 0) {
            return null;
        }

        String prefix = line.substring(0, colon)
                .trim()
                .toLowerCase(Locale.ROOT);

        DeckZone zone = switch (prefix) {
            case "mb" -> DeckZone.MAINBOARD;
            case "sb" -> DeckZone.SIDEBOARD;
            case "cmd" -> DeckZone.COMMAND_ZONE;
            case "comp" -> DeckZone.COMPANION_ZONE;
            case "maybe" -> DeckZone.MAYBE_ZONE;
            default -> null;
        };

        if (zone == null) {
            return null;
        }

        return new ZonePrefix(
                zone,
                line.substring(colon + 1).trim()
        );
    }

    // ------------------------------------------------------------
    // 2. Checklist builder (names only)
    // ------------------------------------------------------------
    public List<String> extractNamesOnly(String rawInput) {
        return parseLines(rawInput).stream()
                .map(ParsedCardLine::name)
                .toList();
    }

    public Object buildChecklist(List<Card> allCards,
                                 List<String> selectedGameTypes,
                                 CollectionSortType sortType) {

        return switch (sortType) {
            case SET -> buildChecklistBySet(allCards, selectedGameTypes);
            case COLOR_RARITY_CMC -> buildChecklistByColorRarityCmc(allCards);
        };
    }

    public List<CardSetDTO> buildChecklistBySet(List<Card> allCards, List<String> selectedGameTypes) {
        return allCards.stream()
                .collect(Collectors.groupingBy(Card::getSet))
                .entrySet().stream()
                .map(entry -> {
                    List<Card> cardsInSet = entry.getValue();
                    List<Card> sortedCards = cardsInSet.stream()
                            .sorted(Comparator.comparing(Card::getColor, Comparator.nullsLast(new CardColorComparator()))
                                    .thenComparing(Card::getName, String.CASE_INSENSITIVE_ORDER)
                                    .thenComparing(Card::getCollectorNumber))
                            .toList();
                    Card sample = sortedCards.getFirst();
                    List<String> games = Optional.ofNullable(sample.getGamesList())
                            .map(s -> Arrays.asList(s.split(",")))
                            .orElse(List.of());
                    return new CardSetDTO(
                            entry.getKey(),
                            sample.getSetName(),
                            sample.getSetType(),
                            LocalDate.parse(sample.getReleasedAt()),
                            sortedCards,
                            games
                    );
                })
                .sorted(Comparator.comparing(CardSetDTO::getSetDate).reversed())
                .filter(dto -> !SET_TYPE_FILTER.contains(dto.getSetType()))
                .filter(dto -> dto.getGameTypes().stream()
                        .map(String::toLowerCase)
                        .anyMatch(selectedGameTypes::contains))
                .toList();
    }

    private List<ColorGroupDTO> buildChecklistByColorRarityCmc(List<Card> allCards) {
        Map<String, Map<String, Map<Integer, List<Card>>>> grouped =
                allCards.stream().collect(
                        Collectors.groupingBy(
                                card -> {
                                    String colors = card.getColor();
                                    if (colors == null || colors.isBlank()) {
                                        return "Colorless";
                                    }
                                    if (colors.length() == 1) {
                                        return switch (colors) {
                                            case "W" -> "White";
                                            case "U" -> "Blue";
                                            case "B" -> "Black";
                                            case "R" -> "Red";
                                            case "G" -> "Green";
                                            default -> "Colorless";
                                        };
                                    }
                                    return "Multi";
                                },
                                Collectors.groupingBy(
                                        Card::getRarity,
                                        Collectors.groupingBy(
                                                card -> calculateCMC(card.getManaCost()),
                                                Collectors.toList()
                                        )
                                )
                        )
                );

        return grouped.entrySet().stream()
                .map(colorEntry -> {
                    List<RarityGroupDTO> rarityGroups =
                            colorEntry.getValue().entrySet().stream()
                                    .map(rarityEntry -> {
                                        List<CmcGroupDTO> cmcGroups =
                                                rarityEntry.getValue().entrySet().stream()
                                                        .map(cmcEntry ->
                                                                new CmcGroupDTO(cmcEntry.getKey(), cmcEntry.getValue()))
                                                        .sorted(Comparator.comparingInt(CmcGroupDTO::getCmc))
                                                        .toList();

                                        return new RarityGroupDTO(rarityEntry.getKey(), cmcGroups);
                                    })
                                    .sorted(Comparator.comparing(RarityGroupDTO::getRarity))
                                    .toList();

                    return new ColorGroupDTO(colorEntry.getKey(), rarityGroups);
                })
                .sorted(Comparator.comparing(ColorGroupDTO::getColor, new CardColorComparator()))
                .toList();
    }


    // ------------------------------------------------------------
    // 3. Decklist builder
    // ------------------------------------------------------------
    public DeckViewModel buildDecklist(String rawInput) {
        List<ParsedCardLine> parsed = parseLines(rawInput);
        List<CardEntry> entries = new ArrayList<>();
        List<String> cardsNotFound = new ArrayList<>();
        AtomicInteger idx = new AtomicInteger();
        for (ParsedCardLine line : parsed) {
            String normalized = CardNameNormalizer.normalizeCardName(line.name());
            List<Card> matches = findAllPrintings(normalized);
            if (matches.isEmpty()) {
                log.warn("Failed to find card: {}, normalized: {}", line.name(), normalized);
                cardsNotFound.add(line.rawInput());
                continue;
            }
            List<Card> filtered = matches.stream()
                    .filter(c -> !SET_TYPE_FILTER.contains(c.getSetType()))
                    .toList();
            if (filtered.isEmpty()) {
                continue;
            }
            Card chosen = chooseBestPrinting(filtered, line);
            if (chosen != null) {
                CardEntry entry = new CardEntry(idx.getAndIncrement(), line.quantity(), chosen);
                entry.getCard().setLocation(line.zone().name().toLowerCase());
                entries.add(entry);
            } else {
                log.warn("Failed to find card with name: {} with Set: {} and Collector Number: {}", line.name(), line.set(), line.collectorNumber());
                cardsNotFound.add(line.rawInput());
            }
        }

        Comparator<CardEntry> byType = Comparator.comparingInt(entry -> {
            var type = entry.getCard().getCardTypes().getCardType().getLast();
            int index = TYPE_ORDER.indexOf(type);
            return index >= 0 ? index : TYPE_ORDER.size();
        });

        return DeckViewModel.fromRawDecklist(entries.stream()
                .sorted(byType.thenComparing(e -> e.getCard().getDisplayName(), String.CASE_INSENSITIVE_ORDER))
                .toList(), cardsNotFound);
    }

    static Card chooseBestPrinting(List<Card> candidates, ParsedCardLine line) {
        List<Card> remaining = candidates;

        if (line.set().isPresent()) {
            remaining = remaining.stream()
                    .filter(c -> c.getSet().equalsIgnoreCase(line.set().get()))
                    .toList();
        }

        if (line.collectorNumber().isPresent()) {
            remaining = remaining.stream()
                    .filter(c -> Objects.equals(c.getCollectorNumber(), line.collectorNumber().get()))
                    .toList();
        }

        if (CollectionUtils.size(remaining) > 1) {
            remaining = remaining.stream()
                    .filter(c -> c.getLang().equals("en"))
                    .toList();
        }

        return remaining.isEmpty() ? null : remaining.getFirst();
    }
}