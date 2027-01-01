package com.jarin.workout_tracker.service;

import com.jarin.workout_tracker.domain.MuscleGroupVolume;
import com.jarin.workout_tracker.domain.WeeklyVolume;
import com.jarin.workout_tracker.exception.InvalidRequestException;
import com.jarin.workout_tracker.repository.StatsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatsServiceTest {

    private static final Long USER_ID = 1L;

    @Mock
    private StatsRepository statsRepository;

    @Test
    void getWeeklyVolume_defaultsToCurrentUtcMondayFromSundayClock() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-27T23:30:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        Instant expectedStart = Instant.parse("2026-12-21T00:00:00Z");
        Instant expectedEnd = Instant.parse("2026-12-28T00:00:00Z");
        List<MuscleGroupVolume> rows = List.of(
                new MuscleGroupVolume("Chest", 8, new BigDecimal("12000.00")),
                new MuscleGroupVolume("Calves", 0, BigDecimal.ZERO)
        );
        when(statsRepository.findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0)).thenReturn(rows);

        WeeklyVolume result = statsService.getWeeklyVolume(USER_ID, null, null, null);

        assertEquals(LocalDate.of(2026, 12, 21), result.weekStart());
        assertEquals(expectedStart, result.windowStart());
        assertEquals(expectedEnd, result.windowEnd());
        assertEquals("UTC", result.timeZone());
        assertEquals(0, result.minSets());
        assertEquals(rows, result.muscleGroups());
        verify(statsRepository).findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0);
    }

    @Test
    void getWeeklyVolume_defaultsToSameDayWhenClockIsAlreadyMondayUtc() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-21T00:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        Instant expectedStart = Instant.parse("2026-12-21T00:00:00Z");
        Instant expectedEnd = Instant.parse("2026-12-28T00:00:00Z");
        when(statsRepository.findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0)).thenReturn(List.of());

        WeeklyVolume result = statsService.getWeeklyVolume(USER_ID, null, 0, null);

        assertEquals(LocalDate.of(2026, 12, 21), result.weekStart());
        assertEquals(expectedStart, result.windowStart());
        assertEquals(expectedEnd, result.windowEnd());
        assertEquals("UTC", result.timeZone());
        assertTrue(result.muscleGroups().isEmpty());
        verify(statsRepository).findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0);
    }

    @Test
    void getWeeklyVolume_usesExplicitWeekStartAndMinSets() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-27T12:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        LocalDate explicitStart = LocalDate.of(2026, 12, 14);
        Instant expectedStart = Instant.parse("2026-12-14T00:00:00Z");
        Instant expectedEnd = Instant.parse("2026-12-21T00:00:00Z");
        List<MuscleGroupVolume> rows = List.of(
                new MuscleGroupVolume("Quads", 6, new BigDecimal("18500.00"))
        );
        when(statsRepository.findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 4)).thenReturn(rows);

        WeeklyVolume result = statsService.getWeeklyVolume(USER_ID, explicitStart, 4, null);

        assertEquals(explicitStart, result.weekStart());
        assertEquals(expectedStart, result.windowStart());
        assertEquals(expectedEnd, result.windowEnd());
        assertEquals("UTC", result.timeZone());
        assertEquals(4, result.minSets());
        assertEquals(rows, result.muscleGroups());
        verify(statsRepository).findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 4);
    }

    @Test
    void getWeeklyVolume_rejectsNegativeMinSets() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-27T12:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        assertThrows(InvalidRequestException.class, () -> statsService.getWeeklyVolume(USER_ID, null, -1, null));
        verifyNoInteractions(statsRepository);
    }

    @Test
    void getWeeklyVolume_preservesZeroVolumeGroupsWhenMinSetsIsZero() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-23T15:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        Instant expectedStart = Instant.parse("2026-12-21T00:00:00Z");
        Instant expectedEnd = Instant.parse("2026-12-28T00:00:00Z");
        List<MuscleGroupVolume> zeroRows = List.of(
                new MuscleGroupVolume("Cardio", 2, BigDecimal.ZERO),
                new MuscleGroupVolume("Biceps", 0, BigDecimal.ZERO)
        );
        when(statsRepository.findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0)).thenReturn(zeroRows);

        WeeklyVolume result = statsService.getWeeklyVolume(USER_ID, null, 0, null);

        assertEquals(2, result.muscleGroups().size());
        assertEquals(BigDecimal.ZERO, result.muscleGroups().get(0).totalVolumeLbs());
        assertEquals(0, result.muscleGroups().get(1).totalSets());
        assertEquals(BigDecimal.ZERO, result.muscleGroups().get(1).totalVolumeLbs());
    }

    @Test
    void getWeeklyVolume_sundayEveningLocalTimeStaysInLocalWeek() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-28T01:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        Instant expectedStart = Instant.parse("2026-12-21T07:00:00Z");
        Instant expectedEnd = Instant.parse("2026-12-28T07:00:00Z");
        List<MuscleGroupVolume> rows = List.of(
                new MuscleGroupVolume("Chest", 5, new BigDecimal("7500.00"))
        );
        when(statsRepository.findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0)).thenReturn(rows);

        WeeklyVolume result = statsService.getWeeklyVolume(USER_ID, null, 0, "America/Denver");

        assertEquals(LocalDate.of(2026, 12, 21), result.weekStart());
        assertEquals(expectedStart, result.windowStart());
        assertEquals(expectedEnd, result.windowEnd());
        assertEquals("America/Denver", result.timeZone());
        assertEquals(rows, result.muscleGroups());
        verify(statsRepository).findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0);
    }

    @Test
    void getWeeklyVolume_handlesSpringForwardDstTransition() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-03-08T18:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        Instant expectedStart = Instant.parse("2026-03-02T07:00:00Z");
        Instant expectedEnd = Instant.parse("2026-03-09T06:00:00Z");
        when(statsRepository.findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0)).thenReturn(List.of());

        WeeklyVolume result = statsService.getWeeklyVolume(USER_ID, LocalDate.of(2026, 3, 2), 0, "America/Denver");

        assertEquals(LocalDate.of(2026, 3, 2), result.weekStart());
        assertEquals(expectedStart, result.windowStart());
        assertEquals(expectedEnd, result.windowEnd());
        assertEquals(167, Duration.between(result.windowStart(), result.windowEnd()).toHours());
        assertEquals("America/Denver", result.timeZone());
        verify(statsRepository).findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0);
    }

    @Test
    void getWeeklyVolume_handlesFallBackDstTransition() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-01T18:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        Instant expectedStart = Instant.parse("2026-10-26T06:00:00Z");
        Instant expectedEnd = Instant.parse("2026-11-02T07:00:00Z");
        when(statsRepository.findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0)).thenReturn(List.of());

        WeeklyVolume result = statsService.getWeeklyVolume(USER_ID, LocalDate.of(2026, 10, 26), 0, "America/Denver");

        assertEquals(LocalDate.of(2026, 10, 26), result.weekStart());
        assertEquals(expectedStart, result.windowStart());
        assertEquals(expectedEnd, result.windowEnd());
        assertEquals(169, Duration.between(result.windowStart(), result.windowEnd()).toHours());
        assertEquals("America/Denver", result.timeZone());
        verify(statsRepository).findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0);
    }

    @Test
    void getWeeklyVolume_trimsValidTimeZone() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-28T01:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        Instant expectedStart = Instant.parse("2026-12-21T07:00:00Z");
        Instant expectedEnd = Instant.parse("2026-12-28T07:00:00Z");
        when(statsRepository.findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0)).thenReturn(List.of());

        WeeklyVolume result = statsService.getWeeklyVolume(USER_ID, null, 0, "  America/Denver  ");

        assertEquals("America/Denver", result.timeZone());
        verify(statsRepository).findWeeklyVolume(USER_ID, expectedStart, expectedEnd, 0);
    }

    @Test
    void getWeeklyVolume_rejectsInvalidTimeZone() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-27T12:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        InvalidRequestException unknownZone = assertThrows(
                InvalidRequestException.class,
                () -> statsService.getWeeklyVolume(USER_ID, null, 0, "Mars/Olympus_Mons")
        );
        assertEquals("Invalid timeZone: 'Mars/Olympus_Mons'", unknownZone.getMessage());

        assertThrows(
                InvalidRequestException.class,
                () -> statsService.getWeeklyVolume(USER_ID, null, 0, "MST")
        );
        verifyNoInteractions(statsRepository);
    }

    @Test
    void getWeeklyVolume_rejectsBlankTimeZone() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-27T12:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        InvalidRequestException emptyEx = assertThrows(
                InvalidRequestException.class,
                () -> statsService.getWeeklyVolume(USER_ID, null, 0, "")
        );
        assertEquals("timeZone must not be blank", emptyEx.getMessage());

        assertThrows(
                InvalidRequestException.class,
                () -> statsService.getWeeklyVolume(USER_ID, null, 0, "   ")
        );
        verifyNoInteractions(statsRepository);
    }

    @Test
    void getWeeklyVolume_rejectsOutOfRangeWeekStartYears() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-27T12:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        InvalidRequestException tooEarly = assertThrows(
                InvalidRequestException.class,
                () -> statsService.getWeeklyVolume(USER_ID, LocalDate.of(1899, 12, 31), 0, "UTC")
        );
        assertEquals("weekStart year must be between 1900 and 9999", tooEarly.getMessage());

        InvalidRequestException tooLate = assertThrows(
                InvalidRequestException.class,
                () -> statsService.getWeeklyVolume(USER_ID, LocalDate.of(10000, 1, 1), 0, "UTC")
        );
        assertEquals("weekStart year must be between 1900 and 9999", tooLate.getMessage());

        assertThrows(
                InvalidRequestException.class,
                () -> statsService.getWeeklyVolume(USER_ID, LocalDate.of(999999999, 12, 31), 0, "UTC")
        );
        assertThrows(
                InvalidRequestException.class,
                () -> statsService.getWeeklyVolume(USER_ID, LocalDate.of(-5000, 1, 1), 0, "UTC")
        );
        verifyNoInteractions(statsRepository);
    }

    @Test
    void getWeeklyVolume_acceptsBoundaryWeekStartYears() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-27T12:00:00Z"), ZoneOffset.UTC);
        StatsService statsService = new StatsService(statsRepository, fixedClock);

        LocalDate minDate = LocalDate.of(1900, 1, 1);
        Instant minStart = Instant.parse("1900-01-01T00:00:00Z");
        Instant minEnd = Instant.parse("1900-01-08T00:00:00Z");
        when(statsRepository.findWeeklyVolume(USER_ID, minStart, minEnd, 0)).thenReturn(List.of());

        WeeklyVolume minResult = statsService.getWeeklyVolume(USER_ID, minDate, 0, "UTC");
        assertEquals(minDate, minResult.weekStart());
        verify(statsRepository).findWeeklyVolume(USER_ID, minStart, minEnd, 0);

        LocalDate maxDate = LocalDate.of(9999, 12, 31);
        Instant maxStart = Instant.parse("9999-12-31T00:00:00Z");
        Instant maxEnd = Instant.parse("+10000-01-07T00:00:00Z");
        when(statsRepository.findWeeklyVolume(USER_ID, maxStart, maxEnd, 0)).thenReturn(List.of());

        WeeklyVolume maxResult = statsService.getWeeklyVolume(USER_ID, maxDate, 0, "UTC");
        assertEquals(maxDate, maxResult.weekStart());
        verify(statsRepository).findWeeklyVolume(USER_ID, maxStart, maxEnd, 0);

        Instant maxDenverStart = Instant.parse("9999-12-31T07:00:00Z");
        Instant maxDenverEnd = Instant.parse("+10000-01-07T07:00:00Z");
        when(statsRepository.findWeeklyVolume(USER_ID, maxDenverStart, maxDenverEnd, 0)).thenReturn(List.of());

        WeeklyVolume maxDenverResult = statsService.getWeeklyVolume(USER_ID, maxDate, 0, "America/Denver");
        assertEquals(maxDate, maxDenverResult.weekStart());
        assertEquals("America/Denver", maxDenverResult.timeZone());
        verify(statsRepository).findWeeklyVolume(USER_ID, maxDenverStart, maxDenverEnd, 0);
    }
}
