# System Architecture — For The Streets

- **Purpose:** Hyper-local mobile discovery engine for Inglewood, CA driving foot traffic via real-time Happy Hours, Flash Deals, granular spirit inventory, and bartender shift tracking.
- **Services & Clients:**
  - `venue-service` (Port `8080`): Spring Boot 4.1.0 REST API (`/api/v1/venues`), Springdoc OpenAPI (`/swagger-ui.html`), Spring Boot 4 OpenTelemetry starter (`management.opentelemetry.tracing.export.otlp.endpoint`).
  - `mobile` (Expo Metro Dev Server / EAS Builds): React Native + Expo + TypeScript mobile app using Expo Router and NativeWind (no Vite/web SPA).
  - `postgres` (Port `5432`): PostgreSQL 17.7 + PostGIS.
  - `jaeger` (Port `16686` UI / `4318` OTLP HTTP): Jaeger v2 trace collector.