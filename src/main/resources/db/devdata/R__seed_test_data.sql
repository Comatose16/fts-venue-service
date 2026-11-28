-- =============================================================================
-- Local / dev seed data.
--
-- This lives in db/devdata, which is only on the Flyway locations list for the
-- local profile. Stage and prod load db/migration only and never see this file.
--
-- Repeatable migration (R__): Flyway re-runs it whenever its checksum changes,
-- so it truncates first and is safe to run any number of times.
-- =============================================================================

TRUNCATE TABLE events, venues RESTART IDENTITY CASCADE;

INSERT INTO venues (name, address, location, time_zone)
VALUES
    ('The Nile Bar',
     '207 S Market St, Inglewood, CA 90301',
     ST_SetSRID(ST_MakePoint(-118.353230, 33.961680), 4326),
     'America/Los_Angeles'),

    ('Three Weavers Brewing Company',
     '1065 E Imperial Hwy, Inglewood, CA 90301',
     ST_SetSRID(ST_MakePoint(-118.337420, 33.930980), 4326),
     'America/Los_Angeles'),

    ('Tom''s Watch Bar',
     '3900 W Century Blvd, Inglewood, CA 90303',
     ST_SetSRID(ST_MakePoint(-118.342120, 33.945620), 4326),
     'America/Los_Angeles'),

    ('Martin''s Cocina y Cantina',
     '160 S Market St, Inglewood, CA 90301',
     ST_SetSRID(ST_MakePoint(-118.353010, 33.962100), 4326),
     'America/Los_Angeles');

-- NOW() returns timestamptz, so these windows are anchored to real instants
-- and stay correct whatever zone the container clock happens to be set to.
INSERT INTO events (event_type, title, description, start_time, end_time, venue_id,
                    drink_specials_detail, food_specials_detail, condition_details, is_active)
VALUES
    ('HAPPY_HOUR',
     'Market Street After-Work Specials',
     '$2 off all local craft draft beers and house spirits',
     NOW() - INTERVAL '1 hour', NOW() + INTERVAL '3 hours',
     (SELECT id FROM venues WHERE name = 'The Nile Bar'),
     '$3 Draft Beers', '$5 Cheeseburgers', NULL, TRUE),

    ('SPECIAL',
     'Game Day IPA Pint Special',
     'Expatriate West Coast IPA, while the keg lasts',
     NOW() - INTERVAL '30 minutes', NOW() + INTERVAL '45 minutes',
     (SELECT id FROM venues WHERE name = 'Three Weavers Brewing Company'),
     NULL, NULL, NULL, TRUE),

    ('HAPPY_HOUR',
     'Pre-Game Tequila & Tacos',
     'Half off signature margaritas and street tacos',
     NOW() - INTERVAL '2 hours', NOW() + INTERVAL '2 hours',
     (SELECT id FROM venues WHERE name = 'Martin''s Cocina y Cantina'),
     '$8 House Margarita', '$3 Street Tacos', NULL, TRUE),

    ('SPECIAL',
     'Late Night Wings',
     'Half price wings after the fourth quarter',
     NOW() - INTERVAL '15 minutes', NOW() + INTERVAL '4 hours',
     (SELECT id FROM venues WHERE name = 'Tom''s Watch Bar'),
     NULL, NULL, 'Dine-in only, with valid ID', TRUE),

    -- Deliberately expired. Proves /live filters on the time window rather than
    -- returning everything attached to a nearby venue.
    ('HAPPY_HOUR',
     'Yesterday''s Happy Hour',
     'Should never appear in /live results',
     NOW() - INTERVAL '26 hours', NOW() - INTERVAL '23 hours',
     (SELECT id FROM venues WHERE name = 'The Nile Bar'),
     '$1 Beers', NULL, NULL, TRUE);
