BEGIN;

-- 1. Flag ingredient vs. non-ingredient categories on global grocery_category
ALTER TABLE grocery_category
    ADD COLUMN IF NOT EXISTS is_ingredient_category BOOLEAN NOT NULL DEFAULT TRUE;

INSERT INTO grocery_category (category_name, display_order, is_ingredient_category)
VALUES
    ('Paper Goods & Household Cleaning', 160, FALSE),
    ('Health, Pharmacy & Personal Care', 170, FALSE),
    ('Pet Supplies', 180, FALSE)
ON CONFLICT (category_name) DO NOTHING;

-- 2. Standalone user-created categories (never tied to global categories; zero orphan risk)
CREATE TABLE IF NOT EXISTS user_category (
    user_category_id SERIAL PRIMARY KEY,
    user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    category_name TEXT NOT NULL,
    display_order INTEGER NOT NULL DEFAULT 500,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_category_user_name UNIQUE (user_id, category_name)
);

CREATE INDEX IF NOT EXISTS idx_user_category_user_id ON user_category(user_id);

-- 3. Per-user store layout profiles (e.g., Albertsons, Fred Meyer)
CREATE TABLE IF NOT EXISTS user_stores (
    store_id SERIAL PRIMARY KEY,
    public_id UUID NOT NULL DEFAULT gen_random_uuid() UNIQUE,
    user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    store_name TEXT NOT NULL,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_user_stores_user_id ON user_stores(user_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_user_stores_user_default ON user_stores(user_id) WHERE is_default = TRUE;

-- 4. Per-store aisle order & optional custom aisle name overrides
CREATE TABLE IF NOT EXISTS store_category_layouts (
    layout_id SERIAL PRIMARY KEY,
    store_id INTEGER NOT NULL REFERENCES user_stores(store_id) ON DELETE CASCADE,
    grocery_category_id INTEGER REFERENCES grocery_category(grocery_category_id) ON DELETE CASCADE,
    user_category_id INTEGER REFERENCES user_category(user_category_id) ON DELETE CASCADE,
    custom_category_name TEXT,
    display_order INTEGER NOT NULL,
    CONSTRAINT chk_store_layout_single_category CHECK (
        (grocery_category_id IS NOT NULL AND user_category_id IS NULL)
        OR (grocery_category_id IS NULL AND user_category_id IS NOT NULL)
    ),
    CONSTRAINT uq_store_layout_global_cat UNIQUE (store_id, grocery_category_id),
    CONSTRAINT uq_store_layout_user_cat UNIQUE (store_id, user_category_id)
);

CREATE INDEX IF NOT EXISTS idx_store_category_layouts_store_id ON store_category_layouts(store_id);

-- 5. Link shopping lists to an optional store layout & items to an optional standalone user category
ALTER TABLE shopping_lists
    ADD COLUMN IF NOT EXISTS store_id INTEGER REFERENCES user_stores(store_id) ON DELETE SET NULL;

ALTER TABLE shopping_list_items
    ADD COLUMN IF NOT EXISTS user_category_id INTEGER REFERENCES user_category(user_category_id) ON DELETE SET NULL;

COMMIT;
