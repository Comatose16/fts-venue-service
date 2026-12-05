# Engineering Conventions — For The Streets

## Backend (Java 25 / Spring Boot 4.1.0)
- **Entities & Logging:** Write explicit constructors, getters, and setters for JPA `@Entity` classes. Use `private static final Logger log = LoggerFactory.getLogger(...)` for SLF4J.
- **DTOs:** Use Java `record` types (or standard classes) for Request/Response DTOs with `Double` wrapper objects (never primitive `double`) so `@NotNull` validation works cleanly.
- **Dependency Injection:** Always use constructor injection (`private final`); never use field `@Autowired`.
- **Exception Handling:** Throw typed domain exceptions (`VenueNotFoundException`) and handle them in `GlobalExceptionHandler` (`@RestControllerAdvice`).
- **Logging Symmetry:** Log `INFO` on arrival and successful exit in the `@RestController` layer for state mutations (`POST`, `PUT`, `DELETE`). Keep `GET` queries at `DEBUG`.
- **Testing:** Use JUnit 5 + **AssertJ** (never Hamcrest). Use `@WebMvcTest` with `@MockitoBean` for controller validation slices, and Testcontainers (`imresamu/postgis:17-3.5-alpine`) for repository integration tests.

## Database (PostgreSQL 17.7 + PostGIS)
- **Schema Management:** Never set `ddl-auto` to `update` or `create`. Keep `ddl-auto: validate` and manage all schema changes via Flyway (`src/main/resources/db/migration/V{N}__{desc}.sql`).
- **Spatial Coordinates:** Store points as `GEOMETRY(Point, 4326)`. Remember JTS `Coordinate(longitude, latitude)` takes **X (lon) first, Y (lat) second**. Query distances using functional GiST indexes on `((location)::geography)`.
- **Unit Conversions:** Use JSR 385 (`javax.measure` / Indriya) via `GeoUtil` rather than inline magic numbers.

## Mobile App (React Native + Expo + TypeScript + NativeWind)
- **Framework:** Mobile-only app built with Expo, Expo Router (file-based navigation in `mobile/app/`), and NativeWind v4. Do not add Vite or web-only DOM libraries.
- **Design System:** Use `Anton` for display headings and `Public Sans` for body copy via `expo-font`. Near-black canvas (`#0D0C0A`) with user-toggled Light Mode in the Filter sheet (no auto-switching). Primary amber (`#F2A541`) and coral-red (`#FF6A58`) for the "Ending Soon" tier.
- **Business Logic:** Compute the red "Ending Soon" treatment client-side from `endTime` (e.g., `< 60 min` remaining), never as a backend event type. Backend event types are `HAPPY_HOUR` and `SPECIAL`.
- **Geolocation & API:** Use `expo-location` for GPS coordinates, falling back to Inglewood, CA center (`33.9617, -118.3531`). Configure API base URL via `EXPO_PUBLIC_API_BASE_URL`.