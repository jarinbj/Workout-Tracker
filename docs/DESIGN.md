# **Workout Progression API — Design Document & Roadmap**

*Author: Jarin Jensen \| Created: December 8, 2026 \| Status: In Progress (Milestone 1 — Reporting & Analytics Up Next)*  
*Target Stack: Java 25 (LTS), Spring Boot 4.2, Maven, PostgreSQL 19, Flyway, Spring Data JDBC (JdbcClient), JUnit 5 & Mockito, OpenAPI/Swagger UI, Docker Compose, GitHub Actions, AWS S3 (IAM).*  
*Shared Brain Location: docs/DESIGN.md in Git (live source of truth for Google Antigravity as of December 27, 2026); this Google Doc serves as the milestone snapshot/backup.*

# **1\. Problem Statement & Goals**

## **The Problem**

Tracking strength workouts in a flat notes app (e.g., Samsung Notes) works for remembering current machine settings, but updating a note overwrites previous weights and reps. There is no durable progression history, no automatic personal-record (PR) detection, and no easy way to answer basic questions at the gym like "What did I lift on this machine last time?" or "Which workout day is up next in my rotation?"

## **Project Goals**

* **Practical daily utility:** Replace flat workout notes with an append-only backend API hosted privately on a Proxmox home lab (reachable over Tailscale) and usable from a phone via Swagger UI or a lightweight mobile shortcut.  
* **Portfolio-grade backend craft:** Serve as a clean, non-proprietary public GitHub repository demonstrating production habits: relational schema design, Flyway migrations, non-trivial PostgreSQL queries (JOINs, GROUP BY/HAVING, CTEs, window functions), clean Spring Boot architecture, JUnit 5/Mockito tests, Docker multi-stage builds, GitHub Actions CI, and least-privilege AWS S3 backups.  
* **Professional AI-assisted workflow & skill reinforcement:** Approach the project like a real workplace codebase—owning architecture, design trade-offs, edge cases, SQL/system understanding, and skeptical PR review while using AI pragmatically to accelerate boilerplate (DTOs, controllers, JUnit 5/Mockito tests, smoke-test scripts) and collaborate on implementation.

## **Explicit Non-Goals (Out of Scope for v1)**

* **No custom frontend:** No React, Vue, Angular, Thymeleaf, or custom CSS. Interactive API usage happens via built-in Swagger/OpenAPI UI (or curl / phone HTTP shortcuts).  
* **No multi-user SaaS auth in v1:** Single-user system protected at the network layer via private Tailscale access (optional static `X-API-Key` header filter later if exposed beyond localhost/Tailscale).  
* **No orchestration bloat:** No Kubernetes, Terraform, microservices, or message queues. One Spring Boot service \+ one PostgreSQL database.  
* **No over-modeled fitness features:** No social feeds, workout video hosting, barcode calorie scanners, or wearable integrations in v1.

# **2\. Core Domain & Data Model (PostgreSQL)**

The schema separates the **reusable catalog** (workout rotation templates and machines) from **immutable, append-only history** (completed sessions and logged sets). All schema changes are managed exclusively through versioned Flyway SQL migrations in `src/main/resources/db/migration/` (e.g., `V1__init.sql`) running across all environments, while local-only seed data (`R__seed_rotation.sql`) lives in `src/main/resources/db/local/` and runs only under the `local` Spring profile so production starts empty.

## **Tables**

1. **`workout_days`** — Defines the ordered rotation (e.g., 1: Chest & Triceps, 2: Back & Biceps, 3: Legs & Lower Body, 4: Shoulders & Upper Body, 5: Cardio & Core) so the API tracks sequential rotation regardless of which calendar days you visit the gym.  
   * `id` (`BIGSERIAL PRIMARY KEY`)  
   * `name` (`VARCHAR(100) NOT NULL UNIQUE`)  
   * `rotation_order` (`INT NOT NULL UNIQUE`)  
   * `is_active` (`BOOLEAN NOT NULL DEFAULT TRUE`)  
2. **`exercises`** — Catalog of machines and exercises (fixed pin-selected machines, bodyweight/power tower, cardio).  
   * `id` (`BIGSERIAL PRIMARY KEY`)  
   * `workout_day_id` (`BIGINT NOT NULL REFERENCES workout_days(id)`)  
   * `name` (`VARCHAR(120) NOT NULL`)  
   * `muscle_group` (`VARCHAR(60) NOT NULL`)  
   * `equipment_type` (`VARCHAR(30) NOT NULL` — e.g., `MACHINE`, `DUMBBELL`, `BODYWEIGHT`, `CARDIO`)  
   * `default_notes` (`TEXT` — e.g., seat pin position, pad setting)  
   * `is_active` (`BOOLEAN NOT NULL DEFAULT TRUE`)  
   * Constraint: `UNIQUE (workout_day_id, name)`  
3. **`workout_sessions`** — Live session lifecycle tracking.  
   * `id` (`BIGSERIAL PRIMARY KEY`)  
   * `workout_day_id` (`BIGINT NOT NULL REFERENCES workout_days(id)`)  
   * `status` (`VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS' CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'ABANDONED'))`)  
   * `started_at` (`TIMESTAMPTZ NOT NULL DEFAULT NOW()`)  
   * `completed_at` (`TIMESTAMPTZ NULL`)  
   * `notes` (`TEXT NULL`)  
   * Constraint: `CHECK (completed_at IS NULL OR completed_at >= started_at)`  
