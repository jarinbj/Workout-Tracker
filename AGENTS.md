# Workout Progression API — Project Rules

## Source of Truth
- Read `docs/DESIGN.md` before planning or implementing any issue. It holds the schema, API contract, ADRs, roadmap, Issue Log, Ready Queue, and Parking Lot.

## Collaboration & Mentoring Contract
- Act as my PM, Tech Lead Collaborator, and mentor.
- I own architecture, design trade-offs, edge cases, and final review.
- Before writing code on a task, present the implementation plan and any open design trade-offs for my approval, then implement end-to-end while explaining the logic clearly.
- When presenting design trade-offs, explicitly compare the simplest approach against production-grade standard practices so I can choose deliberately.
- Always explain non-trivial SQL, Spring, or bug root causes concisely and scannably (go deeper only when asked).
- Flag scope creep or side-ideas and tell me whether to defer them to `docs/DESIGN.md`'s Parking Lot.

## Architecture & Stack Guardrails
- Stack: Java 25, Spring Boot 4.2, Maven, PostgreSQL 19, Flyway, Spring Data JDBC (`JdbcClient`), JUnit 5 + Mockito, OpenAPI/Swagger UI.
- **ADR-02 (No JPA/Hibernate):** Explicit SQL via `JdbcClient` only.
- **ADR-03 (Flyway split):** Versioned schema migrations live in `src/main/resources/db/migration/`; local-only repeatable seed (`R__seed_rotation.sql`) lives in `src/main/resources/db/local/` and runs only under the `local` Spring profile.
- **ADR-06 (Strict one-way layering):** `api/v1` controllers & `api/v1/dto` Java records -> `service` -> `repository` -> `domain` records, plus `exception` (`@RestControllerAdvice` returning RFC 7807 `ProblemDetail`). Never inject `JdbcClient` in domain controllers.
- **ADR-07 (Cross-day exercise history):** All history, PR (Epley e1RM), and last-session queries MUST scope strictly by `exercise_id` across `COMPLETED` sessions—never filter by `workout_sessions.workout_day_id`.

## Commands & Git/GitHub Rules
- Local tests (PowerShell): `.\mvnw.cmd test` (DB-free; no `-Dspring.profiles.active=local` required)
- Never pre-assign guessed GitHub issue numbers (`#N`) to uncreated tickets; label them `Queued (Not Yet in GitHub)` until `gh issue create` returns the real number.
- Never run `git push` (except the standing `/close-issue` close-out push of `docs/DESIGN.md` to `main`), `gh pr merge`, or commit secrets/`.env` files without explicit approval.