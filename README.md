# Workout Progression API & Mobile Gym UI

[![CI](https://github.com/jarinbj/workout-tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/jarinbj/workout-tracker/actions/workflows/ci.yml)

An append-only strength training and workout progression REST API built with **Java 25**, **Spring Boot 4.2**, **Spring Data JDBC (`JdbcClient`)**, **PostgreSQL 19**, and **Flyway**, paired with a thin mobile-first **React + TypeScript + Vite + Tailwind CSS** web UI (`/frontend`) bundled into the same Spring Boot container (ADR-08).

Designed to replace flat gym notes with durable workout history, sequential rotation tracking, automatic personal-record (Epley e1RM) detection, and PostgreSQL-powered progression analytics—self-hosted privately on Proxmox over Tailscale and usable directly from a phone browser or home-screen shortcut.

## Key Features

- **Mobile-First Gym Web UI (ADR-08):** Same-origin React/TypeScript SPA served directly by Spring Boot (`/`), featuring Today/Rotation Home, live between-sets logging with reload recovery, undo set, rest timer, off-day machine logging, Exercise Progression History, Weekly Muscle Volume, and quick catalog modals—with zero CORS configuration and zero extra containers.
- **Sequential Rotation Tracking:** Tracks your next workout day regardless of calendar gaps, prioritizes any active `IN_PROGRESS` session, skips inactive days, and returns full set-by-set benchmarks from the last time each machine was performed.
- **Live Set-by-Set Session Lifecycle:** Explicit `IN_PROGRESS -> COMPLETED | ABANDONED` workflow backed by a PostgreSQL partial unique index (`idx_one_active_session`) enforcing at most one active session at a time, with auto-numbered sets, `SELECT ... FOR UPDATE`-guarded set deletion, and live Epley e1RM PR detection.
- **Cross-Day Exercise History (ADR-07):** Log any active machine inside any workout session without splitting progression history—all history, PR, and last-session queries scope strictly by `exercise_id`.
- **Explicit PostgreSQL Analytics (ADR-02):** Hand-written SQL via `JdbcClient` (no JPA/Hibernate) using CTEs, `DENSE_RANK()`, `LAG()`, and `GROUP BY`/`HAVING` for last-session lookups, session-over-session deltas, and UTC weekly muscle-group volume.
- **Strict Layering & RFC 7807 Errors (ADR-06):** One-way package-by-layer architecture (`api/v1` + Java record DTOs -> `service` -> `repository` -> `domain` records) with centralized `@RestControllerAdvice` `ProblemDetail` responses (preserved even on unknown `/api/**` routes alongside SPA fallback).
- **Containerized & Production-Ready:** Multi-stage Node 22 -> JDK 25 -> non-root JRE 25 Alpine Docker image, isolated PostgreSQL 19 bridge network, and automated nightly `pg_dump` backups with verified restore drills.

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Backend | Java 25 (Temurin), Spring Boot 4.2, Maven (`mvnw`) |
| Data Access & Migrations | Spring Data JDBC (`JdbcClient`), PostgreSQL 19, Flyway |
| Frontend (`/frontend`) | React 19, TypeScript, Vite, Tailwind CSS v4, React Router |
| API Docs & Validation | springdoc-openapi (Swagger UI), Jakarta Bean Validation |
| Testing & CI | JUnit 5, Mockito, Spring `@WebMvcTest`, GitHub Actions |
| Runtime & Ops | Docker (multi-stage), Docker Compose, Proxmox LXC, Tailscale |

## Architecture & Documentation

- **[docs/DESIGN.md](docs/DESIGN.md)** — Full relational schema, API contract, Architecture Decision Records (ADR-01 through ADR-08), phased roadmap, and sprint history.
- **[docs/DEPLOYMENT.md](docs/DEPLOYMENT.md)** — Production deployment runbook for an unprivileged Proxmox LXC over LAN/Tailscale, including single-command rebuilds, automated nightly `pg_dump` backups (`scripts/backup-db.sh`), and restore drills.

## API Endpoints (`/api/v1`)

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/api/v1/health` | Liveness & PostgreSQL connectivity check (`200 UP` / `503 DOWN`) |
| `GET` | `/api/v1/workout-days` | List active workout days in rotation order |
| `POST` | `/api/v1/workout-days` | Add a new workout day to the rotation |
| `PATCH` | `/api/v1/workout-days/{id}` | Edit a workout day or soft-archive/reactivate it |
| `GET` | `/api/v1/workout-days/{id}/last-session` | Get last-time sets for every active machine on a workout day |
| `GET` | `/api/v1/rotation/next` | Get the next scheduled workout day (or active session) with last-time benchmarks |
| `GET` | `/api/v1/exercises` | List all active exercises across active workout days |
| `POST` | `/api/v1/exercises` | Add a machine/exercise to a workout day |
| `PATCH` | `/api/v1/exercises/{id}` | Edit machine settings (`defaultNotes`), move day, or soft-archive/reactivate an exercise |
| `GET` | `/api/v1/exercises/{id}/history` | Chronological progression history with session-over-session `LAG()` deltas |
| `POST` | `/api/v1/sessions` | Start a live `IN_PROGRESS` workout session |
| `GET` | `/api/v1/sessions/{sessionId}` | Fetch session header and logged sets for mid-workout reload recovery |
| `POST` | `/api/v1/sessions/{sessionId}/sets` | Log a single set live with auto `set_number` and Epley e1RM PR detection |
| `DELETE` | `/api/v1/sessions/{sessionId}/sets/{setId}` | Undo a mistyped set in an active `IN_PROGRESS` session |
| `PATCH` | `/api/v1/sessions/{sessionId}/complete` | Complete an active session and return duration, total sets, and volume |
| `PATCH` | `/api/v1/sessions/{sessionId}/abandon` | Cancel an active session without advancing the rotation |
| `GET` | `/api/v1/stats/weekly-volume` | Weekly sets and total volume per muscle group (`weekStart`, `minSets`) |

## Quick Start (Docker Compose — Full App + API)

Prerequisites: [Docker](https://docs.docker.com/get-docker/) with Compose v2.

```bash
git clone https://github.com/jarinbj/workout-tracker.git
cd workout-tracker
cp .env.example .env
# Edit .env and set a strong POSTGRES_PASSWORD
docker compose up -d --build
```

Once both `db` and `api` containers report `(healthy)`:

- **Gym Web UI:** `http://localhost:8080/`
- **Health Check:** `http://localhost:8080/api/v1/health`
- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`

> **Note (ADR-03):** The Docker stack runs without the `local` Spring profile, so Flyway applies only `V1__init.sql` and starts with an empty catalog ready for your own workout days and machines (add them right from the Web UI or Swagger UI). Local development seed data (`R__seed_rotation.sql`) only loads when explicitly running with the `local` Spring profile.

To stop the stack (preserving the `pgdata` volume):

```bash
docker compose down
```

## Local Development (Hot-Reload Frontend + Local Seed DB)

For active development with local PostgreSQL 19 seed data (`R__seed_rotation.sql`) and Vite HMR:

1. **Start the Spring Boot API** with the `local` profile (port `8080`):
   ```bash
   # Linux / macOS
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=local

   # Windows (PowerShell)
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
   ```
2. **Start the Vite dev server** (port `5173`, proxies `/api/*` -> `http://localhost:8080`):
   ```bash
   cd frontend
   npm ci
   npm run dev
   ```
3. Open `http://localhost:5173/`.

## Running Tests & Frontend Build Locally

Backend unit and `@WebMvcTest` suites require **no running PostgreSQL instance, no Node build, and no `.env` file**:

```bash
# Backend tests (Linux / macOS)
./mvnw test

# Backend tests (Windows PowerShell)
.\mvnw.cmd test

# Frontend TypeScript check + production bundle
cd frontend && npm ci && npm run build
```
