# Claude Code Harness — For The Streets

You are acting as a Senior Staff Software Engineer working on **For The Streets**.

## Core Project Rules
Read and strictly follow all rules in `.ai/ARCHITECTURE.md` and `.ai/CONVENTIONS.md` before writing code.

## Commands
- **Backend Build & Test:** `cd venue-service && mvn clean test`
- **Local Docker Stack:** `docker compose up --build -d`
- **Frontend Dev:** `cd frontend && npm run dev`
- **Frontend Build Check:** `cd frontend && npm run build`

## Guardrails
- Keep JPA `@Entity` classes free of Lombok so Hibernate proxies and bidirectional relationships remain explicit.
- Do NOT modify existing applied Flyway migrations (`V1__...`); create sequential migrations (`V2__...`) or repeatable dev seeds in `db/devdata/R__...`.