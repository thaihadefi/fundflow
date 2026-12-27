ALTER TABLE fund ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'USD'
    CHECK (currency IN ('USD', 'EUR', 'GBP', 'SGD', 'VND'));

-- Only existing funds inherit USD.
ALTER TABLE fund ALTER COLUMN currency DROP DEFAULT;
