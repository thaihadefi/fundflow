-- No query filters subscriptions by status alone. Indexing status makes each review
-- step write to every index. Dropping it lets PostgreSQL use heap-only updates.
DROP INDEX subscription_status_idx;
