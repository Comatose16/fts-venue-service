# For The Streets — Venue Service (`fts-venue-service`)

The core Venue & Specials discovery microservice for **For The Streets**, a hyper-local mobile discovery platform (starting in Inglewood, CA) driving foot traffic via real-time Happy Hours and Specials.

## Tech Stack

- **Runtime & Framework:** Java 25, Spring Boot 4.1.0, Spring WebMVC, Spring Data JPA
- **Database & Spatial:** PostgreSQL 17 + PostGIS 3.5, Hibernate Spatial 7.4, JTS, Flyway (`ddl-auto: validate`)
- **Units & Validation:** JSR-385 (`javax.measure` / Indriya) for distance conversions, Jakarta Bean Validation
- **API Docs:** Springdoc OpenAPI 3 (Swagger UI)
- **Observability:** Spring Boot OpenTelemetry starter, Jaeger v2 (local), Micrometer + Prometheus, Actuator health probes
- **Testing:** JUnit 5, AssertJ, `@WebMvcTest` slices, Testcontainers (PostgreSQL/PostGIS)
- **Infrastructure & CI/CD:** Docker (multi-stage build), Docker Compose, GitHub Actions, Terraform (AWS ECS Fargate, ALB, RDS PostgreSQL 17, ECR)

---

## Architecture & Ports

| Port | Purpose | Notes |
| :--- | :--- | :--- |
| `8080` | Public REST API & OpenAPI docs | Serves `/api/v1/**`, `/swagger-ui.html`, `/v3/api-docs` |
| `8081` | Management / Actuator | Isolated port for `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info`, and `/actuator/prometheus` |
| `5432` | PostgreSQL 17 + PostGIS 3.5 | Local development database (`compose.yaml`) |
| `16686` | Jaeger v2 UI | Local distributed tracing UI (`compose.yaml`) |
| `4318` | OTLP HTTP receiver | Trace ingestion endpoint for Jaeger / OTel Collector |

### Key Design Details
- **Spatial Indexing:** Venue coordinates are stored as `GEOMETRY(Point, 4326)` and queried with native PostGIS `ST_DWithin` over a functional GiST geography index, returning venues ordered nearest-first with distance calculated from the search origin.
- **Time-Zone-Aware Scheduling:** Event write payloads accept wall-clock `LocalDateTime` values (`localStartTime`, `localEndTime`) interpreted in the venue's own `ZoneId` and persisted as absolute UTC `Instant`s. Responses project them back into the venue's local time zone.
- **Schema Governance:** Flyway owns all DDL (`spring.jpa.hibernate.ddl-auto=validate`, `spring.flyway.clean-disabled=true`). Migrations live in `src/main/resources/db/migration/`.

---

## Prerequisites

- **JDK 25** (Eclipse Temurin recommended) — the repo includes `./mvnw`, so a global Maven installation is optional.
- **Docker & Docker Compose** — all local Compose and Testcontainers images (`eclipse-temurin`, `maven`, `jaegertracing/jaeger`, `imresamu/postgis`) are multi-architecture and run natively on both **Apple Silicon (`arm64`)** and **`x86_64` (`amd64`)**.

---

## Getting Started

### Option 1: Full Stack with Docker Compose

Starts PostgreSQL/PostGIS, Jaeger v2, and builds/runs `venue-service` with the `local` profile:

```bash
docker compose up --build
```

### Option 2: Run the App Locally Against Dockerized Dependencies

Start only PostGIS and Jaeger in Docker, then run Spring Boot directly via Maven:

```bash
docker compose up -d postgres jaeger
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

### Verify Locally

- **Swagger UI:** [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- **OpenAPI JSON:** [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)
- **Readiness Probe:** [http://localhost:8081/actuator/health/readiness](http://localhost:8081/actuator/health/readiness)
- **Prometheus Metrics:** [http://localhost:8081/actuator/prometheus](http://localhost:8081/actuator/prometheus)
- **Jaeger Tracing UI:** [http://localhost:16686](http://localhost:16686)

### Local Seed Data & Resets

In the `local` and `dev` profiles, Flyway also loads repeatable seed data from `src/main/resources/db/devdata/R__seed_test_data.sql`. To wipe and recreate the local database volume:

```bash
docker compose down -v
docker compose up -d postgres
```

---

## API Reference

Base URL (local): `http://localhost:8080`

