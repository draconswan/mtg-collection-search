package com.dswan.mtg.service;

import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.entity.CardEntity;
import com.dswan.mtg.repository.CardRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CardServiceTest {

    @Test
    void escapeLikePatternEscapesWildcardsAndBackslash() {
        assertEquals("", CardService.escapeLikePattern(null));
        assertEquals("Lightning Bolt", CardService.escapeLikePattern("Lightning Bolt"));
        assertEquals("100\\%\\_\\\\test", CardService.escapeLikePattern("100%_\\test"));
    }

    @Test
    void toScryfallLegalityKeyNormalizesFormats() {
        assertNull(CardService.toScryfallLegalityKey(null));
        assertNull(CardService.toScryfallLegalityKey("  "));
        assertNull(CardService.toScryfallLegalityKey("DEFAULT"));
        assertEquals("commander", CardService.toScryfallLegalityKey("Commander"));
        assertEquals("paupercommander", CardService.toScryfallLegalityKey("Pauper Commander"));
        assertEquals("penny", CardService.toScryfallLegalityKey("Penny Dreadful"));
        assertEquals("standard", CardService.toScryfallLegalityKey("Standard"));
    }

    @Test
    void matchesColorIdentityChecksSubsetAndColorless() {
        assertTrue(CardService.matchesColorIdentity("", "WU"));
        assertTrue(CardService.matchesColorIdentity(null, "C"));
        assertTrue(CardService.matchesColorIdentity("W", "WU"));
        assertTrue(CardService.matchesColorIdentity("WU", "WU"));
        assertFalse(CardService.matchesColorIdentity("G", "C"));
        assertFalse(CardService.matchesColorIdentity("WUG", "WU"));
        assertTrue(CardService.matchesColorIdentity("WUBRG", null));
    }

    @Test
    void matchesFormatLegalityAllowsLegalRestrictedAndUnpopulated() {
        Card legal = new Card();
        legal.setLegalities(Map.of("commander", "legal", "vintage", "restricted", "modern", "banned"));

        assertTrue(CardService.matchesFormatLegality(legal, "commander"));
        assertTrue(CardService.matchesFormatLegality(legal, "vintage"));
        assertFalse(CardService.matchesFormatLegality(legal, "modern"));
        assertFalse(CardService.matchesFormatLegality(legal, "standard"));
        assertTrue(CardService.matchesFormatLegality(legal, null));

        Card unpopulated = new Card();
        assertTrue(CardService.matchesFormatLegality(unpopulated, "commander"));
    }

    @Test
    void findCardsFiltersByFormatAndColorIdentity() {
        CardRepository repo = mock(CardRepository.class);
        CardService service = new CardService(repo);

        CardEntity arcaneSignet = cardEntity("Arcane Signet", "", "{\"commander\":\"legal\",\"standard\":\"not_legal\"}");
        CardEntity counterspell = cardEntity("Counterspell", "U", "{\"commander\":\"legal\",\"standard\":\"not_legal\"}");
        CardEntity lightningBolt = cardEntity("Lightning Bolt", "R", "{\"commander\":\"legal\",\"standard\":\"not_legal\"}");
        CardEntity bannedCard = cardEntity("Mana Crypt", "", "{\"commander\":\"banned\",\"vintage\":\"restricted\"}");
        CardEntity memorabilia = cardEntity("World Champ Signet", "", "{\"commander\":\"legal\"}");
        memorabilia.setSetType("memorabilia");

        when(repo.findAllPrintingsByPartialName("a"))
                .thenReturn(List.of(arcaneSignet, counterspell, lightningBolt, bannedCard, memorabilia));

        List<Card> commanderBlue = service.findCards("a", "Commander", "WU");
        assertEquals(List.of("Arcane Signet", "Counterspell"),
                commanderBlue.stream().map(Card::getName).toList());

        List<Card> commanderColorless = service.findCards("a", "Commander", "C");
        assertEquals(List.of("Arcane Signet"),
                commanderColorless.stream().map(Card::getName).toList());

        List<Card> vintageRestricted = service.findCards("a", "Vintage", "C");
        assertEquals(List.of("Mana Crypt"),
                vintageRestricted.stream().map(Card::getName).toList());

        List<Card> standardAnyColor = service.findCards("a", "Standard", null);
        assertTrue(standardAnyColor.isEmpty());
    }

    @Test
    void findCardsIgnoresColorFilterForFormatsWithoutColorRestrictions() {
        CardRepository repo = mock(CardRepository.class);
        CardService service = new CardService(repo);

        CardEntity whiteCard = cardEntity("Serra Angel", "W", "{\"standard\":\"legal\",\"commander\":\"legal\"}");
        CardEntity offColorCard = cardEntity("Atraxa", "WUBG", "{\"standard\":\"legal\",\"commander\":\"legal\"}");

        when(repo.findAllPrintingsByPartialName("a"))
                .thenReturn(List.of(whiteCard, offColorCard));

        List<Card> standardResults = service.findCards("a", "Standard", "W");
        assertEquals(List.of("Serra Angel", "Atraxa"),
                standardResults.stream().map(Card::getName).toList());

        List<Card> commanderResults = service.findCards("a", "Commander", "W");
        assertEquals(List.of("Serra Angel"),
                commanderResults.stream().map(Card::getName).toList());
    }

    @Test
    void getPrintingsForCardFiltersMemorabiliaAndSortsNewestFirst() {
        CardRepository repo = mock(CardRepository.class);
        CardService service = new CardService(repo);

        CardEntity oldPrint = cardEntity("Lightning Bolt", "R", null);
        oldPrint.setOracleId("oracle-bolt");
        oldPrint.setSetCode("lea");
        oldPrint.setCollectorNumber("161");
        oldPrint.setReleasedAt(LocalDate.of(1993, 8, 5));

        CardEntity newPrint = cardEntity("Lightning Bolt", "R", null);
        newPrint.setOracleId("oracle-bolt");
        newPrint.setSetCode("sta");
        newPrint.setCollectorNumber("42");
        newPrint.setReleasedAt(LocalDate.of(2021, 4, 23));

        CardEntity memPrint = cardEntity("Lightning Bolt", "R", null);
        memPrint.setOracleId("oracle-bolt");
        memPrint.setSetCode("wc99");
        memPrint.setSetType("memorabilia");
        memPrint.setReleasedAt(LocalDate.of(1999, 8, 4));

        when(repo.findById(oldPrint.getId())).thenReturn(Optional.of(oldPrint));
        when(repo.findDistinctPrintingsByOracleId("oracle-bolt"))
                .thenReturn(List.of(oldPrint, memPrint, newPrint));

        List<Card> printings = service.getPrintingsForCard(oldPrint.getId());
        assertEquals(List.of("sta", "lea"),
                printings.stream().map(Card::getSet).toList());
    }

    private static CardEntity cardEntity(String name, String color, String legalities) {
        CardEntity entity = new CardEntity();
        entity.setId(UUID.randomUUID());
        entity.setName(name);
        entity.setLang("en");
        entity.setColor(color);
        entity.setSetType("core");
        entity.setTypeLine("Artifact");
        entity.setManaCost("{2}");
        entity.setLegalities(legalities);
        return entity;
    }
}
