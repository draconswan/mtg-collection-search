ALTER TABLE user_deck_cards
    ADD COLUMN IF NOT EXISTS checked_quantity INTEGER NOT NULL DEFAULT 0;

UPDATE user_deck_cards
SET checked_quantity = quantity
WHERE checked = TRUE AND checked_quantity = 0;
