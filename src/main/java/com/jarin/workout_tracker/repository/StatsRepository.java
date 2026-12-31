package com.jarin.workout_tracker.repository;

import com.jarin.workout_tracker.domain.MuscleGroupVolume;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

@Repository
public class StatsRepository {

    private final JdbcClient jdbcClient;

    public StatsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<MuscleGroupVolume> findWeeklyVolume(Long userId, Instant windowStart, Instant windowEnd, int minSets) {
        String sql = """
                WITH completed_sets_in_window AS (
                    SELECT
                        es.id AS set_id,
                        es.exercise_id,
                        es.weight_lbs,
                        es.reps
                    FROM exercise_sets es
                    JOIN workout_sessions ws ON ws.id = es.session_id
                    WHERE ws.user_id = :userId
                      AND ws.status = 'COMPLETED'
                      AND ws.completed_at >= :windowStart
                      AND ws.completed_at < :windowEnd
                )
                SELECT
                    e.muscle_group,
                    COUNT(c.set_id) AS total_sets,
                    COALESCE(SUM(c.weight_lbs * c.reps), 0) AS total_volume_lbs
                FROM exercises e
                JOIN workout_days wd ON wd.id = e.workout_day_id
                LEFT JOIN completed_sets_in_window c ON c.exercise_id = e.id
                WHERE e.user_id = :userId
                  AND wd.user_id = :userId
                  AND ((e.is_active = TRUE AND wd.is_active = TRUE) OR c.set_id IS NOT NULL)
                GROUP BY e.muscle_group
                HAVING COUNT(c.set_id) >= :minSets
                ORDER BY total_volume_lbs DESC, total_sets DESC, e.muscle_group ASC
                """;
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("windowStart", windowStart.atOffset(ZoneOffset.UTC))
                .param("windowEnd", windowEnd.atOffset(ZoneOffset.UTC))
                .param("minSets", minSets)
                .query(MuscleGroupVolume.class)
                .list();
    }
}
