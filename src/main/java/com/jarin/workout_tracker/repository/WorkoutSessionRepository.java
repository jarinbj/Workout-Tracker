package com.jarin.workout_tracker.repository;

import com.jarin.workout_tracker.domain.SessionHeader;
import com.jarin.workout_tracker.domain.WorkoutSession;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class WorkoutSessionRepository {

    private final JdbcClient jdbcClient;

    public WorkoutSessionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public WorkoutSession createSession(Long workoutDayId, String notes)
    {
        String sql = """
                INSERT INTO workout_sessions (workout_day_id, notes)
                VALUES (:workoutDayId,:notes)
                RETURNING id, workout_day_id, status, started_at, completed_at, notes
                """;
        return jdbcClient.sql(sql)
                .param("workoutDayId", workoutDayId)
                .param("notes", notes)
                .query(WorkoutSession.class)
                .single();
    }
    public Optional<WorkoutSession> findById(Long id)
    {
        String sql = """
                SELECT id, workout_day_id, status, started_at, completed_at, notes FROM workout_sessions WHERE id = :id
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(WorkoutSession.class)
                .optional();
    }

    public Optional<WorkoutSession> findByIdForUpdate(Long id)
    {
        String sql = """
                SELECT id, workout_day_id, status, started_at, completed_at, notes
                FROM workout_sessions
                WHERE id = :id
                FOR UPDATE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(WorkoutSession.class)
                .optional();
    }

    public Optional<SessionHeader> findByIdWithWorkoutDay(Long id)
    {
        String sql = """
                SELECT ws.id,
                       ws.workout_day_id,
                       wd.name AS workout_day_name,
                       ws.status,
                       ws.started_at,
                       ws.completed_at,
                       ws.notes
                FROM workout_sessions ws
                JOIN workout_days wd ON wd.id = ws.workout_day_id
                WHERE ws.id = :id
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(SessionHeader.class)
                .optional();
    }

    public Optional<WorkoutSession> completeSession(Long id, boolean updateNotes, String notes)
    {
        String sql = """
                UPDATE workout_sessions set status = 'COMPLETED', completed_at = now(), notes = CASE WHEN :updateNotes THEN :notes ELSE notes END
                WHERE id = :id
                AND status = 'IN_PROGRESS'
                RETURNING id, workout_day_id, status, started_at, completed_at, notes
                """;
        return jdbcClient.sql(sql)
                .param("updateNotes", updateNotes)
                .param("notes", notes)
                .param("id", id)
                .query(WorkoutSession.class)
                .optional();
    }

    public Optional<WorkoutSession> abandonSession(Long id, boolean updateNotes, String notes)
    {
        String sql = """
                UPDATE workout_sessions set status = 'ABANDONED', completed_at = now(), notes = CASE WHEN :updateNotes THEN :notes ELSE notes END
                WHERE id = :id
                AND status = 'IN_PROGRESS'
                RETURNING id, workout_day_id, status, started_at, completed_at, notes
                """;
        return jdbcClient.sql(sql)
                .param("updateNotes", updateNotes)
                .param("notes", notes)
                .param("id", id)
                .query(WorkoutSession.class)
                .optional();
    }

    public boolean existsActiveSessionForWorkoutDay(Long workoutDayId) {
        String sql = """
                SELECT EXISTS (
                    SELECT 1
                    FROM workout_sessions
                    WHERE workout_day_id = :workoutDayId
                      AND status = 'IN_PROGRESS'
                )
                """;
        return jdbcClient.sql(sql)
                .param("workoutDayId", workoutDayId)
                .query(Boolean.class)
                .single();
    }

    public Optional<WorkoutSession> findActiveSession()
    {
        String sql = """
                SELECT id, workout_day_id, status, started_at, completed_at, notes FROM workout_sessions WHERE status = 'IN_PROGRESS'
                """;
        return jdbcClient.sql(sql)
                .query(WorkoutSession.class)
                .optional();
    }

    public Optional<Integer> findLatestCompletedRotationOrder()
    {
        String sql = """
                SELECT wd.rotation_order FROM workout_days wd
                JOIN workout_sessions ws ON wd.id = ws.workout_day_id
                WHERE ws.status = 'COMPLETED'
                ORDER BY ws.completed_at DESC, ws.id DESC limit 1
                """;
        return jdbcClient.sql(sql)
                .query(Integer.class)
                .optional();
    }
}
