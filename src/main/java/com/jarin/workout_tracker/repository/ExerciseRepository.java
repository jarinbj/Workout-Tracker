package com.jarin.workout_tracker.repository;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.domain.ExerciseCatalogItem;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class ExerciseRepository {

    private final JdbcClient jdbcClient;

    public ExerciseRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Exercise createExercise(
            Long workoutDayId,
            String name,
            String muscleGroup,
            EquipmentType equipmentType,
            String defaultNotes
    ) {
        String sql = """
                INSERT INTO exercises (workout_day_id, name, muscle_group, equipment_type, default_notes)
                VALUES (:workoutDayId,:name,:muscleGroup,:equipmentType,:defaultNotes)
                RETURNING id, workout_day_id, name, muscle_group, equipment_type, default_notes, is_active
                """;
        return jdbcClient.sql(sql)
                .param("workoutDayId", workoutDayId)
                .param("name", name)
                .param("muscleGroup", muscleGroup)
                .param("equipmentType", equipmentType.name())
                .param("defaultNotes", defaultNotes)
                .query(Exercise.class)
                .single();
    }

    public boolean existsActiveById(Long id) {
        String sql = """
                SELECT EXISTS (
                    SELECT 1
                    FROM exercises e
                    JOIN workout_days wd ON wd.id = e.workout_day_id
                    WHERE e.id = :id
                      AND e.is_active = TRUE
                      AND wd.is_active = TRUE
                )
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    public Optional<Exercise> findByIdForUpdate(Long id) {
        String sql = """
                SELECT id, workout_day_id, name, muscle_group, equipment_type, default_notes, is_active
                FROM exercises
                WHERE id = :id
                FOR UPDATE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(Exercise.class)
                .optional();
    }

    public Exercise updateExercise(
            Long id,
            Long workoutDayId,
            String name,
            String muscleGroup,
            EquipmentType equipmentType,
            String defaultNotes,
            boolean isActive
    ) {
        String sql = """
                UPDATE exercises
                SET workout_day_id = :workoutDayId,
                    name = :name,
                    muscle_group = :muscleGroup,
                    equipment_type = :equipmentType,
                    default_notes = :defaultNotes,
                    is_active = :isActive
                WHERE id = :id
                RETURNING id, workout_day_id, name, muscle_group, equipment_type, default_notes, is_active
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .param("workoutDayId", workoutDayId)
                .param("name", name)
                .param("muscleGroup", muscleGroup)
                .param("equipmentType", equipmentType.name())
                .param("defaultNotes", defaultNotes)
                .param("isActive", isActive)
                .query(Exercise.class)
                .single();
    }

    public Optional<Exercise> findActiveById(Long id) {
        String sql = """
                SELECT id, workout_day_id, name, muscle_group, equipment_type, default_notes, is_active
                FROM exercises
                WHERE id = :id
                  AND is_active = TRUE
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(Exercise.class)
                .optional();
    }

    public List<Exercise> findAllActiveByWorkoutDayId(Long workoutDayId) {
        String sql = """
                SELECT id, workout_day_id, name, muscle_group, equipment_type, default_notes, is_active
                FROM exercises
                WHERE is_active = TRUE
                AND workout_day_id = :workoutDayId
                ORDER BY id ASC
                """;
        return jdbcClient.sql(sql)
                .param("workoutDayId", workoutDayId)
                .query(Exercise.class)
                .list();
    }

    public List<ExerciseCatalogItem> findAllActiveWithWorkoutDay() {
        String sql = """
                SELECT e.id,
                       e.workout_day_id,
                       wd.name AS workout_day_name,
                       e.name,
                       e.muscle_group,
                       e.equipment_type,
                       e.default_notes,
                       e.is_active
                FROM exercises e
                JOIN workout_days wd ON wd.id = e.workout_day_id
                WHERE e.is_active = TRUE
                  AND wd.is_active = TRUE
                ORDER BY wd.rotation_order ASC, e.name ASC
                """;
        return jdbcClient.sql(sql)
                .query(ExerciseCatalogItem.class)
                .list();
    }
}
