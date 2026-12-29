# **Workout Progression API — Design Document & Roadmap**

*Author: Jarin Jensen \| Created: December 8, 2026 \| Status: In Progress (Milestones 1, 2 & 3 Complete — Milestone 4: Mobile-First Gym Web UI In Progress)*  
*Target Stack: Java 25 (LTS), Spring Boot 4.2, Maven, PostgreSQL 19, Flyway, Spring Data JDBC (JdbcClient), JUnit 5 & Mockito, OpenAPI/Swagger UI, React + TypeScript + Vite + Tailwind CSS (`/frontend`), Docker Compose, GitHub Actions, AWS S3 (IAM).*  
*Shared Brain Location: docs/DESIGN.md in Git (live source of truth for Google Antigravity as of December 27, 2026); this Google Doc serves as the milestone snapshot/backup.*

# **1\. Problem Statement & Goals**

## **The Problem**

Tracking strength workouts in a flat notes app (e.g., Samsung Notes) works for remembering current machine settings, but updating a note overwrites previous weights and reps. There is no durable progression history, no automatic personal-record (PR) detection, and no easy way to answer basic questions at the gym like "What did I lift on this machine last time?" or "Which workout day is up next in my rotation?"

## **Project Goals**

* **Practical daily utility:** Replace flat workout notes with an append-only backend API hosted privately on a Proxmox home lab (reachable over Tailscale) paired with a thin, mobile-first web UI (`/frontend`) for fast between-sets logging at the gym (plus Swagger UI for API inspection).  
* **Portfolio-grade backend craft:** Serve as a clean, non-proprietary public GitHub repository demonstrating production habits: relational schema design, Flyway migrations, non-trivial PostgreSQL queries (JOINs, GROUP BY/HAVING, CTEs, window functions), clean Spring Boot architecture, JUnit 5/Mockito tests, Docker multi-stage builds, GitHub Actions CI, and least-privilege AWS S3 backups.  
* **Professional AI-assisted workflow & skill reinforcement:** Approach the project like a real workplace codebase—owning architecture, design trade-offs, edge cases, SQL/system understanding, and skeptical PR review while using AI pragmatically to accelerate boilerplate (DTOs, controllers, JUnit 5/Mockito tests, smoke-test scripts) and collaborate on implementation.

## **Explicit Non-Goals (Out of Scope for v1 / v1.1)**

