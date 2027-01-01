package com.jarin.workout_tracker.repository;

import com.jarin.workout_tracker.domain.ExerciseHistoryEntry;
import com.jarin.workout_tracker.domain.ExerciseSet;
import com.jarin.workout_tracker.domain.LastCompletedExerciseSet;
import com.jarin.workout_tracker.domain.SessionSetDetail;
import com.jarin.workout_tracker.domain.SessionStats;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public class ExerciseSetRepository {
    private final JdbcClient jdbcClient;

    public ExerciseSetRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public int findNextSetNumber(Long sessionId, Long exerciseId) {
        String sql = """
                SELECT COALESCE(MAX(set_number), 0) + 1
                FROM exercise_sets
                WHERE session_id = :sessionId
                  AND exercise_id = :exerciseId
                """;
        return jdbcClient.sql(sql)
                .param("sessionId", sessionId)
                .param("exerciseId", exerciseId)
                .query(Integer.class)
                .single();
    }

    public Optional<BigDecimal> findRunningPrE1rm(Long userId, Long exerciseId) {
        String sql = """
                SELECT ROUND(MAX(CASE WHEN es.reps = 1 THEN es.weight_lbs ELSE es.weight_lbs * (30.0 + es.reps) / 30.0 END), 2)
                FROM exercise_sets es
                JOIN workout_sessions ws ON ws.id = es.session_id
                WHERE es.exercise_id = :exerciseId
                  AND ws.user_id = :userId
                  AND es.weight_lbs IS NOT NULL
                  AND es.weight_lbs > 0
                  AND es.reps IS NOT NULL
                  AND ws.status IN ('COMPLETED', 'IN_PROGRESS')
                HAVING COUNT(*) FILTER (WHERE ws.status = 'COMPLETED') > 0
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("exerciseId", exerciseId)
                .query(BigDecimal.class)
                .optional();
    }

    public ExerciseSet createSet(
            Long sessionId,
            Long exerciseId,
            int setNumber,
            BigDecimal weightLbs,
            Integer reps,
            Integer durationSeconds
    ) {
        String sql = """
                INSERT INTO exercise_sets (session_id, exercise_id, set_number, weight_lbs, reps, duration_seconds, logged_at)
                VALUES (:sessionId, :exerciseId, :setNumber, :weightLbs, :reps, :durationSeconds, NOW())
                RETURNING id, session_id, exercise_id, set_number, weight_lbs, reps, duration_seconds, logged_at
                """;
        return jdbcClient.sql(sql)
                .param("sessionId", sessionId)
                .param("exerciseId", exerciseId)
                .param("setNumber", setNumber)
                .param("weightLbs", weightLbs)
                .param("reps", reps)
                .param("durationSeconds", durationSeconds)
                .query(ExerciseSet.class)
                .single();
    }

    public SessionStats getSessionStats(Long userId, Long sessionId) {
        String sql = """
                SELECT COUNT(*) AS total_sets,
                       COALESCE(SUM(es.weight_lbs * es.reps), 0) AS total_volume
                FROM exercise_sets es
                JOIN workout_sessions ws ON ws.id = es.session_id
                WHERE es.session_id = :sessionId
                  AND ws.user_id = :userId
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("sessionId", sessionId)
                .query(SessionStats.class)
                .single();
    }

    public List<LastCompletedExerciseSet> findLastCompletedSetsForWorkoutDay(Long userId, Long workoutDayId) {
        String sql = """
                        WITH ranked_sets AS (
                            SELECT
                            es.exercise_id, es.session_id, ws.completed_at, es.set_number, es.weight_lbs, es.reps, es.duration_seconds,
                                DENSE_RANK() OVER (
                                    PARTITION BY es.exercise_id
                                    ORDER BY ws.completed_at DESC, es.session_id DESC
                                ) AS session_rank
                            FROM exercise_sets es
                            JOIN workout_sessions ws ON ws.id = es.session_id
                            JOIN exercises e ON e.id = es.exercise_id
                            WHERE ws.status = 'COMPLETED'
                              AND ws.user_id = :userId
                              AND e.user_id = :userId
                              AND e.workout_day_id = :workoutDayId
                              AND e.is_active = TRUE
                        )
                        SELECT
                        exercise_id, session_id, completed_at, set_number, weight_lbs, reps, duration_seconds
                        FROM ranked_sets
                        WHERE session_rank = 1
                        ORDER BY exercise_id ASC, set_number ASC
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("workoutDayId", workoutDayId)
                .query(LastCompletedExerciseSet.class)
                .list();
    }

    public List<ExerciseHistoryEntry> findExerciseHistory(Long userId, Long exerciseId) {
        String sql = """
                WITH session_aggregates AS (
                    SELECT
                        ws.id AS session_id,
                        ws.completed_at,
                        wd.name AS workout_day_name,
                        COUNT(es.id) AS set_count,
                        MAX(es.weight_lbs) AS top_weight_lbs,
                        SUM(es.weight_lbs * es.reps) AS raw_volume_lbs,
                        MAX(es.duration_seconds) AS top_duration_seconds,
                        SUM(es.duration_seconds) AS total_duration_seconds
                    FROM exercise_sets es
                    JOIN workout_sessions ws ON ws.id = es.session_id
                    JOIN workout_days wd ON wd.id = ws.workout_day_id
                    WHERE es.exercise_id = :exerciseId
                      AND ws.user_id = :userId
                      AND wd.user_id = :userId
                      AND ws.status = 'COMPLETED'
                    GROUP BY ws.id, ws.completed_at, wd.name
                )
                SELECT
                    session_id,
                    completed_at,
                    workout_day_name,
                    set_count,
                    top_weight_lbs,
                    COALESCE(raw_volume_lbs, 0) AS total_volume_lbs,
                    CASE WHEN top_weight_lbs IS NOT NULL THEN
                        top_weight_lbs - LAG(top_weight_lbs) OVER (
                            PARTITION BY (top_weight_lbs IS NOT NULL)
                            ORDER BY completed_at ASC, session_id ASC
                        )
                    END AS top_weight_delta_lbs,
                    CASE WHEN raw_volume_lbs IS NOT NULL THEN
                        raw_volume_lbs - LAG(raw_volume_lbs) OVER (
                            PARTITION BY (raw_volume_lbs IS NOT NULL)
                            ORDER BY completed_at ASC, session_id ASC
                        )
                    END AS volume_delta_lbs,
                    top_duration_seconds,
                    total_duration_seconds,
                    CASE WHEN top_duration_seconds IS NOT NULL THEN
                        top_duration_seconds - LAG(top_duration_seconds) OVER (
                            PARTITION BY (top_duration_seconds IS NOT NULL)
                            ORDER BY completed_at ASC, session_id ASC
                        )
                    END AS top_duration_delta_seconds
                FROM session_aggregates
                ORDER BY completed_at ASC, session_id ASC
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("exerciseId", exerciseId)
                .query(ExerciseHistoryEntry.class)
                .list();
    }

    public List<SessionSetDetail> findSetsBySessionId(Long userId, Long sessionId) {
        String sql = """
                SELECT es.id,
                       es.exercise_id,
                       e.name AS exercise_name,
                       e.muscle_group,
                       e.equipment_type,
                       es.set_number,
                       es.weight_lbs,
                       es.reps,
                       es.duration_seconds,
                       es.logged_at
                FROM exercise_sets es
                JOIN workout_sessions ws ON ws.id = es.session_id
                JOIN exercises e ON e.id = es.exercise_id
                WHERE es.session_id = :sessionId
                  AND ws.user_id = :userId
                  AND e.user_id = :userId
                ORDER BY es.logged_at ASC, es.id ASC
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("sessionId", sessionId)
                .query(SessionSetDetail.class)
                .list();
    }

    public int deleteByIdAndSessionId(Long userId, Long sessionId, Long setId) {
        String sql = """
                DELETE FROM exercise_sets es
                USING workout_sessions ws
                WHERE es.session_id = ws.id
                  AND es.id = :setId
                  AND es.session_id = :sessionId
                  AND ws.user_id = :userId
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("sessionId", sessionId)
                .param("setId", setId)
                .update();
    }
}
