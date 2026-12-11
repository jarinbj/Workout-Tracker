package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.EquipmentType;
import com.jarin.workout_tracker.domain.Exercise;
import com.jarin.workout_tracker.exception.DuplicateResourceException;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.repository.ExerciseRepository;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExerciseServiceTest {
    @Mock
    private ExerciseRepository exerciseRepository;

    @Mock
    private WorkoutDayRepository workoutDayRepository;

    @InjectMocks
    private ExerciseService exerciseService;

    @Test
    void validCreation() {
        when(workoutDayRepository.existsActiveById(1L)).thenReturn(true);
        Exercise expected = new Exercise(10L, 1L, "test", "testing", EquipmentType.BARBELL, "NOTES", true);

        when(exerciseRepository.createExercise(1L, "test", "testing", EquipmentType.BARBELL, "NOTES"))
                .thenReturn(expected);

        Exercise actual = exerciseService.createExercise(1L, "    test    ", " testing ", EquipmentType.BARBELL, "NOTES           ");

        assertEquals(expected, actual);
        verify(workoutDayRepository).existsActiveById(1L);
        verify(exerciseRepository).createExercise(1L, "test", "testing", EquipmentType.BARBELL, "NOTES");
    }

    @Test
    void missingOrInactiveWorkoutDay() {
        when(workoutDayRepository.existsActiveById(1L)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> exerciseService.createExercise(1L, "    test    ", " testing ", EquipmentType.BARBELL, "NOTES           "));


        verify(workoutDayRepository).existsActiveById(1L);
        verifyNoInteractions(exerciseRepository);
    }

    @Test
    void duplicateExercise() {
        when(workoutDayRepository.existsActiveById(1L)).thenReturn(true);

        when(exerciseRepository.createExercise(1L, "test", "testing", EquipmentType.BARBELL, "NOTES"))
                .thenThrow(new DuplicateKeyException("duplicate"));

        assertThrows(DuplicateResourceException.class, () -> exerciseService.createExercise(1L, "    test    ", " testing ", EquipmentType.BARBELL, "NOTES           "));

        verify(workoutDayRepository).existsActiveById(1L);
        verify(exerciseRepository).createExercise(1L, "test", "testing", EquipmentType.BARBELL, "NOTES");
    }
}