4. **`exercise_sets`** — Append-only record of every set performed during a session.  
   * `id` (`BIGSERIAL PRIMARY KEY`)  
   * `session_id` (`BIGINT NOT NULL REFERENCES workout_sessions(id) ON DELETE CASCADE`)  
   * `exercise_id` (`BIGINT NOT NULL REFERENCES exercises(id)`)  
   * `set_number` (`INT NOT NULL CHECK (set_number > 0)`)  
   * `weight_lbs` (`NUMERIC(6,2) NULL CHECK (weight_lbs >= 0)`) — nullable for cardio/bodyweight  
   * `reps` (`INT NULL CHECK (reps > 0)`) — nullable for timed cardio  
   * `duration_seconds` (`INT NULL CHECK (duration_seconds > 0)`) — for Stair Climber / planks  
   * `logged_at` (`TIMESTAMPTZ NOT NULL DEFAULT NOW()`)  
   * Constraint: `UNIQUE (session_id, exercise_id, set_number)`

## **Planned Indexes**

* `idx_sessions_completed_at` on `workout_sessions (completed_at DESC)` — fast lookup of the most recent completed session for rotation calculation.  
* `idx_one_active_session` (`CREATE UNIQUE INDEX idx_one_active_session ON workout_sessions (status) WHERE status = 'IN_PROGRESS'`) — PostgreSQL partial unique index guaranteeing at most one active in-progress session at a time at the database level.  
* `idx_sets_exercise_session` on `exercise_sets (exercise_id, session_id)` — fast lookup of all sets from the previous session per machine, progression history, and PR detection.

# **3\. MVP API Contract**

All endpoints live under `/api/v1`, validate payloads with Bean Validation (`@Valid`), return clean DTOs (never raw database entities), and use a centralized @RestControllerAdvice error format (RFC 7807 ProblemDetail or consistent JSON error envelope).

