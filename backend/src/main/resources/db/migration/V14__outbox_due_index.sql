-- Index pending mail in delivery order so workers can skip retries that are still waiting.
DROP INDEX outbox_pending_idx;
CREATE INDEX outbox_due_idx ON outbox_message (next_attempt_at, id) WHERE status = 'PENDING';
