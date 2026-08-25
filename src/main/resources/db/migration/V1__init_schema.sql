-- =============================================================================
-- FTS venue-service :: baseline schema
--
-- This file is the source of truth for the database. Hibernate runs with
-- ddl-auto: validate, which turns it into an assertion the application checks
-- at every startup.
--
-- Editing this file is only safe while no deployed environment has run it.
-- Once it ships, every change becomes a new V2__, V3__, ... migration.
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE venues (
    id        BIGSERIAL PRIMARY KEY,
    name      VARCHAR(255) NOT NULL UNIQUE,
    address   VARCHAR(255),
    location  GEOMETRY(Point, 4326) NOT NULL,

    -- IANA zone id. Specials are stored as absolute instants; this column is
    -- what lets us render "4:00 PM" correctly once FTS covers a second metro.
    time_zone VARCHAR(64) NOT NULL DEFAULT 'America/Los_Angeles'
);

CREATE TABLE events (
    id                    BIGSERIAL PRIMARY KEY,
    event_type            VARCHAR(31) NOT NULL,
    title                 VARCHAR(255) NOT NULL,
    description           TEXT,

    -- TIMESTAMPTZ, not TIMESTAMP: an absolute point in time, independent of
    -- whatever zone the database server happens to be configured with.
    start_time            TIMESTAMPTZ NOT NULL,
    end_time              TIMESTAMPTZ NOT NULL,

    venue_id              BIGINT NOT NULL,

    -- SINGLE_TABLE inheritance: these belong to individual subtypes and are
    -- therefore nullable at the table level.
    drink_specials_detail TEXT,
    food_specials_detail  TEXT,
    condition_details     TEXT,
    is_active             BOOLEAN,

    CONSTRAINT fk_events_venue FOREIGN KEY (venue_id) REFERENCES venues(id) ON DELETE CASCADE,
    CONSTRAINT ck_events_window CHECK (end_time > start_time)
);

-- Functional GiST index on the geography cast. Every spatial query in the
-- service casts to ::geography for metre-based maths, so the index expression
-- has to match that cast exactly or the planner ignores it. This one index
-- backs both the ST_DWithin filter and the <-> KNN distance ordering.
CREATE INDEX idx_venues_location_geography ON venues USING GIST ((location::geography));

-- Postgres does not index foreign keys automatically. Without this, every
-- venue join and every ON DELETE CASCADE is a sequential scan of events.
CREATE INDEX idx_events_venue_id ON events (venue_id);

-- The live-specials sweep: seek by venue, then range-scan the time window.
CREATE INDEX idx_events_live ON events (venue_id, start_time, end_time);
