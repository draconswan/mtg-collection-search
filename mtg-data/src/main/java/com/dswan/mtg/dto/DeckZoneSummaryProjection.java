package com.dswan.mtg.dto;

import java.util.UUID;

public interface DeckZoneSummaryProjection {

    UUID getDeckId();

    String getDeckName();

    String getDeckType();

    String getLocation();

    Long getQuantity();

    Long getCheckedQuantity();

    Long getProxyQuantity();

    String getColors();
}