BEGIN;

CREATE TABLE IF NOT EXISTS user_store_shares (
    store_share_id   SERIAL PRIMARY KEY,
    store_id         INTEGER NOT NULL REFERENCES user_stores(store_id) ON DELETE CASCADE,
    shared_user_id   INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    access_level_id  INTEGER NOT NULL REFERENCES access_levels(access_level_id),
    shared_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_store_share UNIQUE (store_id, shared_user_id)
);

CREATE INDEX IF NOT EXISTS idx_user_store_shares_user ON user_store_shares(shared_user_id);

COMMIT;