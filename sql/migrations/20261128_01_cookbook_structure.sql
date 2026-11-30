BEGIN;

CREATE TABLE IF NOT EXISTS cookbooks (
    cookbook_id SERIAL PRIMARY KEY,
    public_id UUID NOT NULL DEFAULT gen_random_uuid() UNIQUE,
    user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    description TEXT,
    recipe_visibility_id INTEGER NOT NULL DEFAULT 2 REFERENCES recipe_visibility(recipe_visibility_id),
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_cookbooks_user_id ON cookbooks(user_id);
CREATE INDEX IF NOT EXISTS idx_cookbooks_visibility ON cookbooks(recipe_visibility_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_cookbooks_user_default ON cookbooks(user_id) WHERE is_default = TRUE;

CREATE TABLE IF NOT EXISTS cookbook_shares (
    cookbook_share_id SERIAL PRIMARY KEY,
    cookbook_id INTEGER NOT NULL REFERENCES cookbooks(cookbook_id) ON DELETE CASCADE,
    shared_user_id INTEGER REFERENCES users(user_id) ON DELETE CASCADE,
    shared_token_id UUID UNIQUE,
    access_level_id INTEGER NOT NULL REFERENCES access_levels(access_level_id),
    shared_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_cookbook_shares_cookbook_user UNIQUE (cookbook_id, shared_user_id)
);

CREATE INDEX IF NOT EXISTS idx_cookbook_shares_shared_user ON cookbook_shares(shared_user_id);

INSERT INTO cookbooks (user_id, title, description, recipe_visibility_id, is_default)
SELECT
    u.user_id,
    'My Saved Recipes',
    'Default personal cookbook',
    2,
    TRUE
FROM users u
WHERE NOT EXISTS (
    SELECT 1 FROM cookbooks c WHERE c.user_id = u.user_id AND c.is_default = TRUE
);

ALTER TABLE recipe_saves
    ADD COLUMN IF NOT EXISTS recipe_save_id SERIAL,
    ADD COLUMN IF NOT EXISTS cookbook_id INTEGER,
    ADD COLUMN IF NOT EXISTS added_by_user_id INTEGER;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'recipe_saves'
          AND column_name = 'user_id'
    ) THEN
        EXECUTE '
            UPDATE recipe_saves rs
            SET
                cookbook_id = c.cookbook_id,
                added_by_user_id = rs.user_id
            FROM cookbooks c
            WHERE c.user_id = rs.user_id
              AND c.is_default = TRUE
              AND rs.cookbook_id IS NULL
        ';
    END IF;
END $$;

ALTER TABLE recipe_saves
    ALTER COLUMN cookbook_id SET NOT NULL;

ALTER TABLE recipe_saves
    DROP CONSTRAINT IF EXISTS fk_recipe_saves_user;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'recipe_saves'
          AND column_name = 'user_id'
    ) THEN
        ALTER TABLE recipe_saves DROP CONSTRAINT IF EXISTS recipe_saves_pkey;
        ALTER TABLE recipe_saves DROP COLUMN user_id;
        ALTER TABLE recipe_saves ADD CONSTRAINT recipe_saves_pkey PRIMARY KEY (recipe_save_id);
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_recipe_saves_cookbook_recipe') THEN
        ALTER TABLE recipe_saves ADD CONSTRAINT uq_recipe_saves_cookbook_recipe UNIQUE (cookbook_id, recipe_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_recipe_saves_cookbook') THEN
        ALTER TABLE recipe_saves ADD CONSTRAINT fk_recipe_saves_cookbook FOREIGN KEY (cookbook_id) REFERENCES cookbooks(cookbook_id) ON DELETE CASCADE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_recipe_saves_added_by_user') THEN
        ALTER TABLE recipe_saves ADD CONSTRAINT fk_recipe_saves_added_by_user FOREIGN KEY (added_by_user_id) REFERENCES users(user_id) ON DELETE SET NULL;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_recipe_saves_recipe_id ON recipe_saves(recipe_id);

COMMIT;
