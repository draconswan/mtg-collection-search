package com.dswan.mtg.repository;

import com.dswan.mtg.entity.CardEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface CardRepository extends JpaRepository<CardEntity, UUID> {
    String CARD_WITH_ID_NOT_FOUND = "Card with id %s not found";

    @Query(value = """
            WITH matched AS (
                SELECT *
                FROM card c
                WHERE lower(c.name) = lower(:cardName)
                    OR lower(split_part(c.name, ' // ', 1)) = lower(:cardName)
                    OR (c.layout IS DISTINCT FROM 'prepare' AND c.layout IS DISTINCT FROM 'adventure' AND lower(split_part(c.name, ' // ', 2)) = lower(:cardName))
                    OR lower(c.flavor_name) = lower(:cardName)
                    OR lower(split_part(c.flavor_name, ' // ', 1)) = lower(:cardName)
                    OR (c.layout IS DISTINCT FROM 'prepare' AND c.layout IS DISTINCT FROM 'adventure' AND lower(split_part(c.flavor_name, ' // ', 2)) = lower(:cardName))
                    OR lower(c.printed_name) = lower(:cardName)
                    OR lower(split_part(c.printed_name, ' // ', 1)) = lower(:cardName)
                    OR (c.layout IS DISTINCT FROM 'prepare' AND c.layout IS DISTINCT FROM 'adventure' AND lower(split_part(c.printed_name, ' // ', 2)) = lower(:cardName))
            )
            SELECT DISTINCT ON (set_code, collector_number)
                   *
            FROM matched
            ORDER BY
                set_code,
                collector_number,
                CASE
                    WHEN lang = 'en' THEN 1
                    WHEN lang = 'ja' THEN 2
                    ELSE 3
                END,
                id
            """, nativeQuery = true)
    List<CardEntity> findAllPrintingsForCardName(@Param("cardName") String cardName);


    @Query(value = """
            WITH matched AS (
                SELECT *
                FROM card c
                WHERE (
                        (
                            (c.layout IS DISTINCT FROM 'prepare' AND c.layout IS DISTINCT FROM 'adventure')
                            OR POSITION('//' IN :namePart) > 0
                        )
                        AND (
                            lower(c.name) LIKE lower(CONCAT('%', :namePart, '%')) ESCAPE '\\'
                            OR lower(c.flavor_name) LIKE lower(CONCAT('%', :namePart, '%')) ESCAPE '\\'
                            OR lower(c.printed_name) LIKE lower(CONCAT('%', :namePart, '%')) ESCAPE '\\'
                        )
                    )
                   OR lower(split_part(c.name, ' // ', 1)) LIKE lower(CONCAT('%', :namePart, '%')) ESCAPE '\\'
                   OR lower(split_part(c.flavor_name, ' // ', 1)) LIKE lower(CONCAT('%', :namePart, '%')) ESCAPE '\\'
                   OR lower(split_part(c.printed_name, ' // ', 1)) LIKE lower(CONCAT('%', :namePart, '%')) ESCAPE '\\'
            )
            SELECT DISTINCT ON (set_code, collector_number)
                   *
            FROM matched
            ORDER BY
                set_code,
                collector_number,
                CASE
                    WHEN lang = 'en' THEN 1
                    WHEN lang = 'ja' THEN 2
                    ELSE 3
                END,
                id
            """, nativeQuery = true)
    List<CardEntity> findAllPrintingsByPartialName(@Param("namePart") String namePart);

    List<CardEntity> findByOracleId(String oracleId);

    @Query(value = """
            SELECT DISTINCT ON (set_code, collector_number)
                   *
            FROM card
            WHERE oracle_id = :oracleId
            ORDER BY
                set_code,
                collector_number,
                CASE
                    WHEN lang = 'en' THEN 1
                    WHEN lang = 'ja' THEN 2
                    ELSE 3
                END,
                id
            """, nativeQuery = true)
    List<CardEntity> findDistinctPrintingsByOracleId(@Param("oracleId") String oracleId);
}
