package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.MuscleGroupVolume;
import com.jarin.workout_tracker.domain.WeeklyVolume;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.repository.StatsRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

@Service
public class StatsService {

    private static final ZoneId DEFAULT_TIME_ZONE = ZoneId.of("UTC");
    private static final int MIN_WEEK_START_YEAR = 1900;
    private static final int MAX_WEEK_START_YEAR = 9999;

    private final StatsRepository statsRepository;
    private final Clock clock;

    public StatsService(StatsRepository statsRepository, Clock clock) {
        this.statsRepository = statsRepository;
        this.clock = clock;
    }

    public WeeklyVolume getWeeklyVolume(Long userId, LocalDate weekStart, Integer minSets, String timeZone) {
        int resolvedMinSets = (minSets == null) ? 0 : minSets;
        if (resolvedMinSets < 0) {
            throw new InvalidRequestException("minSets must be greater than or equal to 0");
        }

        ZoneId zoneId = resolveTimeZone(timeZone);

        if (weekStart != null
                && (weekStart.getYear() < MIN_WEEK_START_YEAR || weekStart.getYear() > MAX_WEEK_START_YEAR)) {
            throw new InvalidRequestException(
                    "weekStart year must be between " + MIN_WEEK_START_YEAR + " and " + MAX_WEEK_START_YEAR
            );
        }

        LocalDate resolvedWeekStart = (weekStart != null)
                ? weekStart
                : clock.instant()
                        .atZone(zoneId)
                        .toLocalDate()
                        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        Instant windowStart = resolvedWeekStart.atStartOfDay(zoneId).toInstant();
        Instant windowEnd = resolvedWeekStart.plusDays(7).atStartOfDay(zoneId).toInstant();

        List<MuscleGroupVolume> muscleGroups = statsRepository.findWeeklyVolume(userId, windowStart, windowEnd, resolvedMinSets);
        return new WeeklyVolume(resolvedWeekStart, windowStart, windowEnd, zoneId.getId(), resolvedMinSets, muscleGroups);
    }

    private ZoneId resolveTimeZone(String timeZone) {
        if (timeZone == null) {
            return DEFAULT_TIME_ZONE;
        }
        String trimmed = timeZone.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidRequestException("timeZone must not be blank");
        }
        try {
            return ZoneId.of(trimmed);
        } catch (DateTimeException ex) {
            throw new InvalidRequestException("Invalid timeZone: '" + trimmed + "'");
        }
    }
}
