-- PostgreSQL schema addition. Review and apply separately before deployment.
-- This script is not executed automatically by the application.
BEGIN;
CREATE TABLE analysis_jobs (
    job_id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    request_key varchar(128) NOT NULL,
    UNIQUE (user_id, request_key),
    target_date date NOT NULL,
    status varchar(20) NOT NULL,
    requested_at timestamp with time zone NOT NULL
);
CREATE INDEX idx_analysis_job_user ON analysis_jobs(user_id, requested_at);
CREATE TABLE analysis_outbox (
    event_id uuid PRIMARY KEY,
    job_id uuid NOT NULL UNIQUE REFERENCES analysis_jobs(job_id),
    payload text NOT NULL,
    status varchar(20) NOT NULL,
    created_at timestamp with time zone NOT NULL,
    attempt_count integer NOT NULL DEFAULT 0,
    next_attempt_at timestamp with time zone NOT NULL,
    sent_at timestamp with time zone,
    last_error varchar(200)
);
CREATE INDEX idx_analysis_outbox_pending ON analysis_outbox(status, created_at);
COMMIT;