### Venues (`/api/v1/venues`)

| Method | Path | Description |
| :--- | :--- | :--- |
| `POST` | `/api/v1/venues` | Onboard a new venue with WGS84 coordinates |
| `GET` | `/api/v1/venues/{id}` | Fetch venue details by ID |
| `GET` | `/api/v1/venues/nearby` | Spatial sweep (`latitude`, `longitude`, `radiusInMiles`, `limit`, `offset`) |
| `GET` | `/api/v1/venues/live` | Core discovery query — nearby venues with at least one currently active event |
| `PUT` | `/api/v1/venues/{id}` | Update venue details and coordinates |
| `DELETE` | `/api/v1/venues/{id}` | Delete a venue and its cascaded events |

### Events (`/api/v1/venues/{venueId}/events`)

| Method | Path | Description |
| :--- | :--- | :--- |
| `POST` | `/api/v1/venues/{venueId}/events` | Attach a `HAPPY_HOUR` or `SPECIAL` event to a venue |
| `GET` | `/api/v1/venues/{venueId}/events` | List all events on a venue's schedule (including expired) |
| `DELETE` | `/api/v1/venues/{venueId}/events/{eventId}` | Permanently remove an event from a venue |

### Example Requests

**Find what's live right now near Inglewood, CA:**

```bash
curl "http://localhost:8080/api/v1/venues/live?latitude=33.9617&longitude=-118.3531&radiusInMiles=5"
```

**Onboard a venue:**

```bash
curl -X POST http://localhost:8080/api/v1/venues \
  -H "Content-Type: application/json" \
  -d '{
    "name": "The Inglewood Lounge",
    "address": "101 S Market St, Inglewood, CA 90301",
    "latitude": 33.9617,
    "longitude": -118.3531
  }'
```

**Add a Happy Hour event (`type: "HAPPY_HOUR"`):**

```bash
curl -X POST http://localhost:8080/api/v1/venues/1/events \
  -H "Content-Type: application/json" \
  -d '{
    "type": "HAPPY_HOUR",
    "title": "Weekday Happy Hour",
    "description": "Half-off house cocktails and bar bites",
    "localStartTime": "2026-12-04T16:00:00",
    "localEndTime": "2026-12-04T19:00:00",
    "drinkSpecials": "$7 margaritas, $5 drafts",
    "foodSpecials": "$8 wings & sliders",
    "active": true
  }'
```

**Add a Special event (`type: "SPECIAL"`):**

```bash
curl -X POST http://localhost:8080/api/v1/venues/1/events \
  -H "Content-Type: application/json" \
  -d '{
    "type": "SPECIAL",
    "title": "Game Day Wings",
    "description": "2-for-1 wings during home games",
    "localStartTime": "2026-12-04T17:00:00",
    "localEndTime": "2026-12-04T21:00:00",
    "conditions": "Dine-in only",
    "active": true
  }'
```

---

## Configuration & Profiles

| Profile | SSL (`sslmode`) | Flyway Seed Data | Trace Sampling | Intended Environment |
| :--- | :---: | :---: | :---: | :--- |
| `local` | No | Yes | `1.0` (100%) | Local Docker Compose / laptop dev |
| `dev` | `require` | Yes | `0.0` (disabled) | AWS ECS dev environment |
| `stage` | `require` | No (DDL only) | `0.5` (50%) | Staging / load testing |
| `prod` | `require` | No (DDL only) | `0.1` (10%) | Production |

### Environment Variables

| Variable | Description | Default (`local`) |
| :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | Active Spring profile (`local`, `dev`, `stage`, `prod`) | — |
| `DB_HOST` | PostgreSQL hostname | `localhost` |
| `DB_PORT` | PostgreSQL port | `5432` |
| `DB_NAME` | Database name | `fts` |
| `DB_USERNAME` | Database username | `postgres` |
| `DB_PASSWORD` | Database password | `postgres` |
| `OTLP_ENDPOINT` | OTLP HTTP trace receiver URL | `http://localhost:4318/v1/traces` |
| `GRAFANA_OTLP_ENDPOINT` | OTLP metrics export URL (`prod`) | — |
| `GRAFANA_OTLP_AUTH_HEADER` | OTLP metrics auth header (`prod`) | — |

