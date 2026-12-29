package com.dswan.mtg.client;

import com.dswan.mtg.domain.cards.Deck;
import com.dswan.mtg.domain.entity.UserLandGroupReportDto;
import com.dswan.mtg.domain.entity.UserProxyReportDto;
import com.dswan.mtg.domain.model.DeckStateForm;
import com.dswan.mtg.dto.DeckSummaryView;
import com.dswan.mtg.dto.MissingCardsPageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class DeckApiClient {

    private static final ParameterizedTypeReference<List<DeckSummaryView>> DECK_SUMMARY_LIST =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<UserLandGroupReportDto>> LAND_AUDIT_LIST =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<UserProxyReportDto>> PROXY_AUDIT_LIST =
            new ParameterizedTypeReference<>() {};

    private final MtgDataClientSupport support;

    public List<DeckSummaryView> getDeckSummaries() {
        List<DeckSummaryView> result = support.client().get()
                .uri(support.buildUri("/api/v1/decks/summaries"))
                .headers(support::applyForwardedAuthHeaders)
                .retrieve()
                .body(DECK_SUMMARY_LIST);
        return result == null ? List.of() : result;
    }

    public Deck getDeck(String deckId) {
        String encodedId = MtgDataClientSupport.encodePathSegment(deckId);
        return support.client().get()
                .uri(support.buildUri("/api/v1/decks/" + encodedId))
                .headers(support::applyForwardedAuthHeaders)
                .retrieve()
                .body(Deck.class);
    }

    public Deck saveDeck(Deck deck) {
        return support.client().post()
                .uri(support.buildUri("/api/v1/decks"))
                .headers(support::applyForwardedAuthHeaders)
                .contentType(MediaType.APPLICATION_JSON)
                .body(deck)
                .retrieve()
                .body(Deck.class);
    }

    public Deck saveDeckFromForm(DeckStateForm form) {
        return support.client().post()
                .uri(support.buildUri("/api/v1/decks/from-form"))
                .headers(support::applyForwardedAuthHeaders)
                .contentType(MediaType.APPLICATION_JSON)
                .body(form)
                .retrieve()
                .body(Deck.class);
    }

    public void deleteDeck(String deckId) {
        String encodedId = MtgDataClientSupport.encodePathSegment(deckId);
        support.client().delete()
                .uri(support.buildUri("/api/v1/decks/" + encodedId))
                .headers(support::applyForwardedAuthHeaders)
                .retrieve()
                .toBodilessEntity();
    }

    public List<UserLandGroupReportDto> getLandAudit() {
        List<UserLandGroupReportDto> result = support.client().get()
                .uri(support.buildUri("/api/v1/decks/audits/lands"))
                .headers(support::applyForwardedAuthHeaders)
                .retrieve()
                .body(LAND_AUDIT_LIST);
        return result == null ? List.of() : result;
    }

    public List<UserProxyReportDto> getProxyAudit() {
        List<UserProxyReportDto> result = support.client().get()
                .uri(support.buildUri("/api/v1/decks/audits/proxies"))
                .headers(support::applyForwardedAuthHeaders)
                .retrieve()
                .body(PROXY_AUDIT_LIST);
        return result == null ? List.of() : result;
    }

    public MissingCardsPageResponse getMissingCards(List<String> types,
                                                    List<UUID> deckIds,
                                                    int page,
                                                    int numSets) {
        Map<String, List<String>> params = new LinkedHashMap<>();
        if (types != null && !types.isEmpty()) {
            params.put("type", types);
        }
        if (deckIds != null && !deckIds.isEmpty()) {
            params.put("deckIds", deckIds.stream().map(UUID::toString).toList());
        }
        params.put("page", List.of(String.valueOf(page)));
        params.put("numSets", List.of(String.valueOf(numSets)));

        MissingCardsPageResponse response = support.client().get()
                .uri(support.buildUri("/api/v1/decks/missing", params))
                .headers(support::applyForwardedAuthHeaders)
                .retrieve()
                .body(MissingCardsPageResponse.class);
        return response == null ? new MissingCardsPageResponse(Map.of(), 0) : response;
    }
}
