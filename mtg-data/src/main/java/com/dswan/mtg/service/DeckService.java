package com.dswan.mtg.service;

import com.dswan.mtg.domain.cards.Deck;
import com.dswan.mtg.domain.cards.DeckZone;
import com.dswan.mtg.entity.*;
import com.dswan.mtg.domain.entity.UserLandGroupReportDto;
import com.dswan.mtg.domain.entity.UserProxyReportDto;
import com.dswan.mtg.mapper.DeckMapper;
import com.dswan.mtg.dto.DeckSummaryView;
import com.dswan.mtg.dto.DeckZoneSummaryProjection;
import com.dswan.mtg.repository.*;
import com.dswan.mtg.repository.collection.UserCardCollectionRepository;
import com.dswan.mtg.repository.collection.UserCardDeckAssignmentRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.dswan.mtg.repository.CardRepository.CARD_WITH_ID_NOT_FOUND;
import static com.dswan.mtg.repository.DeckRepository.DECK_WITH_ID_NOT_FOUND;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeckService {
    private final CardRepository cardRepository;
    private final DeckRepository deckRepository;
    private final DeckCardRepository deckCardRepository;
    private final UserRepository userRepository;
    private final CardReportRepository cardReportRepository;
    private final UserCardCollectionRepository userCardCollectionRepository;
    private final UserCardDeckAssignmentRepository userCardDeckAssignmentRepository;

    @Transactional
    public Deck saveDeck(Deck deck) {
        DeckEntity entity;
        if (deck.getId() == null) {
            entity = DeckMapper.toNewEntity(deck);
            entity.setUserEntity(currentUser());
            entity = deckRepository.save(entity);
        } else {
            entity = deckRepository.findById(UUID.fromString(deck.getId()))
                    .orElseThrow(() -> new RuntimeException("Deck not found"));
            DeckMapper.updateEntity(entity, deck);
        }
        // Sync cards safely
        DeckMapper.syncCards(entity, deck);
        deckRepository.save(entity);
        // Sync checked cards with user collection
        syncDeckAssignments(entity);
        return DeckMapper.toDomain(entity);
    }

    private void syncDeckAssignments(DeckEntity deck) {
        Map<UUID, Integer> requiredQuantities = new HashMap<>();
        Map<UUID, UserCardCollectionEntity> collections = new HashMap<>();
        for (DeckCardEntity dc : deck.getCards()) {
            if (!Boolean.TRUE.equals(dc.getChecked()) || Boolean.TRUE.equals(dc.getProxy())) {
                continue;
            }
            UserCardCollectionEntity collection = getOrCreateCollection(deck.getUserEntity(), dc.getCard());
            requiredQuantities.merge(collection.getId(), dc.getQuantity(), Integer::sum);
            collections.put(collection.getId(), collection);
        }

        Map<UUID, UserCardDeckAssignmentEntity> existing = userCardDeckAssignmentRepository.findByDeckId(deck.getId())
                .stream()
                .collect(Collectors.toMap(
                        UserCardDeckAssignmentEntity::getUserCollectionId,
                        Function.identity()
                ));

        for (var entry : requiredQuantities.entrySet()) {
            UUID collectionId = entry.getKey();
            int requiredQuantity = entry.getValue();
            UserCardCollectionEntity collection = collections.get(collectionId);
            if (collection.getQuantity() < requiredQuantity) {
                collection.setQuantity(requiredQuantity);
                userCardCollectionRepository.save(collection);
            }
            UserCardDeckAssignmentEntity assignment = existing.remove(collectionId);
            if (assignment == null) {
                assignment = new UserCardDeckAssignmentEntity();
                assignment.setUserCollectionId(collectionId);
                assignment.setDeckId(deck.getId());
            }
            assignment.setAssignedQuantity(requiredQuantity);
            userCardDeckAssignmentRepository.save(assignment);
        }
        // Remove assignments no longer represented by checked, non-proxy cards.
        userCardDeckAssignmentRepository.deleteAll(existing.values());
    }

    private UserEntity currentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found: " + username));
    }

    public boolean deckExists(UUID deckId) {
        return deckRepository.existsById(deckId);
    }

    public boolean isDeckOwnedByUser(UUID deckId, Long userId) {
        if (deckId == null || userId == null) {
            return false;
        }
        return deckRepository.existsByIdAndUserEntityId(deckId, userId);
    }

    @Transactional
    public Deck getDeck(String deckId) {
        Optional<DeckEntity> entity = deckRepository.findById(UUID.fromString(deckId));
        if (entity.isEmpty()) {
            log.warn("Deck with id {} not found", deckId);
            return null;
        }
        return DeckMapper.toDomain(entity.get());
    }

    @Transactional
    public List<DeckSummaryView> getDecksSummaryForUser(Long userId) {
        List<DeckZoneSummaryProjection> rows = deckRepository.findDeckSummaries(userId);
        Map<UUID, List<DeckZoneSummaryProjection>> grouped = rows.stream()
                .collect(Collectors.groupingBy(
                        DeckZoneSummaryProjection::getDeckId,
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        List<DeckSummaryView> result = new ArrayList<>();
        for (var entry : grouped.entrySet()) {
            UUID id = entry.getKey();
            List<DeckZoneSummaryProjection> deckRows = entry.getValue();
            DeckZoneSummaryProjection first = deckRows.getFirst();
            Map<DeckZone, Long> zoneCounts = new EnumMap<>(DeckZone.class);
            long checked = 0;
            long proxies = 0;
            for (DeckZoneSummaryProjection row : deckRows) {
                if (row.getLocation() != null) {
                    DeckZone zone = DeckZone.fromString(row.getLocation());
                    zoneCounts.merge(zone, row.getQuantity(), Long::sum);
                }
                checked += row.getCheckedQuantity();
                proxies += row.getProxyQuantity();
            }
            DeckSummaryView view = new DeckSummaryView(
                    id,
                    first.getDeckName(),
                    first.getDeckType(),
                    zoneCounts,
                    checked,
                    proxies,
                    first.getColors(),
                    null
            );
            result.add(view);
        }
        return result;
    }

    @Transactional
    public List<Deck> getDecksForUser(Long userId) {
        List<DeckEntity> entities = deckRepository.findByUserEntityId(userId);
        List<Deck> decks = new ArrayList<>();
        for (DeckEntity entity : entities) {
            decks.add(DeckMapper.toDomain(entity));
        }
        return decks;
    }

    @Transactional
    public void deleteDeck(String id) {
        if (!deckRepository.existsById(UUID.fromString(id))) {
            log.warn(String.format(DECK_WITH_ID_NOT_FOUND, id));
            return;
        }
        var deckUUID = UUID.fromString(id);
        var deck = deckRepository.findById(deckUUID).orElse(null);
        if (deck != null) {
            for (DeckCardEntity dc : deck.getCards()) {
                if (Boolean.TRUE.equals(dc.getChecked()) && !Boolean.TRUE.equals(dc.getProxy())) {
                    var collection = getOrCreateCollection(deck.getUserEntity(), dc.getCard());
                    adjustAssignment(collection.getId(), deckUUID, -dc.getQuantity());
                }
            }
        }
        deckRepository.deleteById(deckUUID);
    }

    @Transactional
    public boolean removeCardFromDeck(String deckId, String cardId, String zone) {
        try {
            DeckEntity deck = deckRepository.findById(UUID.fromString(deckId))
                    .orElseThrow(() -> new RuntimeException(String.format(DECK_WITH_ID_NOT_FOUND, deckId)));
            cardRepository.findById(UUID.fromString(cardId))
                    .orElseThrow(() -> new RuntimeException(String.format(CARD_WITH_ID_NOT_FOUND, cardId)));
            DeckCardId deckCardId = new DeckCardId();
            deckCardId.setDeckId(UUID.fromString(deckId));
            deckCardId.setCardId(UUID.fromString(cardId));
            deckCardId.setLocation(DeckZone.fromString(zone).name().toLowerCase());
            DeckCardEntity deckCardEntity = deckCardRepository.findById(deckCardId).orElse(null);
            if (deckCardEntity == null) {
                return false;
            }
            Integer delta = deckCardEntity.getQuantity();
            deck.getCards().remove(deckCardEntity);
            deckRepository.save(deck);
            if (Boolean.TRUE.equals(deckCardEntity.getChecked()) && !Boolean.TRUE.equals(deckCardEntity.getProxy())) {
                var collection = getOrCreateCollection(deck.getUserEntity(), deckCardEntity.getCard());
                adjustAssignment(collection.getId(), deck.getId(), delta);
            }
        } catch (Exception ex) {
            log.warn("Failed to remove card {} from deck {}", cardId, deckId, ex);
            return false;
        }
        return true;
    }

    @Transactional
    public boolean addCardToDeck(String deckId, String cardId, String zone) {
        try {
            DeckEntity deck = deckRepository.findById(UUID.fromString(deckId))
                    .orElseThrow(() -> new RuntimeException(String.format(DECK_WITH_ID_NOT_FOUND, deckId)));
            CardEntity card = cardRepository.findById(UUID.fromString(cardId))
                    .orElseThrow(() -> new RuntimeException(String.format(CARD_WITH_ID_NOT_FOUND, cardId)));
            DeckCardId deckCardId = new DeckCardId();
            deckCardId.setDeckId(UUID.fromString(deckId));
            deckCardId.setCardId(UUID.fromString(cardId));
            deckCardId.setLocation(DeckZone.fromNullableString(zone).name().toLowerCase());
            DeckCardEntity deckCardEntity = deckCardRepository.findById(deckCardId).orElse(null);
            if (deckCardEntity == null) {
                deckCardEntity = new DeckCardEntity();
                deckCardEntity.setDeckEntity(deck);
                deckCardEntity.setCard(card);
                deckCardEntity.setQuantity(1);
                deckCardEntity.setId(deckCardId);
                deckCardEntity.setChecked(false);
                deckCardRepository.save(deckCardEntity);
                if (Boolean.TRUE.equals(deckCardEntity.getChecked()) && !Boolean.TRUE.equals(deckCardEntity.getProxy())) {
                    var collection = getOrCreateCollection(deck.getUserEntity(), deckCardEntity.getCard());
                    adjustAssignment(collection.getId(), deck.getId(), 1);
                }
            }
        } catch (Exception ex) {
            log.warn("Failed to add card {} to deck {}", cardId, deckId, ex);
            return false;
        }
        return true;
    }

    @Transactional
    public boolean updateDeckCardQuantity(String deckId, String cardId, Integer newQuantity, String zone) {
        try {
            UUID deckUUID = UUID.fromString(deckId);
            DeckEntity deckEntity = deckRepository.findById(deckUUID)
                    .orElseThrow(() -> new RuntimeException(String.format(DECK_WITH_ID_NOT_FOUND, deckId)));
            UUID cardUUID = UUID.fromString(cardId);
            cardRepository.findById(cardUUID)
                    .orElseThrow(() -> new RuntimeException(String.format(CARD_WITH_ID_NOT_FOUND, cardId)));
            DeckCardId deckCardId = new DeckCardId();
            deckCardId.setDeckId(deckUUID);
            deckCardId.setCardId(cardUUID);
            deckCardId.setLocation(DeckZone.fromString(zone).name().toLowerCase());
            DeckCardEntity deckCardEntity = deckCardRepository.findById(deckCardId)
                    .orElseThrow(() -> new RuntimeException(String.format("Card with id %s not found in deck with id %s", cardId, deckId)));
            int oldQuantity = deckCardEntity.getQuantity();
            int oldCheckedQty = effectiveCheckedQuantity(deckCardEntity);
            int newCheckedQty = Math.min(oldCheckedQty, newQuantity);
            deckCardEntity.setQuantity(newQuantity);
            deckCardEntity.setCheckedQuantity(newCheckedQty);
            deckCardEntity.setChecked(newQuantity > 0 && newCheckedQty >= newQuantity);
            deckCardRepository.save(deckCardEntity);
            if (!Boolean.TRUE.equals(deckCardEntity.getProxy()) && newCheckedQty != oldCheckedQty) {
                var collection = getOrCreateCollection(deckEntity.getUserEntity(), deckCardEntity.getCard());
                adjustAssignment(collection.getId(), deckEntity.getId(), newCheckedQty - oldCheckedQty);
            }
        } catch (Exception ex) {
            log.warn("Failed to update card quantity for card {} in deck {}", cardId, deckId, ex);
            return false;
        }
        return true;
    }

    @Transactional
    public boolean updateDeckCardChecked(UUID deckId, UUID cardId, String zone, Boolean checked) {
        try {
            DeckEntity deckEntity = deckRepository.findById(deckId)
                    .orElseThrow(() -> new RuntimeException(String.format(DECK_WITH_ID_NOT_FOUND, deckId)));
            cardRepository.findById(cardId)
                    .orElseThrow(() -> new RuntimeException(String.format(CARD_WITH_ID_NOT_FOUND, cardId)));
            DeckCardId deckCardId = new DeckCardId();
            deckCardId.setDeckId(deckId);
            deckCardId.setCardId(cardId);
            deckCardId.setLocation(DeckZone.fromString(zone).name().toLowerCase());
            DeckCardEntity deckCardEntity = deckCardRepository.findById(deckCardId)
                    .orElseThrow(() -> new RuntimeException(String.format("Card with id %s not found in deck with id %s", cardId, deckId)));
            int oldCheckedQty = effectiveCheckedQuantity(deckCardEntity);
            int newCheckedQty = Boolean.TRUE.equals(checked) ? deckCardEntity.getQuantity() : 0;
            deckCardEntity.setChecked(checked);
            deckCardEntity.setCheckedQuantity(newCheckedQty);
            deckCardRepository.save(deckCardEntity);
            var collection = getOrCreateCollection(deckEntity.getUserEntity(), deckCardEntity.getCard());
            if (!Boolean.TRUE.equals(deckCardEntity.getProxy())) {
                if (newCheckedQty > collection.getQuantity()) {
                    collection.setQuantity(newCheckedQty);
                    userCardCollectionRepository.save(collection);
                }
                int delta = newCheckedQty - oldCheckedQty;
                if (delta != 0) {
                    adjustAssignment(collection.getId(), deckId, delta);
                }
            }

        } catch (Exception ex) {
            log.warn("Failed to update card checked state for card {} in deck {}", cardId, deckId, ex);
            return false;
        }
        return true;
    }

    @Transactional
    public boolean updateDeckCardCheckedQuantity(UUID deckId, UUID cardId, String zone, Integer checkedQuantity) {
        try {
            if (checkedQuantity == null || checkedQuantity < 0) {
                return false;
            }
            DeckEntity deckEntity = deckRepository.findById(deckId)
                    .orElseThrow(() -> new RuntimeException(String.format(DECK_WITH_ID_NOT_FOUND, deckId)));
            cardRepository.findById(cardId)
                    .orElseThrow(() -> new RuntimeException(String.format(CARD_WITH_ID_NOT_FOUND, cardId)));
            DeckCardId deckCardId = new DeckCardId();
            deckCardId.setDeckId(deckId);
            deckCardId.setCardId(cardId);
            deckCardId.setLocation(DeckZone.fromString(zone).name().toLowerCase());
            DeckCardEntity deckCardEntity = deckCardRepository.findById(deckCardId)
                    .orElseThrow(() -> new RuntimeException(String.format("Card with id %s not found in deck with id %s", cardId, deckId)));

            int totalQty = deckCardEntity.getQuantity() == null ? 0 : deckCardEntity.getQuantity();
            int oldCheckedQty = effectiveCheckedQuantity(deckCardEntity);
            int newCheckedQty = Math.min(checkedQuantity, totalQty);
            deckCardEntity.setCheckedQuantity(newCheckedQty);
            deckCardEntity.setChecked(totalQty > 0 && newCheckedQty >= totalQty);
            deckCardRepository.save(deckCardEntity);

            if (!Boolean.TRUE.equals(deckCardEntity.getProxy())) {
                var collection = getOrCreateCollection(deckEntity.getUserEntity(), deckCardEntity.getCard());
                if (newCheckedQty > collection.getQuantity()) {
                    collection.setQuantity(newCheckedQty);
                    userCardCollectionRepository.save(collection);
                }
                int delta = newCheckedQty - oldCheckedQty;
                if (delta != 0) {
                    adjustAssignment(collection.getId(), deckId, delta);
                }
            }
            return true;
        } catch (Exception ex) {
            log.warn("Failed to update checked quantity for card {} in deck {}", cardId, deckId, ex);
            return false;
        }
    }

    @Transactional
    public boolean updateDeckCardFoil(UUID deckId, UUID cardId, String zone, Boolean foil) {
        try {
            deckRepository.findById(deckId)
                    .orElseThrow(() -> new RuntimeException(String.format(DECK_WITH_ID_NOT_FOUND, deckId)));
            cardRepository.findById(cardId)
                    .orElseThrow(() -> new RuntimeException(String.format(CARD_WITH_ID_NOT_FOUND, cardId)));
            DeckCardId deckCardId = new DeckCardId();
            deckCardId.setDeckId(deckId);
            deckCardId.setCardId(cardId);
            deckCardId.setLocation(DeckZone.fromString(zone).name().toLowerCase());
            DeckCardEntity deckCardEntity = deckCardRepository.findById(deckCardId)
                    .orElseThrow(() -> new RuntimeException(String.format("Card with id %s not found in deck with id %s", cardId, deckId)));
            deckCardEntity.setFoil(Boolean.TRUE.equals(foil));
            deckCardRepository.save(deckCardEntity);
            return true;
        } catch (Exception ex) {
            log.warn("Failed to update foil state for card {} in deck {}", cardId, deckId, ex);
            return false;
        }
    }

    @Transactional
    public boolean moveCard(String deckId, String cardId, int quantity, String currentZoneRaw, String targetZoneRaw) {
        try {
            UUID deckUUID = UUID.fromString(deckId);
            UUID cardUUID = UUID.fromString(cardId);
            DeckEntity deck = deckRepository.findById(deckUUID).orElseThrow(() -> new RuntimeException(String.format(DECK_WITH_ID_NOT_FOUND, deckId)));
            CardEntity card = cardRepository.findById(cardUUID).orElseThrow(() -> new RuntimeException(String.format(CARD_WITH_ID_NOT_FOUND, cardId)));
            DeckZone targetZone = DeckZone.fromString(targetZoneRaw);
            DeckZone currentZone = DeckZone.fromString(currentZoneRaw);
            if (targetZone == currentZone) {
                throw new IllegalArgumentException("Target zone must be different from the current zone");
            }
            DeckCardId currentId = new DeckCardId();
            currentId.setDeckId(deckUUID);
            currentId.setCardId(cardUUID);
            currentId.setLocation(currentZone.name().toLowerCase());
            DeckCardEntity source = deckCardRepository.findById(currentId).orElseThrow(() -> new RuntimeException(String.format("Card %s not found in deck %s", cardId, deckId)));
            int currentQty = source.getQuantity();
            if (quantity < 1 || quantity > currentQty) {
                throw new IllegalArgumentException("Invalid quantity to move");
            }
            // Subtract from original
            source.setQuantity(currentQty - quantity);
            // Find existing entry in target zone
            DeckCardId targetId = new DeckCardId();
            targetId.setDeckId(deckUUID);
            targetId.setCardId(cardUUID);
            targetId.setLocation(targetZone.name().toLowerCase());
            DeckCardEntity existingTarget = deckCardRepository.findById(targetId).orElse(null);
            if (existingTarget != null) {
                // Merge quantities
                existingTarget.setQuantity(existingTarget.getQuantity() + quantity);
                deckCardRepository.save(existingTarget);
            } else {
                // Create new DeckCardEntity in target zone
                DeckCardEntity newEntry = new DeckCardEntity();
                DeckCardId newId = new DeckCardId();
                newId.setDeckId(deckUUID);
                newId.setCardId(cardUUID);
                newId.setLocation(targetZone.name().toLowerCase());
                newEntry.setId(newId);
                newEntry.setDeckEntity(deck);
                newEntry.setCard(card);
                newEntry.setQuantity(quantity);
                newEntry.setChecked(source.getChecked());
                newEntry.setProxy(source.getProxy());
                newEntry.setFoil(source.getFoil());
                deckCardRepository.save(newEntry);
            }
            // Remove original if empty
            if (source.getQuantity() == 0) {
                deckCardRepository.delete(source);
            } else {
                deckCardRepository.save(source);
            }
            return true;
        } catch (Exception ex) {
            log.error("Failed to move card {} in deck {}: {}", cardId, deckId, ex.getMessage());
            return false;
        }
    }

    @Transactional
    public void changePrinting(String deckId, String currentCardId, String targetCardId, int quantity, String zoneRaw) {
        UUID deckUUID = UUID.fromString(deckId);
        UUID currentCardUUID = UUID.fromString(currentCardId);
        UUID targetCardUUID = UUID.fromString(targetCardId);
        if (currentCardUUID.equals(targetCardUUID)) {
            throw new IllegalArgumentException("Target printing must be different from the current printing");
        }

        DeckEntity deck = deckRepository.findById(deckUUID)
                .orElseThrow(() -> new IllegalArgumentException(String.format(DECK_WITH_ID_NOT_FOUND, deckId)));
        CardEntity currentCard = cardRepository.findById(currentCardUUID)
                .orElseThrow(() -> new IllegalArgumentException(String.format(CARD_WITH_ID_NOT_FOUND, currentCardId)));
        CardEntity targetCard = cardRepository.findById(targetCardUUID)
                .orElseThrow(() -> new IllegalArgumentException(String.format(CARD_WITH_ID_NOT_FOUND, targetCardId)));

        if (currentCard.getOracleId() != null
                && targetCard.getOracleId() != null
                && !currentCard.getOracleId().equals(targetCard.getOracleId())) {
            throw new IllegalArgumentException("Target printing must belong to the same card");
        }

        String normalizedZone = DeckZone.fromString(zoneRaw).name().toLowerCase();
        DeckCardId sourceId = new DeckCardId();
        sourceId.setDeckId(deckUUID);
        sourceId.setCardId(currentCardUUID);
        sourceId.setLocation(normalizedZone);
        DeckCardEntity source = deckCardRepository.findById(sourceId)
                .orElseThrow(() -> new IllegalArgumentException(
                        String.format("Card %s not found in deck %s (%s)", currentCardId, deckId, normalizedZone)));

        int currentQty = source.getQuantity();
        if (quantity < 1 || quantity > currentQty) {
            throw new IllegalArgumentException("Quantity to switch must be between 1 and " + currentQty);
        }

        boolean sourceCheckedNonProxy = Boolean.TRUE.equals(source.getChecked()) && !Boolean.TRUE.equals(source.getProxy());
        boolean sourceChecked = Boolean.TRUE.equals(source.getChecked());
        boolean sourceProxy = Boolean.TRUE.equals(source.getProxy());
        boolean sourceFoil = Boolean.TRUE.equals(source.getFoil());

        int remaining = currentQty - quantity;
        if (remaining == 0) {
            deckCardRepository.delete(source);
        } else {
            source.setQuantity(remaining);
            deckCardRepository.save(source);
        }

        if (sourceCheckedNonProxy) {
            var oldCollection = getOrCreateCollection(deck.getUserEntity(), currentCard);
            adjustAssignment(oldCollection.getId(), deckUUID, -quantity);
        }

        DeckCardId targetId = new DeckCardId();
        targetId.setDeckId(deckUUID);
        targetId.setCardId(targetCardUUID);
        targetId.setLocation(normalizedZone);
        DeckCardEntity existingTarget = deckCardRepository.findById(targetId).orElse(null);

        if (existingTarget != null) {
            int mergedQty = existingTarget.getQuantity() + quantity;
            existingTarget.setQuantity(mergedQty);
            deckCardRepository.save(existingTarget);
            if (Boolean.TRUE.equals(existingTarget.getChecked()) && !Boolean.TRUE.equals(existingTarget.getProxy())) {
                var targetCollection = getOrCreateCollection(deck.getUserEntity(), targetCard);
                if (targetCollection.getQuantity() < mergedQty) {
                    targetCollection.setQuantity(mergedQty);
                    userCardCollectionRepository.save(targetCollection);
                }
                adjustAssignment(targetCollection.getId(), deckUUID, quantity);
            }
        } else {
            DeckCardEntity newEntry = new DeckCardEntity();
            newEntry.setId(targetId);
            newEntry.setDeckEntity(deck);
            newEntry.setCard(targetCard);
            newEntry.setQuantity(quantity);
            newEntry.setChecked(sourceChecked);
            newEntry.setProxy(sourceProxy);
            newEntry.setFoil(sourceFoil);
            deckCardRepository.save(newEntry);
            if (sourceCheckedNonProxy) {
                var targetCollection = getOrCreateCollection(deck.getUserEntity(), targetCard);
                if (targetCollection.getQuantity() < quantity) {
                    targetCollection.setQuantity(quantity);
                    userCardCollectionRepository.save(targetCollection);
                }
                adjustAssignment(targetCollection.getId(), deckUUID, quantity);
            }
        }
    }

    @Transactional
    public boolean updateDeckCardCheckedAny(UUID deckId, UUID cardId, String zone, Integer quantity) {
        if (quantity == null || quantity < 1) {
            return false;
        }
        // 1. Load clicked printing
        CardEntity clicked = cardRepository.findById(cardId).orElseThrow(() -> new IllegalArgumentException("Card not found"));
        String oracleId = clicked.getOracleId();
        // 2. Load all deck entries for this oracle_id
        List<DeckCardEntity> entries = deckCardRepository.findAllByDeckIdAndOracleId(deckId, oracleId);
        if (entries.isEmpty()) {
            return false;
        }
        DeckEntity deck = entries.getFirst().getDeckEntity();

        // 3. Check if the exact clicked printing already exists in the deck
        DeckCardEntity exactEntry = entries.stream()
                .filter(e -> clicked.getId().equals(e.getCard().getId()))
                .filter(e -> zone == null || zone.isBlank() || zone.equalsIgnoreCase(e.getId().getLocation()))
                .findFirst()
                .orElseGet(() -> entries.stream()
                        .filter(e -> clicked.getId().equals(e.getCard().getId()))
                        .findFirst()
                        .orElse(null));

        if (exactEntry != null) {
            int uncheckedOnExact = exactEntry.getQuantity() - effectiveCheckedQuantity(exactEntry);
            if (uncheckedOnExact > 0) {
                int addChecked = Math.min(quantity, uncheckedOnExact);
                int updatedChecked = effectiveCheckedQuantity(exactEntry) + addChecked;
                exactEntry.setCheckedQuantity(updatedChecked);
                exactEntry.setChecked(updatedChecked >= exactEntry.getQuantity());
                deckCardRepository.save(exactEntry);
                return true;
            }
        }

        // 4. Find another entry for this oracle_id that still has unchecked copies
        DeckCardEntity source = entries.stream()
                .filter(e -> e.getQuantity() - effectiveCheckedQuantity(e) > 0)
                .findFirst()
                .orElse(null);

        if (source == null) {
            return false;
        }

        int sourceUnchecked = source.getQuantity() - effectiveCheckedQuantity(source);
        int moveQty = Math.min(quantity, sourceUnchecked);
        String effectiveZone = (zone == null || zone.isBlank()) ? source.getId().getLocation() : zone;

        int newSourceQty = source.getQuantity() - moveQty;
        if (newSourceQty <= 0) {
            deckCardRepository.deleteByPrimaryKey(source.getId().getDeckId(), source.getId().getCardId(), source.getId().getLocation());
        } else {
            source.setQuantity(newSourceQty);
            int sourceChecked = Math.min(effectiveCheckedQuantity(source), newSourceQty);
            source.setCheckedQuantity(sourceChecked);
            source.setChecked(sourceChecked >= newSourceQty);
            deckCardRepository.save(source);
        }

        if (exactEntry != null) {
            exactEntry.setQuantity(exactEntry.getQuantity() + moveQty);
            int updatedChecked = effectiveCheckedQuantity(exactEntry) + moveQty;
            exactEntry.setCheckedQuantity(updatedChecked);
            exactEntry.setChecked(updatedChecked >= exactEntry.getQuantity());
            deckCardRepository.save(exactEntry);
            return true;
        }

        DeckCardEntity newEntry = new DeckCardEntity();
        DeckCardId deckCardId = new DeckCardId();
        deckCardId.setCardId(clicked.getId());
        deckCardId.setDeckId(deck.getId());
        deckCardId.setLocation(effectiveZone);
        newEntry.setId(deckCardId);
        newEntry.setDeckEntity(deck);
        newEntry.setCard(clicked);
        newEntry.setQuantity(moveQty);
        newEntry.setCheckedQuantity(moveQty);
        newEntry.setChecked(true);
        deckCardRepository.save(newEntry);
        return true;
    }

    private static int effectiveCheckedQuantity(DeckCardEntity entity) {
        int qty = entity.getQuantity() == null ? 0 : entity.getQuantity();
        if (entity.getCheckedQuantity() != null && entity.getCheckedQuantity() > 0) {
            return Math.min(entity.getCheckedQuantity(), qty);
        }
        return Boolean.TRUE.equals(entity.getChecked()) ? qty : 0;
    }

    public List<UserLandGroupReportDto> getLandAuditForUser(Long userId) {
        return cardReportRepository.getUserLandGroupReport(userId);
    }

    public List<UserProxyReportDto> getProxyAuditForUser(Long userId) {
        return cardReportRepository.getUserProxiesReport(userId);
    }

    private UserCardCollectionEntity getOrCreateCollection(UserEntity userEntity, CardEntity card) {
        return userCardCollectionRepository.findByUserEntityAndCard(userEntity, card)
                .orElseGet(() -> {
                    var e = new UserCardCollectionEntity();
                    e.setUserEntity(userEntity);
                    e.setCard(card);
                    e.setQuantity(0);
                    return userCardCollectionRepository.save(e);
                });
    }

    private void adjustAssignment(UUID collectionId, UUID deckId, int delta) {
        var assignments = userCardDeckAssignmentRepository.findByDeckIdAndUserCollectionId(deckId, collectionId);
        UserCardDeckAssignmentEntity assignment;
        if (assignments.isEmpty()) {
            assignment = new UserCardDeckAssignmentEntity();
            assignment.setUserCollectionId(collectionId);
            assignment.setDeckId(deckId);
            assignment.setAssignedQuantity(0);
        } else {
            assignment = assignments.getFirst();
        }
        int newQty = assignment.getAssignedQuantity() + delta;
        if (newQty < 0) {
            newQty = 0;
        }
        assignment.setAssignedQuantity(newQty);
        userCardDeckAssignmentRepository.save(assignment);
    }
}