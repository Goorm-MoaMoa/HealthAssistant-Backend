-- For a DB that already has the initial analysis_outbox table. Run while publisher is disabled.
BEGIN;
ALTER TABLE analysis_outbox ADD COLUMN IF NOT EXISTS attempt_count integer NOT NULL DEFAULT 0;
ALTER TABLE analysis_outbox ADD COLUMN IF NOT EXISTS next_attempt_at timestamp with time zone;
ALTER TABLE analysis_outbox ADD COLUMN IF NOT EXISTS sent_at timestamp with time zone;
ALTER TABLE analysis_outbox ADD COLUMN IF NOT EXISTS last_error varchar(200);
UPDATE analysis_outbox SET next_attempt_at = created_at WHERE next_attempt_at IS NULL;
ALTER TABLE analysis_outbox ALTER COLUMN next_attempt_at SET NOT NULL;
COMMIT;
