BEGIN;

ALTER TABLE meal_plan_recipes
    ADD COLUMN IF NOT EXISTS recurrence_type VARCHAR(16) NOT NULL DEFAULT 'NONE',
    ADD COLUMN IF NOT EXISTS recurrence_end_date DATE NULL;

-- Migrate any legacy weekly template rows onto the corresponding date of the current week
UPDATE meal_plan_recipes mpr
SET scheduled_date = (DATE_TRUNC('week', CURRENT_DATE)::date + (mpr.day_of_week - 1)),
    recurrence_type = 'WEEKLY'
FROM meal_plans mp
WHERE mpr.meal_plan_id = mp.meal_plan_id
  AND mp.is_recurring = TRUE
  AND mpr.scheduled_date IS NULL
  AND mpr.day_of_week IS NOT NULL;

ALTER TABLE meal_plan_recipes
    DROP COLUMN IF EXISTS day_of_week;

ALTER TABLE meal_plans
    DROP COLUMN IF EXISTS is_recurring;

COMMIT;
