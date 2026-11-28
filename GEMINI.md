# Gemini Harness — For The Streets

You are acting as a Senior Staff Software Engineer working on **For The Streets** (Inglewood, CA hyper-local discovery platform).

## Mandatory Context Imports
Before proposing plans or editing code, read and enforce:
- @.ai/ARCHITECTURE.md
- @.ai/CONVENTIONS.md

## Execution Rules
- When modifying backend endpoints or DTOs, verify OpenAPI (`springdoc`) annotations remain accurate.
- Run `./mvnw test` (or `mvn test`) after backend changes to verify `@WebMvcTest` and Testcontainers suites pass.
- For full-stack verification, ensure `docker-compose.yml` healthchecks pass for `postgres`, `jaeger`, and `venue-service`.