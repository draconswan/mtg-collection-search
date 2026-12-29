package com.dswan.mtg.model;

import com.dswan.mtg.domain.cards.*;
import com.dswan.mtg.domain.model.CardStateForm;
import com.dswan.mtg.domain.model.DeckStateForm;
import com.dswan.mtg.util.CardColorComparator;
import com.dswan.mtg.util.DeckProcessingUtil;
import lombok.Data;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Data
public class DeckViewModel {
    private String deckId;
    private String deckName;
    private DeckFormat deckFormat;
    private List<DeckZoneGroup> zones;
    private String previewCard;

    private int totalQuantity;
    private int totalProxies;

    private DeckStateForm deckStateForm;

    private Map<String, List<String>> deckFormats;
    private List<String> cardsNotFound;
    private List<String> deckColors = List.of();

    public String getDeckColorsCode() {
        if (deckColors == null || deckColors.isEmpty()) {
            return "";
        }
        return String.join("", deckColors);
    }

    public String getColorRestrictedFormatsCode() {
        return String.join(",", DeckFormat.getColorRestrictedFormatKeys());
    }

    public static DeckViewModel buildDeckViewModel(Deck deck) {
        DeckFormat format = DeckFormat.fromString(deck.getDeckType());

        AtomicInteger idx = new AtomicInteger();
        List<CardEntry> cardEntries = deck.getCards().stream()
                .map(card -> new CardEntry(idx.getAndIncrement(), card.getQuantity(), card))
                .toList();

        List<DeckZoneGroup> zones = new ArrayList<>();
        for (DeckZone zone : format.zones) {
            List<CardEntry> zoneEntries = cardEntries.stream()
                    .filter(e -> DeckZone.fromString(e.getCard().getLocation()) == zone)
                    .toList();

            Map<String, Integer> typeQuantities = new LinkedHashMap<>();
            Map<String, List<CardEntry>> orderedCardGroups =
                    DeckProcessingUtil.getOrderedCardGroups(zoneEntries, typeQuantities);

            DeckZoneGroup zoneGroup = new DeckZoneGroup();
            zoneGroup.setZone(zone);

            List<CardGroup> typeGroups = orderedCardGroups.entrySet().stream()
                    .map(e -> new CardGroup(e.getKey(), e.getValue()))
                    .toList();

            zoneGroup.setGroups(typeGroups);
            zones.add(zoneGroup);
        }

        DeckStateForm form = new DeckStateForm();
        form.setDeckId(deck.getId());
        form.setDeckName(deck.getName());
        form.setDeckFormat(deck.getType());
        form.setCards(deck.getCards().stream()
                .map(card -> {
                    CardStateForm cardStateForm = new CardStateForm();
                    cardStateForm.setCardId(card.getId());
                    cardStateForm.setQuantity(card.getQuantity());
                    cardStateForm.setChecked(card.isChecked());
                    cardStateForm.setCheckedQuantity(card.getCheckedQuantity());
                    cardStateForm.setZone(card.getLocation());
                    return cardStateForm;
                })
                .toList());
        DeckViewModel vm = new DeckViewModel();
        vm.setDeckId(deck.getId());
        vm.setDeckName(deck.getName());
        vm.setDeckFormat(format);
        vm.setZones(zones);
        vm.setPreviewCard(findPreviewCard(zones));
        vm.setTotalQuantity(zones.stream().mapToInt(DeckZoneGroup::getTotalQuantity).sum());
        vm.setTotalProxies(zones.stream().mapToInt(DeckZoneGroup::getTotalProxies).sum());
        vm.setDeckStateForm(form);
        vm.setDeckFormats(DeckFormats.FORMATS);
        vm.setCardsNotFound(List.of());
        vm.setDeckColors(resolveColorRestrictions(deck, format));
        return vm;
    }

    private static List<String> resolveColorRestrictions(Deck deck, DeckFormat format) {
        if (format.minCommandZoneSize > 0 && deck.getCards() != null) {
            List<Card> commanders = deck.getCards().stream()
                    .filter(c -> DeckZone.fromString(c.getLocation()) == DeckZone.COMMAND_ZONE)
                    .toList();
            if (!commanders.isEmpty()) {
                List<String> raw = commanders.stream()
                        .flatMap(c -> {
                            List<String> ci = c.getColorIdentity();
                            return (ci == null || ci.isEmpty()) ? Stream.of("C") : ci.stream();
                        })
                        .distinct()
                        .toList();
                List<String> filtered = raw.size() > 1
                        ? raw.stream().filter(c -> !"C".equals(c)).toList()
                        : raw;
                return filtered.stream()
                        .sorted(new CardColorComparator())
                        .toList();
            }
        }
        List<String> colors = deck.getDeckColors();
        return colors == null ? List.of() : colors;
    }

    public static DeckViewModel fromRawDecklist(List<CardEntry> cardEntries, List<String> cardsNotFound) {
        Map<DeckZone, List<CardEntry>> byZone = cardEntries.stream().collect(Collectors.groupingBy(e -> DeckZone.fromString(e.getCard().getLocation())));
        List<DeckZoneGroup> zoneGroups = new ArrayList<>();
        for (var zoneEntry : byZone.entrySet()) {
            DeckZone zone = zoneEntry.getKey();
            List<CardEntry> zoneEntries = zoneEntry.getValue();
            Map<String, Integer> typeQuantities = new LinkedHashMap<>();
            Map<String, List<CardEntry>> orderedCardGroups = DeckProcessingUtil.getOrderedCardGroups(zoneEntries, typeQuantities);
            List<CardGroup> typeGroups = orderedCardGroups.entrySet().stream()
                    .map(e -> new CardGroup(e.getKey(), e.getValue()))
                    .toList();
            zoneGroups.add(new DeckZoneGroup(zone, typeGroups));
        }
        DeckStateForm form = new DeckStateForm();
        form.setCards(cardEntries.stream()
                .map(entry -> {
                    CardStateForm cardStateForm = new CardStateForm();
                    cardStateForm.setCardId(entry.getCard().getId());
                    cardStateForm.setQuantity(entry.getQuantity());
                    cardStateForm.setChecked(entry.getCard().isChecked());
                    cardStateForm.setCheckedQuantity(entry.getCard().getCheckedQuantity());
                    cardStateForm.setProxy(entry.getCard().isProxy());
                    cardStateForm.setZone(entry.getCard().getLocation());
                    return cardStateForm;
                })
                .toList());
        DeckViewModel vm = new DeckViewModel();
        vm.setDeckId(null); // no deck yet
        vm.setDeckName("New Decklist");
        vm.setDeckFormat(DeckFormat.DEFAULT);
        vm.setZones(zoneGroups);
        vm.setTotalQuantity(zoneGroups.stream().mapToInt(DeckZoneGroup::getTotalQuantity).sum());
        vm.setTotalProxies(zoneGroups.stream().mapToInt(DeckZoneGroup::getTotalProxies).sum());
        vm.setDeckStateForm(form);
        vm.setCardsNotFound(cardsNotFound);
        vm.setDeckFormats(DeckFormats.FORMATS);
        return vm;
    }

    private static String findPreviewCard(List<DeckZoneGroup> zones) {
        return Optional.ofNullable(zones)
                .stream()
                .flatMap(List::stream)
                .findFirst()
                .flatMap(zone -> zone.getGroups().stream().findFirst())
                .flatMap(group -> group.getEntries().stream().findFirst())
                .map(CardEntry::getCard)
                .map(Card::getImageUris)
                .map(Images::getNormal)
                .orElse(null);
    }
}