BEGIN;

CREATE TABLE IF NOT EXISTS user_recipe_notes (
    user_recipe_note_id SERIAL PRIMARY KEY,
    user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    recipe_id INTEGER NOT NULL REFERENCES recipes(recipe_id) ON DELETE CASCADE,
    try_status VARCHAR(20) NOT NULL DEFAULT 'HAVENT_TRIED'
        CHECK (try_status IN ('TRY_AGAIN', 'HAVENT_TRIED', 'NOT_AGAIN')),
    private_note TEXT,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_recipe_notes_user_recipe UNIQUE (user_id, recipe_id)
);

CREATE INDEX IF NOT EXISTS idx_user_recipe_notes_user_id
    ON user_recipe_notes (user_id);

COMMIT;
