package com.jarin.workout_tracker.integration;

import com.jarin.workout_tracker.api.v1.dto.ExerciseHistoryEntryResponse;
import com.jarin.workout_tracker.api.v1.dto.ExerciseHistoryResponse;
import com.jarin.workout_tracker.api.v1.dto.ExerciseLastSessionResponse;
import com.jarin.workout_tracker.api.v1.dto.ExerciseResponse;
import com.jarin.workout_tracker.api.v1.dto.ExerciseSetResponse;
import com.jarin.workout_tracker.api.v1.dto.LogSetRequest;
import com.jarin.workout_tracker.api.v1.dto.MuscleGroupVolumeResponse;
import com.jarin.workout_tracker.api.v1.dto.NextRotationResponse;
import com.jarin.workout_tracker.api.v1.dto.SessionDetailResponse;
import com.jarin.workout_tracker.api.v1.dto.SessionResponse;
import com.jarin.workout_tracker.api.v1.dto.UpdateExerciseRequest;
import com.jarin.workout_tracker.api.v1.dto.UpdateWorkoutDayRequest;
import com.jarin.workout_tracker.api.v1.dto.UserResponse;
import com.jarin.workout_tracker.api.v1.dto.WeeklyVolumeResponse;
import com.jarin.workout_tracker.api.v1.dto.WorkoutDayLastSessionResponse;
import com.jarin.workout_tracker.api.v1.dto.WorkoutDayResponse;
import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.domain.EquipmentType;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class WorkoutSqlAnalyticsIT extends AbstractPostgresIntegrationTest {

    @Test
    void denseRankLastSessionHonorsCrossDayHistoryTieBreakerAndIgnoresUnfinishedSessions() {
        UserResponse user = createUser("Alice");
        WorkoutDayResponse chestDay = createWorkoutDay(user.id(), "Chest & Triceps", 1);
        WorkoutDayResponse backDay = createWorkoutDay(user.id(), "Back & Biceps", 2);

        ExerciseResponse bench = createExercise(user.id(), chestDay.id(), "Bench Press", "Chest", EquipmentType.MACHINE, "Seat 4");
        ExerciseResponse cableFly = createExercise(user.id(), chestDay.id(), "Cable Fly", "Chest", EquipmentType.MACHINE, null);

        // Session 1: Older completed session on home day (Chest).
        SessionResponse s1 = startSession(user.id(), chestDay.id(), null);
        logSet(user.id(), s1.id(), new LogSetRequest(bench.id(), 1, new BigDecimal("135.00"), 10, null));
        completeSession(user.id(), s1.id(), null);
        setSessionTimestamps(s1.id(), Instant.parse("2026-03-01T10:00:00Z"), Instant.parse("2026-03-01T10:45:00Z"));

        // Session 2: Newer completed off-day session on Back day (ADR-07).
        SessionResponse s2 = startSession(user.id(), backDay.id(), null);
        logSet(user.id(), s2.id(), new LogSetRequest(bench.id(), 1, new BigDecimal("145.00"), 8, null));
        logSet(user.id(), s2.id(), new LogSetRequest(bench.id(), 2, new BigDecimal("155.00"), 6, null));
        completeSession(user.id(), s2.id(), null);
        setSessionTimestamps(s2.id(), Instant.parse("2026-03-03T09:00:00Z"), Instant.parse("2026-03-03T10:00:00Z"));

        // Session 3: Same completed_at timestamp as Session 2 -> higher session_id must win DENSE_RANK tie-breaker.
        SessionResponse s3 = startSession(user.id(), backDay.id(), null);
        logSet(user.id(), s3.id(), new LogSetRequest(bench.id(), 1, new BigDecimal("160.00"), 5, null));
        logSet(user.id(), s3.id(), new LogSetRequest(bench.id(), 2, new BigDecimal("165.00"), 5, null));
        completeSession(user.id(), s3.id(), null);
        setSessionTimestamps(s3.id(), Instant.parse("2026-03-03T09:30:00Z"), Instant.parse("2026-03-03T10:00:00Z"));

        // Session 4: Later ABANDONED session must be ignored.
        SessionResponse s4 = startSession(user.id(), chestDay.id(), null);
        logSet(user.id(), s4.id(), new LogSetRequest(bench.id(), 1, new BigDecimal("200.00"), 1, null));
        abandonSession(user.id(), s4.id(), null);
        setSessionTimestamps(s4.id(), Instant.parse("2026-03-04T10:00:00Z"), Instant.parse("2026-03-04T10:15:00Z"));

        // Session 5: Active IN_PROGRESS session must be ignored for completed last-session benchmarks.
        SessionResponse s5 = startSession(user.id(), chestDay.id(), "Active now");
        logSet(user.id(), s5.id(), new LogSetRequest(bench.id(), 1, new BigDecimal("225.00"), 1, null));

        WorkoutDayLastSessionResponse lastSession = restTestClient.get()
                .uri("/api/v1/workout-days/{id}/last-session", chestDay.id())
                .header(UserContextInterceptor.USER_ID_HEADER, user.id().toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(WorkoutDayLastSessionResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(lastSession).isNotNull();
        Map<String, ExerciseLastSessionResponse> byName = lastSession.exercises().stream()
                .collect(Collectors.toMap(ExerciseLastSessionResponse::name, Function.identity()));

        ExerciseLastSessionResponse benchBenchmarks = byName.get("Bench Press");
        assertThat(benchBenchmarks.lastSessionId()).isEqualTo(s3.id());
        assertThat(benchBenchmarks.lastPerformedAt()).isEqualTo(Instant.parse("2026-03-03T10:00:00Z"));
        assertThat(benchBenchmarks.sets()).hasSize(2);
        assertThat(benchBenchmarks.sets().get(0).setNumber()).isEqualTo(1);
        assertThat(benchBenchmarks.sets().get(0).weightLbs()).isEqualByComparingTo("160.00");
        assertThat(benchBenchmarks.sets().get(1).setNumber()).isEqualTo(2);
        assertThat(benchBenchmarks.sets().get(1).weightLbs()).isEqualByComparingTo("165.00");

        ExerciseLastSessionResponse flyBenchmarks = byName.get("Cable Fly");
        assertThat(flyBenchmarks.lastSessionId()).isNull();
        assertThat(flyBenchmarks.lastPerformedAt()).isNull();
        assertThat(flyBenchmarks.sets()).isEmpty();

        // While s5 is active, /rotation/next prioritizes s5 and still returns s3 as Bench Press's last completed benchmark.
        NextRotationResponse activeRotation = restTestClient.get()
                .uri("/api/v1/rotation/next")
                .header(UserContextInterceptor.USER_ID_HEADER, user.id().toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(NextRotationResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(activeRotation).isNotNull();
        assertThat(activeRotation.activeSession()).isNotNull();
        assertThat(activeRotation.activeSession().id()).isEqualTo(s5.id());
        assertThat(activeRotation.workoutDay().id()).isEqualTo(chestDay.id());
        assertThat(activeRotation.exercises().stream()
                .filter(e -> e.id().equals(bench.id()))
                .findFirst()
                .orElseThrow()
                .lastSessionId()).isEqualTo(s3.id());

        // Abandon s5 -> rotation wraps around from latest COMPLETED day (Back, order 2) back to Chest (order 1).
        abandonSession(user.id(), s5.id(), null);
        NextRotationResponse wrappedRotation = restTestClient.get()
                .uri("/api/v1/rotation/next")
                .header(UserContextInterceptor.USER_ID_HEADER, user.id().toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(NextRotationResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(wrappedRotation).isNotNull();
        assertThat(wrappedRotation.activeSession()).isNull();
        assertThat(wrappedRotation.workoutDay().id()).isEqualTo(chestDay.id());
        assertThat(wrappedRotation.exercises().stream()
                .filter(e -> e.id().equals(bench.id()))
                .findFirst()
                .orElseThrow()
                .lastSessionId()).isEqualTo(s3.id());
    }

    @Test
    void lagHistoryComputesPartitionedDeltasAcrossWeightedTimedAndMixedCrossDaySessions() {
        UserResponse user = createUser("Alice");
        WorkoutDayResponse coreDay = createWorkoutDay(user.id(), "Core", 1);
        WorkoutDayResponse pullDay = createWorkoutDay(user.id(), "Pull", 2);
        ExerciseResponse plank = createExercise(user.id(), coreDay.id(), "Plank", "Core", EquipmentType.BODYWEIGHT, null);

        // Session 1: Weighted reps baseline (topWeight 110, volume 1880).
        SessionResponse s1 = startSession(user.id(), coreDay.id(), null);
        logSet(user.id(), s1.id(), new LogSetRequest(plank.id(), 1, new BigDecimal("100.00"), 10, null));
        logSet(user.id(), s1.id(), new LogSetRequest(plank.id(), 2, new BigDecimal("110.00"), 8, null));
        completeSession(user.id(), s1.id(), null);
        setSessionTimestamps(s1.id(), Instant.parse("2026-03-01T10:00:00Z"), Instant.parse("2026-03-01T10:30:00Z"));

        // Session 2: Timed-only (durations 60s, 90s -> topDuration 90, totalDuration 150; weight/volume deltas must be null).
        SessionResponse s2 = startSession(user.id(), coreDay.id(), null);
        logSet(user.id(), s2.id(), new LogSetRequest(plank.id(), 1, null, null, 60));
        logSet(user.id(), s2.id(), new LogSetRequest(plank.id(), 2, null, null, 90));
        completeSession(user.id(), s2.id(), null);
        setSessionTimestamps(s2.id(), Instant.parse("2026-03-02T10:00:00Z"), Instant.parse("2026-03-02T10:30:00Z"));

        // Session 3: Off-day weighted reps on Pull day (ADR-07) -> deltas compare against Session 1, skipping Session 2.
        SessionResponse s3 = startSession(user.id(), pullDay.id(), null);
        logSet(user.id(), s3.id(), new LogSetRequest(plank.id(), 1, new BigDecimal("120.00"), 10, null));
        completeSession(user.id(), s3.id(), null);
        setSessionTimestamps(s3.id(), Instant.parse("2026-03-03T10:00:00Z"), Instant.parse("2026-03-03T10:30:00Z"));

        // Session 4: Weighted timed hold (25 lb, 120s, reps null) -> topWeight compares against s3 (-95),
        // topDuration compares against s2 (+30), and volumeDelta stays null because raw_volume_lbs is null.
        SessionResponse s4 = startSession(user.id(), coreDay.id(), null);
        logSet(user.id(), s4.id(), new LogSetRequest(plank.id(), 1, new BigDecimal("25.00"), null, 120));
        completeSession(user.id(), s4.id(), null);
        setSessionTimestamps(s4.id(), Instant.parse("2026-03-04T10:00:00Z"), Instant.parse("2026-03-04T10:30:00Z"));

        // Session 5: Abandoned session must be excluded.
        SessionResponse s5 = startSession(user.id(), coreDay.id(), null);
        logSet(user.id(), s5.id(), new LogSetRequest(plank.id(), 1, new BigDecimal("500.00"), 1, null));
        abandonSession(user.id(), s5.id(), null);

        ExerciseHistoryResponse history = restTestClient.get()
                .uri("/api/v1/exercises/{id}/history", plank.id())
                .header(UserContextInterceptor.USER_ID_HEADER, user.id().toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(ExerciseHistoryResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(history).isNotNull();
        assertThat(history.history()).hasSize(4);

        ExerciseHistoryEntryResponse e1 = history.history().get(0);
        assertThat(e1.sessionId()).isEqualTo(s1.id());
        assertThat(e1.workoutDayName()).isEqualTo("Core");
        assertThat(e1.topWeightLbs()).isEqualByComparingTo("110.00");
        assertThat(e1.totalVolumeLbs()).isEqualByComparingTo("1880.00");
        assertThat(e1.topWeightDeltaLbs()).isNull();
        assertThat(e1.volumeDeltaLbs()).isNull();
        assertThat(e1.topDurationSeconds()).isNull();
        assertThat(e1.totalDurationSeconds()).isNull();
        assertThat(e1.topDurationDeltaSeconds()).isNull();

        ExerciseHistoryEntryResponse e2 = history.history().get(1);
        assertThat(e2.sessionId()).isEqualTo(s2.id());
        assertThat(e2.topWeightLbs()).isNull();
        assertThat(e2.totalVolumeLbs()).isEqualByComparingTo("0");
        assertThat(e2.topWeightDeltaLbs()).isNull();
        assertThat(e2.volumeDeltaLbs()).isNull();
        assertThat(e2.topDurationSeconds()).isEqualTo(90);
        assertThat(e2.totalDurationSeconds()).isEqualTo(150L);
        assertThat(e2.topDurationDeltaSeconds()).isNull();

        ExerciseHistoryEntryResponse e3 = history.history().get(2);
        assertThat(e3.sessionId()).isEqualTo(s3.id());
        assertThat(e3.workoutDayName()).isEqualTo("Pull");
        assertThat(e3.topWeightLbs()).isEqualByComparingTo("120.00");
        assertThat(e3.totalVolumeLbs()).isEqualByComparingTo("1200.00");
        assertThat(e3.topWeightDeltaLbs()).isEqualByComparingTo("10.00");
        assertThat(e3.volumeDeltaLbs()).isEqualByComparingTo("-680.00");
        assertThat(e3.topDurationSeconds()).isNull();
        assertThat(e3.topDurationDeltaSeconds()).isNull();

        ExerciseHistoryEntryResponse e4 = history.history().get(3);
        assertThat(e4.sessionId()).isEqualTo(s4.id());
        assertThat(e4.topWeightLbs()).isEqualByComparingTo("25.00");
        assertThat(e4.topWeightDeltaLbs()).isEqualByComparingTo("-95.00");
        assertThat(e4.totalVolumeLbs()).isEqualByComparingTo("0");
        assertThat(e4.volumeDeltaLbs()).isNull();
        assertThat(e4.topDurationSeconds()).isEqualTo(120);
        assertThat(e4.totalDurationSeconds()).isEqualTo(120L);
        assertThat(e4.topDurationDeltaSeconds()).isEqualTo(30);
    }

    @Test
    void weeklyVolumeHonorsDstTimezoneBoundsArchivedPreservationAndMinSets() {
        UserResponse user = createUser("Alice");
        WorkoutDayResponse upperDay = createWorkoutDay(user.id(), "Upper", 1);
        WorkoutDayResponse legsDay = createWorkoutDay(user.id(), "Legs", 2);

        ExerciseResponse bench = createExercise(user.id(), upperDay.id(), "Bench Press", "Chest", EquipmentType.MACHINE, null);
        ExerciseResponse incline = createExercise(user.id(), upperDay.id(), "Incline Press", "Chest", EquipmentType.MACHINE, null);
        createExercise(user.id(), upperDay.id(), "Bicep Curl", "Biceps", EquipmentType.DUMBBELL, null);
        ExerciseResponse retiredShoulder = createExercise(user.id(), upperDay.id(), "Retired Press", "Shoulders", EquipmentType.MACHINE, null);
        ExerciseResponse squat = createExercise(user.id(), legsDay.id(), "Hack Squat", "Legs", EquipmentType.MACHINE, null);

        // 2026-03-08 is US Spring-Forward DST in America/Denver (167-hour week: 2026-03-02T07:00Z .. 2026-03-09T06:00Z).
        // Session A: 2026-03-08 23:30 MDT == 2026-03-09T05:30:00Z (inside 2026-03-02 Denver week, inside 2026-03-09 UTC week).
        SessionResponse sA = startSession(user.id(), upperDay.id(), null);
        logSet(user.id(), sA.id(), new LogSetRequest(bench.id(), 1, new BigDecimal("100.00"), 10, null));
        logSet(user.id(), sA.id(), new LogSetRequest(incline.id(), 1, new BigDecimal("80.00"), 10, null));
        logSet(user.id(), sA.id(), new LogSetRequest(squat.id(), 1, new BigDecimal("200.00"), 5, null));
        completeSession(user.id(), sA.id(), null);
        setSessionTimestamps(sA.id(), Instant.parse("2026-03-09T04:45:00Z"), Instant.parse("2026-03-09T05:30:00Z"));

        // Session B: Exactly 2026-03-09T06:00:00Z == 2026-03-09 00:00 MDT (half-open upper bound -> excluded from 2026-03-02 Denver).
        SessionResponse sB = startSession(user.id(), upperDay.id(), null);
        logSet(user.id(), sB.id(), new LogSetRequest(bench.id(), 1, new BigDecimal("150.00"), 10, null));
        completeSession(user.id(), sB.id(), null);
        setSessionTimestamps(sB.id(), Instant.parse("2026-03-09T05:40:00Z"), Instant.parse("2026-03-09T06:00:00Z"));

        // Archive: Incline Press (has sets in window), Retired Press (0 sets), and entire Legs day (has sets in window).
        restTestClient.patch()
                .uri("/api/v1/exercises/{id}", incline.id())
                .header(UserContextInterceptor.USER_ID_HEADER, user.id().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new UpdateExerciseRequest(null, null, null, null, null, false))
                .exchange()
                .expectStatus().isOk();

        restTestClient.patch()
                .uri("/api/v1/exercises/{id}", retiredShoulder.id())
                .header(UserContextInterceptor.USER_ID_HEADER, user.id().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new UpdateExerciseRequest(null, null, null, null, null, false))
                .exchange()
                .expectStatus().isOk();

        restTestClient.patch()
                .uri("/api/v1/workout-days/{id}", legsDay.id())
                .header(UserContextInterceptor.USER_ID_HEADER, user.id().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new UpdateWorkoutDayRequest(null, null, false))
                .exchange()
                .expectStatus().isOk();

        // 1. America/Denver weekStart=2026-03-02 with minSets=0
        WeeklyVolumeResponse denverWeek = restTestClient.get()
                .uri("/api/v1/stats/weekly-volume?weekStart=2026-03-02&timeZone=America/Denver&minSets=0")
                .header(UserContextInterceptor.USER_ID_HEADER, user.id().toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(WeeklyVolumeResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(denverWeek).isNotNull();
        assertThat(denverWeek.timeZone()).isEqualTo("America/Denver");
        assertThat(denverWeek.windowStart()).isEqualTo(Instant.parse("2026-03-02T07:00:00Z"));
        assertThat(denverWeek.windowEnd()).isEqualTo(Instant.parse("2026-03-09T06:00:00Z"));

        Map<String, MuscleGroupVolumeResponse> denverByGroup = denverWeek.muscleGroups().stream()
                .collect(Collectors.toMap(MuscleGroupVolumeResponse::muscleGroup, Function.identity()));

        // Chest includes both active Bench (1000) and archived Incline (800), excludes Session B at windowEnd.
        assertThat(denverByGroup).containsOnlyKeys("Chest", "Legs", "Biceps");
        assertThat(denverByGroup.get("Chest").totalSets()).isEqualTo(2);
        assertThat(denverByGroup.get("Chest").totalVolumeLbs()).isEqualByComparingTo("1800.00");
        // Legs is preserved despite parent day being archived because it has completed sets in window.
        assertThat(denverByGroup.get("Legs").totalSets()).isEqualTo(1);
        assertThat(denverByGroup.get("Legs").totalVolumeLbs()).isEqualByComparingTo("1000.00");
        // Active Biceps with 0 sets is preserved via LEFT JOIN + COALESCE; archived Shoulders with 0 sets is excluded.
        assertThat(denverByGroup.get("Biceps").totalSets()).isZero();
        assertThat(denverByGroup.get("Biceps").totalVolumeLbs()).isEqualByComparingTo("0");

        // 2. HAVING COUNT(c.set_id) >= minSets filter
        WeeklyVolumeResponse denverMinTwo = restTestClient.get()
                .uri("/api/v1/stats/weekly-volume?weekStart=2026-03-02&timeZone=America/Denver&minSets=2")
                .header(UserContextInterceptor.USER_ID_HEADER, user.id().toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(WeeklyVolumeResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(denverMinTwo).isNotNull();
        assertThat(denverMinTwo.muscleGroups())
                .extracting(MuscleGroupVolumeResponse::muscleGroup)
                .containsExactly("Chest");

        // 3. UTC weekStart=2026-03-09 includes BOTH Session A (05:30Z) and Session B (06:00Z).
        WeeklyVolumeResponse utcNextWeek = restTestClient.get()
                .uri("/api/v1/stats/weekly-volume?weekStart=2026-03-09&timeZone=UTC&minSets=1")
                .header(UserContextInterceptor.USER_ID_HEADER, user.id().toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(WeeklyVolumeResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(utcNextWeek).isNotNull();
        Map<String, MuscleGroupVolumeResponse> utcByGroup = utcNextWeek.muscleGroups().stream()
                .collect(Collectors.toMap(MuscleGroupVolumeResponse::muscleGroup, Function.identity()));
        assertThat(utcByGroup.get("Chest").totalSets()).isEqualTo(3);
        assertThat(utcByGroup.get("Chest").totalVolumeLbs()).isEqualByComparingTo("3300.00");
        assertThat(utcByGroup.get("Legs").totalSets()).isEqualTo(1);
        assertThat(utcByGroup.get("Legs").totalVolumeLbs()).isEqualByComparingTo("1000.00");
    }

    @Test
    void deleteSetUsingAndCrossUserEndpointsEnforceStrict404TenantIsolation() {
        UserResponse alice = createUser("Alice");
        UserResponse bob = createUser("Bob");

        WorkoutDayResponse aliceDay = createWorkoutDay(alice.id(), "Push", 1);
        ExerciseResponse aliceExercise = createExercise(alice.id(), aliceDay.id(), "Bench", "Chest", EquipmentType.MACHINE, null);
        SessionResponse aliceSession = startSession(alice.id(), aliceDay.id(), null);
        ExerciseSetResponse aliceSet1 = logSet(alice.id(), aliceSession.id(),
                new LogSetRequest(aliceExercise.id(), 1, new BigDecimal("135.00"), 10, null));
        ExerciseSetResponse aliceSet2 = logSet(alice.id(), aliceSession.id(),
                new LogSetRequest(aliceExercise.id(), 2, new BigDecimal("145.00"), 8, null));

        WorkoutDayResponse bobDay = createWorkoutDay(bob.id(), "Push", 1);
        ExerciseResponse bobExercise = createExercise(bob.id(), bobDay.id(), "Bench", "Chest", EquipmentType.MACHINE, null);
        SessionResponse bobSession = startSession(bob.id(), bobDay.id(), null);
        ExerciseSetResponse bobSet = logSet(bob.id(), bobSession.id(),
                new LogSetRequest(bobExercise.id(), 1, new BigDecimal("95.00"), 12, null));

        // Bob cannot delete Alice's set via Alice's session or via his own session (DELETE ... USING isolation).
        restTestClient.delete()
                .uri("/api/v1/sessions/{sessionId}/sets/{setId}", aliceSession.id(), aliceSet1.id())
                .header(UserContextInterceptor.USER_ID_HEADER, bob.id().toString())
                .exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);

        restTestClient.delete()
                .uri("/api/v1/sessions/{sessionId}/sets/{setId}", bobSession.id(), aliceSet1.id())
                .header(UserContextInterceptor.USER_ID_HEADER, bob.id().toString())
                .exchange()
                .expectStatus().isNotFound();

        // Bob cannot log Alice's exercise into Bob's own active session.
        restTestClient.post()
                .uri("/api/v1/sessions/{sessionId}/sets", bobSession.id())
                .header(UserContextInterceptor.USER_ID_HEADER, bob.id().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LogSetRequest(aliceExercise.id(), null, new BigDecimal("100.00"), 10, null))
                .exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);

        // Cross-user read & write probes all return 404 Not Found.
        restTestClient.get()
                .uri("/api/v1/sessions/{sessionId}", aliceSession.id())
                .header(UserContextInterceptor.USER_ID_HEADER, bob.id().toString())
                .exchange()
                .expectStatus().isNotFound();

        restTestClient.post()
                .uri("/api/v1/sessions/{sessionId}/sets", aliceSession.id())
                .header(UserContextInterceptor.USER_ID_HEADER, bob.id().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LogSetRequest(bobExercise.id(), null, new BigDecimal("100.00"), 10, null))
                .exchange()
                .expectStatus().isNotFound();

        restTestClient.patch()
                .uri("/api/v1/sessions/{sessionId}/complete", aliceSession.id())
                .header(UserContextInterceptor.USER_ID_HEADER, bob.id().toString())
                .exchange()
                .expectStatus().isNotFound();

        restTestClient.get()
                .uri("/api/v1/workout-days/{id}/last-session", aliceDay.id())
                .header(UserContextInterceptor.USER_ID_HEADER, bob.id().toString())
                .exchange()
                .expectStatus().isNotFound();

        restTestClient.get()
                .uri("/api/v1/exercises/{id}/history", aliceExercise.id())
                .header(UserContextInterceptor.USER_ID_HEADER, bob.id().toString())
                .exchange()
                .expectStatus().isNotFound();

        // Alice's sets remain completely untouched; Alice deleting her own set 1 returns 204 and leaves set 2 & Bob's set intact.
        restTestClient.delete()
                .uri("/api/v1/sessions/{sessionId}/sets/{setId}", aliceSession.id(), aliceSet1.id())
                .header(UserContextInterceptor.USER_ID_HEADER, alice.id().toString())
                .exchange()
                .expectStatus().isNoContent();

        SessionDetailResponse aliceDetail = restTestClient.get()
                .uri("/api/v1/sessions/{sessionId}", aliceSession.id())
                .header(UserContextInterceptor.USER_ID_HEADER, alice.id().toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(SessionDetailResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(aliceDetail).isNotNull();
        assertThat(aliceDetail.sets()).hasSize(1);
        assertThat(aliceDetail.sets().getFirst().id()).isEqualTo(aliceSet2.id());

        SessionDetailResponse bobDetail = restTestClient.get()
                .uri("/api/v1/sessions/{sessionId}", bobSession.id())
                .header(UserContextInterceptor.USER_ID_HEADER, bob.id().toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(SessionDetailResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(bobDetail).isNotNull();
        assertThat(bobDetail.sets()).hasSize(1);
        assertThat(bobDetail.sets().getFirst().id()).isEqualTo(bobSet.id());

        // Completing Alice's session does not leak into Bob's weekly-volume stats.
        completeSession(alice.id(), aliceSession.id(), null);
        setSessionTimestamps(aliceSession.id(), Instant.parse("2026-03-04T10:00:00Z"), Instant.parse("2026-03-04T10:30:00Z"));

        WeeklyVolumeResponse bobStats = restTestClient.get()
                .uri("/api/v1/stats/weekly-volume?weekStart=2026-03-02&timeZone=UTC&minSets=0")
                .header(UserContextInterceptor.USER_ID_HEADER, bob.id().toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(WeeklyVolumeResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(bobStats).isNotNull();
        assertThat(bobStats.muscleGroups()).hasSize(1);
        assertThat(bobStats.muscleGroups().getFirst().totalSets()).isZero();
        assertThat(bobStats.muscleGroups().getFirst().totalVolumeLbs()).isEqualByComparingTo("0");
    }

    @Test
    void runningPrE1rmHonorsCompletedBaselineCrossDaySetsAndSameSessionTies() {
        UserResponse user = createUser("Alice");
        WorkoutDayResponse pushDay = createWorkoutDay(user.id(), "Push", 1);
        WorkoutDayResponse pullDay = createWorkoutDay(user.id(), "Pull", 2);
        ExerciseResponse bench = createExercise(user.id(), pushDay.id(), "Bench Press", "Chest", EquipmentType.MACHINE, null);

        // Session 1: First ever weighted sets establish baseline only (HAVING COMPLETED > 0 -> isPersonalRecord false).
        SessionResponse s1 = startSession(user.id(), pushDay.id(), null);
        ExerciseSetResponse baseline1 = logSet(user.id(), s1.id(),
                new LogSetRequest(bench.id(), null, new BigDecimal("135.00"), 10, null));
        assertThat(baseline1.isPersonalRecord()).isFalse();
        assertThat(baseline1.estimated1Rm()).isEqualByComparingTo("180.00");

        ExerciseSetResponse baseline2 = logSet(user.id(), s1.id(),
                new LogSetRequest(bench.id(), null, new BigDecimal("150.00"), 10, null));
        assertThat(baseline2.isPersonalRecord()).isFalse();
        assertThat(baseline2.estimated1Rm()).isEqualByComparingTo("200.00");
        completeSession(user.id(), s1.id(), null);

        // Session 2 (off-day on Pull day per ADR-07): verify timed set, PR beat, same-session tie, and second beat.
        SessionResponse s2 = startSession(user.id(), pullDay.id(), null);

        ExerciseSetResponse timedSet = logSet(user.id(), s2.id(),
                new LogSetRequest(bench.id(), null, null, null, 60));
        assertThat(timedSet.isPersonalRecord()).isFalse();
        assertThat(timedSet.estimated1Rm()).isNull();

        ExerciseSetResponse firstPr = logSet(user.id(), s2.id(),
                new LogSetRequest(bench.id(), null, new BigDecimal("165.00"), 10, null));
        assertThat(firstPr.isPersonalRecord()).isTrue();
        assertThat(firstPr.estimated1Rm()).isEqualByComparingTo("220.00");

        // Exact tie in the same IN_PROGRESS session must NOT re-trigger isPersonalRecord.
        ExerciseSetResponse tiedPr = logSet(user.id(), s2.id(),
                new LogSetRequest(bench.id(), null, new BigDecimal("165.00"), 10, null));
        assertThat(tiedPr.isPersonalRecord()).isFalse();
        assertThat(tiedPr.estimated1Rm()).isEqualByComparingTo("220.00");

        // Strictly beating the in-session peak DOES trigger isPersonalRecord.
        ExerciseSetResponse secondPr = logSet(user.id(), s2.id(),
                new LogSetRequest(bench.id(), null, new BigDecimal("180.00"), 10, null));
        assertThat(secondPr.isPersonalRecord()).isTrue();
        assertThat(secondPr.estimated1Rm()).isEqualByComparingTo("240.00");
    }
}
