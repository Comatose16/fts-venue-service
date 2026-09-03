# CLAUDE.md — Venue service

## About this project
Venue REST API in Java 25 + Spring Boot 4.1. Main domains:
**Venues**, **Events** (Happy Hour, Special, Flash Deal). Integrates with Postgres 17.7.

## Mandatory stack
- **Language:** Java 25 (LTS). Use records for DTOs, pattern matching, virtual threads.
- **Framework:** Spring Boot 4.1.x, Spring Data JPA, Spring Validation, Spring Security 6.
- **Database:** Postgres 17.7 in production, Testcontainers for integration tests.
- **Build:** Maven 3.9+ (`./mvnw`). NEVER edit pom.xml without justifying the dependency.
- **Migrations:** Flyway. Files in `src/main/resources/db/migration/V{n}__{name}.sql`.

## Code conventions
- Root package: `com.forthestreets.venue-serive`.
- Layers: `controller` (REST) → `service` (rules) → `repository` (JPA).
- DTOs are `record`. JPA entities are classes with Lombok `@Getter @Setter` (only).
- REST endpoints follow `/api/v1/{resource}`. Version in URL, not header.
- Errors: throw domain exceptions extending `VenueException` in `exception`.
  A `@RestControllerAdvice` in `config.GlobalExceptionHandler` converts to RFC 7807.
- Structured logs via SLF4J + Logback JSON. **Never** `System.out.println`.
- Don't use `@Autowired` on fields. Always constructor injection.

## Test conventions
- Minimum coverage: 80% lines in `service/`. Controller via `@WebMvcTest`.
- Integration: `@SpringBootTest` + `@Testcontainers` with real Postgres.
- Don't use `@MockBean` (deprecated in 3.4+). Use `@MockitoBean`.
- Names: `method_givenCondition_thenResult`.

## Git conventions
- Branches: `feature/FTS-{n}-{slug}`, `bugfix/FTS-{n}-{slug}`
- Commits: Conventional Commits.
- PRs: title format `[FTS-{n}] {description}`. Always reference the issue.

## Agent limits
- **NEVER** run commands against production. Valid envs: `local`, `dev`, `staging`.
- **NEVER** `git push --force` on shared branches (`main`, `develop`).
- **NEVER** commit credentials. Verify with `git diff --staged` before committing.
- **NEVER** approve your own PR. Always wait for human reviewer.
- If a skill doesn't exist for what you're doing, **stop** and ask for guidance.