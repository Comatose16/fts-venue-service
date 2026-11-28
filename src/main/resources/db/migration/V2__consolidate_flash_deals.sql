-- =============================================================================
-- FTS venue-service :: fold FLASH_DEAL into SPECIAL
--
-- Urgency turned out to be a property of the time window, not a category anyone
-- declares. An offer ending in twenty minutes is urgent whether it was typed as
-- a flash deal or a happy hour, so the client derives that treatment from
-- end_time and the discriminator drops to two values.
--
-- is_active moves up to Event in the same change. Pulling an offer that is no
-- longer honoured, without deleting the record, was never a flash-deal idea.
-- =============================================================================

UPDATE events
SET event_type = 'SPECIAL'
WHERE event_type = 'FLASH_DEAL';

-- Rows written while is_active belonged to a single subtype left it NULL, and a
-- NULL there has always meant "published". Backfill before tightening the column
-- so the entity can map a primitive and ddl-auto: validate still agrees.
UPDATE events
SET is_active = TRUE
WHERE is_active IS NULL;

ALTER TABLE events ALTER COLUMN is_active SET DEFAULT TRUE;
ALTER TABLE events ALTER COLUMN is_active SET NOT NULL;
