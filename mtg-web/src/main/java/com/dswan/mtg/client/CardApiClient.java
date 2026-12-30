package com.dswan.mtg.client;

import com.dswan.mtg.domain.cards.Card;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CardApiClient {

    private static final ParameterizedTypeReference<List<Card>> CARD_LIST_TYPE = new ParameterizedTypeReference<>() {};

    private final MtgDataClientSupport support;

    public List<Card> findAllPrintingsForName(String name) {
        return support.getList("/api/v1/cards/printings", Map.of("name", List.of(name)), CARD_LIST_TYPE);
    }

    public List<Card> findAllPrintingsForNames(List<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        return support.postJsonForList("/api/v1/cards/printings/batch", names, CARD_LIST_TYPE);
    }
}
