package com.dswan.mtg.dto;

import java.util.UUID;

public interface UserCollectionDeckAssignmentProjection {
    Long getUserId();

    String getOracleId();

    UUID getDeckId();

    String getDeckName();

    Long getAssignedQuantity();
}