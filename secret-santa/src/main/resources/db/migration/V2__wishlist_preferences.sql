-- Wishlist rows become: Preference 1 (required), Preference 2, Preference 3 and multi-select categories.
-- Existing rows are kept: title -> preference1, link -> preference2, notes -> preference3.

ALTER TABLE wishlist_item ADD COLUMN preference1 VARCHAR(500);
ALTER TABLE wishlist_item ADD COLUMN preference2 VARCHAR(500);
ALTER TABLE wishlist_item ADD COLUMN preference3 VARCHAR(500);
ALTER TABLE wishlist_item ADD COLUMN categories VARCHAR(500);
ALTER TABLE wishlist_item ADD COLUMN other_category VARCHAR(100);

UPDATE wishlist_item
SET preference1 = SUBSTRING(title, 1, 500),
    preference2 = SUBSTRING(link, 1, 500),
    preference3 = SUBSTRING(notes, 1, 500);

ALTER TABLE wishlist_item ALTER COLUMN preference1 SET NOT NULL;

ALTER TABLE wishlist_item DROP COLUMN title;
ALTER TABLE wishlist_item DROP COLUMN link;
ALTER TABLE wishlist_item DROP COLUMN notes;
