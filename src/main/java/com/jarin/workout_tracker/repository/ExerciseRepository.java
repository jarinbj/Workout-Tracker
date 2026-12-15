package com.jarin.workout_tracker.repository;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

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
                SELECT EXISTS (SELECT 1 FROM exercises WHERE id = :id AND is_active = TRUE)
                """;
        return jdbcClient.sql(sql)
                .param("id", id)
                .query(Boolean.class)
                .single();
    }
}
