CREATE TABLE workout_days (
                              id             BIGSERIAL PRIMARY KEY,
                              name           VARCHAR(100) NOT NULL UNIQUE,
                              rotation_order INT NOT NULL UNIQUE CHECK (rotation_order > 0),
                              is_active      BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE exercises (
                           id             BIGSERIAL PRIMARY KEY,
                           workout_day_id BIGINT NOT NULL REFERENCES workout_days(id),
                           name           VARCHAR(120) NOT NULL,
                           muscle_group   VARCHAR(60) NOT NULL,
                           equipment_type VARCHAR(30) NOT NULL,
                           default_notes  TEXT,
                           is_active      BOOLEAN NOT NULL DEFAULT TRUE,

                           UNIQUE (workout_day_id, name)
);

CREATE TABLE workout_sessions (
                                  id             BIGSERIAL PRIMARY KEY,
                                  workout_day_id BIGINT NOT NULL REFERENCES workout_days(id),
                                  status         VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS'
                                      CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'ABANDONED')),
                                  started_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                                  completed_at   TIMESTAMPTZ NULL,
                                  notes          TEXT NULL,

                                  CHECK (completed_at IS NULL OR completed_at >= started_at),
                                  CHECK (status <> 'COMPLETED' OR completed_at IS NOT NULL)
);

CREATE TABLE exercise_sets (
                               id               BIGSERIAL PRIMARY KEY,
                               session_id       BIGINT NOT NULL REFERENCES workout_sessions(id) ON DELETE CASCADE,
                               exercise_id      BIGINT NOT NULL REFERENCES exercises(id),
                               set_number       INT NOT NULL CHECK (set_number > 0),
                               weight_lbs       NUMERIC(6,2) NULL CHECK (weight_lbs >= 0),
                               reps             INT NULL CHECK (reps > 0),
                               duration_seconds INT NULL CHECK (duration_seconds > 0),
                               logged_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                               UNIQUE (session_id, exercise_id, set_number)
);

-- Indexes
CREATE INDEX idx_sessions_completed_at
    ON workout_sessions (completed_at DESC NULLS LAST)
    WHERE status = 'COMPLETED';

CREATE UNIQUE INDEX idx_one_active_session
    ON workout_sessions (status)
    WHERE status = 'IN_PROGRESS';

CREATE INDEX idx_sets_exercise_session
    ON exercise_sets (exercise_id, session_id);