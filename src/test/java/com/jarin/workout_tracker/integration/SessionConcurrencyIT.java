package com.jarin.workout_tracker.integration;

import com.jarin.workout_tracker.api.v1.dto.ExerciseResponse;
import com.jarin.workout_tracker.api.v1.dto.ExerciseSetResponse;
import com.jarin.workout_tracker.api.v1.dto.LogSetRequest;
import com.jarin.workout_tracker.api.v1.dto.SessionResponse;
import com.jarin.workout_tracker.api.v1.dto.SessionSummaryResponse;
import com.jarin.workout_tracker.api.v1.dto.StartSessionRequest;
import com.jarin.workout_tracker.api.v1.dto.UserResponse;
import com.jarin.workout_tracker.api.v1.dto.WorkoutDayResponse;
import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.domain.EquipmentType;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class SessionConcurrencyIT extends AbstractPostgresIntegrationTest {

    private record HttpStatusAndMediaType(int status, MediaType contentType) {
    }

    private record CompleteOutcome(int status, SessionSummaryResponse summary) {
    }

    @Test
    void idxOneActiveSessionAllowsOnePerUserAndConcurrentDifferentUsers() throws Exception {
        UserResponse alice = createUser("Alice");
        WorkoutDayResponse aliceDay1 = createWorkoutDay(alice.id(), "Push", 1);
        WorkoutDayResponse aliceDay2 = createWorkoutDay(alice.id(), "Pull", 2);

        UserResponse bob = createUser("Bob");
        WorkoutDayResponse bobDay = createWorkoutDay(bob.id(), "Legs", 1);

        UserResponse carol = createUser("Carol");
        WorkoutDayResponse carolDay = createWorkoutDay(carol.id(), "Upper", 1);

        RestClient http = createJdkRestClient();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            // 1. Same user starting two sessions concurrently on two different workout days
            //    bypasses workout_days row-lock contention and hits idx_one_active_session directly.
            CyclicBarrier sameUserBarrier = new CyclicBarrier(2);
            Future<HttpStatusAndMediaType> aliceStart1 = pool.submit(() -> {
                sameUserBarrier.await(10, TimeUnit.SECONDS);
                return postStartSession(http, alice.id(), aliceDay1.id());
            });
            Future<HttpStatusAndMediaType> aliceStart2 = pool.submit(() -> {
                sameUserBarrier.await(10, TimeUnit.SECONDS);
                return postStartSession(http, alice.id(), aliceDay2.id());
            });

            List<HttpStatusAndMediaType> sameUserResults = List.of(
                    aliceStart1.get(15, TimeUnit.SECONDS),
                    aliceStart2.get(15, TimeUnit.SECONDS)
            );
            assertThat(sameUserResults)
                    .extracting(HttpStatusAndMediaType::status)
                    .containsExactlyInAnyOrder(201, 409);
            assertThat(sameUserResults.stream()
                    .filter(r -> r.status() == 409)
                    .findFirst()
                    .orElseThrow()
                    .contentType())
                    .satisfies(ct -> assertThat(ct.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).isTrue());

            Long aliceActiveCount = jdbcClient.sql("""
                            SELECT COUNT(*)
                            FROM workout_sessions
                            WHERE user_id = :userId
                              AND status = 'IN_PROGRESS'
                            """)
                    .param("userId", alice.id())
                    .query(Long.class)
                    .single();
            assertThat(aliceActiveCount).isEqualTo(1L);

            // 2. Two different users starting sessions simultaneously both succeed with 201.
            CyclicBarrier diffUserBarrier = new CyclicBarrier(2);
            Future<Integer> bobStart = pool.submit(() -> {
                diffUserBarrier.await(10, TimeUnit.SECONDS);
                return postStartSession(http, bob.id(), bobDay.id()).status();
            });
            Future<Integer> carolStart = pool.submit(() -> {
                diffUserBarrier.await(10, TimeUnit.SECONDS);
                return postStartSession(http, carol.id(), carolDay.id()).status();
            });

            assertThat(List.of(
                    bobStart.get(15, TimeUnit.SECONDS),
                    carolStart.get(15, TimeUnit.SECONDS)
            )).containsExactly(201, 201);
        } finally {
            shutdownPool(pool);
        }
    }

    @Test
    void forUpdateRowLockBlocksLogSetAndDeleteSetUntilCompletionCommits() throws Exception {
        UserResponse alice = createUser("Alice");
        WorkoutDayResponse day = createWorkoutDay(alice.id(), "Push", 1);
        ExerciseResponse bench = createExercise(alice.id(), day.id(), "Bench Press", "Chest", EquipmentType.MACHINE, null);

        SessionResponse session = startSession(alice.id(), day.id(), null);
        ExerciseSetResponse initialSet = logSet(alice.id(), session.id(),
                new LogSetRequest(bench.id(), 1, new BigDecimal("135.00"), 10, null));

        RestClient http = createJdkRestClient();
        CountDownLatch lockAcquired = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            // Thread 1 holds SELECT ... FOR UPDATE on the workout_sessions row, then completes it.
            Future<?> lockHolder = pool.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                jdbcClient.sql("SELECT id FROM workout_sessions WHERE id = :id FOR UPDATE")
                        .param("id", session.id())
                        .query(Long.class)
                        .single();
                lockAcquired.countDown();
                try {
                    assertThat(releaseLock.await(10, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                jdbcClient.sql("""
                                UPDATE workout_sessions
                                SET status = 'COMPLETED',
                                    completed_at = GREATEST(NOW(), started_at)
                                WHERE id = :id
                                """)
                        .param("id", session.id())
                        .update();
            }));

            assertThat(lockAcquired.await(10, TimeUnit.SECONDS)).isTrue();

            // Launch POST /sets and DELETE /sets/{id} while Thread 1 holds the row lock.
            Future<Integer> logSetFuture = pool.submit(() ->
                    postLogSetStatus(http, alice.id(), session.id(), bench.id(), new BigDecimal("155.00"), 8));
            Future<Integer> deleteSetFuture = pool.submit(() ->
                    deleteSetStatus(http, alice.id(), session.id(), initialSet.id()));

            // Prove at PostgreSQL's lock manager level that BOTH HTTP requests are blocked waiting on Thread 1's lock.
            awaitLockedTransactions(2, Duration.ofSeconds(10));
            assertThat(logSetFuture.isDone()).isFalse();
            assertThat(deleteSetFuture.isDone()).isFalse();

            // Release Thread 1 so it commits status = 'COMPLETED'.
            releaseLock.countDown();
            lockHolder.get(10, TimeUnit.SECONDS);

            // Both blocked requests unblock, see status = 'COMPLETED', and return 409 Conflict.
            assertThat(logSetFuture.get(10, TimeUnit.SECONDS)).isEqualTo(409);
            assertThat(deleteSetFuture.get(10, TimeUnit.SECONDS)).isEqualTo(409);

            // Verify neither request mutated the completed session's sets.
            Long setCount = jdbcClient.sql("SELECT COUNT(*) FROM exercise_sets WHERE session_id = :sessionId")
                    .param("sessionId", session.id())
                    .query(Long.class)
                    .single();
            assertThat(setCount).isEqualTo(1L);
        } finally {
            releaseLock.countDown();
            shutdownPool(pool);
        }
    }

    @Test
    void completeSessionWaitsForInFlightSetTransactionAndIncludesCommittedSetInSummary() throws Exception {
        UserResponse alice = createUser("Alice");
        WorkoutDayResponse day = createWorkoutDay(alice.id(), "Push", 1);
        ExerciseResponse bench = createExercise(alice.id(), day.id(), "Bench Press", "Chest", EquipmentType.MACHINE, null);

        SessionResponse session = startSession(alice.id(), day.id(), null);

        RestClient http = createJdkRestClient();
        CountDownLatch lockAcquired = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // Simulate an in-flight logSet transaction holding SELECT ... FOR UPDATE on workout_sessions.
            Future<?> inFlightLogSet = pool.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                jdbcClient.sql("SELECT id FROM workout_sessions WHERE id = :id FOR UPDATE")
                        .param("id", session.id())
                        .query(Long.class)
                        .single();
                lockAcquired.countDown();
                try {
                    assertThat(releaseLock.await(10, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                jdbcClient.sql("""
                                INSERT INTO exercise_sets (session_id, exercise_id, set_number, weight_lbs, reps)
                                VALUES (:sessionId, :exerciseId, 1, 200.00, 5)
                                """)
                        .param("sessionId", session.id())
                        .param("exerciseId", bench.id())
                        .update();
            }));

            assertThat(lockAcquired.await(10, TimeUnit.SECONDS)).isTrue();

            // Fire PATCH /complete while the set transaction holds the row lock.
            Future<CompleteOutcome> completeFuture = pool.submit(() ->
                    patchCompleteSession(http, alice.id(), session.id()));

            // Verify PATCH /complete's UPDATE is blocked in PostgreSQL waiting for the FOR UPDATE holder.
            awaitLockedTransactions(1, Duration.ofSeconds(10));
            assertThat(completeFuture.isDone()).isFalse();

            // Commit the set insert, allowing PATCH /complete to proceed.
            releaseLock.countDown();
            inFlightLogSet.get(10, TimeUnit.SECONDS);

            CompleteOutcome outcome = completeFuture.get(10, TimeUnit.SECONDS);
            assertThat(outcome.status()).isEqualTo(200);
            assertThat(outcome.summary()).isNotNull();
            assertThat(outcome.summary().totalSets()).isEqualTo(1);
            assertThat(outcome.summary().totalVolume()).isEqualByComparingTo("1000.00");
        } finally {
            releaseLock.countDown();
            shutdownPool(pool);
        }
    }

    @Test
    void concurrentCompleteVsLogSetAndDeleteSetMaintainSummaryInvariants() throws Exception {
        UserResponse alice = createUser("Alice");
        WorkoutDayResponse day = createWorkoutDay(alice.id(), "Push", 1);
        ExerciseResponse bench = createExercise(alice.id(), day.id(), "Bench Press", "Chest", EquipmentType.MACHINE, null);

        RestClient http = createJdkRestClient();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // Race A: PATCH /complete vs POST /sets (5 barrier-synchronized rounds)
            for (int i = 0; i < 5; i++) {
                SessionResponse session = startSession(alice.id(), day.id(), null);
                CyclicBarrier barrier = new CyclicBarrier(2);

                Future<CompleteOutcome> completeFuture = pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return patchCompleteSession(http, alice.id(), session.id());
                });
                Future<Integer> logSetFuture = pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return postLogSetStatus(http, alice.id(), session.id(), bench.id(), new BigDecimal("100.00"), 10);
                });

                CompleteOutcome completeOutcome = completeFuture.get(15, TimeUnit.SECONDS);
                int logStatus = logSetFuture.get(15, TimeUnit.SECONDS);

                assertThat(completeOutcome.status()).isEqualTo(200);
                assertThat(logStatus).isIn(201, 409);

                int dbSetCount = jdbcClient.sql("SELECT COUNT(*) FROM exercise_sets WHERE session_id = :sessionId")
                        .param("sessionId", session.id())
                        .query(Integer.class)
                        .single();

                if (logStatus == 201) {
                    assertThat(dbSetCount).isEqualTo(1);
                    assertThat(completeOutcome.summary().totalSets()).isEqualTo(1);
                    assertThat(completeOutcome.summary().totalVolume()).isEqualByComparingTo("1000.00");
                } else {
                    assertThat(dbSetCount).isZero();
                    assertThat(completeOutcome.summary().totalSets()).isZero();
                    assertThat(completeOutcome.summary().totalVolume()).isEqualByComparingTo("0");
                }
            }

            // Race B: PATCH /complete vs DELETE /sets/{setId} (5 barrier-synchronized rounds)
            for (int i = 0; i < 5; i++) {
                SessionResponse session = startSession(alice.id(), day.id(), null);
                ExerciseSetResponse existingSet = logSet(alice.id(), session.id(),
                        new LogSetRequest(bench.id(), 1, new BigDecimal("100.00"), 10, null));
                CyclicBarrier barrier = new CyclicBarrier(2);

                Future<CompleteOutcome> completeFuture = pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return patchCompleteSession(http, alice.id(), session.id());
                });
                Future<Integer> deleteFuture = pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return deleteSetStatus(http, alice.id(), session.id(), existingSet.id());
                });

                CompleteOutcome completeOutcome = completeFuture.get(15, TimeUnit.SECONDS);
                int deleteStatus = deleteFuture.get(15, TimeUnit.SECONDS);

                assertThat(completeOutcome.status()).isEqualTo(200);
                assertThat(deleteStatus).isIn(204, 409);

                int dbSetCount = jdbcClient.sql("SELECT COUNT(*) FROM exercise_sets WHERE session_id = :sessionId")
                        .param("sessionId", session.id())
                        .query(Integer.class)
                        .single();

                if (deleteStatus == 204) {
                    assertThat(dbSetCount).isZero();
                    assertThat(completeOutcome.summary().totalSets()).isZero();
                    assertThat(completeOutcome.summary().totalVolume()).isEqualByComparingTo("0");
                } else {
                    assertThat(dbSetCount).isEqualTo(1);
                    assertThat(completeOutcome.summary().totalSets()).isEqualTo(1);
                    assertThat(completeOutcome.summary().totalVolume()).isEqualByComparingTo("1000.00");
                }
            }
        } finally {
            shutdownPool(pool);
        }
    }

    private HttpStatusAndMediaType postStartSession(RestClient http, Long userId, Long workoutDayId) {
        HttpStatusAndMediaType result = http.post()
                .uri("/api/v1/sessions")
                .header(UserContextInterceptor.USER_ID_HEADER, userId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new StartSessionRequest(workoutDayId, null))
                .exchange((req, res) -> new HttpStatusAndMediaType(
                        res.getStatusCode().value(),
                        res.getHeaders().getContentType()
                ));
        assertThat(result).isNotNull();
        return result;
    }

    private void shutdownPool(ExecutorService pool) throws InterruptedException {
        pool.shutdownNow();
        pool.awaitTermination(5, TimeUnit.SECONDS);
    }

    private int postLogSetStatus(
            RestClient http,
            Long userId,
            Long sessionId,
            Long exerciseId,
            BigDecimal weightLbs,
            int reps
    ) {
        Integer status = http.post()
                .uri("/api/v1/sessions/{sessionId}/sets", sessionId)
                .header(UserContextInterceptor.USER_ID_HEADER, userId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LogSetRequest(exerciseId, null, weightLbs, reps, null))
                .exchange((req, res) -> res.getStatusCode().value());
        assertThat(status).isNotNull();
        return status;
    }

    private int deleteSetStatus(RestClient http, Long userId, Long sessionId, Long setId) {
        Integer status = http.delete()
                .uri("/api/v1/sessions/{sessionId}/sets/{setId}", sessionId, setId)
                .header(UserContextInterceptor.USER_ID_HEADER, userId.toString())
                .exchange((req, res) -> res.getStatusCode().value());
        assertThat(status).isNotNull();
        return status;
    }

    private CompleteOutcome patchCompleteSession(RestClient http, Long userId, Long sessionId) {
        CompleteOutcome outcome = http.patch()
                .uri("/api/v1/sessions/{sessionId}/complete", sessionId)
                .header(UserContextInterceptor.USER_ID_HEADER, userId.toString())
                .exchange((req, res) -> {
                    int status = res.getStatusCode().value();
                    SessionSummaryResponse body = (status == 200)
                            ? res.bodyTo(SessionSummaryResponse.class)
                            : null;
                    return new CompleteOutcome(status, body);
                });
        assertThat(outcome).isNotNull();
        return outcome;
    }

    private void awaitLockedTransactions(int expectedWaiters, Duration timeout) throws InterruptedException {
        Instant deadline = Instant.now().plus(timeout);
        while (Instant.now().isBefore(deadline)) {
            Integer waiting = jdbcClient.sql("""
                            SELECT COUNT(*)
                            FROM pg_stat_activity
                            WHERE datname = current_database()
                              AND pid <> pg_backend_pid()
                              AND wait_event_type = 'Lock'
                              AND wait_event IN ('transactionid', 'tuple')
                            """)
                    .query(Integer.class)
                    .single();
            if (waiting >= expectedWaiters) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Timed out waiting for " + expectedWaiters
                + " PostgreSQL backend(s) to block on row lock");
    }
}
