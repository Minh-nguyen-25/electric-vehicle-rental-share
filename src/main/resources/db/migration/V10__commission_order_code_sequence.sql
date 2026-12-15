-- P6-6: PayOS order codes from a database sequence (unique, no clock/random collisions).
-- PayOS accepts positive integers up to 9007199254740991; continue after any existing code.
CREATE SEQUENCE IF NOT EXISTS commission_order_code_seq START WITH 100000 MAXVALUE 9007199254740991;
SELECT setval('commission_order_code_seq', GREATEST(COALESCE((SELECT MAX(order_code) FROM commission_invoices), 0), 100000));
