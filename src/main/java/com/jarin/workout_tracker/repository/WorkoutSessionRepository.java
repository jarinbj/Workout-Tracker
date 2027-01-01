package com.jarin.workout_tracker.repository;

import com.jarin.workout_tracker.domain.SessionHeader;
import com.jarin.workout_tracker.domain.SessionStatus;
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

    public WorkoutSession createSession(Long userId, Long workoutDayId, String notes) {
        String sql = """
                INSERT INTO workout_sessions (user_id, workout_day_id, notes)
                VALUES (:userId, :workoutDayId, :notes)
                RETURNING id, workout_day_id, status, started_at, completed_at, notes
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("workoutDayId", workoutDayId)
                .param("notes", notes)
                .query(WorkoutSession.class)
                .single();
    }

    public Optional<WorkoutSession> findById(Long userId, Long id) {
        String sql = """
                SELECT id, workout_day_id, status, started_at, completed_at, notes
                FROM workout_sessions
                WHERE id = :id
                  AND user_id = :userId
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .query(WorkoutSession.class)
                .optional();
    }

    public Optional<WorkoutSession> findByIdForUpdate(Long userId, Long id) {
        String sql = """
                SELECT id, workout_day_id, status, started_at, completed_at, notes
                FROM workout_sessions
                WHERE id = :id
                  AND user_id = :userId
                FOR UPDATE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .query(WorkoutSession.class)
                .optional();
    }

    public Optional<SessionHeader> findByIdWithWorkoutDay(Long userId, Long id) {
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
                  AND ws.user_id = :userId
                  AND wd.user_id = :userId
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("userId", userId)
                .query(SessionHeader.class)
                .optional();
    }

    public Optional<WorkoutSession> completeSession(Long userId, Long id, boolean updateNotes, String notes) {
        return transitionActiveSessionStatus(userId, id, SessionStatus.COMPLETED, updateNotes, notes);
    }

    public Optional<WorkoutSession> abandonSession(Long userId, Long id, boolean updateNotes, String notes) {
        return transitionActiveSessionStatus(userId, id, SessionStatus.ABANDONED, updateNotes, notes);
    }

    private Optional<WorkoutSession> transitionActiveSessionStatus(
            Long userId,
            Long id,
            SessionStatus targetStatus,
            boolean updateNotes,
            String notes
    ) {
        String sql = """
                UPDATE workout_sessions
                SET status = :targetStatus,
                    completed_at = GREATEST(NOW(), started_at),
                    notes = CASE WHEN :updateNotes THEN :notes ELSE notes END
                WHERE id = :id
                  AND user_id = :userId
                  AND status = 'IN_PROGRESS'
                RETURNING id, workout_day_id, status, started_at, completed_at, notes
                """;
        return jdbcClient.sql(sql)
                .param("targetStatus", targetStatus.name())
                .param("updateNotes", updateNotes)
                .param("notes", notes)
                .param("id", id)
                .param("userId", userId)
                .query(WorkoutSession.class)
                .optional();
    }

    public boolean existsActiveSessionForWorkoutDay(Long userId, Long workoutDayId) {
        String sql = """
                SELECT EXISTS (
                    SELECT 1
                    FROM workout_sessions
                    WHERE user_id = :userId
                      AND workout_day_id = :workoutDayId
                      AND status = 'IN_PROGRESS'
                )
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("workoutDayId", workoutDayId)
                .query(Boolean.class)
                .single();
    }

    public Optional<WorkoutSession> findActiveSession(Long userId) {
        String sql = """
                SELECT id, workout_day_id, status, started_at, completed_at, notes
                FROM workout_sessions
                WHERE user_id = :userId
                  AND status = 'IN_PROGRESS'
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .query(WorkoutSession.class)
                .optional();
    }

    public Optional<Integer> findLatestCompletedRotationOrder(Long userId) {
        String sql = """
                SELECT wd.rotation_order
                FROM workout_days wd
                JOIN workout_sessions ws ON wd.id = ws.workout_day_id
                WHERE ws.user_id = :userId
                  AND wd.user_id = :userId
                  AND ws.status = 'COMPLETED'
                ORDER BY ws.completed_at DESC, ws.id DESC
                LIMIT 1
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .query(Integer.class)
                .optional();
    }
}
