package com.dswan.mtg.client;

import com.dswan.mtg.domain.cards.CollectionOverview;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CollectionApiClient {

    private final MtgDataClientSupport support;

    public CollectionOverview getOverview() {
        return support.get("/api/v1/collection/overview", CollectionOverview.class);
    }
}
