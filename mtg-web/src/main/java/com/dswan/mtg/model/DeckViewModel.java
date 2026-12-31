package com.dswan.mtg.model;

import com.dswan.mtg.domain.cards.*;
import com.dswan.mtg.domain.model.CardStateForm;
import com.dswan.mtg.domain.model.DeckStateForm;
import com.dswan.mtg.util.CardColorComparator;
import com.dswan.mtg.util.DeckProcessingUtil;
import lombok.Data;

import java.text.Normalizer;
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
    private String edhrecUrl;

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

        List<DeckZoneGroup> zones = format.zones.stream()
                .map(zone -> buildZoneGroup(zone, cardEntries.stream()
                        .filter(e -> DeckZone.fromString(e.getCard().getLocation()) == zone)
                        .toList()))
                .toList();

        DeckStateForm form = new DeckStateForm();
        form.setDeckId(deck.getId());
        form.setDeckName(deck.getName());
        form.setDeckFormat(deck.getType());
        form.setCards(cardEntries.stream().map(DeckViewModel::toCardStateForm).toList());

        DeckViewModel vm = createBaseViewModel(deck.getId(), deck.getName(), format, zones, form, List.of());
        vm.setPreviewCard(findPreviewCard(zones));
        vm.setDeckColors(resolveColorRestrictions(deck, format));
        vm.setEdhrecUrl(resolveEdhrecUrl(deck, format));
        return vm;
    }

    public static DeckViewModel fromRawDecklist(List<CardEntry> cardEntries, List<String> cardsNotFound) {
        Map<DeckZone, List<CardEntry>> byZone = cardEntries.stream()
                .collect(Collectors.groupingBy(e -> DeckZone.fromString(e.getCard().getLocation())));
        List<DeckZoneGroup> zoneGroups = byZone.entrySet().stream()
                .map(entry -> buildZoneGroup(entry.getKey(), entry.getValue()))
                .toList();

        DeckStateForm form = new DeckStateForm();
        form.setCards(cardEntries.stream().map(DeckViewModel::toCardStateForm).toList());

        return createBaseViewModel(null, "New Decklist", DeckFormat.DEFAULT, zoneGroups, form, cardsNotFound);
    }

    private static DeckZoneGroup buildZoneGroup(DeckZone zone, List<CardEntry> zoneEntries) {
        Map<String, List<CardEntry>> orderedCardGroups =
                DeckProcessingUtil.getOrderedCardGroups(zoneEntries, new LinkedHashMap<>());
        List<CardGroup> typeGroups = orderedCardGroups.entrySet().stream()
                .map(e -> new CardGroup(e.getKey(), e.getValue()))
                .toList();
        return new DeckZoneGroup(zone, typeGroups);
    }

    private static CardStateForm toCardStateForm(CardEntry entry) {
        Card card = entry.getCard();
        CardStateForm cardStateForm = new CardStateForm();
        cardStateForm.setCardId(card.getId());
        cardStateForm.setQuantity(entry.getQuantity());
        cardStateForm.setChecked(card.isChecked());
        cardStateForm.setCheckedQuantity(card.getCheckedQuantity());
        cardStateForm.setProxy(card.isProxy());
        cardStateForm.setFoil(card.isFoil());
        cardStateForm.setZone(card.getLocation());
        return cardStateForm;
    }

    private static DeckViewModel createBaseViewModel(String deckId,
                                                     String deckName,
                                                     DeckFormat format,
                                                     List<DeckZoneGroup> zones,
                                                     DeckStateForm form,
                                                     List<String> cardsNotFound) {
        DeckViewModel vm = new DeckViewModel();
        vm.setDeckId(deckId);
        vm.setDeckName(deckName);
        vm.setDeckFormat(format);
        vm.setZones(zones);
        vm.setTotalQuantity(zones.stream().mapToInt(DeckZoneGroup::getTotalQuantity).sum());
        vm.setTotalProxies(zones.stream().mapToInt(DeckZoneGroup::getTotalProxies).sum());
        vm.setDeckStateForm(form);
        vm.setDeckFormats(DeckFormats.FORMATS);
        vm.setCardsNotFound(cardsNotFound);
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

    static String resolveEdhrecUrl(Deck deck, DeckFormat format) {
        if (deck == null || format == null
                || !format.hasColorIdentityRestriction()
                || format.hasSignatureSpell
                || deck.getCards() == null) {
            return null;
        }
        List<String> commanderSlugs = deck.getCards().stream()
                .filter(c -> DeckZone.fromString(c.getLocation()) == DeckZone.COMMAND_ZONE)
                .map(Card::getName)
                .map(DeckViewModel::toEdhrecSlug)
                .filter(Objects::nonNull)
                .sorted()
                .toList();
        if (commanderSlugs.isEmpty()) {
            return null;
        }
        return "https://edhrec.com/commanders/" + String.join("-", commanderSlugs);
    }

    static String toEdhrecSlug(String cardName) {
        if (cardName == null || cardName.isBlank()) {
            return null;
        }
        String frontFace = cardName.split("\\s*//\\s*", 2)[0];
        String normalized = Normalizer.normalize(frontFace, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("['’‘\"“”]", "")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return normalized.isEmpty() ? null : normalized;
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
