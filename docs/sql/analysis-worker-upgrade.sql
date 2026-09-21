-- Apply before deploying the worker-enabled backend; review against the target DB first.
BEGIN;
ALTER TABLE analysis_jobs ADD COLUMN IF NOT EXISTS lease_token uuid;
ALTER TABLE analysis_jobs ADD COLUMN IF NOT EXISTS lease_until timestamp with time zone;
ALTER TABLE analysis_jobs ADD COLUMN IF NOT EXISTS completed_at timestamp with time zone;
ALTER TABLE analysis_jobs ADD COLUMN IF NOT EXISTS result_payload text;
COMMIT;