---

## Testing

Make sure Docker is running (required for Testcontainers PostGIS integration tests), then run:

```bash
./mvnw test
```

Or run the full verification lifecycle (same command executed in CI):

```bash
./mvnw --batch-mode --no-transfer-progress verify
```

### Test Layers
- **Unit tests:** Service logic (`DefaultVenueServiceTest`, `DefaultEventServiceTest`) using JUnit 5, Mockito, and AssertJ.
- **Web slice tests:** Request validation and error handling (`VenueControllerValidationTest`, `EventControllerValidationTest`) using `@WebMvcTest`.
- **Integration tests:** Repository spatial queries, Flyway migrations, and full Spring context boot (`VenueRepositoryIntegrationTest`, `VenueServiceApplicationTests`) backed by a shared singleton Testcontainers PostGIS instance (`imresamu/postgis:17-3.5-alpine`).

---

## Observability & Production Compose

- **Local tracing:** Traces export to Jaeger v2 at `http://localhost:4318/v1/traces` and can be inspected at `http://localhost:16686`.
- **Metrics & Probes:** Actuator exposes `/actuator/health/liveness`, `/actuator/health/readiness`, and `/actuator/prometheus` on port `8081`.
- **Self-hosted observability stack:** [`compose.production.yaml`](compose.production.yaml) wires `venue-service` alongside OpenTelemetry Collector (`otel/opentelemetry-collector-contrib`), Prometheus (`prom/prometheus`), and Grafana (`grafana/grafana`).

---

## CI/CD & AWS Infrastructure

- **CI (`.github/workflows/ci.yml`):** Runs `./mvnw verify` (including Testcontainers PostGIS tests) on every push to `develop`/`main` and every pull request, publishing JUnit reports.
- **CD (`.github/workflows/deploy-dev.yml`):** On merges to `develop`, invokes CI as a gate, authenticates to AWS via OIDC, builds and pushes `dev-<short-sha>` and `dev-latest` to Amazon ECR, scans the image with Trivy, rolls the ECS Fargate task definition, waits for service stability, and runs a live smoke test against `/api/v1/venues/nearby`.
- **Terraform (`infra/`):** Provisions S3 state bootstrap, shared ECR, and environment modules (VPC, ALB, ECS Fargate, RDS PostgreSQL 17 with Secrets Manager-managed passwords, IAM). See [`infra/README.md`](infra/README.md) for setup and operational runbooks.

---

## Project Structure

```text
.
├── Dockerfile                        # Multi-stage Maven + Eclipse Temurin 25 JRE Alpine build
├── compose.yaml                      # Local dev stack (PostGIS 17/3.5, Jaeger v2, venue-service)
├── compose.production.yaml           # Production-style stack with OTel Collector, Prometheus, Grafana
├── pom.xml                           # Maven build (Spring Boot 4.1.0, Java 25)
├── .github/workflows/
│   ├── ci.yml                        # Build & test gate
│   └── deploy-dev.yml                # ECR build/push, Trivy scan, ECS rollout, smoke test
├── infra/                            # Terraform AWS infrastructure (see infra/README.md)
└── src/
    ├── main/
    │   ├── java/com/forthestreets/venueservice/
    │   │   ├── config/               # Clock, OpenAPI, ZoneId converter
    │   │   ├── controller/           # VenueController, EventController
    │   │   ├── domain/               # Venue, Event, HappyHour, Special JPA entities
    │   │   ├── dto/                  # Request/Response records & sealed EventRequest
    │   │   ├── exception/            # Domain exceptions & GlobalExceptionHandler
    │   │   ├── mapper/               # EventMapper
    │   │   ├── repository/           # Spring Data JPA + PostGIS native spatial queries
    │   │   ├── service/              # VenueService, EventService
    │   │   └── util/                 # GeometryUtils (JSR-385 & JTS helpers)
    │   └── resources/
    │       ├── application*.yml      # Base + local, dev, stage, prod Spring profiles
    │       ├── logback-spring.xml    # Logging + OTel appender config
    │       └── db/
    │           ├── migration/        # Flyway DDL migrations (V1, V2, ...)
    │           └── devdata/          # Repeatable local/dev seed data
    └── test/                         # Unit, @WebMvcTest, and Testcontainers integration tests
```
