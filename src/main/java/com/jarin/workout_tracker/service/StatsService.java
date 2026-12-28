package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.MuscleGroupVolume;
import com.jarin.workout_tracker.domain.WeeklyVolume;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.repository.StatsRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

@Service
public class StatsService {

    private final StatsRepository statsRepository;
    private final Clock clock;

    public StatsService(StatsRepository statsRepository, Clock clock) {
        this.statsRepository = statsRepository;
        this.clock = clock;
    }

    public WeeklyVolume getWeeklyVolume(LocalDate weekStart, Integer minSets) {
        int resolvedMinSets = (minSets == null) ? 0 : minSets;
        if (resolvedMinSets < 0) {
            throw new InvalidRequestException("minSets must be greater than or equal to 0");
        }

        LocalDate resolvedWeekStart = (weekStart != null)
                ? weekStart
                : clock.instant()
                        .atZone(ZoneOffset.UTC)
                        .toLocalDate()
                        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        Instant windowStart = resolvedWeekStart.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant windowEnd = resolvedWeekStart.plusDays(7).atStartOfDay(ZoneOffset.UTC).toInstant();

        List<MuscleGroupVolume> muscleGroups = statsRepository.findWeeklyVolume(windowStart, windowEnd, resolvedMinSets);
        return new WeeklyVolume(resolvedWeekStart, windowStart, windowEnd, resolvedMinSets, muscleGroups);
    }
}
