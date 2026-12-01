BEGIN;

INSERT INTO recipe_saves (cookbook_id, recipe_id, added_by_user_id)
SELECT c.cookbook_id, r.recipe_id, r.user_id
FROM recipes r
	JOIN cookbooks c ON c.user_id = r.user_id AND c.is_default = true
ON CONFLICT (cookbook_id, recipe_id) DO NOTHING;

COMMIT;
