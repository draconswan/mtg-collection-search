package com.dswan.mtg.dto;

import java.math.BigDecimal;
import java.util.UUID;

public interface UserCollectionSummaryProjection {
    Long getUserId();

    String getOracleId();

    UUID getCardId();

    String getCardName();

    String getScryfallURI();

    String getSetName();

    String getCollectorNumber();

    Long getOwnedQuantity();

    Long getAssignedQuantity();

    Long getUnassignedQuantity();

    BigDecimal getUnitPrice();

    BigDecimal getTotalValue();
}
