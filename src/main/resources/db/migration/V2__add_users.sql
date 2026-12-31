CREATE TABLE users (
    id         BIGSERIAL PRIMARY KEY,
    name       VARCHAR(80) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE workout_days
    ADD COLUMN user_id BIGINT REFERENCES users(id);

ALTER TABLE exercises
    ADD COLUMN user_id BIGINT REFERENCES users(id);

ALTER TABLE workout_sessions
    ADD COLUMN user_id BIGINT REFERENCES users(id);

-- Backfill pre-existing V1 rows only during an in-place upgrade; clean databases stay completely empty ([]).
DO $$
DECLARE
    migration_user_id BIGINT;
BEGIN
    IF EXISTS (SELECT 1 FROM workout_days)
       OR EXISTS (SELECT 1 FROM exercises)
       OR EXISTS (SELECT 1 FROM workout_sessions) THEN
        INSERT INTO users (name)
        VALUES ('Default User')
        RETURNING id INTO migration_user_id;

        UPDATE workout_days
        SET user_id = migration_user_id
        WHERE user_id IS NULL;

        UPDATE exercises
        SET user_id = migration_user_id
        WHERE user_id IS NULL;

        UPDATE workout_sessions
        SET user_id = migration_user_id
        WHERE user_id IS NULL;

        PERFORM setval(pg_get_serial_sequence('users', 'id'), (SELECT MAX(id) FROM users), TRUE);
    END IF;
END $$;

ALTER TABLE workout_days
    ALTER COLUMN user_id SET NOT NULL;

ALTER TABLE exercises
    ALTER COLUMN user_id SET NOT NULL;

ALTER TABLE workout_sessions
    ALTER COLUMN user_id SET NOT NULL;

-- Replace global uniqueness on workout_days with per-user uniqueness and enforce same-user parent day FKs.
ALTER TABLE workout_days
    DROP CONSTRAINT workout_days_name_key,
    DROP CONSTRAINT workout_days_rotation_order_key,
    ADD CONSTRAINT workout_days_user_id_name_key UNIQUE (user_id, name),
    ADD CONSTRAINT workout_days_user_id_rotation_order_key UNIQUE (user_id, rotation_order),
    ADD CONSTRAINT workout_days_id_user_id_key UNIQUE (id, user_id);

ALTER TABLE exercises
    DROP CONSTRAINT exercises_workout_day_id_fkey,
    ADD CONSTRAINT exercises_workout_day_user_fk
        FOREIGN KEY (workout_day_id, user_id) REFERENCES workout_days (id, user_id);

ALTER TABLE workout_sessions
    DROP CONSTRAINT workout_sessions_workout_day_id_fkey,
    ADD CONSTRAINT workout_sessions_workout_day_user_fk
        FOREIGN KEY (workout_day_id, user_id) REFERENCES workout_days (id, user_id);

-- Rebuild indexes for per-user isolation and concurrent active sessions.
DROP INDEX idx_one_active_session;
CREATE UNIQUE INDEX idx_one_active_session
    ON workout_sessions (user_id, status)
    WHERE status = 'IN_PROGRESS';

DROP INDEX idx_sessions_completed_at;
CREATE INDEX idx_sessions_completed_at
    ON workout_sessions (user_id, completed_at DESC NULLS LAST)
    WHERE status = 'COMPLETED';

CREATE INDEX idx_workout_days_user_active_order
    ON workout_days (user_id, rotation_order)
    WHERE is_active = TRUE;

CREATE INDEX idx_exercises_user_day
    ON exercises (user_id, workout_day_id);
