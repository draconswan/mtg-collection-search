package com.dswan.mtg.model;

import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.domain.cards.Deck;
import com.dswan.mtg.domain.cards.DeckFormat;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DeckViewModelTest {

    @Test
    void buildsEdhrecUrlForSingleCommander() {
        Deck deck = deckWithCommanders(card("Atraxa, Praetors' Voice", "command_zone"));

        assertThat(DeckViewModel.resolveEdhrecUrl(deck, DeckFormat.COMMANDER))
                .isEqualTo("https://edhrec.com/commanders/atraxa-praetors-voice");
    }

    @Test
    void buildsSortedEdhrecUrlForPartnerCommanders() {
        Deck deck = deckWithCommanders(
                card("Tymna the Weaver", "command_zone"),
                card("Kraum, Ludevic's Opus", "command_zone")
        );

        assertThat(DeckViewModel.resolveEdhrecUrl(deck, DeckFormat.COMMANDER))
                .isEqualTo("https://edhrec.com/commanders/kraum-ludevics-opus-tymna-the-weaver");
    }

    @Test
    void usesCanonicalNameNotFlavorName() {
        Card card = card("Zilortha, Strength Incarnate", "command_zone");
        card.setLang("en");
        card.setFlavorName("Godzilla, King of the Monsters");
        Deck deck = deckWithCommanders(card);

        assertThat(DeckViewModel.resolveEdhrecUrl(deck, DeckFormat.COMMANDER))
                .isEqualTo("https://edhrec.com/commanders/zilortha-strength-incarnate");
    }

    @Test
    void slugifiesSpecialCharactersDiacriticsAndDoubleFacedCards() {
        assertThat(DeckViewModel.toEdhrecSlug("Lim-Dûl the Necromancer"))
                .isEqualTo("lim-dul-the-necromancer");
        assertThat(DeckViewModel.toEdhrecSlug("K'rrik, Son of Yawgmoth"))
                .isEqualTo("krrik-son-of-yawgmoth");
        assertThat(DeckViewModel.toEdhrecSlug("Esika, God of the Tree // The Prismatic Bridge"))
                .isEqualTo("esika-god-of-the-tree");
        assertThat(DeckViewModel.toEdhrecSlug("Minsc & Boo, Timeless Heroes"))
                .isEqualTo("minsc-boo-timeless-heroes");
    }

    @Test
    void returnsNullForNonCommanderFormatsOathbreakerAndEmptyCommandZone() {
        Deck withCommander = deckWithCommanders(card("The Ur-Dragon", "command_zone"));
        Deck withoutCommander = deckWithCommanders(card("Sol Ring", "mainboard"));

        assertThat(DeckViewModel.resolveEdhrecUrl(withCommander, DeckFormat.MODERN)).isNull();
        assertThat(DeckViewModel.resolveEdhrecUrl(withCommander, DeckFormat.OATHBREAKER)).isNull();
        assertThat(DeckViewModel.resolveEdhrecUrl(withoutCommander, DeckFormat.COMMANDER)).isNull();
    }

    private Deck deckWithCommanders(Card... cards) {
        Deck deck = new Deck();
        deck.setCards(List.of(cards));
        return deck;
    }

    private Card card(String name, String location) {
        Card card = new Card();
        card.setName(name);
        card.setLocation(location);
        return card;
    }
}
