package com.dswan.mtg.service;

import com.dswan.mtg.entity.*;
import com.dswan.mtg.repository.*;
import com.dswan.mtg.repository.collection.UserCardCollectionRepository;
import com.dswan.mtg.repository.collection.UserCardDeckAssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DeckServiceTest {
    private CardRepository cardRepository;
    private DeckRepository deckRepository;
    private DeckCardRepository deckCardRepository;
    private UserCardCollectionRepository collectionRepository;
    private UserCardDeckAssignmentRepository assignmentRepository;
    private DeckService deckService;

    private UUID deckId;
    private DeckEntity deck;
    private UserEntity user;

    @BeforeEach
    void setUp() {
        cardRepository = mock(CardRepository.class);
        deckRepository = mock(DeckRepository.class);
        deckCardRepository = mock(DeckCardRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        CardReportRepository cardReportRepository = mock(CardReportRepository.class);
        collectionRepository = mock(UserCardCollectionRepository.class);
        assignmentRepository = mock(UserCardDeckAssignmentRepository.class);

        deckService = new DeckService(
                cardRepository,
                deckRepository,
                deckCardRepository,
                userRepository,
                cardReportRepository,
                collectionRepository,
                assignmentRepository
        );

        user = new UserEntity();
        user.setId(1L);

        deckId = UUID.randomUUID();
        deck = new DeckEntity();
        deck.setId(deckId);
        deck.setUserEntity(user);
        when(deckRepository.findById(deckId)).thenReturn(Optional.of(deck));
    }

    @Test
    void changePrintingSplitsMultipleCopiesIntoTwoRowsAndUpdatesAssignments() {
        CardEntity oldCard = card("oracle-1");
        CardEntity newCard = card("oracle-1");
        DeckCardEntity source = deckCard(oldCard, "mainboard", 4, true, false);

        UserCardCollectionEntity oldCol = collection(oldCard, 4);
        UserCardCollectionEntity newCol = collection(newCard, 0);
        UserCardDeckAssignmentEntity oldAssign = assignment(oldCol.getId(), 4);

        when(cardRepository.findById(oldCard.getId())).thenReturn(Optional.of(oldCard));
        when(cardRepository.findById(newCard.getId())).thenReturn(Optional.of(newCard));
        when(deckCardRepository.findById(source.getId())).thenReturn(Optional.of(source));
        when(deckCardRepository.findById(idFor(newCard.getId(), "mainboard"))).thenReturn(Optional.empty());
        when(collectionRepository.findByUserEntityAndCard(user, oldCard)).thenReturn(Optional.of(oldCol));
        when(collectionRepository.findByUserEntityAndCard(user, newCard)).thenReturn(Optional.of(newCol));
        when(assignmentRepository.findByDeckIdAndUserCollectionId(deckId, oldCol.getId()))
                .thenReturn(List.of(oldAssign));
        when(assignmentRepository.findByDeckIdAndUserCollectionId(deckId, newCol.getId()))
                .thenReturn(List.of());

        deckService.changePrinting(deckId.toString(), oldCard.getId().toString(), newCard.getId().toString(), 2, "mainboard");

        assertEquals(2, source.getQuantity());
        verify(deckCardRepository).save(source);
        verify(deckCardRepository, never()).delete(source);

        ArgumentCaptor<DeckCardEntity> savedCaptor = ArgumentCaptor.forClass(DeckCardEntity.class);
        verify(deckCardRepository, times(2)).save(savedCaptor.capture());
        DeckCardEntity splitRow = savedCaptor.getAllValues().get(1);
        assertEquals(newCard.getId(), splitRow.getId().getCardId());
        assertEquals(2, splitRow.getQuantity());
        assertTrue(splitRow.getChecked());
        assertFalse(splitRow.getProxy());

        assertEquals(2, oldAssign.getAssignedQuantity());
        assertEquals(2, newCol.getQuantity());
    }

    @Test
    void changePrintingAllCopiesDeletesSourceAndMergesIntoExistingPrinting() {
        CardEntity oldCard = card("oracle-1");
        CardEntity newCard = card("oracle-1");
        DeckCardEntity source = deckCard(oldCard, "mainboard", 2, false, false);
        DeckCardEntity existing = deckCard(newCard, "mainboard", 1, false, false);

        when(cardRepository.findById(oldCard.getId())).thenReturn(Optional.of(oldCard));
        when(cardRepository.findById(newCard.getId())).thenReturn(Optional.of(newCard));
        when(deckCardRepository.findById(source.getId())).thenReturn(Optional.of(source));
        when(deckCardRepository.findById(existing.getId())).thenReturn(Optional.of(existing));

        deckService.changePrinting(deckId.toString(), oldCard.getId().toString(), newCard.getId().toString(), 2, "mainboard");

        verify(deckCardRepository).delete(source);
        assertEquals(3, existing.getQuantity());
        verify(deckCardRepository).save(existing);
    }

    @Test
    void changePrintingRejectsDifferentCardOrInvalidQuantity() {
        CardEntity oldCard = card("oracle-1");
        CardEntity differentCard = card("oracle-2");
        CardEntity sameOracle = card("oracle-1");
        DeckCardEntity source = deckCard(oldCard, "mainboard", 2, false, false);

        when(cardRepository.findById(oldCard.getId())).thenReturn(Optional.of(oldCard));
        when(cardRepository.findById(differentCard.getId())).thenReturn(Optional.of(differentCard));
        when(cardRepository.findById(sameOracle.getId())).thenReturn(Optional.of(sameOracle));
        when(deckCardRepository.findById(source.getId())).thenReturn(Optional.of(source));

        assertThrows(IllegalArgumentException.class, () ->
                deckService.changePrinting(deckId.toString(), oldCard.getId().toString(), oldCard.getId().toString(), 1, "mainboard"));
        assertThrows(IllegalArgumentException.class, () ->
                deckService.changePrinting(deckId.toString(), oldCard.getId().toString(), differentCard.getId().toString(), 1, "mainboard"));
        assertThrows(IllegalArgumentException.class, () ->
                deckService.changePrinting(deckId.toString(), oldCard.getId().toString(), sameOracle.getId().toString(), 3, "mainboard"));
        assertThrows(IllegalArgumentException.class, () ->
                deckService.changePrinting(deckId.toString(), oldCard.getId().toString(), sameOracle.getId().toString(), 0, "mainboard"));

        verify(deckCardRepository, never()).save(any());
        verify(deckCardRepository, never()).delete(any());
    }

    private CardEntity card(String oracleId) {
        CardEntity entity = new CardEntity();
        entity.setId(UUID.randomUUID());
        entity.setOracleId(oracleId);
        return entity;
    }

    private DeckCardId idFor(UUID cardId, String zone) {
        DeckCardId id = new DeckCardId();
        id.setDeckId(deckId);
        id.setCardId(cardId);
        id.setLocation(zone);
        return id;
    }

    private DeckCardEntity deckCard(CardEntity card, String zone, int qty, boolean checked, boolean proxy) {
        DeckCardEntity entity = new DeckCardEntity();
        entity.setId(idFor(card.getId(), zone));
        entity.setDeckEntity(deck);
        entity.setCard(card);
        entity.setQuantity(qty);
        entity.setChecked(checked);
        entity.setProxy(proxy);
        return entity;
    }

    private UserCardCollectionEntity collection(CardEntity card, int qty) {
        UserCardCollectionEntity entity = new UserCardCollectionEntity();
        entity.setId(UUID.randomUUID());
        entity.setUserEntity(user);
        entity.setCard(card);
        entity.setQuantity(qty);
        return entity;
    }

    private UserCardDeckAssignmentEntity assignment(UUID collectionId, int assignedQty) {
        UserCardDeckAssignmentEntity entity = new UserCardDeckAssignmentEntity();
        entity.setUserCollectionId(collectionId);
        entity.setDeckId(deckId);
        entity.setAssignedQuantity(assignedQty);
        return entity;
    }
}
