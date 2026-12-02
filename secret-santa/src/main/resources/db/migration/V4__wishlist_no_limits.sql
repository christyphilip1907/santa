-- Preference 1 is optional and wishlist texts have no length limit any more.

ALTER TABLE wishlist_item ALTER COLUMN preference1 DROP NOT NULL;
ALTER TABLE wishlist_item ALTER COLUMN preference1 SET DATA TYPE VARCHAR;
ALTER TABLE wishlist_item ALTER COLUMN preference2 SET DATA TYPE VARCHAR;
ALTER TABLE wishlist_item ALTER COLUMN preference3 SET DATA TYPE VARCHAR;
ALTER TABLE wishlist_item ALTER COLUMN other_category SET DATA TYPE VARCHAR;
