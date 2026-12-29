package com.dswan.mtg.client;

import com.dswan.mtg.domain.cards.CollectionOverview;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CollectionApiClient {

    private final MtgDataClientSupport support;

    public CollectionOverview getOverview() {
        return support.client().get()
                .uri(support.buildUri("/api/v1/collection/overview"))
                .headers(support::applyForwardedAuthHeaders)
                .retrieve()
                .body(CollectionOverview.class);
    }
}