* **No heavyweight native mobile or over-engineered frontend:** No Android Studio, React Native, APK builds, offline IndexedDB sync queues, or heavy frontend state/charting frameworks. Milestone 4 adds a thin, AI-assisted mobile-first React + TypeScript + Vite + Tailwind web UI in `/frontend` strictly for gym utility, while backend architecture and SQL remain the primary hands-on showcase.  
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
| `POST /api/v1/workout-days` | Add a new workout day to the rotation | Validates payload with `@Valid` (`@NotBlank @Size(max = 100)`, `@NotNull @Positive`), trims `name`, inserts via `JdbcClient RETURNING` (`is_active = TRUE` default), returns `201 Created` \+ `Location` header, and maps duplicate `name` or `rotation_order` (`DuplicateKeyException`) to `409 Conflict` RFC 7807 `ProblemDetail`. |
| `GET /api/v1/rotation/next` | Show which workout day is up next \+ full last-time sets per machine | Prioritizes any active `IN_PROGRESS` session (returning activeSession summary \+ its day's benchmarks); otherwise finds the latest `COMPLETED` session's `rotation_order`, skips inactive days, wraps around to the lowest active `rotation_order` (404 `ProblemDetail` if no active days exist), and joins all logged sets from the most recent `COMPLETED` session per active machine using a PostgreSQL `DENSE_RANK()` CTE partitioned strictly by `exercise_id` (ignoring `workout_sessions.workout_day_id` per ADR-07). |
| `GET /api/v1/workout-days/{id}/last-session` | Check last time's sets, reps, and weights for any specific workout day | Validates an active workout day (404 `ProblemDetail` if missing or inactive) and returns every active machine assigned to that day—preserving machines with zero history as sets: \[\] and null metadata—along with all sets from the most recent `COMPLETED` session per `exercise_id` via the shared `DENSE_RANK()` CTE (not filtered by `workout_sessions.workout_day_id` per ADR-07). |
| `POST /api/v1/sessions` | Start a live workout session | Creates an `IN_PROGRESS` session (`started_at = NOW()`); returns `201 Created` with `sessionId` (or `409 Conflict` if another session is already `IN_PROGRESS`). |
| `GET /api/v1/sessions/{sessionId}` | Fetch session detail + logged sets for reload recovery | `@Transactional(readOnly = true)` two-query lookup returning session header (including `workoutDayName`) plus all logged sets joined directly to `exercises` on `exercise_id` (ADR-07 cross-day compliant, ordered by `logged_at ASC, id ASC`, no `is_active` filter so historical machines/days still render); returns `sets: []` when empty or `404 ProblemDetail` if missing. |
| `POST /api/v1/sessions/{sessionId}/sets` | Log one completed set live between sets | `@Transactional` insert of one `exercise_sets` row (`exercise_id`, `weight_lbs`, `reps`, `duration_seconds`), auto-incrementing `set_number` per exercise within the session if omitted; validates that `exercise_id` exists and is active without requiring `exercise.workout_day_id` to match `session.workout_day_id` (allowing cross-day machine logging); rejects writes to `COMPLETED`/`ABANDONED` sessions (`409 Conflict`) and returns the saved set \+ an `isPersonalRecord` flag and `estimated1Rm` (null for cardio/bodyweight sets) computed via Epley e1RM strictly by `exercise_id` across `COMPLETED`/`IN_PROGRESS` sessions gated by at least one prior `COMPLETED` weighted set (preventing duplicate PR flags on ties within the same session). |
| `DELETE /api/v1/sessions/{sessionId}/sets/{setId}` | Undo a mistyped set in an active session | `@Transactional` delete guarded by `SELECT ... FROM workout_sessions WHERE id = :id FOR UPDATE` to serialize against concurrent `complete`/`abandon` updates; returns `404 Not Found` if session missing, `409 Conflict` (`InvalidSessionStateException`) if `COMPLETED`/`ABANDONED` (checked before `setId`), `404 Not Found` if set missing or belongs to another session (`WHERE id = :setId AND session_id = :sessionId`), and `204 No Content` on success (`findNextSetNumber` stays collision-free). |
| `PATCH /api/v1/sessions/{sessionId}/complete` | Finish the active workout session | Atomic status update (`status = 'COMPLETED'`, `completed_at = NOW()`) on active session where `status = 'IN_PROGRESS'` (`404 Not Found` / `409 Conflict` if missing or already finished); accepts optional `CompleteSessionRequest` body (omitting body preserves existing notes, providing body trims/normalizes notes); returns `SessionSummaryResponse` (`durationSeconds`, `durationFormatted`, `totalSets`, `totalVolume` across all logged sets in the session). |
| `PATCH /api/v1/sessions/{sessionId}/abandon` | Cancel an active workout session | Atomic status update (`status = 'ABANDONED'`, `completed_at = NOW()`) guarded by `WHERE status = 'IN_PROGRESS'` (`404 Not Found` / `409 Conflict` if missing or already finished); accepts optional `AbandonSessionRequest` body (preserve when omitted, trim/blank-to-null when provided); returns `200 OK` `SessionResponse`, immediately releasing `idx_one_active_session` without advancing `GET /api/v1/rotation/next`. |
| `GET /api/v1/exercises` | List active exercises across active workout days | `@Transactional(readOnly = true)` catalog query joining `exercises` and `workout_days` filtered by `e.is_active = TRUE AND wd.is_active = TRUE`, ordered by `wd.rotation_order ASC, e.name ASC`, returning `ExerciseCatalogItemResponse` DTOs (including `workoutDayId` and `workoutDayName`). |
| `POST /api/v1/exercises` | Add a new machine/exercise to a workout day | Validates payload with `@Valid`, trims inputs (blank `defaultNotes` \-\> `null`), verifies active `workoutDayId` (`404 Not Found`), and inserts via `JdbcClient RETURNING`; returns `201 Created` with `Location` header (or `400/409` RFC 7807 `ProblemDetail`). |
| `GET /api/v1/exercises/{id}/history` | View progression history for one machine | Validates active exercise (`404 Not Found` `ProblemDetail` if missing/inactive); aggregates `COMPLETED` sessions strictly by `exercise_id` (ADR-07 cross-day compliant, joining `workout_days` only for `workoutDayName`) and computes chronological session-over-session `topWeightDeltaLbs` and `volumeDeltaLbs` via a PostgreSQL CTE \+ `LAG()` window function (`ORDER BY completed_at ASC, session_id ASC`), with null-safe cardio/bodyweight handling (`topWeightLbs: null`, `totalVolumeLbs: 0`). |
| `GET /api/v1/stats/weekly-volume` | Weekly sets & volume per muscle group | Accepts optional `weekStart` (`LocalDate`, defaults to current UTC Monday via injected `Clock`) and `minSets` (default `0`, `@Min(0)` \+ `InvalidRequestException` \-\> `400` `ProblemDetail`); aggregates active muscle groups via a filtered `completed_sets_in_window` CTE \+ `LEFT JOIN` \+ `GROUP BY` \+ `HAVING` over a half-open UTC 7-day window (`>= windowStart AND < windowEnd`) with `COALESCE` for zero-volume groups. |

# **4\. Architecture & Key Trade-Offs (Mini-ADRs)**

* **ADR-01: Append-Only History vs. Mutable Current State**  
  * *Decision:* Never overwrite past workout sets; store each gym visit as a new `workout_sessions` row with child `exercise_sets`.  
  * *Trade-off:* Slightly more query complexity to fetch "current" weight on a machine (requires a window function or `DISTINCT ON`), in exchange for permanent progression history, auditability, and effortless PR detection.  
* **ADR-02: Spring Data JDBC (JdbcClient) \+ Flyway vs. JPA/Hibernate**  
  * *Decision:* Use explicit SQL with `JdbcClient` and Spring Data JDBC, dropping `spring-boot-starter-data-jpa` entirely, and manage schemas exclusively via **Flyway**.  
  * *Trade-off:* Slightly more explicit SQL upfront, in exchange for avoiding repository scanning collisions and Hibernate lazy-loading magic, keeping queries transparent and tunable in PostgreSQL, and directly reinforcing SQL fluency.  
* **ADR-03: Separate Local Dev DB vs. Co-Located Proxmox Prod DB**  
  * *Decision:* Run a disposable local PostgreSQL instance on the dev PC (active under Spring profile `local`) with `application-local.yml` enabling `classpath:db/local` for repeatable dev seed data (`R__seed_rotation.sql`) so production starts with a clean, empty database, and a separate "prod" PostgreSQL container co-located with the app in a lightweight unprivileged Proxmox Linux container (LXC, with `nesting=1,keyctl=1`) running Docker Compose.  
  * *Trade-off:* Keeps local experimentation 100% isolated from real gym logs without adding the operational overhead of a staging environment or a dedicated database server. Running Docker inside an unprivileged Proxmox LXC minimizes RAM/boot overhead (~245 MiB live stack footprint) while keeping Postgres hidden on a private container bridge network, with the minor caveat of checking nested Docker compatibility on major Proxmox kernel/AppArmor upgrades.  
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
* **ADR-08: Monorepo `/frontend` with Same-Origin Static Serving via Multi-Stage Docker Build**  
  * *Decision:* Place the thin mobile-first React + TypeScript + Vite + Tailwind web UI in a `/frontend` directory within this repository. Use Vite's dev proxy (`/api` -> `http://localhost:8080`) for local development, and add a `node:22-alpine` build stage to `Dockerfile` that bundles `frontend/dist/` into Spring Boot static resources with a minimal SPA route fallback controller/config (preserving RFC 7807 `ProblemDetail` `404`s on `/api/**` and keeping `/swagger-ui/**` and `/v3/api-docs/**` accessible). Defer HTTPS via `tailscale serve` and full Service Worker standalone PWA installation until multi-user / direct Tailscale node expansion (Parking Lot).  
  * *Trade-off:* Adds a short Node build stage to Docker builds when `/frontend` changes, in exchange for single-workspace DTO/UI contract alignment for AI-assisted development, zero production CORS configuration, zero extra containers or RAM overhead on the 2 GB Proxmox LXC, and single-command `docker compose up -d --build` deploys.

# **5\. Phased Implementation Roadmap**

*Rule of thumb: Freeze Milestone 1 until it runs end-to-end with green tests. Keep each milestone to small, clean, single-purpose Git commits.*

## **Milestone 0: Environment & Repo Skeleton (Completed)**

- [x] Verify local JDK 25 (Temurin), IntelliJ IDEA, and local PostgreSQL (`workout_tracker` database) are installed and running.  
- [x] Generate Spring Boot project via start.spring.io (Maven, Java 25, Spring Web, Validation, PostgreSQL Driver, Flyway, Spring Data JDBC, Spring Boot Actuator, springdoc-openapi for Swagger UI).  
- [x] Initialize Git repository, push initial skeleton to GitHub, and commit this document as `docs/DESIGN.md`.  
- [x] Configure `application.yml` (common settings) \+ `application-local.yml` (local Postgres credentials via env vars or gitignored local override — never commit passwords).

## **Milestone 1: Core Local MVP (Tier 1 Fluency Focus) (Completed)**

- [x] Write `V1__init.sql` Flyway migration creating `workout_days`, `exercises`, `workout_sessions` (including `status`, `started_at`, `completed_at`), `exercise_sets`, and indexes (including the partial unique index `idx_one_active_session`); add local-only repeatable seed migration `src/main/resources/db/local/R__seed_rotation.sql` (configured via `spring.flyway.locations` in `application-local.yml` so production starts empty) (Completed).  
- [x] Walking Skeleton (Issue \#1: `GET /api/v1/health` and `GET /api/v1/workout-days` with `Controller -> Service -> Repository` \+ `WorkoutDayServiceTest`) (Completed).  
- [x] Exercise Catalog Creation & Global Error Handling (Issue \#2: `POST /api/v1/exercises` \+ centralized `@RestControllerAdvice ProblemDetail` error handling) (Completed).  
- [x] Implement `GET /api/v1/rotation/next` and `GET /api/v1/workout-days/{id}/last-session` returning full set-by-set history from the last time each machine was performed (Completed — Issue \#8).  
- [x] Implement session lifecycle endpoints: `POST /api/v1/sessions` (start), `POST /api/v1/sessions/{sessionId}/sets` (log single set live \+ auto `set_number` \+ PR flag), `PATCH /api/v1/sessions/{sessionId}/complete` (finish), and `PATCH /api/v1/sessions/{sessionId}/abandon` (cancel) (Completed — Issues \#6 & \#11).  
- [x] Implement reporting endpoints: `GET /api/v1/exercises/{id}/history` (`LAG()`) and `GET /api/v1/stats/weekly-volume` (`GROUP BY`/`HAVING`) (Completed — Issue \#10).  
- [x] Pre-prod hardening: `POST /api/v1/workout-days`, `PATCH /api/v1/sessions/{sessionId}/abandon`, `404`/`405` RFC 7807 handlers, shared `ExerciseLastSessionResponse.from(...)`, and DB-free `.\mvnw.cmd test` with ByteBuddy `-javaagent` (Completed — Issue \#11).  
- [x] JUnit 5 \+ Mockito unit & `@WebMvcTest` suite covering rotation wrap-around, active-session priority, rejecting concurrent active sessions, abandoning active sessions, rejecting set logs on finished sessions, auto-numbering sets, PR detection, chronological `LAG()` history, UTC weekly-volume stats, and 400/404/405/409 error handling (Completed across Issues \#1, \#2, \#6, \#8, \#10, and \#11; 66 tests passing DB-free).  
- [x] Verify the full create \-\> query \-\> history \-\> next-rotation \-\> abandon loop via Swagger UI & `curl` against local PostgreSQL (Completed — Issues \#10 & \#11).

## **Milestone 2: Dockerize & Deploy to Proxmox "Prod" (Tier 2 — Docker) (Completed)**

- [x] Write a clean **multi-stage `Dockerfile`**: Maven/JDK 25 build stage (with BuildKit `/root/.m2` cache mount) \-\> slim JRE 25 Alpine runtime stage, dedicated non-root user (`appuser`), and `.dockerignore` (Completed — Issue \#12).  
- [x] Write `docker-compose.yml` running the Spring Boot app \+ PostgreSQL 19 on a private bridge network with a named volume (`pgdata:/var/lib/postgresql`), Postgres healthcheck (`pg_isready`), app `depends_on: condition: service_healthy`, memory limits (`512m` per container + `-XX:MaxRAMPercentage=70.0`), and `.env` injection (gitignored, with `.env.example` committed) (Completed — Issue \#12).  
- [x] Provision a lightweight unprivileged Debian/Ubuntu LXC on Proxmox (`nesting=1,keyctl=1`, 2 GB RAM, Docker Engine installed), deploy via `docker compose up -d`, and verify `/api/v1/health` and Swagger UI are reachable from your phone over cellular \+ Tailscale (Completed — Issue \#13).  
- [x] Add an automated nightly `pg_dump` backup script (`scripts/backup-db.sh` via `cron`, 14-day retention) saving compressed `.sql.gz` snapshots outside the container volume and verify a cross-machine restore drill into a disposable local Postgres 19 DB (Completed — Issue \#13).

## **Milestone 3: Automated CI Pipeline (Tier 2 — GitHub Actions) (Completed)**

- [x] Create `.github/workflows/ci.yml` running on `pull_request` and `push` to `main`: checkout, JDK 25 setup with Maven dependency caching, `mvn test`, and `docker build` verification (Completed — Issue \#19).  
- [x] Open a test PR with an intentionally failing JUnit assertion to confirm CI fails closed, fix it, and merge green (Completed — Issue \#19).  
- [x] Add a clean top-level `README.md` with project overview, architecture summary, CI status badge, quick local run steps (`docker compose up`), and a link to `docs/DESIGN.md` (Completed — Issue \#19).

## **Milestone 4: Mobile-First Gym Web UI (`/frontend`)**

- [x] Add UI-enabler backend endpoints: `GET /api/v1/sessions/{sessionId}` (session detail + logged sets for mid-workout reload recovery, ADR-07 compliant), `GET /api/v1/exercises` (active exercise catalog for off-day logging and history selection), and `DELETE /api/v1/sessions/{sessionId}/sets/{setId}` (undo mistyped sets on `IN_PROGRESS` sessions only, hardened with `SELECT ... FOR UPDATE`) (Completed — Issue \#21).  
- [ ] Scaffold `/frontend` (React + TypeScript + Vite + Tailwind CSS with Vite `/api` dev proxy) and build the core gym loop: Today / Rotation Home (with day switcher and machine `defaultNotes`) and Active Session Logger (large mobile tap targets, pinned last-session sets, live PR badges, mid-workout reload recovery, undo set, off-day exercise picker, rest timer, Complete/Abandon flow).  
- [ ] Add secondary Progress & Catalog views: Exercise Progression History (`GET /api/v1/exercises/{id}/history`), Weekly Muscle Volume (`GET /api/v1/stats/weekly-volume`), and quick modals to add workout days and exercises (`POST /api/v1/workout-days`, `POST /api/v1/exercises`).  
- [ ] Package `/frontend` into the multi-stage `Dockerfile` (`node:22-alpine` -> Spring Boot static resources + SPA fallback preserving `/api/**` 404s and `/swagger-ui/**`), add a `frontend` build/typecheck job to `.github/workflows/ci.yml`, add mobile web manifest/icons, update `docs/DEPLOYMENT.md` & `README.md`, and verify live on Proxmox from a phone over Tailscale.

## **Milestone 5: Core AWS Building Blocks (Tier 2 — AWS)**

- [ ] Ensure AWS root MFA and a low monthly billing alarm (\$5–\$10) are active before creating any resources.  
- [ ] Create a private S3 bucket (block all public access, default encryption enabled) and a least-privilege IAM policy/user scoped strictly to `s3:PutObject` and `s3:ListBucket` on `backups/workout-tracker/*`.  
- [ ] Extend the Proxmox backup script to upload nightly compressed `pg_dump` files to S3 and verify a restore into your local dev Postgres database works end-to-end.  
- [ ] *(Optional Cloud Lab)* Run a short-lived ECS Fargate \+ private RDS PostgreSQL dry run with locked-down security groups, inspect logs in CloudWatch, then tear down all compute/DB resources to keep AWS spend near zero.

## **Later / Nice-to-Have Ideas (Post-Core)**

- [ ] Add a minimal `X-API-Key` Spring filter if you ever expose the API beyond Tailscale.  
- [ ] Add Testcontainers integration tests (`@Testcontainers` \+ real PostgreSQL container) to verify Flyway migrations, window-function SQL queries, and multi-threaded concurrency/race-condition guarantees (e.g., `idx_one_active_session` concurrent starts and `SELECT ... FOR UPDATE` session-row serialization between `PATCH /complete` and `DELETE /sets/{setId}` / `POST /sets`) directly in CI.  
- [ ] Add optional daily nutrition/calorie summary logging as a separate `daily_nutrition_logs` table with rolling 7-day average SQL queries.

# **6\. Sprint Log & Issue Backlog**

## **Current Snapshot**

* **Active Milestone:** Milestone 4 — Mobile-First Gym Web UI (`/frontend`) (Milestones 1, 2 & 3 complete; Milestone 5: Core AWS Building Blocks shifted after Milestone 4)  
* **Last Completed Issue:** Issue \#21 (Add UI-enabler session detail, exercise list, and in-progress set deletion endpoints — `GET /api/v1/sessions/{sessionId}`, `GET /api/v1/exercises`, and `DELETE /api/v1/sessions/{sessionId}/sets/{setId}` with `SELECT ... FOR UPDATE` session-row serialization; 86 DB-free tests passing; verified live against local PostgreSQL 19 & `/v3/api-docs`) — merged December 29, 2026 (PR \#25)  
* **Next Active Issue:** Issue \#22 — \[Milestone 4 \| frontend\] Scaffold `/frontend` and build core gym flow (Rotation Home & Active Session Logger)  
* **Live Endpoints:** `GET /api/v1/health`, `GET /api/v1/workout-days`, `POST /api/v1/workout-days`, `GET /api/v1/workout-days/{id}/last-session`, `GET /api/v1/rotation/next`, `GET /api/v1/exercises`, `POST /api/v1/exercises`, `GET /api/v1/exercises/{id}/history`, `POST /api/v1/sessions`, `GET /api/v1/sessions/{sessionId}`, `POST /api/v1/sessions/{sessionId}/sets`, `DELETE /api/v1/sessions/{sessionId}/sets/{setId}`, `PATCH /api/v1/sessions/{sessionId}/complete`, `PATCH /api/v1/sessions/{sessionId}/abandon`, `GET /api/v1/stats/weekly-volume`  
* **Current Flyway State:** `src/main/resources/db/migration/V1__init.sql` (schema \+ indexes) and `src/main/resources/db/local/R__seed_rotation.sql` (local-only repeatable seed with 5 workout days and 24 exercises)  
* **Architecture:** Strict one-way package-by-layer (`api/v1`, `api/v1/dto`, `service`, `repository`, `domain`, `exception`, `config`)  
* **Local Test Command (PowerShell):** `.\mvnw.cmd test` (DB-free, no `-Dspring.profiles.active=local` needed, zero Mockito dynamic self-attach warnings via ByteBuddy `-javaagent`; 86 tests passing).  
* **Development Style:** Professional AI-assisted workflow using Google Antigravity with Git-native context (updated Dec 27, 2026: user owns architecture, design decisions, edge cases, understanding of every line merged, and PR review; `docs/DESIGN.md` is the live Shared Brain, `AGENTS.md` holds standing rules, and `.agents/skills/` drives recurring issue/PR/sprint workflows).

## **Issue Log**

| Issue \# | Title | Status | Key Files / Decisions |
| :---- | :---- | :---- | :---- |
| \#1 | Walking Skeleton: Health Check & Active Workout Days | Completed (2026-12-08) | `V1__init.sql`, `R__seed_rotation.sql` (local-only profile), `HealthController` (200/503), `WorkoutDay` record, `WorkoutDayRepository` (`JdbcClient`), `WorkoutDayService`, `WorkoutDayResponse` DTO, `WorkoutDayController`, `WorkoutDayServiceTest` (JUnit 5/Mockito) |
| \#2 | Exercise Catalog Creation & Centralized Error Handling | Completed (2026-12-10) | `EquipmentType` enum, `Exercise` record, `CreateExerciseRequest` (`@Valid`) & `ExerciseResponse` DTOs, `GlobalExceptionHandler` (`@RestControllerAdvice` RFC 7807 `ProblemDetail` for 400/404/409/500 with field-level errors map), `ResourceNotFoundException`, `DuplicateResourceException`, `WorkoutDayRepository.existsActiveById`, `ExerciseRepository.createExercise` (`INSERT ... RETURNING`), `ExerciseService` (trimming, blank-to-null notes, `DuplicateKeyException` \-\> 409), `ExerciseController` (`POST /api/v1/exercises`, 201 \+ Location via `ServletUriComponentsBuilder`), `ExerciseServiceTest` & updated `WorkoutDayServiceTest` |
| \#6 | Live Workout Session Lifecycle | Completed (2026-12-15) | `SessionStatus` enum, `WorkoutSession`, `ExerciseSet`, `LoggedSetResult`, `SessionStats`, `SessionSummary` domain records; `StartSessionRequest`, `LogSetRequest`, `CompleteSessionRequest`, `SessionResponse`, `ExerciseSetResponse` (with `estimated1Rm`), `SessionSummaryResponse` DTOs; `InvalidSessionStateException` & `GlobalExceptionHandler` 409 Conflict handler; `ExerciseRepository.existsActiveById`, `WorkoutSessionRepository` (`createSession`, `findById`, atomic `completeSession`), `ExerciseSetRepository` (`findNextSetNumber`, `findRunningPrE1rm` Epley e1RM with `HAVING COMPLETED` baseline, `createSet`, `getSessionStats`); `WorkoutSessionService` (`@TransactionallogSet` & `completeSession`, ADR-07 cross-day logging, `BigDecimal` Epley e1RM); `WorkoutSessionController` (`POST /sessions`, `POST /sessions/{sessionId}/sets`, `PATCH /sessions/{sessionId}/complete`); `WorkoutSessionServiceTest` (17 JUnit 5/Mockito tests) |
| \#8 | Next Rotation & Last-Session History | Completed (2026-12-22) | `LastCompletedExerciseSet`, `ExerciseLastSession`, `WorkoutDayLastSession`, `NextRotation` domain records; `ActiveSessionSummaryResponse`, `LastSessionSetResponse`, `ExerciseLastSessionResponse`, `WorkoutDayLastSessionResponse`, `NextRotationResponse` DTOs; `WorkoutDayRepository` (`findById`, `findActiveById`), `ExerciseRepository.findAllActiveByWorkoutDayId`, `WorkoutSessionRepository` (`findActiveSession`, `findLatestCompletedRotationOrder`), `ExerciseSetRepository.findLastCompletedSetsForWorkoutDay` (PostgreSQL `DENSE_RANK()` CTE partitioned by `exercise_id`, ADR-07 cross-day compliant); `WorkoutDayService` (`getLastSessionForWorkoutDay`, package-private `assembleLastSession`), `RotationService` (`getNextRotation` with active-session priority, inactive-day skip, wrap-around); `WorkoutDayController` (`GET /api/v1/workout-days/{id}/last-session`), `RotationController` (`GET /api/v1/rotation/next`); `RotationServiceTest` (7 tests) & `WorkoutDayServiceTest` (3 tests); verified live against local PostgreSQL |
| \#10 | Exercise Progression History & Weekly Volume Stats | Completed (2026-12-27) | `TimeConfig` (`Clock.systemUTC()`), `InvalidRequestException`, `GlobalExceptionHandler` (`MethodArgumentTypeMismatchException`, `HandlerMethodValidationException`, `InvalidRequestException` \-\> 400 `ProblemDetail`), `ExerciseHistory`, `ExerciseHistoryEntry`, `MuscleGroupVolume`, `WeeklyVolume` domain records; `ExerciseHistoryResponse`, `ExerciseHistoryEntryResponse`, `MuscleGroupVolumeResponse`, `WeeklyVolumeResponse` DTOs; `ExerciseRepository.findActiveById`, `ExerciseSetRepository.findExerciseHistory` (CTE \+ `LAG()`, ADR-07 cross-day compliant), `StatsRepository.findWeeklyVolume` (filtered `completed_sets_in_window` CTE \+ `LEFT JOIN` \+ `GROUP BY` \+ `HAVING` \+ `COALESCE`, UTC `OffsetDateTime` binding); `ExerciseService.getExerciseHistory` (`@Transactional(readOnly = true)`), `StatsService.getWeeklyVolume` (injected `Clock` UTC Monday default, half-open `[windowStart, windowEnd)`); `ExerciseController` (`GET /api/v1/exercises/{id}/history`), `StatsController` (`GET /api/v1/stats/weekly-volume`); `ExerciseServiceTest`, `StatsServiceTest`, `StatsControllerTest`, `ExerciseControllerTest` (46 tests passing; verified live against local PostgreSQL 19 & Swagger UI) |
| \#11 | Pre-prod readiness: workout day creation, session abandonment, and error/test hardening | Completed (2026-12-27) | `CreateWorkoutDayRequest`, `AbandonSessionRequest` DTOs; `WorkoutDayRepository.createWorkoutDay` (`INSERT ... RETURNING`), `WorkoutDayService.createWorkoutDay` (trim `name`, `DuplicateKeyException` \-\> `DuplicateResourceException` 409), `WorkoutDayController` (`POST /api/v1/workout-days`, 201 \+ `Location`); `WorkoutSessionRepository.abandonSession` (atomic `UPDATE ... WHERE status = 'IN_PROGRESS' RETURNING`), `WorkoutSessionService.abandonSession` (optional notes preserve/replace, 404/409 fallback), `WorkoutSessionController` (`PATCH /api/v1/sessions/{sessionId}/abandon`, 200 `SessionResponse`); `GlobalExceptionHandler` (`NoResourceFoundException` \-\> 404 `ProblemDetail`, `HttpRequestMethodNotSupportedException` \-\> 405 `ProblemDetail` \+ RFC 9110 `Allow` header); `ExerciseLastSessionResponse.from(...)` deduplicating `WorkoutDayController` & `RotationController`; removed starter `WorkoutTrackerApplicationTests` and configured `maven-dependency-plugin:properties` \+ `maven-surefire-plugin` ByteBuddy `-javaagent` in `pom.xml`; `WorkoutDayControllerTest`, `WorkoutSessionControllerTest`, and expanded `WorkoutDayServiceTest`/`WorkoutSessionServiceTest`/`ExerciseServiceTest` (66 tests passing DB-free; verified live via 12/12 `curl` smoke tests against local PostgreSQL 19) |
| \#12 | Containerize API and PostgreSQL stack with multi-stage Dockerfile and Docker Compose | Completed (2026-12-28) | Multi-stage `Dockerfile` (`# syntax=docker/dockerfile:1`, `eclipse-temurin:25-jdk` with BuildKit `/root/.m2` cache mount \+ `dependency:go-offline` \-\> slim `eclipse-temurin:25-jre-alpine` non-root `appuser`, `/api/v1/health` healthcheck, exec-form `ENTRYPOINT`, 107 MB compressed); `.dockerignore` (ADR-03 defense-in-depth excluding `.env*`, `application-local.yml`, `src/main/resources/db/local/`); `docker-compose.yml` (`postgres:19` on private `workout-net` bridge network with no host ports, `pgdata:/var/lib/postgresql` per Postgres 18/19+ layout, `pg_isready` healthcheck, `depends_on: service_healthy`, fail-fast `${VAR:?required}`, configurable `API_BIND_ADDRESS` defaulting to `127.0.0.1`, `mem_limit: 512m` per container, `shm_size: 128m` on `db`, `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=70.0` on `api`); `.env.example`; verified live on local Docker Desktop (66/66 unit tests, non-root `uid=100`, empty initial catalog `[]`, `V1__init.sql` only, restart persistence, `api` 182.8 MiB / `db` 49.0 MiB) |
| \#13 | Deploy to Proxmox LXC over Tailscale and add automated pg\_dump backups | Completed (2026-12-28) | `scripts/backup-db.sh` (atomic temp-file + `EXIT` cleanup trap, `set -euo pipefail`, `umask 077`, `docker compose exec -T`, portable `--no-owner --no-privileges`, `gzip -t` + non-empty decompressed check, 14-day retention pruning only after verified dump); `docs/DEPLOYMENT.md` (unprivileged Proxmox LXC with `nesting=1,keyctl=1`, Docker Engine + Compose, private LAN + Tailscale subnet router, `chmod 600 .env`, nightly `cron` at `03:00`, local restore drill); `.gitattributes` (`*.sh text eol=lf`), `.dockerignore` (`scripts/`), `.env.example`; verified live on Proxmox LXC (`api` 149.8 MiB / `db` 95.3 MiB, `200 UP` on `/api/v1/health`, empty catalog `[]`, phone cellular+Tailscale Swagger UI, SSH key auth, nightly `cron` configured, manual `2.1K` `-rw-------` backup, and zero-error local Postgres 19 restore drill via `ON_ERROR_STOP=1`) (PR \#18) |
| \#19 | Add GitHub Actions CI pipeline and top-level README.md | Completed (2026-12-28) | `.github/workflows/ci.yml` (two gated checks on `pull_request` & `push` to `main`: `Unit Tests` running `./mvnw -B test` on Temurin JDK 25 with Maven cache \-\> `Docker Build` with `needs: test`, Buildx GHA layer cache, and ADR-03 `/app/app.jar` hygiene check excluding `application-local.yml`, `db/local/`, and `.env`; least-privilege `contents: read` & PR-only `concurrency` cancellation); `mvnw` executable mode (`100755`); `.dockerignore` (`.github/` excluded); top-level `README.md` (live CI badge, architecture/endpoint overview, Docker Compose quick start, DB-free test instructions, links to `docs/DESIGN.md` & `docs/DEPLOYMENT.md`); verified live green CI, fail-closed red `Unit Tests` (19s) + skipped `Docker Build` on PR, and green revert (PR \#20) |
| \#21 | Add UI-enabler session detail, exercise list, and in-progress set deletion endpoints | Completed (2026-12-29) | `SessionHeader`, `SessionSetDetail`, `SessionDetail`, `ExerciseCatalogItem` domain records; `SessionDetailResponse`, `SessionSetDetailResponse`, `ExerciseCatalogItemResponse` DTOs; `WorkoutSessionRepository` (`findByIdWithWorkoutDay`, `findByIdForUpdate` with `SELECT ... FOR UPDATE`), `ExerciseSetRepository` (`findSetsBySessionId` ADR-07 cross-day direct join ordered by `logged_at ASC, id ASC`, `deleteByIdAndSessionId`), `ExerciseRepository.findAllActiveWithWorkoutDay` (`e.is_active AND wd.is_active`, ordered by `rotation_order ASC, name ASC`); `WorkoutSessionService` (`getSessionDetail`, `deleteSet` with `FOR UPDATE` row lock and `409`-over-`404` precedence), `ExerciseService.listActiveExercises`; `WorkoutSessionController` (`GET /api/v1/sessions/{sessionId}`, `DELETE /api/v1/sessions/{sessionId}/sets/{setId}` -> `204`), `ExerciseController` (`GET /api/v1/exercises`); +20 JUnit 5/Mockito & `@WebMvcTest` tests (86 passing DB-free); verified live against local PostgreSQL 19 & `/v3/api-docs` (PR \#25) |

## **Up Next (Ready Queue)**

* **Issue \#22 — \[Milestone 4 \| frontend\] Scaffold `/frontend` and build core gym flow (Rotation Home & Active Session Logger)** (Est: 1–2 days)  
  * **Goal:** Deliver the primary phone-friendly gym workflow in `/frontend` (React + TypeScript + Vite + Tailwind CSS) so workouts can be started, logged set-by-set with live PR feedback, reloaded safely mid-workout, and completed/abandoned with big tap targets.  
  * **Scope:**  
    * Scaffold `/frontend` (React + TypeScript + Vite + Tailwind CSS) with Vite dev proxy (`/api` -> `http://localhost:8080`) and a typed API client + RFC 7807 `ProblemDetail` error parser matching `api/v1/dto/*`.  
    * **Today / Rotation Home view:** Fetch `GET /api/v1/rotation/next` (plus day switcher via `GET /api/v1/workout-days` and `GET /api/v1/workout-days/{id}/last-session`), displaying active/next day, machine `defaultNotes`, last-time sets, and a prominent **Start / Resume Workout** action.  
    * **Active Session Logger view:** Mobile-first dark UI (`390px` phone viewport primary target) with pinned last-session benchmarks per machine, smart input fields by `equipmentType` (`weightLbs` + `reps`, bodyweight `reps`, cardio `durationSeconds`), pre-filled weight/reps from prior set, instant PR badge (`isPersonalRecord` + `estimated1Rm`), mid-workout reload restoration via `GET /api/v1/sessions/{sessionId}`, per-set undo/delete button (`DELETE /api/v1/sessions/{sessionId}/sets/{setId}`), off-day exercise picker (`GET /api/v1/exercises`), lightweight client-side rest timer, and Complete/Abandon confirmation modals displaying `SessionSummaryResponse`.  
  * **Edge Cases:** Empty catalog (0 workout days or 0 exercises on a day) shows a clean empty state instead of crashing; browser reload mid-session restores active session + logged sets seamlessly; `409 Conflict` (concurrent session or already-finished session) surfaces clear user feedback and resyncs state; cardio/bodyweight sets handle `null` `weightLbs`/`estimated1Rm` gracefully.  
  * **Acceptance Criteria:** `npm run build` (TypeScript typecheck + Vite bundle) passes cleanly with zero errors; full start -> log sets -> PR display -> reload page -> undo set -> off-day set -> complete/abandon loop verified against local Spring Boot + PostgreSQL in a mobile viewport (`390x844`).  
  * **Unit Test & Verification Checklist:** `npm run build` succeeds; `.\mvnw.cmd test` stays green; manual/browser walkthrough verified across empty, weighted, bodyweight, cardio, cross-day, reload, and error states.

* **Issue \#23 — \[Milestone 4 \| frontend\] Add Progress History, Weekly Volume & Quick Catalog Management views** (Est: 1 day)  
  * **Goal:** Complete the daily gym web UI by adding lightweight progression/volume reporting and in-app forms to add new workout days or machines without opening Swagger UI.  
  * **Scope:**  
    * **Exercise Progression History view:** Exercise selector backed by `GET /api/v1/exercises` displaying chronological sessions from `GET /api/v1/exercises/{id}/history` with top-weight and volume deltas (`topWeightDeltaLbs`, `volumeDeltaLbs`), workout day badge, and null-safe cardio/bodyweight rendering.  
    * **Weekly Muscle Volume view:** Mobile-friendly breakdown of `GET /api/v1/stats/weekly-volume` with week navigation (`weekStart` Monday picker) and clean handling of zero-volume muscle groups.  
    * **Quick Catalog Management:** Clean modal/drawer forms for `POST /api/v1/workout-days` and `POST /api/v1/exercises` with client-side + server-side RFC 7807 field validation display (`400`/`409`) and automatic list refresh after creation.  
  * **Edge Cases:** Exercises with zero completed history show a clear empty state; first session in history renders `null` deltas cleanly (no `NaN` or `+null`); duplicate day name/rotation order or duplicate exercise name (`409 Conflict`) displays the backend `ProblemDetail` message inline without clearing user input.  
  * **Acceptance Criteria:** All 3 views navigate cleanly via mobile bottom navigation bar on `390px` viewport; `npm run build` passes cleanly; new workout days and exercises created in the UI immediately appear in Rotation Home and the off-day exercise picker.  
  * **Unit Test & Verification Checklist:** `npm run build` succeeds; browser verification against local Spring Boot + PostgreSQL covers history with/without deltas, weekly volume across weeks, and catalog creation + `400`/`409` validation handling.

* **Issue \#24 — \[Milestone 4 \| devops, frontend\] Package `/frontend` into multi-stage Docker build, CI pipeline & Proxmox deploy** (Est: 1 day)  
  * **Goal:** Ship `/frontend` as a same-origin production bundle inside the existing Spring Boot Docker image (ADR-08) with zero extra containers or CORS config, gated by GitHub Actions CI, and verified live on Proxmox from a phone over Tailscale.  
  * **Scope:**  
    * Update `Dockerfile` with a `node:22-alpine` stage (`npm ci && npm run build`) copying `frontend/dist/` into Spring Boot static resources (`src/main/resources/static/` or `/app/static`), and update `.dockerignore` (`frontend/node_modules`, `frontend/dist`, etc.) so Docker builds stay lean and ADR-03 compliant.  
    * Add a minimal SPA route fallback controller/config forwarding client-side routes to `index.html` while keeping `/api/**` returning RFC 7807 `ProblemDetail` `404` and keeping `/swagger-ui/**` + `/v3/api-docs/**` working.  
    * Add mobile web manifest (`manifest.webmanifest`) and app icons in `/frontend/public/` for clean mobile browser/home-screen bookmarking over HTTP LAN/Tailscale.  
    * Add a `frontend` build/typecheck job to `.github/workflows/ci.yml` and confirm the `Docker Build` + ADR-03 JAR hygiene verification pass cleanly.  
    * Update `docs/DEPLOYMENT.md` and `README.md` with local dev (`npm run dev` + Spring Boot) and single-command Proxmox deploy steps, then deploy and smoke-test live on Proxmox over cellular + Tailscale.  
  * **Edge Cases:** Direct browser navigation/refresh on deep client routes (e.g., `/history`, `/stats`) loads the React app instead of Spring's 404; unknown `/api/v1/does-not-exist` STILL returns JSON `404 ProblemDetail` (not `index.html`); `/swagger-ui/index.html` remains reachable; container RAM footprint stays well within the `512m` limit on Proxmox LXC; `.env` and `db/local/` remain excluded from the production JAR.  
  * **Acceptance Criteria:** `docker compose up -d --build` serves the full UI at `http://<host>:8080/` and API at `/api/v1/*` on one origin with zero CORS; GitHub Actions CI passes (`Unit Tests`, `Frontend Build`, `Docker Build` + ADR-03 check); live phone test over cellular + Tailscale succeeds on Proxmox.  
  * **Unit Test & Verification Checklist:** Add `@WebMvcTest` verifying SPA fallback routing vs. `/api/**` 404 `ProblemDetail`; `.\mvnw.cmd test`, `npm run build`, local Docker build + `docker stats` check, GitHub Actions green, and live Proxmox cellular+Tailscale phone verification.

* **Queued (Not Yet in GitHub) — \[Milestone 5 \| devops\] Automate offsite AWS S3 uploads for nightly Proxmox `pg_dump` backups** (Est: 0.5–1 day)  
  * **Goal:** Protect Proxmox workout data against local host or disk failure by extending the nightly backup workflow to upload verified compressed `pg_dump` snapshots to a private, encrypted AWS S3 bucket using least-privilege IAM credentials, and prove end-to-end restore from S3.  
  * **Scope:**  
    * Verify AWS root MFA and a low monthly billing alarm (\$5–\$10) are active before provisioning any AWS resources.  
    * Create a private S3 bucket (Block All Public Access enabled, default SSE encryption, optional lifecycle expiration) and a least-privilege IAM user/policy scoped strictly to `s3:PutObject` and `s3:ListBucket` on `backups/workout-tracker/*` (no delete or admin permissions).  
    * Extend `scripts/backup-db.sh` with opt-in S3 upload support (`S3_BUCKET` / `S3_PREFIX` env vars, running only after local `gzip -t` + non-empty verification succeeds, and staying backward-compatible when unset) and document AWS setup + S3 restore drill steps in `docs/DEPLOYMENT.md`.  
    * Run a live backup \-\> S3 upload \-\> S3 download \-\> local PostgreSQL 19 restore drill.  
  * **Edge Cases:** Never commit AWS access keys or bucket names/ARNs to Git (keep credentials root-only `0600` on Proxmox); verify `backup-db.sh` still succeeds locally when `S3_BUCKET` is unset; confirm backup IAM credentials are denied `s3:DeleteObject` and access outside `backups/workout-tracker/*`.  
  * **Acceptance Criteria:** Root MFA + billing alarm active; private S3 bucket + least-privilege IAM policy verified; `scripts/backup-db.sh` uploads verified `.sql.gz` backups to `s3://<bucket>/backups/workout-tracker/`; `docs/DEPLOYMENT.md` updated; live S3 download + local Postgres 19 restore drill passes with `ON_ERROR_STOP=1`.  
  * **Unit Test & Verification Checklist:** Existing `.\mvnw.cmd test` (66+ tests) and GitHub Actions CI pass green; manual `backup-db.sh` run uploads to S3; `aws s3 rm` with backup IAM credentials returns `AccessDenied`; downloaded S3 snapshot restores cleanly into a disposable Postgres 19 database.

## **Parking Lot / Deferred Follow-Ups**

* Optional CI speedup: remove `needs: test` in `.github/workflows/ci.yml` to run `Unit Tests` and `Docker Build` in parallel if faster PR turnaround is preferred over gated skipping.  
* Remove unused Spring Initializr `HELP.md` stub from repo root.  
* Bootstrap real 5-day workout rotation and machines on the live Proxmox instance via Swagger UI (deferred from Issue \#13 Step 5 until ready to load real gym machines).  
* Optional future Tailscale direct node / sidecar on the Proxmox LXC (deferred until multi-user / Tailscale Node Sharing expansion; also unlocks automatic HTTPS via `tailscale serve` and full Service Worker standalone PWA installation via `vite-plugin-pwa`).  
* Split "Leg Curl Machine (Seated or Lying)" into two separate exercises once PR tracking begins (60-70 lb resistance difference between machines).  
* Sync `docs/DESIGN.md` back to this Google Drive Design Doc snapshot/backup at the end of each milestone.  
* Add `PATCH /api/v1/exercises/{id}` to edit/prune `default_notes` on an exercise anytime to prevent bloat.  
* Add `PATCH /api/v1/sessions/{id}/notes` to edit session notes mid-workout or retroactively after completion.  
* Add `PATCH /api/v1/sessions/{id}/sets/{setId}` (and/or session timestamp editing) to fix a logged set or missed cardio duration after the fact.  
* (Optional) Add an end-of-session PR highlights list on `PATCH /api/v1/sessions/{sessionId}/complete` showing only the single highest peak PR per exercise for that workout.  
* Add multi-category PR tracking (separate raw weight PR, rep PR, bodyweight rep PR, and volume PR) beyond Epley e1RM.  
* Full catalog decoupling (`V2` Flyway migration): replace `exercises.workout_day_id` with a Many-to-Many `workout_day_exercises` join table (allowing the same machine to appear on multiple template days with unified history) and optionally make `workout_sessions.workout_day_id` nullable for ad-hoc freestyle sessions (updating `GET /api/v1/rotation/next` to skip freestyle sessions when calculating the next rotation day).  
* 2-user household support (future Flyway migration): add a lightweight `users` table with static per-user `X-API-Key` header auth over Tailscale, backfill `user_id` (defaulting existing records to user 1\) on user-scoped tables so each user has independent rotations, PRs, and machine `default_notes`, and rebuild `idx_one_active_session` on `(user_id, status)` so both users can log concurrent active sessions without hitting a 409 Conflict.  
* Extend `GET /api/v1/stats/weekly-volume` with an optional flexible date range (e.g., custom `days` window beyond 7 days or a multi-week `DATE_TRUNC('week', completed_at)` time-series endpoint) for longer-term volume trends and future frontend/dashboard charts.  
* Frontend enhancements deferred past Milestone 4: offline-first IndexedDB write queue, interactive multi-week progression chart libraries, and custom UI themes.  
* Testcontainers PostgreSQL integration & concurrency tests: add `@Testcontainers` tests running real PostgreSQL 19 to verify Flyway migrations, SQL queries, and multi-threaded race-condition behavior (concurrent `POST /sessions` against `idx_one_active_session`, concurrent `PATCH /complete` vs. `DELETE /sets/{setId}` `SELECT ... FOR UPDATE` row locking, and extending `findByIdForUpdate` to `POST /sessions/{sessionId}/sets` for matching session-row serialization).  

## **Sprint Workflow Protocol (Git-Native Antigravity Workflow)**

* **Live Shared Brain:** `docs/DESIGN.md` in the Git repository is the live source of truth read directly by Google Antigravity. This Google Doc is synced from `docs/DESIGN.md` at milestone boundaries as a backup snapshot.  
* **Standing Rules & Skills:** Repo root `AGENTS.md` automatically loads architecture guardrails (ADR-02, ADR-03, ADR-06, ADR-07), mentoring rules, and Git/test constraints into every Antigravity session. Recurring workflows live in `.agents/skills/` (`/start-issue`, `/pre-pr-review`, `/close-issue`, `/plan-sprint`).  
* **Kickoff (new Antigravity session per issue):** Start on a clean feature branch (`git checkout main && git pull && git checkout -b issue-[N]-short-name`) and invoke `/start-issue [N]` so Antigravity reads `docs/DESIGN.md`, runs `gh issue view [N]`, verifies acceptance criteria, and confirms which parts to write hands-on vs. generate.  
* **Pre-PR Review:** After `.\mvnw.cmd test` and Swagger UI / `curl` smoke tests pass, invoke `/pre-pr-review` to inspect `git diff main...HEAD` against acceptance criteria and ADRs and generate the `gh pr create` command (keep Antigravity tool permissions on request-review for git push and gh pr create).  
* **Close-out (after PR merge):** Invoke `/close-issue [N]` to update `docs/DESIGN.md` Section 6 (Current Snapshot, Issue Log, Ready Queue, Parking Lot) and any changed API/ADR rows, commit the updated doc, and pull main locally. Sync `docs/DESIGN.md` back to this Drive backup doc at milestone close-out.  
* **Issue Numbering:** GitHub shares a single counter between Issues and Pull Requests. Keep uncreated Ready Queue tickets labeled "Queued (Not Yet in GitHub)" and only assign \#N after `gh issue create` returns the actual GitHub number (synced via `gh issue list`).  
* **Playbook Reference:** See companion document [Workout Progression API \- Sprint Workflow & Prompt Playbook](https://docs.google.com/document/d/1LASIdfXgEBaV-iywyXEbccN4UAmOAiCnohHSGKWNTbA/edit) for `AGENTS.md` setup, Antigravity skill definitions, and PM/developer role rules.