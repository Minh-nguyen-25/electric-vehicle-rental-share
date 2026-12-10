-- AUDIT-PAY-02/PAY-04: a bank transaction id may be recorded at most once.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM payments
        WHERE transaction_id IS NOT NULL
        GROUP BY transaction_id
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'V2 aborted: duplicate payments.transaction_id values exist; resolve them manually before migrating';
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_transaction_id
    ON payments (transaction_id)
    WHERE transaction_id IS NOT NULL;
