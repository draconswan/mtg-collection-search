package com.dswan.mtg.service;

import com.dswan.mtg.domain.ParsedCardLine;
import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.domain.cards.CardEntry;
import com.dswan.mtg.domain.cards.Deck;
import com.dswan.mtg.domain.cards.DeckZone;
import com.dswan.mtg.entity.CardEntity;
import com.dswan.mtg.mapper.CardMapper;
import com.dswan.mtg.domain.user.CollectionSortType;
import com.dswan.mtg.dto.CmcGroupDTO;
import com.dswan.mtg.dto.ColorGroupDTO;
import com.dswan.mtg.dto.RarityGroupDTO;
import com.dswan.mtg.model.DeckViewModel;
import com.dswan.mtg.client.CardApiClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.dswan.mtg.util.CardProcessingUtil.calculateCMC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CardProcessingServiceTest {

    private final CardApiClient cardApiClient = mock(CardApiClient.class);
    private final CardProcessingService service = new CardProcessingService(cardApiClient);

    // ------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------

    private Card card(
            String name,
            String set,
            String setName,
            String setType,
            String releasedAt,
            String color,
            String collectorNumber,
            String rarity,
            String gamesList
    ) {
        Card c = new Card();
        c.setName(name);
        c.setSet(set);
        c.setSetName(setName);
        c.setSetType(setType);
        c.setReleasedAt(releasedAt);
        c.setColor(color);
        c.setCollectorNumber(collectorNumber);
        c.setRarity(rarity);
        c.setGamesList(gamesList);
        return c;
    }

    private CardEntity entity() {
        CardEntity cardEntity = new CardEntity();
        cardEntity.setId(UUID.randomUUID());
        return cardEntity;
    }

    // ------------------------------------------------------------
    // parseLines
    // ------------------------------------------------------------

    @Test
    @DisplayName("parseLines filters comments and parses zone prefixes")
    void parseLines_filtersNoise() {
        String input = """
                // comment
                # also comment
                SB: 1 Sol Ring
                1 Lightning Bolt (2XM) 350 *F*
                """;

        var result = service.parseLines(input);

        assertThat(result).hasSize(2);

        assertThat(result.get(0))
                .satisfies(line -> {
                    assertThat(line.quantity()).isEqualTo(1);
                    assertThat(line.name()).isEqualTo("Sol Ring");
                    assertThat(line.zone()).isEqualTo(DeckZone.SIDEBOARD);
                });

        assertThat(result.get(1))
                .satisfies(line -> {
                    assertThat(line.quantity()).isEqualTo(1);
                    assertThat(line.name()).isEqualTo("Lightning Bolt");
                    assertThat(line.set()).contains("2xm");
                    assertThat(line.collectorNumber()).contains("350");
                    assertThat(line.zone()).isEqualTo(DeckZone.MAINBOARD);
                });
    }

    @Test
    @DisplayName("parseLines handles multiple valid lines")
    void parseLines_multiple() {
        String input = """
                1 Sol Ring (CMM) 123
                2 Brainstorm (ICE) 72 *E*
                """;

        var result = service.parseLines(input);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).name()).isEqualTo("Sol Ring");
        assertThat(result.get(1).name()).isEqualTo("Brainstorm");
    }

    // ------------------------------------------------------------
    // extractNamesOnly
    // ------------------------------------------------------------

    @Test
    void extractNamesOnly_returnsJustNames() {
        String input = """
                1 Sol Ring (CMM) 123
                2 Brainstorm (ICE) 72 *E*
                """;

        var names = service.extractNamesOnly(input);

        assertThat(names).containsExactly("Sol Ring", "Brainstorm");
    }

    @Test
    void parseLines_sideboardHeader() {
        String input = """
                Sideboard:
                1 Sol Ring
                1 Arcane Signet
                """;

        var result = service.parseLines(input);

        assertThat(result)
                .extracting(ParsedCardLine::zone)
                .containsExactly(
                        DeckZone.SIDEBOARD,
                        DeckZone.SIDEBOARD
                );
    }

    @Test
    void parseLines_commanderHeader() {
        String input = """
                Commander:
                1 Atraxa, Praetors' Voice
                """;

        var result = service.parseLines(input);

        assertThat(result).singleElement().satisfies(line -> assertThat(line.zone()).isEqualTo(DeckZone.COMMAND_ZONE));
    }

    @Test
    void parseLines_commanderPrefix() {
        String input = """
                CMD: 1 Atraxa, Praetors' Voice
                """;

        var result = service.parseLines(input);

        assertThat(result).singleElement()
                .satisfies(line -> {
                    assertThat(line.name()).isEqualTo("Atraxa, Praetors' Voice");
                    assertThat(line.zone()).isEqualTo(DeckZone.COMMAND_ZONE);
                });
    }

    // ------------------------------------------------------------
    // findAllPrintings
    // ------------------------------------------------------------

    @Test
    void findAllPrintings_mapsEntitiesToDomain() {
        Card c1 = CardMapper.toDomain(entity());
        Card c2 = CardMapper.toDomain(entity());

        when(cardApiClient.findAllPrintingsForName("sol ring"))
                .thenReturn(List.of(c1, c2));

        var result = service.findAllPrintings("sol ring");

        assertThat(result)
                .containsExactly(c1, c2);
    }

    // ------------------------------------------------------------
    // findAllPrintingsForNames
    // ------------------------------------------------------------

    @Test
    void findAllPrintingsForNames_flattensResults() {
        Card c1 = CardMapper.toDomain(entity());
        Card c2 = CardMapper.toDomain(entity());

        when(cardApiClient.findAllPrintingsForNames(List.of("sol ring", "lightning bolt")))
                .thenReturn(List.of(c1, c2));

        var result = service.findAllPrintingsForNames(List.of("sol ring", "lightning bolt"));

        assertThat(result)
                .containsExactly(c1, c2);
    }

    // ------------------------------------------------------------
    // buildChecklist – SET mode
    // ------------------------------------------------------------

    @Test
    void buildChecklist_groupsSortsAndFilters() {
        Card c1 = card("Sol Ring", "cmm", "Commander Masters", "memorabilia",
                "2023-08-01", "W", "123", "uncommon", "paper,arena");

        Card c2 = card("Lightning Bolt", "m10", "Magic 2010", "core",
                "2009-07-17", "R", "150", "common", "paper");

        var result = service.buildChecklist(
                List.of(c1, c2),
                List.of("paper"),
                CollectionSortType.SET
        );

        assertThat(result)
                .isInstanceOf(List.class);

        @SuppressWarnings("unchecked")
        List<?> list = (List<?>) result;

        assertThat(list)
                .hasSize(1)
                .first()
                .satisfies(dtoObj -> {
                    var dto = (com.dswan.mtg.dto.CardSetDTO) dtoObj;
                    assertThat(dto.getSetCode()).isEqualTo("m10");
                    assertThat(dto.getCards()).hasSize(1);
                    assertThat(dto.getSetDate()).isEqualTo(LocalDate.parse("2009-07-17"));
                });
    }

    @Test
    @DisplayName("buildChecklist dispatches to SET mode")
    void buildChecklist_dispatchesToSet() {
        Card c = card("Sol Ring", "cmm", "Commander Masters", "core",
                "2023-08-01", "W", "123", "uncommon", "paper");
        c.setManaCost("{1}");

        var result = service.buildChecklist(
                List.of(c),
                List.of("paper"),
                CollectionSortType.SET
        );

        assertThat(result).isInstanceOf(List.class);
        assertThat(((List<?>) result)).hasSize(1);
    }

    @Test
    @DisplayName("SET mode filters by game type")
    void setMode_filtersByGameType() {
        Card c1 = card("Sol Ring", "cmm", "Commander Masters", "core",
                "2023-08-01", "W", "123", "uncommon", "arena");
        Card c2 = card("Lightning Bolt", "m10", "Magic 2010", "core",
                "2009-07-17", "R", "150", "common", "paper");

        var result = service.buildChecklist(
                List.of(c1, c2),
                List.of("paper"),
                CollectionSortType.SET
        );

        @SuppressWarnings("unchecked")
        List<com.dswan.mtg.dto.CardSetDTO> list = (List<com.dswan.mtg.dto.CardSetDTO>) result;

        assertThat(list).hasSize(1);
        assertThat(list.get(0).getCards()).extracting(Card::getName)
                .containsExactly("Lightning Bolt");
    }

    // ------------------------------------------------------------
    // buildChecklist – COLOR_RARITY_CMC mode
    // ------------------------------------------------------------

    @Test
    @DisplayName("buildChecklist dispatches to COLOR_RARITY_CMC mode")
    void buildChecklist_dispatchesToColorRarityCmc() {
        Card c = card("Sol Ring", "cmm", "Commander Masters", "core",
                "2023-08-01", "W", "123", "uncommon", "paper");
        c.setManaCost("{1}{W}");

        var result = service.buildChecklist(
                List.of(c),
                List.of("paper"),
                CollectionSortType.COLOR_RARITY_CMC
        );

        assertThat(result).isInstanceOf(List.class);

        @SuppressWarnings("unchecked")
        List<ColorGroupDTO> groups = (List<ColorGroupDTO>) result;

        assertThat(groups).hasSize(1);
        assertThat(groups.get(0).getColor()).isEqualTo("White");
    }

    @Test
    @DisplayName("COLOR_RARITY_CMC groups by color, rarity, and CMC")
    void colorRarityCmc_groupsCorrectly() {
        Card c1 = card("Sol Ring", "cmm", "Commander Masters", "core",
                "2023-08-01", "W", "123", "uncommon", "paper");
        c1.setManaCost("{1}{W}");

        Card c2 = card("Swords to Plowshares", "2xm", "Double Masters", "core",
                "2020-08-07", "W", "22", "uncommon", "paper");
        c2.setManaCost("{W}");

        var result = service.buildChecklist(
                List.of(c1, c2),
                List.of("paper"),
                CollectionSortType.COLOR_RARITY_CMC
        );

        @SuppressWarnings("unchecked")
        List<ColorGroupDTO> groups = (List<ColorGroupDTO>) result;

        assertThat(groups).hasSize(1);
        ColorGroupDTO white = groups.get(0);

        assertThat(white.getColor()).isEqualTo("White");
        assertThat(white.getRarities()).isNotEmpty();

        RarityGroupDTO rarity = white.getRarities().get(0);
        assertThat(rarity.getCmcs()).hasSize(2);
    }

    @Test
    @DisplayName("CMC grouping inside COLOR_RARITY_CMC is correct")
    void buildChecklist_colorRarityCmc_cmcGroupingCorrect() {
        Card c = card("Test Card", "set", "Set Name", "core",
                "2020-01-01", "U", "001", "Rare", "paper");
        c.setManaCost("{2}{U}");

        var result = service.buildChecklist(
                List.of(c),
                List.of("paper"),
                CollectionSortType.COLOR_RARITY_CMC
        );

        @SuppressWarnings("unchecked")
        List<ColorGroupDTO> groups = (List<ColorGroupDTO>) result;

        CmcGroupDTO cmcGroup = groups.get(0)
                .getRarities().get(0)
                .getCmcs().get(0);

        assertThat(cmcGroup.getCmc()).isEqualTo(3);
        assertThat(cmcGroup.getCards()).extracting(Card::getName)
                .containsExactly("Test Card");
    }

    // ------------------------------------------------------------
    // calculateCMC
    // ------------------------------------------------------------

    @Test
    @DisplayName("calculateCMC handles numeric, hybrid, phyrexian, snow, X")
    void calculateCMC_allSymbols() {
        assertThat(calculateCMC("{1}{W}{W}")).isEqualTo(3);
        assertThat(calculateCMC("{X}{G}")).isEqualTo(1);
        assertThat(calculateCMC("{2/U}{2/U}")).isEqualTo(4);
        assertThat(calculateCMC("{W/P}{G/P}")).isEqualTo(2);
        assertThat(calculateCMC("{S}{S}{G}")).isEqualTo(3);
        assertThat(calculateCMC("{W}{G}")).isEqualTo(2);
        assertThat(calculateCMC("{8}")).isEqualTo(8);
        assertThat(calculateCMC("")).isEqualTo(0);
    }

    // ------------------------------------------------------------
    // chooseBestPrinting
    // ------------------------------------------------------------

    @Test
    void chooseBestPrinting_prefersMatchingSet() {
        Card c1 = card("Sol Ring", "cmm", null, null, null, null, "123", "uncommon", null);
        Card c2 = card("Sol Ring", "m10", null, null, null, null, "123", "uncommon", null);
        ParsedCardLine line = new ParsedCardLine(1, "Sol Ring", DeckZone.MAINBOARD, Optional.of("m10"), Optional.empty(), "raw");
        Card result = CardProcessingService.chooseBestPrinting(List.of(c1, c2), line);
        assertThat(result).isEqualTo(c2);
    }

    @Test
    void chooseBestPrinting_prefersMatchingCollectorNumber() {
        Card c1 = card("Sol Ring", "cmm", null, null, null, null, "123", "uncommon", null);
        Card c2 = card("Sol Ring", "cmm", null, null, null, null, "350", "uncommon", null);
        ParsedCardLine line = new ParsedCardLine(1, "Sol Ring", DeckZone.MAINBOARD, Optional.empty(), Optional.of("350"), "raw");
        Card result = CardProcessingService.chooseBestPrinting(List.of(c1, c2), line);
        assertThat(result).isEqualTo(c2);
    }

    @Test
    void chooseBestPrinting_returnsNullIfNoMatch() {
        Card c1 = card("Sol Ring", "cmm", null, null, null, null, "123", "uncommon", null);

        ParsedCardLine line = new ParsedCardLine(1, "Sol Ring", DeckZone.MAINBOARD, Optional.of("m10"), Optional.empty(), "raw");

        Card result = CardProcessingService.chooseBestPrinting(List.of(c1), line);

        assertThat(result).isNull();
    }

    @Test
    @DisplayName("chooseBestPrinting prefers English when multiple remain")
    void chooseBestPrinting_prefersEnglish() {
        Card c1 = card("Sol Ring", "cmm", null, null, null, null, "123", "uncommon", null);
        c1.setLang("jp");

        Card c2 = card("Sol Ring", "cmm", null, null, null, null, "123", "uncommon", null);
        c2.setLang("en");

        ParsedCardLine line = new ParsedCardLine(1, "Sol Ring", DeckZone.MAINBOARD, Optional.empty(), Optional.empty(), "raw");

        Card result = CardProcessingService.chooseBestPrinting(List.of(c1, c2), line);

        assertThat(result).isEqualTo(c2);
    }

    @Test
    @DisplayName("chooseBestPrinting matches The List (plst) even when Moxfield sequential collector number differs")
    void chooseBestPrinting_fallsBackForPlstCollectorNumber() {
        Card sokPrint = card("Rune-Tail, Kitsune Ascendant // Rune-Tail's Essence", "sok", null, "expansion", null, "W", "27", "rare", null);
        sokPrint.setLang("en");
        Card plstPrint = card("Rune-Tail, Kitsune Ascendant // Rune-Tail's Essence", "plst", null, "masters", null, "W", "SOK-27", "rare", null);
        plstPrint.setLang("en");

        ParsedCardLine line = new ParsedCardLine(
                1,
                "Rune-Tail, Kitsune Ascendant / Rune-Tail's Essence",
                DeckZone.MAINBOARD,
                Optional.of("plst"),
                Optional.of("660"),
                "1 Rune-Tail, Kitsune Ascendant / Rune-Tail's Essence (PLIST) 660"
        );

        Card result = CardProcessingService.chooseBestPrinting(List.of(sokPrint, plstPrint), line);

        assertThat(result).isEqualTo(plstPrint);
    }

    // ------------------------------------------------------------
    // buildDecklist
    // ------------------------------------------------------------

    @Test
    void buildDecklist_findsCardsAndSorts() {
        String input = """
                1 Sol Ring (CMM) 123
                2 Lightning Bolt (M10) 150
                """;

        CardEntity solEntity = new CardEntity();
        solEntity.setId(UUID.randomUUID());
        solEntity.setName("Sol Ring");
        solEntity.setSetName("Commander Masters");
        solEntity.setSetType("masters");
        solEntity.setSetCode("cmm");
        solEntity.setCollectorNumber("123");
        solEntity.setTypeLine("Artifact");

        CardEntity boltEntity = new CardEntity();
        boltEntity.setId(UUID.randomUUID());
        boltEntity.setName("Lightning Bolt");
        boltEntity.setSetName("Magic 2010");
        boltEntity.setSetType("core");
        boltEntity.setSetCode("m10");
        boltEntity.setCollectorNumber("150");
        boltEntity.setTypeLine("Instant");

        when(cardApiClient.findAllPrintingsForName("sol ring"))
                .thenReturn(List.of(CardMapper.toDomain(solEntity)));

        when(cardApiClient.findAllPrintingsForName("lightning bolt"))
                .thenReturn(List.of(CardMapper.toDomain(boltEntity)));

        DeckViewModel result = service.buildDecklist(input);

        assertThat(result.getZones().getFirst().getGroups()).hasSize(2);
        assertThat(result.getCardsNotFound()).isEmpty();

        List<Card> cards = result.getZones().stream()
                .flatMap(zone -> zone.getGroups().stream())
                .flatMap(group -> group.getEntries().stream())
                .map(CardEntry::getCard)
                .toList();

        assertThat(cards)
                .extracting(Card::getName)
                .containsExactly("Lightning Bolt", "Sol Ring");
    }

    @Test
    void buildDecklist_recordsMissingCards() {
        String input = "1 Missing Card";

        when(cardApiClient.findAllPrintingsForName("missing card"))
                .thenReturn(List.of());

        DeckViewModel result = service.buildDecklist(input);

        assertThat(result.getZones()).isEmpty();
        assertThat(result.getCardsNotFound()).containsExactly("1 Missing Card");
    }

    @Test
    @DisplayName("buildDecklist handles empty input")
    void buildDecklist_emptyInput() {
        DeckViewModel result = service.buildDecklist("");

        assertThat(result.getZones()).isEmpty();
        assertThat(result.getCardsNotFound()).isEmpty();
    }

    @Test
    @DisplayName("buildDecklist handles missing set and collector number")
    void buildDecklist_missingSetAndCollector() {
        CardEntity e = new CardEntity();
        e.setId(UUID.randomUUID());
        e.setName("Sol Ring");
        e.setSetCode("cmm");
        e.setSetName("Commander Masters");
        e.setSetType("masters");
        e.setReleasedAt(LocalDate.parse("2023-08-01"));
        e.setCollectorNumber("123");
        e.setTypeLine("Artifact");

        when(cardApiClient.findAllPrintingsForName("sol ring"))
                .thenReturn(List.of(CardMapper.toDomain(e)));

        DeckViewModel result = service.buildDecklist("1 Sol Ring");

        assertThat(result.getZones()).hasSize(1);
        assertThat(result.getCardsNotFound()).isEmpty();
    }

    // ------------------------------------------------------------
    // exportDecklist & resolveDecklistCards
    // ------------------------------------------------------------

    @Test
    @DisplayName("exportDecklist outputs Moxfield format ordered by zone and round-trips through parseLines")
    void exportDecklist_formatsZonesAndRoundTrips() {
        Card commander = card("Atraxa, Praetors' Voice", "c16", null, null, null, null, "28", "mythic", null);
        commander.setQuantity(1);
        commander.setLocation("command_zone");

        Card mainBolt = card("Lightning Bolt", "sta", null, null, null, null, "42", "rare", null);
        mainBolt.setQuantity(2);
        mainBolt.setLocation("mainboard");

        Card mainSignet = card("Arcane Signet", "c21", null, null, null, null, "234", "common", null);
        mainSignet.setQuantity(1);
        mainSignet.setLocation("mainboard");

        Card sideBolt = card("Lightning Bolt", "sta", null, null, null, null, "42", "rare", null);
        sideBolt.setQuantity(1);
        sideBolt.setLocation("sideboard");

        Deck deck = new Deck();
        deck.setCards(List.of(sideBolt, mainBolt, commander, mainSignet));

        String exported = service.exportDecklist(deck);

        assertThat(exported).isEqualTo("""
                Commander:
                1 Atraxa, Praetors' Voice (C16) 28

                Mainboard:
                1 Arcane Signet (C21) 234
                2 Lightning Bolt (STA) 42

                Sideboard:
                1 Lightning Bolt (STA) 42""");

        var parsed = service.parseLines(exported);
        assertThat(parsed).hasSize(4);
        assertThat(parsed).extracting(ParsedCardLine::zone)
                .containsExactly(DeckZone.COMMAND_ZONE, DeckZone.MAINBOARD, DeckZone.MAINBOARD, DeckZone.SIDEBOARD);
        assertThat(parsed).extracting(ParsedCardLine::name)
                .containsExactly("Atraxa, Praetors' Voice", "Arcane Signet", "Lightning Bolt", "Lightning Bolt");
    }

    @Test
    @DisplayName("resolveDecklistCards merges duplicate entries in the same zone while keeping separate zones")
    void resolveDecklistCards_mergesSameZoneAndSeparatesZones() {
        CardEntity bolt = new CardEntity();
        bolt.setId(UUID.randomUUID());
        bolt.setName("Lightning Bolt");
        bolt.setSetCode("sta");
        bolt.setSetType("core");
        bolt.setCollectorNumber("42");
        bolt.setTypeLine("Instant");
        bolt.setLang("en");

        when(cardApiClient.findAllPrintingsForName("lightning bolt"))
                .thenAnswer(inv -> List.of(CardMapper.toDomain(bolt)));
        when(cardApiClient.findAllPrintingsForName("unknown card")).thenReturn(List.of());

        String input = """
                Mainboard:
                1 Lightning Bolt (STA) 42
                2 Lightning Bolt (STA) 42
                Sideboard:
                1 Lightning Bolt (STA) 42
                1 Unknown Card
                """;

        var result = service.resolveDecklistCards(input);

        assertThat(result.cards()).hasSize(2);
        assertThat(result.cards().get(0).getLocation()).isEqualTo("mainboard");
        assertThat(result.cards().get(0).getQuantity()).isEqualTo(3);
        assertThat(result.cards().get(1).getLocation()).isEqualTo("sideboard");
        assertThat(result.cards().get(1).getQuantity()).isEqualTo(1);
        assertThat(result.cardsNotFound()).containsExactly("1 Unknown Card");
    }
}
