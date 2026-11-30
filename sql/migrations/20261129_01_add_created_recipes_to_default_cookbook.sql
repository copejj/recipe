BEGIN;

-- Ensure every user has a default personal cookbook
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

-- Add every user's created recipes into their default personal cookbook
INSERT INTO recipe_saves (cookbook_id, recipe_id, added_by_user_id, saved_at)
SELECT
    c.cookbook_id,
    r.recipe_id,
    r.user_id,
    r.created_at
FROM recipes r
JOIN cookbooks c ON c.user_id = r.user_id AND c.is_default = TRUE
ON CONFLICT (cookbook_id, recipe_id) DO NOTHING;

COMMIT;
