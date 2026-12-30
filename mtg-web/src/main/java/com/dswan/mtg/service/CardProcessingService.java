package com.dswan.mtg.service;

import com.dswan.mtg.client.CardApiClient;
import com.dswan.mtg.domain.ParsedCardLine;
import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.domain.cards.CardEntry;
import com.dswan.mtg.domain.cards.Deck;
import com.dswan.mtg.domain.cards.DeckZone;
import com.dswan.mtg.domain.user.CollectionSortType;
import com.dswan.mtg.dto.CardSetDTO;
import com.dswan.mtg.dto.CmcGroupDTO;
import com.dswan.mtg.dto.ColorGroupDTO;
import com.dswan.mtg.dto.RarityGroupDTO;
import com.dswan.mtg.model.DeckViewModel;
import com.dswan.mtg.model.ZonePrefix;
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

    private final CardApiClient cardApiClient;

    public CardProcessingService(CardApiClient cardApiClient) {
        this.cardApiClient = cardApiClient;
    }

    /**
     * Fetch all printings for a given card name.
     */
    public List<Card> findAllPrintings(String normalizedName) {
        return cardApiClient.findAllPrintingsForName(normalizedName);
    }

    /**
     * Fetch all printings for a list of card names.
     */
    public List<Card> findAllPrintingsForNames(List<String> names) {
        return cardApiClient.findAllPrintingsForNames(names);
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
    // 3. Decklist export & builder
    // ------------------------------------------------------------
    private static final List<DeckZone> EXPORT_ZONE_ORDER = List.of(
            DeckZone.COMMAND_ZONE,
            DeckZone.MAINBOARD,
            DeckZone.SIDEBOARD,
            DeckZone.COMPANION_ZONE,
            DeckZone.MAYBE_ZONE
    );

    public record ParsedDecklistResult(List<Card> cards, List<String> cardsNotFound) {
    }

    public String exportDecklist(Deck deck) {
        return exportDecklist(deck, "bulk");
    }

    public String exportDecklist(Deck deck, String format) {
        if (deck == null || CollectionUtils.isEmpty(deck.getCards())) {
            return "";
        }
        String normalizedFormat = format == null ? "bulk" : format.trim().toLowerCase(Locale.ROOT);
        Map<DeckZone, List<Card>> byZone = deck.getCards().stream()
                .collect(Collectors.groupingBy(c -> DeckZone.fromNullableString(c.getLocation())));

        return switch (normalizedFormat) {
            case "plain" -> exportPlainText(byZone);
            case "moxfield" -> exportMoxfield(byZone);
            default -> exportBulkEdit(byZone);
        };
    }

    private String exportBulkEdit(Map<DeckZone, List<Card>> byZone) {
        List<String> sections = new ArrayList<>();
        for (DeckZone zone : EXPORT_ZONE_ORDER) {
            List<Card> zoneCards = byZone.get(zone);
            if (CollectionUtils.isEmpty(zoneCards)) {
                continue;
            }
            List<String> lines = new ArrayList<>();
            lines.add(formatZoneHeader(zone));
            zoneCards.stream()
                    .sorted(exportCardComparator())
                    .map(CardProcessingService::formatExportLine)
                    .forEach(lines::add);
            sections.add(String.join("\n", lines));
        }
        return String.join("\n\n", sections);
    }

    private String exportMoxfield(Map<DeckZone, List<Card>> byZone) {
        List<String> sections = new ArrayList<>();
        List<DeckZone> moxfieldOrder = List.of(
                DeckZone.MAINBOARD,
                DeckZone.COMMAND_ZONE,
                DeckZone.COMPANION_ZONE,
                DeckZone.SIDEBOARD,
                DeckZone.MAYBE_ZONE
        );
        for (DeckZone zone : moxfieldOrder) {
            List<Card> zoneCards = byZone.get(zone);
            if (CollectionUtils.isEmpty(zoneCards)) {
                continue;
            }
            List<String> lines = new ArrayList<>();
            if (zone != DeckZone.MAINBOARD) {
                String header = switch (zone) {
                    case COMMAND_ZONE -> "COMMANDER:";
                    case COMPANION_ZONE -> "COMPANION:";
                    case SIDEBOARD -> "SIDEBOARD:";
                    case MAYBE_ZONE -> "MAYBEBOARD:";
                    default -> formatZoneHeader(zone);
                };
                lines.add(header);
            }
            zoneCards.stream()
                    .sorted(exportCardComparator())
                    .map(CardProcessingService::formatExportLine)
                    .forEach(lines::add);
            sections.add(String.join("\n", lines));
        }
        return String.join("\n\n", sections);
    }

    private String exportPlainText(Map<DeckZone, List<Card>> byZone) {
        boolean includeHeaders = byZone.size() > 1 || (byZone.size() == 1 && !byZone.containsKey(DeckZone.MAINBOARD));
        List<String> sections = new ArrayList<>();
        for (DeckZone zone : EXPORT_ZONE_ORDER) {
            List<Card> zoneCards = byZone.get(zone);
            if (CollectionUtils.isEmpty(zoneCards)) {
                continue;
            }
            Map<String, Integer> combinedQty = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (Card card : zoneCards) {
                if (card.getName() == null || card.getName().isBlank()) {
                    continue;
                }
                int qty = card.getQuantity() == null ? 1 : card.getQuantity();
                combinedQty.merge(card.getName(), qty, Integer::sum);
            }
            List<String> lines = new ArrayList<>();
            if (includeHeaders) {
                lines.add(formatZoneHeader(zone));
            }
            combinedQty.forEach((name, qty) -> lines.add(qty + " " + name));
            sections.add(String.join("\n", lines));
        }
        return String.join("\n\n", sections);
    }

    private static Comparator<Card> exportCardComparator() {
        return Comparator
                .comparing(Card::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(Card::getSet, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(Card::getCollectorNumber, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
    }

    private static String formatZoneHeader(DeckZone zone) {
        return switch (zone) {
            case COMMAND_ZONE -> "Commander:";
            case MAINBOARD -> "Mainboard:";
            case SIDEBOARD -> "Sideboard:";
            case COMPANION_ZONE -> "Companion:";
            case MAYBE_ZONE -> "Maybeboard:";
        };
    }

    private static String formatExportLine(Card card) {
        StringBuilder sb = new StringBuilder();
        int qty = card.getQuantity() == null ? 1 : card.getQuantity();
        sb.append(qty).append(' ').append(card.getName());
        if (card.getSet() != null && !card.getSet().isBlank()) {
            sb.append(" (").append(card.getSet().toUpperCase(Locale.ROOT)).append(')');
            if (card.getCollectorNumber() != null && !card.getCollectorNumber().isBlank()) {
                sb.append(' ').append(card.getCollectorNumber());
            }
        }
        return sb.toString();
    }

    public ParsedDecklistResult resolveDecklistCards(String rawInput) {
        List<ParsedCardLine> parsed = parseLines(rawInput == null ? "" : rawInput);
        Map<String, Card> mergedByCardAndZone = new LinkedHashMap<>();
        List<String> cardsNotFound = new ArrayList<>();

        for (ParsedCardLine line : parsed) {
            String normalized = CardNameNormalizer.normalizeCardName(line.name());
            List<Card> matches = findAllPrintings(normalized);
            if (matches.isEmpty()) {
                log.warn("Failed to find card: {}, normalized: {}", line.name(), normalized);
                cardsNotFound.add(line.rawInput().trim());
                continue;
            }
            List<Card> filtered = matches.stream()
                    .filter(c -> !SET_TYPE_FILTER.contains(c.getSetType()))
                    .toList();
            if (filtered.isEmpty()) {
                cardsNotFound.add(line.rawInput().trim());
                continue;
            }
            Card chosen = chooseBestPrinting(filtered, line);
            if (chosen == null) {
                log.warn("Failed to find card with name: {} with Set: {} and Collector Number: {}",
                        line.name(), line.set(), line.collectorNumber());
                cardsNotFound.add(line.rawInput().trim());
                continue;
            }
            String zone = line.zone().name().toLowerCase(Locale.ROOT);
            String key = chosen.getId() + "|" + zone;
            Card existing = mergedByCardAndZone.get(key);
            if (existing != null) {
                existing.setQuantity(existing.getQuantity() + line.quantity());
            } else {
                chosen.setQuantity(line.quantity());
                chosen.setLocation(zone);
                mergedByCardAndZone.put(key, chosen);
            }
        }
        return new ParsedDecklistResult(new ArrayList<>(mergedByCardAndZone.values()), cardsNotFound);
    }

    public DeckViewModel buildDecklist(String rawInput) {
        ParsedDecklistResult resolved = resolveDecklistCards(rawInput);
        AtomicInteger idx = new AtomicInteger();
        List<CardEntry> entries = resolved.cards().stream()
                .map(card -> new CardEntry(idx.getAndIncrement(), card.getQuantity(), card))
                .toList();

        Comparator<CardEntry> byType = Comparator.comparingInt(entry -> {
            var type = entry.getCard().getCardTypes().getCardType().getLast();
            int index = TYPE_ORDER.indexOf(type);
            return index >= 0 ? index : TYPE_ORDER.size();
        });

        return DeckViewModel.fromRawDecklist(entries.stream()
                .sorted(byType.thenComparing(e -> e.getCard().getDisplayName(), String.CASE_INSENSITIVE_ORDER))
                .toList(), resolved.cardsNotFound());
    }

    static Card chooseBestPrinting(List<Card> candidates, ParsedCardLine line) {
        List<Card> remaining = candidates;

        if (line.set().isPresent()) {
            remaining = remaining.stream()
                    .filter(c -> c.getSet().equalsIgnoreCase(line.set().get()))
                    .toList();
        }

        if (line.collectorNumber().isPresent() && !remaining.isEmpty()) {
            List<Card> byCollector = remaining.stream()
                    .filter(c -> Objects.equals(c.getCollectorNumber(), line.collectorNumber().get()))
                    .toList();
            // Moxfield numbers The List (PLIST/plst) sequentially while Scryfall uses "SET-NUM"
            if (!byCollector.isEmpty() || !"plst".equalsIgnoreCase(line.set().orElse(""))) {
                remaining = byCollector;
            }
        }

        if (CollectionUtils.size(remaining) > 1) {
            remaining = remaining.stream()
                    .filter(c -> "en".equals(c.getLang()))
                    .toList();
        }

        return remaining.isEmpty() ? null : remaining.getFirst();
    }
}