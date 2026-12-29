package com.dswan.mtg.domain.cards;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CardTypeInfoTest {

    @Test
    void parsesFrontFaceOnlyForDoubleFacedCards() {
        CardTypeInfo growingRites = CardTypeInfo.fromTypeLine("Legendary Enchantment // Legendary Land");
        assertEquals(CardSupertype.LEGENDARY, growingRites.getSupertype());
        assertEquals(List.of(CardType.ENCHANTMENT), growingRites.getCardType());
        assertEquals(List.of(), growingRites.getSubtypes());

        CardTypeInfo fable = CardTypeInfo.fromTypeLine("Enchantment — Saga // Enchantment Creature — Goblin Shaman");
        assertNull(fable.getSupertype());
        assertEquals(List.of(CardType.ENCHANTMENT), fable.getCardType());
        assertEquals(List.of("Saga"), fable.getSubtypes());

        CardTypeInfo mdfcLand = CardTypeInfo.fromTypeLine("Sorcery // Land");
        assertEquals(List.of(CardType.SORCERY), mdfcLand.getCardType());
    }

    @Test
    void preservesMultipleTypesOnSingleFacedCard() {
        CardTypeInfo artifactCreature = CardTypeInfo.fromTypeLine("Artifact Creature — Golem");
        assertEquals(List.of(CardType.ARTIFACT, CardType.CREATURE), artifactCreature.getCardType());
        assertEquals(List.of("Golem"), artifactCreature.getSubtypes());
    }
}
