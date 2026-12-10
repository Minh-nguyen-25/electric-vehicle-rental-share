-- Rollback script for V2__payment_idempotency.sql
DROP INDEX IF EXISTS uq_payments_transaction_id;
