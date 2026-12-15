package com.jarin.workout_tracker.repository;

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
}
