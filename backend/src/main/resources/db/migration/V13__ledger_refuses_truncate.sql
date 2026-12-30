-- TRUNCATE skips row triggers, including when another table is truncated with CASCADE.
CREATE TRIGGER ledger_no_truncate
    BEFORE TRUNCATE ON ledger_entry
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_ledger_change();
