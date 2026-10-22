ALTER TABLE workout_days
    DROP CONSTRAINT IF EXISTS workout_days_plan_id_fkey;

ALTER TABLE workout_plans
    ALTER COLUMN id TYPE VARCHAR(320),
    ALTER COLUMN user_id TYPE VARCHAR(255);

ALTER TABLE workout_days
    ALTER COLUMN plan_id TYPE VARCHAR(320);

ALTER TABLE workout_days
    ADD CONSTRAINT workout_days_plan_id_fkey
    FOREIGN KEY (plan_id) REFERENCES workout_plans(id) ON DELETE CASCADE;

ALTER TABLE training_sessions
    ALTER COLUMN user_id TYPE VARCHAR(255);

ALTER TABLE equipment_configs
    ALTER COLUMN user_id TYPE VARCHAR(255);
