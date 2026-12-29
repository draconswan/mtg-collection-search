package com.dswan.mtg.dto;

import java.util.List;
import java.util.Map;

public record MissingCardsPageResponse(
        Map<String, List<UncheckedCardView>> groupedBySet,
        int totalPages
) {}
