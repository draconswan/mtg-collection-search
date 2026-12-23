package com.dswan.mtg.repository.collection;

import com.dswan.mtg.dto.UserCollectionDeckAssignmentProjection;
import com.dswan.mtg.dto.UserCollectionSummaryProjection;
import com.dswan.mtg.entity.UserCardCollectionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface UserCollectionQueriesRepository
        extends org.springframework.data.repository.Repository<UserCardCollectionEntity, UUID> {

    @Query(value = """
            SELECT
                user_id AS "userId",
                oracle_id AS "oracleId",
                card_name AS "cardName",
                scryfall_uri as "scryfallURI",
                owned_quantity AS "ownedQuantity",
                assigned_quantity AS "assignedQuantity",
                unassigned_quantity AS "unassignedQuantity",
                set_name AS "setName",
                collector_number AS "collectorNumber",
                unit_price AS "unitPrice",
                total_value AS "totalValue"
            FROM user_collection_summary_view
            WHERE user_id = :userId
            ORDER BY card_name, oracle_id
            """,
            countQuery = """
                    SELECT COUNT(*)
                    FROM user_collection_summary_view
                    WHERE user_id = :userId
                    """,
            nativeQuery = true)
    Page<UserCollectionSummaryProjection> findSummaryByUserId(
            @Param("userId") Long userId,
            Pageable pageable
    );

    @Query(value = """
            SELECT
                user_id AS "userId",
                oracle_id AS "oracleId",
                deck_id AS "deckId",
                deck_name AS "deckName",
                assigned_quantity AS "assignedQuantity"
            FROM user_collection_deck_assignments_view
            WHERE user_id = :userId
            ORDER BY deck_name
            """, nativeQuery = true)
    List<UserCollectionDeckAssignmentProjection> findAssignmentsByUserId(
            @Param("userId") Long userId
    );
}
