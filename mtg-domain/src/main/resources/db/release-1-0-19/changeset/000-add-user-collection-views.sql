CREATE OR REPLACE VIEW public.user_collection_deck_assignments_view AS
SELECT
    ucc.user_id,
    c.oracle_id,
    ud.id AS deck_id,
    ud.deckname AS deck_name,
    SUM(ucda.assigned_quantity)::bigint AS assigned_quantity
FROM public.user_card_deck_assignments ucda
JOIN public.user_card_collection ucc
    ON ucc.id = ucda.user_collection_id
JOIN public.card c
    ON c.id = ucc.card_id
JOIN public.user_decks ud
    ON ud.id = ucda.deck_id
   AND ud.user_id = ucc.user_id
WHERE c.oracle_id IS NOT NULL
GROUP BY ucc.user_id, c.oracle_id, ud.id, ud.deckname;

CREATE OR REPLACE VIEW public.user_collection_summary_view AS
WITH owned AS (
    SELECT
        ucc.user_id,
        ucc.card_id,
        c.oracle_id,
        MIN(c.name) AS card_name,
        MIN(c.scryfall_uri) as scryfall_uri,
        MIN(c.set_name) AS set_name,
        MIN(c.collector_number) AS collector_number,
        SUM(ucc.quantity)::bigint AS owned_quantity,
        (NULLIF(c.prices_list::jsonb ->> 'usd', ''))::numeric(12,2) AS unit_price
    FROM public.user_card_collection ucc
    JOIN public.card c
        ON c.id = ucc.card_id
    WHERE c.oracle_id IS NOT NULL
    GROUP BY
        ucc.user_id,
        ucc.card_id,
        c.oracle_id,
        c.prices_list
),
assigned AS (
    SELECT
        ucc.user_id,
        ucc.card_id,
        SUM(ucda.assigned_quantity)::bigint AS assigned_quantity
    FROM public.user_card_deck_assignments ucda
    JOIN public.user_card_collection ucc
        ON ucc.id = ucda.user_collection_id
    JOIN public.user_decks ud
        ON ud.id = ucda.deck_id
       AND ud.user_id = ucc.user_id
    GROUP BY
        ucc.user_id,
        ucc.card_id
)
SELECT
    o.user_id,
    o.oracle_id,
    o.card_name,
    o.scryfall_uri,
    o.owned_quantity,
    COALESCE(a.assigned_quantity, 0::bigint) AS assigned_quantity,
    o.owned_quantity - COALESCE(a.assigned_quantity, 0::bigint) AS unassigned_quantity,
    o.card_id,
    o.set_name,
    o.collector_number,
    o.unit_price,
    (o.owned_quantity * o.unit_price)::numeric(14,2) AS total_value
FROM owned o
LEFT JOIN assigned a
    ON a.user_id = o.user_id
   AND a.card_id = o.card_id;