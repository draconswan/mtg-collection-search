package com.dswan.mtg.client;

import com.dswan.mtg.domain.cards.Card;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CardApiClient {

    private static final ParameterizedTypeReference<List<Card>> CARD_LIST_TYPE = new ParameterizedTypeReference<>() {};

    private final MtgDataClientSupport support;

    public List<Card> findAllPrintingsForName(String name) {
        List<Card> result = support.client().get()
                .uri(support.buildUri("/api/v1/cards/printings", Map.of("name", List.of(name))))
                .headers(support::applyForwardedAuthHeaders)
                .retrieve()
                .body(CARD_LIST_TYPE);
        return result == null ? List.of() : result;
    }

    public List<Card> findAllPrintingsForNames(List<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        List<Card> result = support.client().post()
                .uri(support.buildUri("/api/v1/cards/printings/batch"))
                .headers(support::applyForwardedAuthHeaders)
                .contentType(MediaType.APPLICATION_JSON)
                .body(names)
                .retrieve()
                .body(CARD_LIST_TYPE);
        return result == null ? List.of() : result;
    }
}
