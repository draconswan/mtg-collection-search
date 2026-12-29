package com.dswan.mtg.service;

import com.dswan.mtg.entity.CardEntity;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CardBatchServiceTest {

    @Test
    void appendCopyFieldEscapesSpecialCharactersAndHandlesNull() {
        StringBuilder sb = new StringBuilder();
        CardBatchService.appendCopyField(sb, null);
        assertEquals("\\N", sb.toString());

        sb.setLength(0);
        CardBatchService.appendCopyField(sb, "a\\b\tc\nd\re\0f");
        assertEquals("a\\\\b\\tc\\nd\\ref", sb.toString());
    }

    @Test
    void appendCopyLineFormatsAllColumnsInOrder() {
        UUID id = UUID.fromString("12345678-1234-1234-1234-1234567890ab");
        CardEntity card = new CardEntity();
        card.setId(id);
        card.setOracleId("oracle-1");
        card.setName("Card\\Name");
        card.setLang("en");
        card.setReleasedAt(LocalDate.of(2025, 2, 14));
        card.setColor(null); // should encode as empty string, not \N
        card.setSetCode("drc");
        card.setLegalities("{\"standard\":\"legal\"}");
        card.setLayout("prepare");

        StringBuilder sb = new StringBuilder();
        CardBatchService.appendCopyLine(sb, card);

        String line = sb.toString();
        assertTrue(line.endsWith("\n"));
        String[] cols = line.substring(0, line.length() - 1).split("\t", -1);
        assertEquals(21, cols.length);
        assertEquals(id.toString(), cols[0]);
        assertEquals("oracle-1", cols[1]);
        assertEquals("Card\\\\Name", cols[2]);
        assertEquals("\\N", cols[3]); // flavor_name
        assertEquals("\\N", cols[4]); // printed_name
        assertEquals("en", cols[7]);
        assertEquals("2025-02-14", cols[8]);
        assertEquals("", cols[10]); // color
        assertEquals("drc", cols[12]);
        assertEquals("{\"standard\":\"legal\"}", cols[19]);
        assertEquals("prepare", cols[20]);
    }

    @Test
    void matchesLanguageTokenFiltersCompactAndAllowsSpacedJson() {
        String[] tokens = {"\"lang\":\"en\"", "\"lang\":\"ja\"", "\"lang\":\"ph\""};

        assertTrue(DatabasePopulationService.matchesLanguageToken("{\"name\":\"A\",\"lang\":\"en\"}", tokens));
        assertTrue(DatabasePopulationService.matchesLanguageToken("{\"name\":\"A\",\"lang\":\"ja\"}", tokens));
        assertTrue(DatabasePopulationService.matchesLanguageToken("{\"name\":\"A\",\"lang\":\"ph\"}", tokens));
        assertFalse(DatabasePopulationService.matchesLanguageToken("{\"name\":\"A\",\"lang\":\"es\"}", tokens));
        assertFalse(DatabasePopulationService.matchesLanguageToken("{\"name\":\"A\",\"lang\":\"fr\"}", tokens));
        assertTrue(DatabasePopulationService.matchesLanguageToken("{\"name\":\"A\",\"lang\": \"es\"}", tokens));
    }
}
