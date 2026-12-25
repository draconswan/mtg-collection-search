package com.dswan.mtg.repository;

import com.dswan.mtg.dto.DeckZoneSummaryProjection;
import com.dswan.mtg.entity.DeckEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DeckRepository extends JpaRepository<DeckEntity, UUID> {

    String DECK_WITH_ID_NOT_FOUND = "Deck with id %s not found";

    List<DeckEntity> findByUserEntityId(Long userId);

    boolean existsByIdAndUserEntityId(UUID id, Long userId);

    @Query("""
            SELECT
                d.id AS deckId,
                d.deckName AS deckName,
                d.deckType AS deckType,
                dc.id.location AS location,
                COALESCE(SUM(dc.quantity), 0) AS quantity,
                COALESCE(SUM(
                    CASE WHEN dc.checked = true
                         THEN dc.quantity
                         ELSE 0
                    END
                ), 0) AS checkedQuantity,
                COALESCE(SUM(
                    CASE WHEN dc.proxy = true
                         THEN dc.quantity
                         ELSE 0
                    END
                ), 0) AS proxyQuantity,
                d.colors AS colors
            FROM DeckEntity d
            LEFT JOIN d.cards dc
            WHERE d.userEntity.id = :userId
            GROUP BY d.id, d.deckName, d.deckType,
                     d.colors, dc.id.location
            """)
    List<DeckZoneSummaryProjection> findDeckSummaries(
            @Param("userId") Long userId
    );
}