| Method & Path | Purpose | Notable Backend / SQL Behavior |
| :---- | :---- | :---- |
| `GET /api/v1/health` | Liveness check | Custom HealthController running SELECT 1 via JdbcClient; returns 200 OK (UP) or 503 Service Unavailable (DOWN) on DataAccessException. |
| `GET /api/v1/workout-days` | List active workout days in rotation order | Returns active workout\_days ordered by rotation\_order ASC as clean response DTOs (Java records) via Controller \-\> Service \-\> Repository. |
| `GET /api/v1/rotation/next` | Show which workout day is up next \+ full last-time sets per machine | Prioritizes any active `IN_PROGRESS` session (returning activeSession summary \+ its day's benchmarks); otherwise finds the latest `COMPLETED` session's `rotation_order`, skips inactive days, wraps around to the lowest active `rotation_order` (404 `ProblemDetail` if no active days exist), and joins all logged sets from the most recent `COMPLETED` session per active machine using a PostgreSQL `DENSE_RANK()` CTE partitioned strictly by `exercise_id` (ignoring `workout_sessions.workout_day_id` per ADR-07). |
| `GET /api/v1/workout-days/{id}/last-session` | Check last time's sets, reps, and weights for any specific workout day | Validates an active workout day (404 `ProblemDetail` if missing or inactive) and returns every active machine assigned to that day—preserving machines with zero history as sets: \[\] and null metadata—along with all sets from the most recent `COMPLETED` session per `exercise_id` via the shared `DENSE_RANK()` CTE (not filtered by `workout_sessions.workout_day_id` per ADR-07). |
| `POST /api/v1/sessions` | Start a live workout session | Creates an `IN_PROGRESS` session (`started_at = NOW()`); returns `201 Created` with `sessionId` (or `409 Conflict` if another session is already `IN_PROGRESS`). |
| `POST /api/v1/sessions/{sessionId}/sets` | Log one completed set live between sets | `@Transactional` insert of one `exercise_sets` row (`exercise_id`, `weight_lbs`, `reps`, `duration_seconds`), auto-incrementing `set_number` per exercise within the session if omitted; validates that `exercise_id` exists and is active without requiring `exercise.workout_day_id` to match `session.workout_day_id` (allowing cross-day machine logging); rejects writes to `COMPLETED`/`ABANDONED` sessions (`409 Conflict`) and returns the saved set \+ an `isPersonalRecord` flag and `estimated1Rm` (null for cardio/bodyweight sets) computed via Epley e1RM strictly by `exercise_id` across `COMPLETED`/`IN_PROGRESS` sessions gated by at least one prior `COMPLETED` weighted set (preventing duplicate PR flags on ties within the same session). |
| `PATCH /api/v1/sessions/{sessionId}/complete` | Finish the active workout session | Atomic status update (`status = 'COMPLETED'`, `completed_at = NOW()`) on active session where `status = 'IN_PROGRESS'` (`404 Not Found` / `409 Conflict` if missing or already finished); accepts optional `CompleteSessionRequest` body (omitting body preserves existing notes, providing body trims/normalizes notes); returns `SessionSummaryResponse` (`durationSeconds`, `durationFormatted`, `totalSets`, `totalVolume` across all logged sets in the session). |
| `POST /api/v1/exercises` | Add a new machine/exercise to a workout day | Validates payload with `@Valid`, trims inputs (blank `defaultNotes` \-\> `null`), verifies active `workoutDayId` (`404 Not Found`), and inserts via `JdbcClient RETURNING`; returns `201 Created` with `Location` header (or `400/409` RFC 7807 `ProblemDetail`). |
| `GET /api/v1/exercises/{id}/history` | View progression history for one machine | Returns chronological sessions with top weight, total volume (`weight * reps`), and session-over-session delta using SQL `LAG()` window function. |
| `GET /api/v1/stats/weekly-volume` | Weekly sets & volume per muscle group | Multi-table `JOIN` \+ `GROUP BY` \+ `HAVING` \+ half-open timestamp window (`>=` and `<`) with `COALESCE` for zero-volume groups. |

# **4\. Architecture & Key Trade-Offs (Mini-ADRs)**

* **ADR-01: Append-Only History vs. Mutable Current State**  
  * *Decision:* Never overwrite past workout sets; store each gym visit as a new `workout_sessions` row with child `exercise_sets`.  
  * *Trade-off:* Slightly more query complexity to fetch "current" weight on a machine (requires a window function or `DISTINCT ON`), in exchange for permanent progression history, auditability, and effortless PR detection.  
* **ADR-02: Spring Data JDBC (JdbcClient) \+ Flyway vs. JPA/Hibernate**  
  * *Decision:* Use explicit SQL with `JdbcClient` and Spring Data JDBC, dropping `spring-boot-starter-data-jpa` entirely, and manage schemas exclusively via **Flyway**.  
  * *Trade-off:* Slightly more explicit SQL upfront, in exchange for avoiding repository scanning collisions and Hibernate lazy-loading magic, keeping queries transparent and tunable in PostgreSQL, and directly reinforcing SQL fluency.  
* **ADR-03: Separate Local Dev DB vs. Co-Located Proxmox Prod DB**  
  * *Decision:* Run a disposable local PostgreSQL instance on the dev PC (active under Spring profile `local`) with `application-local.yml` enabling `classpath:db/local` for repeatable dev seed data (`R__seed_rotation.sql`) so production starts with a clean, empty database, and a separate "prod" PostgreSQL container co-located with the app in a single lightweight Linux VM on Proxmox (running Docker Compose).  
  * *Trade-off:* Keeps local experimentation 100% isolated from real gym logs without adding the operational overhead of a staging environment or a dedicated database server. Running Docker inside a Proxmox VM (rather than nested in an LXC) avoids cgroup/UID-mapping friction on upgrades while keeping Postgres hidden on a private container bridge network.  
* **ADR-04: Network-Layer Privacy First (Tailscale)**  
  * *Decision:* Bind the Proxmox deployment strictly to the private LAN/Tailscale interface rather than exposing the API to the public internet.  
  * *Trade-off:* Eliminates TLS/public-auth attack surface for a single-user personal tool while keeping it reachable from a phone at the gym.  
* **ADR-05: Live Set-by-Set Session Lifecycle vs. End-of-Workout Batch Submit**  
  * *Decision:* Model workouts as an explicit `IN_PROGRESS -> COMPLETED` (or `ABANDONED`) session lifecycle where each set is persisted immediately via `POST /sessions/{id}/sets`, backed by a PostgreSQL partial unique index limiting concurrent active sessions to one.  
  * *Trade-off:* Adds state-transition validation (`409 Conflict` on logging to a finished session or starting a second active session), in exchange for matching real gym behavior and guaranteeing zero data loss if a phone browser closes mid-workout.  
* **ADR-06: Strict Package-by-Layer Architecture**  
  * *Decision:* Enforce strict one-way layering (`api/v1` controllers & `api/v1/dto` Java records \-\> `service` \-\> `repository` \-\> `domain` records, plus `exception` `@RestControllerAdvice`). Domain controllers never inject `JdbcClient` directly (`HealthController` is the sole operational exception), and controllers do not wrap domain calls in broad `try/catch` blocks.  
  * *Trade-off:* Slightly more boilerplate for simple read endpoints, in exchange for clean testability (`@WebMvcTest` \+ Mockito), decoupled JSON contracts, and centralized RFC 7807 `ProblemDetail` error handling.  
* **ADR-07: Primary-Day Catalog with Decoupled Cross-Day Exercise History**  
  * *Decision:* Keep `exercises.workout_day_id` as each machine's primary/home day for v1 rotation templates, while explicitly allowing any active `exercise_id` to be logged inside any `IN_PROGRESS` session (`POST /api/v1/sessions/{sessionId}/sets`). All history, PR detection (e1RM), and "last time" queries (`rotation/next`, `workout-days/{id}/last-session`, `exercises/{id}/history`) MUST scope strictly by `exercise_id` across `COMPLETED` sessions—never filtering by `workout_sessions.workout_day_id`. Session detail and summary queries MUST join `exercise_sets` directly to `exercises` on `exercise_id` rather than joining through `workout_sessions.workout_day_id`.  
  * *Trade-off:* Avoids an early Many-to-Many join-table refactor (`workout_day_exercises`) during Milestone 1 while supporting real-world gym behavior (swapping workout days or hitting off-day machines mid-session without corrupting rotation order or splitting machine progression history). Full Many-to-Many day scheduling and nullable `workout_sessions.workout_day_id` for freestyle sessions are deferred to the Parking Lot.

# **5\. Phased Implementation Roadmap**

*Rule of thumb: Freeze Milestone 1 until it runs end-to-end with green tests. Keep each milestone to small, clean, single-purpose Git commits.*

## **Milestone 0: Environment & Repo Skeleton (Completed)**

- [x] Verify local JDK 25 (Temurin), IntelliJ IDEA, and local PostgreSQL (`workout_tracker` database) are installed and running.  
- [x] Generate Spring Boot project via start.spring.io (Maven, Java 25, Spring Web, Validation, PostgreSQL Driver, Flyway, Spring Data JDBC, Spring Boot Actuator, springdoc-openapi for Swagger UI).  
- [x] Initialize Git repository, push initial skeleton to GitHub, and commit this document as `docs/DESIGN.md`.  
- [x] Configure `application.yml` (common settings) \+ `application-local.yml` (local Postgres credentials via env vars or gitignored local override — never commit passwords).

## **Milestone 1: Core Local MVP (Tier 1 Fluency Focus)**

- [x] Write `V1__init.sql` Flyway migration creating `workout_days`, `exercises`, `workout_sessions` (including `status`, `started_at`, `completed_at`), `exercise_sets`, and indexes (including the partial unique index `idx_one_active_session`); add local-only repeatable seed migration `src/main/resources/db/local/R__seed_rotation.sql` (configured via `spring.flyway.locations` in `application-local.yml` so production starts empty) (Completed).  
- [x] Walking Skeleton (Issue \#1: `GET /api/v1/health` and `GET /api/v1/workout-days` with `Controller -> Service -> Repository` \+ `WorkoutDayServiceTest`) (Completed).  
- [x] Exercise Catalog Creation & Global Error Handling (Issue \#2: `POST /api/v1/exercises` \+ centralized `@RestControllerAdvice ProblemDetail` error handling) (Completed).  
- [x] Implement `GET /api/v1/rotation/next` and `GET /api/v1/workout-days/{id}/last-session` returning full set-by-set history from the last time each machine was performed (Completed — Issue \#8).  
- [x] Implement session lifecycle endpoints: `POST /api/v1/sessions` (start), `POST /api/v1/sessions/{sessionId}/sets` (log single set live \+ auto `set_number` \+ PR flag), and `PATCH /api/v1/sessions/{sessionId}/complete` (finish) (Completed — Issue \#6).  
- [ ] Implement reporting endpoints: `GET /api/v1/exercises/{id}/history` (`LAG()`) and `GET /api/v1/stats/weekly-volume` (`GROUP BY`/`HAVING`).  
- [x] JUnit 5 \+ Mockito unit tests covering rotation wrap-around, active-session priority, rejecting concurrent active sessions, rejecting set logs on completed sessions, auto-numbering sets, and PR detection (Completed across Issues \#1, \#2, \#6, and \#8; reporting tests will ship with the next issue).  
- [ ] Verify the full create \-\> query \-\> history \-\> next-rotation loop via Swagger UI (`/swagger-ui/index.html`) against local PostgreSQL.

## **Milestone 2: Dockerize & Deploy to Proxmox "Prod" (Tier 2 — Docker)**

- [ ] Write a clean **multi-stage `Dockerfile`**: Maven/JDK 25 build stage \-\> slim JRE 25 runtime stage, dedicated non-root user, and `.dockerignore`.  
- [ ] Write `docker-compose.yml` running the Spring Boot app \+ PostgreSQL on a private bridge network with a named volume, Postgres healthcheck (`pg_isready`), app `depends_on: condition: service_healthy`, and `.env` injection (gitignored, with `.env.example` committed).  
- [ ] Spin up a lightweight Debian/Ubuntu VM on Proxmox (\~1.5–2 GB RAM, Docker Engine installed), deploy via `docker compose up -d`, and verify Swagger UI is reachable from your phone over Tailscale.  
- [ ] Add a simple scheduled `pg_dump` backup script (cron or `systemd` timer) saving compressed `.sql.gz` snapshots outside the container volume.

## **Milestone 3: Automated CI Pipeline (Tier 2 — GitHub Actions)**

- [ ] Create `.github/workflows/ci.yml` running on `pull_request` and `push` to `main`: checkout, JDK 25 setup with Maven dependency caching, `mvn test`, and `docker build` verification.  
- [ ] Open a test PR with an intentionally failing JUnit assertion to confirm CI fails closed, fix it, and merge green.  
- [ ] Add a clean top-level `README.md` with project overview, architecture summary, CI status badge, quick local run steps (`docker compose up`), and a link to `docs/DESIGN.md`.

## **Milestone 4: Core AWS Building Blocks (Tier 2 — AWS)**

- [ ] Ensure AWS root MFA and a low monthly billing alarm (\$5–\$10) are active before creating any resources.  
- [ ] Create a private S3 bucket (block all public access, default encryption enabled) and a least-privilege IAM policy/user scoped strictly to `s3:PutObject` and `s3:ListBucket` on `backups/workout-tracker/*`.  
- [ ] Extend the Proxmox backup script to upload nightly compressed `pg_dump` files to S3 and verify a restore into your local dev Postgres database works end-to-end.  
- [ ] *(Optional Cloud Lab)* Run a short-lived ECS Fargate \+ private RDS PostgreSQL dry run with locked-down security groups, inspect logs in CloudWatch, then tear down all compute/DB resources to keep AWS spend near zero.

## **Later / Nice-to-Have Ideas (Strictly After Milestone 3\)**

- [ ] Add a minimal `X-API-Key` Spring filter if you ever expose the API beyond Tailscale.  
- [ ] Add Testcontainers integration tests (`@Testcontainers` \+ real PostgreSQL container) to verify Flyway migrations and window-function SQL queries directly in CI.  
- [ ] Build a quick Android / HTTP Shortcuts button on your phone to hit `GET /api/v1/rotation/next` and `POST /api/v1/sessions` in two taps at the gym.  
- [ ] Add optional daily nutrition/calorie summary logging as a separate `daily_nutrition_logs` table with rolling 7-day average SQL queries.

# **6\. Sprint Log & Issue Backlog**

## **Current Snapshot**

* **Active Milestone:** Milestone 1 — Core Local MVP  
* **Last Completed Issue:** Issue \#8 (Next Rotation & Last-Session History — `GET /api/v1/rotation/next`, `GET /api/v1/workout-days/{id}/last-session`) — merged December 22, 2026  
* **Next Active Issue:** Issue \#10 — Implement exercise progression history and weekly volume stats endpoints (`GET /api/v1/exercises/{id}/history`, `GET /api/v1/stats/weekly-volume`)  
* **Live Endpoints:** `GET /api/v1/health`, `GET /api/v1/workout-days`, `GET /api/v1/workout-days/{id}/last-session`, `GET /api/v1/rotation/next`, `POST /api/v1/exercises`, `POST /api/v1/sessions`, `POST /api/v1/sessions/{sessionId}/sets`, `PATCH /api/v1/sessions/{sessionId}/complete`  
* **Current Flyway State:** `src/main/resources/db/migration/V1__init.sql` (schema \+ indexes) and `src/main/resources/db/local/R__seed_rotation.sql` (local-only repeatable seed with 5 workout days and 24 exercises)  
* **Architecture:** Strict one-way package-by-layer (`api/v1`, `api/v1/dto`, `service`, `repository`, `domain`, `exception`)  
* **Local Test Command (PowerShell):** `.\mvnw.cmd test "-Dspring.profiles.active=local"` (quotes prevent PowerShell from splitting the `-D` flag, and the `local` profile supplies local PostgreSQL credentials required by `WorkoutTrackerApplicationTests`).  
* **Development Style:** Professional AI-assisted workflow using Google Antigravity with Git-native context (updated Dec 27, 2026: user owns architecture, design decisions, edge cases, understanding of every line merged, and PR review; `docs/DESIGN.md` is the live Shared Brain, `AGENTS.md` holds standing rules, and `.agents/skills/` drives recurring issue/PR/sprint workflows).

## **Issue Log**

| Issue \# | Title | Status | Key Files / Decisions |
| :---- | :---- | :---- | :---- |
| \#1 | Walking Skeleton: Health Check & Active Workout Days | Completed (2026-12-08) | `V1__init.sql`, `R__seed_rotation.sql` (local-only profile), `HealthController` (200/503), `WorkoutDay` record, `WorkoutDayRepository` (`JdbcClient`), `WorkoutDayService`, `WorkoutDayResponse` DTO, `WorkoutDayController`, `WorkoutDayServiceTest` (JUnit 5/Mockito) |
| \#2 | Exercise Catalog Creation & Centralized Error Handling | Completed (2026-12-10) | `EquipmentType` enum, `Exercise` record, `CreateExerciseRequest` (`@Valid`) & `ExerciseResponse` DTOs, `GlobalExceptionHandler` (`@RestControllerAdvice` RFC 7807 `ProblemDetail` for 400/404/409/500 with field-level errors map), `ResourceNotFoundException`, `DuplicateResourceException`, `WorkoutDayRepository.existsActiveById`, `ExerciseRepository.createExercise` (`INSERT ... RETURNING`), `ExerciseService` (trimming, blank-to-null notes, `DuplicateKeyException` \-\> 409), `ExerciseController` (`POST /api/v1/exercises`, 201 \+ Location via `ServletUriComponentsBuilder`), `ExerciseServiceTest` & updated `WorkoutDayServiceTest` |
| \#6 | Live Workout Session Lifecycle | Completed (2026-12-15) | `SessionStatus` enum, `WorkoutSession`, `ExerciseSet`, `LoggedSetResult`, `SessionStats`, `SessionSummary` domain records; `StartSessionRequest`, `LogSetRequest`, `CompleteSessionRequest`, `SessionResponse`, `ExerciseSetResponse` (with `estimated1Rm`), `SessionSummaryResponse` DTOs; `InvalidSessionStateException` & `GlobalExceptionHandler` 409 Conflict handler; `ExerciseRepository.existsActiveById`, `WorkoutSessionRepository` (`createSession`, `findById`, atomic `completeSession`), `ExerciseSetRepository` (`findNextSetNumber`, `findRunningPrE1rm` Epley e1RM with `HAVING COMPLETED` baseline, `createSet`, `getSessionStats`); `WorkoutSessionService` (`@TransactionallogSet` & `completeSession`, ADR-07 cross-day logging, `BigDecimal` Epley e1RM); `WorkoutSessionController` (`POST /sessions`, `POST /sessions/{sessionId}/sets`, `PATCH /sessions/{sessionId}/complete`); `WorkoutSessionServiceTest` (17 JUnit 5/Mockito tests) |
| \#8 | Next Rotation & Last-Session History | Completed (2026-12-22) | `LastCompletedExerciseSet`, `ExerciseLastSession`, `WorkoutDayLastSession`, `NextRotation` domain records; `ActiveSessionSummaryResponse`, `LastSessionSetResponse`, `ExerciseLastSessionResponse`, `WorkoutDayLastSessionResponse`, `NextRotationResponse` DTOs; `WorkoutDayRepository` (`findById`, `findActiveById`), `ExerciseRepository.findAllActiveByWorkoutDayId`, `WorkoutSessionRepository` (`findActiveSession`, `findLatestCompletedRotationOrder`), `ExerciseSetRepository.findLastCompletedSetsForWorkoutDay` (PostgreSQL `DENSE_RANK()` CTE partitioned by `exercise_id`, ADR-07 cross-day compliant); `WorkoutDayService` (`getLastSessionForWorkoutDay`, package-private `assembleLastSession`), `RotationService` (`getNextRotation` with active-session priority, inactive-day skip, wrap-around); `WorkoutDayController` (`GET /api/v1/workout-days/{id}/last-session`), `RotationController` (`GET /api/v1/rotation/next`); `RotationServiceTest` (7 tests) & `WorkoutDayServiceTest` (3 tests); verified live against local PostgreSQL |

## **Up Next (Ready Queue)**

* **Issue \#10 — \[Milestone 1 \| backend\] Implement exercise progression history and weekly volume stats endpoints (`GET /api/v1/exercises/{id}/history`, `GET /api/v1/stats/weekly-volume`)** (Est: 2–3 days)  
  * **Goal:** Complete the final two Milestone 1 reporting endpoints to deliver chronological session-over-session progression tracking (PostgreSQL `LAG()`) and weekly muscle-group volume analytics, closing out Milestone 1's core MVP loop.  
  * **Scope:**  
    * `GET /api/v1/exercises/{id}/history`: Validate active exercise (404 if missing/inactive); query `COMPLETED` sessions strictly by `exercise_id` (ADR-07 cross-day compliant) ordered chronologically (`completed_at ASC, session_id ASC`) using a PostgreSQL CTE \+ `LAG()` window function returning `sessionId`, `completedAt`, `workoutDayName`, `setCount`, `topWeightLbs`, `totalVolumeLbs`, `topWeightDeltaLbs`, and `volumeDeltaLbs`.  
    * `GET /api/v1/stats/weekly-volume`: Accept optional `weekStart` (`LocalDate`, defaults to current UTC Monday via injected `Clock`) and `minSets` (default `0`, validated `>= 0`); aggregate `COMPLETED` sets per muscle group via multi-table `LEFT JOIN` \+ `GROUP BY` \+ `HAVING` over a half-open UTC 7-day window (`>= windowStart AND < windowEnd`) with `COALESCE` for zero-volume groups.  
    * Follow strict ADR-06 layering (`StatsController` / `ExerciseController` \-\> Services \-\> Repositories \-\> domain records & Java record DTOs) and verify the full Milestone 1 loop via Swagger UI against local PostgreSQL.  
  * **Edge Cases:** Unknown/inactive exercise returns 404; active exercise with no completed sessions returns `history: []`; first session has `null` `LAG()` deltas; cardio/bodyweight sets (`weight_lbs` or `reps` null) contribute `0` to volume and `null` to top weight/delta without failing; cross-day sets are included per ADR-07; half-open window includes `>= windowStart` and excludes `>= windowEnd`; `IN_PROGRESS` and `ABANDONED` sessions are excluded; invalid query params return 400 `ProblemDetail`.  
  * **Acceptance Criteria:** Both endpoints return accurate SQL aggregations and RFC 7807 `ProblemDetail` errors under ADR-06/ADR-07; full create \-\> log \-\> complete \-\> history \-\> stats \-\> next-rotation loop verified live in Swagger UI; unit tests pass.  
  * **Unit Test Checklist:** Exercise history service tests (chronological deltas, empty history, 404 missing/inactive exercise); `StatsService` tests (default UTC Monday calculation with fixed `Clock`, explicit `weekStart` & `minSets`, half-open bounds, zero-volume preservation, negative `minSets` rejection).  
* **Issue \#11 — \[Milestone 1 \| backend\] Pre-prod readiness: workout day creation, session abandonment, and error/test hardening** (Est: 1–2 days)  
  * **Goal:** Close the final operational and testing blockers before deploying an empty production database to Proxmox (Milestone 2\) and running database-free GitHub Actions CI (Milestone 3).  
  * **Scope:**  
    * `POST /api/v1/workout-days`: Create a new active workout day (`name`, `rotationOrder`) with `@Valid`, trimmed `name`, `201 Created` \+ `Location` header, and `DuplicateKeyException` \-\> `409 Conflict` (`DuplicateResourceException`) so empty prod databases (ADR-03) can be bootstrapped via API/Swagger.  
    * `PATCH /api/v1/sessions/{sessionId}/abandon`: Atomically mark an `IN_PROGRESS` session `ABANDONED` (`completed_at = NOW()`), releasing `idx_one_active_session` on accidental starts (`404` if missing, `409` if already `COMPLETED`/`ABANDONED`).  
    * `GlobalExceptionHandler` hardening: Map `NoResourceFoundException` \-\> `404 Not Found` and `HttpRequestMethodNotSupportedException` \-\> `405 Method Not Allowed` (`ProblemDetail`).  
    * CI-ready Maven test setup: Remove/decouple `WorkoutTrackerApplicationTests` (`@SpringBootTest`) so plain `./mvnw test` runs without PostgreSQL, and configure `maven-surefire-plugin` with ByteBuddy `-javaagent` to silence the JDK 25 Mockito self-attach warning.  
    * Optional Issue \#8 hygiene: Add `@Transactional(readOnly = true)` on multi-query read methods (`RotationService.getNextRotation`, `WorkoutDayService.getLastSessionForWorkoutDay`), extract shared `ExerciseLastSessionResponse.from(...)`, and sync `docs/DESIGN.md` in Git for Milestone 1 close-out.  
  * **Edge Cases:** Blank/oversized workout day name or `rotationOrder <= 0` returns 400 with field errors; duplicate name or `rotationOrder` returns 409; abandoning an already finished session returns 409; abandoned sessions do not advance `GET /api/v1/rotation/next` and immediately allow starting a new session; wrong HTTP verbs return 405 and unknown routes return 404; `./mvnw test` passes with PostgreSQL stopped.  
  * **Acceptance Criteria:** `POST /api/v1/workout-days` and `PATCH /api/v1/sessions/{sessionId}/abandon` work end-to-end; 404/405 handlers return RFC 7807 `ProblemDetail`; plain `./mvnw test` passes without `-Dspring.profiles.active=local` or Mockito agent warnings; `docs/DESIGN.md` synced.  
  * **Unit Test Checklist:** `WorkoutDayServiceTest` (create trimming, duplicate key \-\> 409); `WorkoutSessionServiceTest` (abandon success, 404 missing, 409 already completed/abandoned); `GlobalExceptionHandler` 404/405 tests; `ExerciseServiceTest` blank `defaultNotes` \-\> `null` normalization test.  
* **Issue \#12 — \[Milestone 2 \| devops\] Containerize API and PostgreSQL stack with multi-stage Dockerfile and Docker Compose** (Est: 1–2 days)  
  * **Goal:** Package the Spring Boot API and PostgreSQL 19 into a reproducible, non-root containerized stack with Docker Compose and verify clean-database startup locally before deploying to Proxmox.  
  * **Scope:**  
    * Multi-stage `Dockerfile` (Maven/JDK 25 build stage \-\> slim JRE 25 runtime stage running as dedicated non-root user) and `.dockerignore`.  
    * `docker-compose.yml` running `api` \+ `db` (`postgres:19`) on a private bridge network with named volume (`pgdata`), `pg_isready` healthcheck on `db`, `depends_on: condition: service_healthy`, API healthcheck, and environment-variable DB wiring with the `local` profile disabled so production starts unseeded (ADR-03).  
    * Commit `.env.example` with placeholder vars and ensure `.env` is gitignored.  
  * **Edge Cases:** API waits for PostgreSQL readiness without crash-looping; `R__seed_rotation.sql` does NOT run in Docker Compose; container runs as non-root; missing required `.env` variables fail fast; data survives container restarts (`docker compose down && docker compose up -d`).  
  * **Acceptance Criteria:** `docker build` succeeds cleanly; `docker compose up --build -d` boots both services healthy; Flyway applies `V1__init.sql` only (`GET /api/v1/workout-days` starts empty `[]`); `POST /api/v1/workout-days` \+ session logging persists across restarts; zero secrets committed.  
  * **Unit Test & Verification Checklist:** `./mvnw test` passes as regression gate; verify non-root user (`docker compose exec api id`); verify empty initial catalog (no dev seed); verify persistence across container restart; verify `docker compose ps` shows both services `(healthy)`.  
* **Issue \#13 — \[Milestone 2 \| devops\] Deploy to Proxmox VM over Tailscale and add automated pg\_dump backups** (Est: 1–2 days)  
  * **Goal:** Deploy the containerized API privately on a Proxmox Linux VM reachable over Tailscale (ADR-04) and safeguard workout history with nightly compressed `pg_dump` backups and a verified restore drill.  
  * **Scope:**  
    * Provision a lightweight Debian/Ubuntu VM on Proxmox (\~1.5–2 GB RAM) with Docker Engine, Docker Compose, and Tailscale; bind API strictly to private LAN/Tailscale interface (never public internet).  
    * Add `scripts/backup-db.sh` running `docker compose exec -T db pg_dump` piped to `gzip` outside the container volume with timestamped filenames and retention pruning (e.g., 14–30 days), scheduled nightly via systemd timer or cron.  
    * Add `docs/DEPLOYMENT.md` covering VM setup, deployment updates, backup configuration, and restore steps; bootstrap live workout days/machines via Swagger UI and verify mobile access over Tailscale.  
  * **Edge Cases:** `set -euo pipefail` prevents leaving 0-byte corrupt `.sql.gz` files or pruning valid backups on `pg_dump` failure; `-T` flag avoids cron/systemd TTY failures; `.env` locked down (`chmod 600`) on the VM; no private IPs or credentials committed to Git.  
  * **Acceptance Criteria:** Live Proxmox stack returns `200 UP` on `/api/v1/health` and serves Swagger UI to phone over Tailscale; `scripts/backup-db.sh` and `docs/DEPLOYMENT.md` are committed; nightly backup writes valid compressed snapshots outside the volume; restore drill into a local disposable Postgres DB succeeds with intact data.  
  * **Unit Test & Verification Checklist:** `./mvnw test` regression gate stays green; `bash -n scripts/backup-db.sh` syntax check passes; failure-mode check confirms clean non-zero exit with no partial `.sql.gz` artifact; local restore test confirms all 4 tables and row counts match; phone Tailscale smoke test passes.

## **Parking Lot / Deferred Follow-Ups**

* Split "Leg Curl Machine (Seated or Lying)" into two separate exercises once PR tracking begins (60-70 lb resistance difference between machines).  
* Add `POST /api/v1/workout-days` (or an initial production setup flow) before deploying an empty database to Proxmox.  
* Sync `docs/DESIGN.md` back to this Google Drive Design Doc snapshot/backup at the end of each milestone.  
* Handle Spring's `NoResourceFoundException` in `GlobalExceptionHandler` so unknown URLs return 404 Not Found instead of hitting the 500 Exception catch-all.  
* Add a dedicated `ExerciseServiceTest` case asserting blank/whitespace `defaultNotes` normalize to null (optional unit-test polish from Issue \#2).  
* Add `PATCH /api/v1/exercises/{id}` to edit/prune `default_notes` on an exercise anytime to prevent bloat.  
* Add `PATCH /api/v1/sessions/{id}/notes` to edit session notes mid-workout or retroactively after completion.  
* Add `PATCH /api/v1/sessions/{id}/sets/{setId}` (and/or session timestamp editing) to fix a logged set or missed cardio duration after the fact.  
* Add `PATCH /api/v1/sessions/{id}/abandon` to explicitly mark an active session `ABANDONED`.  
* (Optional) Add an end-of-session PR highlights list on `PATCH /api/v1/sessions/{sessionId}/complete` showing only the single highest peak PR per exercise for that workout.  
* Add multi-category PR tracking (separate raw weight PR, rep PR, bodyweight rep PR, and volume PR) beyond Epley e1RM.  
* Full catalog decoupling (`V2` Flyway migration): replace `exercises.workout_day_id` with a Many-to-Many `workout_day_exercises` join table (allowing the same machine to appear on multiple template days with unified history) and optionally make `workout_sessions.workout_day_id` nullable for ad-hoc freestyle sessions (updating `GET /api/v1/rotation/next` to skip freestyle sessions when calculating the next rotation day).  
* 2-user household support (future Flyway migration): add a lightweight `users` table with static per-user `X-API-Key` header auth over Tailscale, backfill `user_id` (defaulting existing records to user 1\) on user-scoped tables so each user has independent rotations, PRs, and machine `default_notes`, and rebuild `idx_one_active_session` on `(user_id, status)` so both users can log concurrent active sessions without hitting a 409 Conflict.  
* Remove or convert Spring Initializr's starter `WorkoutTrackerApplicationTests` (`@SpringBootTest`) before Milestone 3 CI so `./mvnw test` runs cleanly without a live PostgreSQL instance (until Testcontainers are added). (Until then, run local tests in PowerShell with `.\mvnw.cmd test "-Dspring.profiles.active=local"`.)  
* Configure `maven-surefire-plugin` with ByteBuddy `-javaagent` to silence the JDK 25 Mockito dynamic self-attach warning.  
* Handle Spring's `HttpRequestMethodNotSupportedException` (or extend `ResponseEntityExceptionHandler`) in `GlobalExceptionHandler` so wrong HTTP verbs (e.g., POST to `PATCH /api/v1/sessions/{id}/complete`) return 405 Method Not Allowed instead of hitting the 500 catch-all.  
* Optional Issue \#8 cleanup: extract duplicated `toExerciseResponse` mapping from `RotationController` and `WorkoutDayController` into `ExerciseLastSessionResponse.from(...)` and add `@Transactional(readOnly = true)` to multi-query read service methods (`RotationService.getNextRotation`, `WorkoutDayService.getLastSessionForWorkoutDay`).  
* Extend `GET /api/v1/stats/weekly-volume` with an optional flexible date range (e.g., custom `days` window beyond 7 days or a multi-week `DATE_TRUNC('week', completed_at)` time-series endpoint) for longer-term volume trends and future frontend/dashboard charts.  
* Optional Swagger UI alternatives (post-Milestone 2, alongside the Android HTTP Shortcuts idea in Section 5): drop in Scalar reading `/v3/api-docs` (via a tiny static HTML page if Spring Boot 4.2 starter compatibility lags) for a cleaner dark-mode browser API viewer, and/or serve a single lightweight static `index.html` from `src/main/resources/static/` with large mobile tap targets for live gym logging without adding a React/Node frontend build.

## **Sprint Workflow Protocol (Git-Native Antigravity Workflow)**

* **Live Shared Brain:** `docs/DESIGN.md` in the Git repository is the live source of truth read directly by Google Antigravity. This Google Doc is synced from `docs/DESIGN.md` at milestone boundaries as a backup snapshot.  
* **Standing Rules & Skills:** Repo root `AGENTS.md` automatically loads architecture guardrails (ADR-02, ADR-03, ADR-06, ADR-07), mentoring rules, and Git/test constraints into every Antigravity session. Recurring workflows live in `.agents/skills/` (`/start-issue`, `/pre-pr-review`, `/close-issue`, `/plan-sprint`).  
* **Kickoff (new Antigravity session per issue):** Start on a clean feature branch (`git checkout main && git pull && git checkout -b issue-[N]-short-name`) and invoke `/start-issue [N]` so Antigravity reads `docs/DESIGN.md`, runs `gh issue view [N]`, verifies acceptance criteria, and confirms which parts to write hands-on vs. generate.  
* **Pre-PR Review:** After `.\mvnw.cmd test "-Dspring.profiles.active=local"` and Swagger UI smoke tests pass, invoke `/pre-pr-review` to inspect `git diff main...HEAD` against acceptance criteria and ADRs and generate the `gh pr create` command (keep Antigravity tool permissions on request-review for git push and gh pr create).  
* **Close-out (after PR merge):** Invoke `/close-issue [N]` to update `docs/DESIGN.md` Section 6 (Current Snapshot, Issue Log, Ready Queue, Parking Lot) and any changed API/ADR rows, commit the updated doc, and pull main locally. Sync `docs/DESIGN.md` back to this Drive backup doc at milestone close-out.  
* **Issue Numbering:** GitHub shares a single counter between Issues and Pull Requests. Keep uncreated Ready Queue tickets labeled "Queued (Not Yet in GitHub)" and only assign \#N after `gh issue create` returns the actual GitHub number (synced via `gh issue list`).  
* **Playbook Reference:** See companion document [Workout Progression API \- Sprint Workflow & Prompt Playbook](https://docs.google.com/document/d/1LASIdfXgEBaV-iywyXEbccN4UAmOAiCnohHSGKWNTbA/edit) for `AGENTS.md` setup, Antigravity skill definitions, and PM/developer role rules.