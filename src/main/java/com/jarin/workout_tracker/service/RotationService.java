package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.NextRotation;
import com.jarin.workout_tracker.domain.WorkoutDay;
import com.jarin.workout_tracker.domain.WorkoutDayLastSession;
import com.jarin.workout_tracker.domain.WorkoutSession;
import com.jarin.workout_tracker.exception.ResourceNotFoundException;
import com.jarin.workout_tracker.repository.WorkoutDayRepository;
import com.jarin.workout_tracker.repository.WorkoutSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class RotationService {
    private final WorkoutDayRepository workoutDayRepository;
    private final WorkoutSessionRepository workoutSessionRepository;
    private final WorkoutDayService workoutDayService;

    public RotationService(
            WorkoutDayRepository workoutDayRepository,
            WorkoutSessionRepository workoutSessionRepository,
            WorkoutDayService workoutDayService
    ) {
        this.workoutDayRepository = workoutDayRepository;
        this.workoutSessionRepository = workoutSessionRepository;
        this.workoutDayService = workoutDayService;
    }

    @Transactional(readOnly = true)
    public NextRotation getNextRotation(Long userId) {
        Optional<WorkoutSession> activeSession = workoutSessionRepository.findActiveSession(userId);

        if (activeSession.isPresent()) {
            WorkoutDay workoutDay = workoutDayRepository.findById(userId, activeSession.get().workoutDayId())
                    .orElseThrow(() -> new ResourceNotFoundException("Workout day not found for id: " + activeSession.get().workoutDayId()));
            WorkoutDayLastSession workoutDayLastSession = workoutDayService.assembleLastSession(userId, workoutDay);
            return new NextRotation(activeSession.get(), workoutDayLastSession);
        }

        List<WorkoutDay> allActive = workoutDayRepository.findAllActive(userId);

        if (allActive.isEmpty()) {
            throw new ResourceNotFoundException("Can not find any active workout days");
        }

        Optional<Integer> latestCompletedRotationOrder = workoutSessionRepository.findLatestCompletedRotationOrder(userId);

        WorkoutDay nextDay;
        if (latestCompletedRotationOrder.isEmpty()) {
            nextDay = allActive.getFirst();
        } else {
            int lastOrder = latestCompletedRotationOrder.get();
            WorkoutDay found = allActive.getFirst();
            for (WorkoutDay day : allActive) {
                if (day.rotationOrder() > lastOrder) {
                    found = day;
                    break;
                }
            }
            nextDay = found;
        }

        WorkoutDayLastSession workoutDayLastSession = workoutDayService.assembleLastSession(userId, nextDay);

        return new NextRotation(null, workoutDayLastSession);
    }
}
