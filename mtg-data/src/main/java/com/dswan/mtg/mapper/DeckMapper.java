package com.dswan.mtg.mapper;

import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.domain.cards.Deck;
import com.dswan.mtg.domain.cards.DeckZone;
import com.dswan.mtg.entity.DeckCardEntity;
import com.dswan.mtg.entity.DeckCardId;
import com.dswan.mtg.entity.DeckEntity;
import com.dswan.mtg.util.CardColorComparator;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class DeckMapper {
    private static final ZoneId UTC = ZoneId.of("UTC");

    public static Deck toDomain(DeckEntity entity) {
        if (entity == null) {
            return null;
        }
        Deck deck = new Deck();
        deck.setId(entity.getId().toString());
        deck.setName(entity.getDeckName());
        deck.setType(entity.getDeckType());
        deck.setCreatedAt(entity.getCreatedAt() != null
                ? entity.getCreatedAt().atZoneSameInstant(UTC)
                : null);
        deck.setLastUpdated(entity.getLastUpdated() != null
                ? entity.getLastUpdated().atZoneSameInstant(UTC)
                : null);
        if (entity.getCards() != null && !entity.getCards().isEmpty()) {
            List<Card> domainCards = entity.getCards().stream()
                    .map(dc -> {
                        Card card = CardMapper.toDomain(dc.getCard());
                        int qty = dc.getQuantity() == null ? 0 : dc.getQuantity();
                        int checkedQty = dc.getCheckedQuantity() == null
                                ? (Boolean.TRUE.equals(dc.getChecked()) ? qty : 0)
                                : Math.max(0, Math.min(dc.getCheckedQuantity(), qty));
                        card.setQuantity(qty);
                        card.setChecked(Boolean.TRUE.equals(dc.getChecked()) || (qty > 0 && checkedQty >= qty));
                        card.setCheckedQuantity(checkedQty);
                        card.setProxy(dc.getProxy());
                        card.setFoil(Boolean.TRUE.equals(dc.getFoil()));
                        card.setLocation(dc.getId().getLocation());
                        return card;
                    })
                    .collect(Collectors.toList());
            deck.setCards(domainCards);
        } else {
            deck.setCards(new ArrayList<>());
        }
        return deck;
    }

    public static DeckEntity toNewEntity(Deck domain) {
        DeckEntity entity = new DeckEntity();
        entity.setDeckName(domain.getName());
        entity.setDeckType(domain.getType());
        entity.setCreatedAt(domain.getCreatedAt() != null
                ? domain.getCreatedAt().toOffsetDateTime()
                : null);
        entity.setLastUpdated(domain.getLastUpdated() != null
                ? domain.getLastUpdated().toOffsetDateTime()
                : null);
        entity.setColors(domain.getDeckColors().stream().sorted(new CardColorComparator()).collect(Collectors.joining()));
        return entity;
    }

    public static void updateEntity(DeckEntity entity, Deck domain) {
        entity.setDeckName(domain.getName());
        entity.setDeckType(domain.getType());
        entity.setLastUpdated(domain.getLastUpdated() != null
                ? domain.getLastUpdated().toOffsetDateTime()
                : null);
        entity.setColors(domain.getDeckColors().stream().sorted(new CardColorComparator()).collect(Collectors.joining()));
    }

    public static void syncCards(DeckEntity entity, Deck domain) {
        // Combine duplicate entries within the same zone
        Map<String, Card> normalized = domain.getCards().stream()
                .collect(Collectors.toMap(
                        c -> cardZoneKey(c.getId(), c.getLocation()),
                        c -> {
                            Card copy = new Card();
                            copy.setId(c.getId());
                            copy.setQuantity(c.getQuantity());
                            copy.setChecked(c.isChecked());
                            copy.setCheckedQuantity(resolveCheckedQuantity(c));
                            copy.setProxy(c.isProxy());
                            copy.setFoil(c.isFoil());
                            copy.setLocation(normalizeZone(c.getLocation()));
                            return copy;
                        },
                        (a, b) -> {
                            a.setQuantity(a.getQuantity() + b.getQuantity());
                            int combinedChecked = resolveCheckedQuantity(a) + resolveCheckedQuantity(b);
                            a.setCheckedQuantity(Math.min(combinedChecked, a.getQuantity()));
                            a.setChecked(a.getQuantity() > 0 && a.getCheckedQuantity() >= a.getQuantity());
                            a.setFoil(a.isFoil() || b.isFoil());
                            return a;
                        }
                ));
        // Remove cards not in incoming deck (matched by cardId + zone)
        entity.getCards().removeIf(existing ->
                !normalized.containsKey(cardZoneKey(
                        existing.getCard().getId().toString(),
                        existing.getId().getLocation()))
        );
        // Add or update incoming cards
        for (Card card : normalized.values()) {
            UUID cardId = UUID.fromString(card.getId());
            String location = normalizeZone(card.getLocation());
            entity.getCards().stream()
                    .filter(e -> e.getCard().getId().equals(cardId)
                            && normalizeZone(e.getId().getLocation()).equals(location))
                    .findFirst()
                    .ifPresentOrElse(
                            e -> {
                                int checkedQty = Math.max(0, Math.min(resolveCheckedQuantity(card), card.getQuantity()));
                                e.setQuantity(card.getQuantity());
                                e.setCheckedQuantity(checkedQty);
                                e.setChecked(card.getQuantity() > 0 && checkedQty >= card.getQuantity());
                                e.setProxy(card.isProxy());
                                e.setFoil(card.isFoil());
                            },
                            () -> {
                                DeckCardEntity newCard = new DeckCardEntity();
                                newCard.setDeckEntity(entity);
                                newCard.setCard(CardMapper.toEntity(card));

                                DeckCardId id = new DeckCardId();
                                id.setDeckId(entity.getId());
                                id.setCardId(cardId);
                                id.setLocation(location);
                                newCard.setId(id);

                                int checkedQty = Math.max(0, Math.min(resolveCheckedQuantity(card), card.getQuantity()));
                                newCard.setQuantity(card.getQuantity());
                                newCard.setCheckedQuantity(checkedQty);
                                newCard.setChecked(card.getQuantity() > 0 && checkedQty >= card.getQuantity());
                                newCard.setProxy(card.isProxy());
                                newCard.setFoil(card.isFoil());

                                entity.getCards().add(newCard);
                            }
                    );
        }
    }

    private static int resolveCheckedQuantity(Card card) {
        if (card.getCheckedQuantity() != null && card.getCheckedQuantity() > 0) {
            return card.getCheckedQuantity();
        }
        return card.isChecked() ? (card.getQuantity() == null ? 0 : card.getQuantity()) : 0;
    }

    private static String normalizeZone(String location) {
        return DeckZone.fromNullableString(location).name().toLowerCase();
    }

    private static String cardZoneKey(String cardId, String location) {
        return cardId + "|" + normalizeZone(location);
    }
}