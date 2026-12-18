USE banktx;
SET SESSION cte_max_recursion_depth = 200000;

INSERT INTO customer (customer_id, name)
WITH RECURSIVE n AS (SELECT 1 AS i UNION ALL SELECT i + 1 FROM n WHERE i < 50)
SELECT CONCAT('SEEDC', LPAD(i, 3, '0')), CONCAT('Seed Customer ', i) FROM n;

INSERT INTO account (account_id, customer_id, balance, status)
WITH RECURSIVE n AS (SELECT 1 AS i UNION ALL SELECT i + 1 FROM n WHERE i < 200)
SELECT CONCAT('SA', LPAD(i, 4, '0')),
       CONCAT('SEEDC', LPAD(1 + ((i - 1) MOD 50), 3, '0')),
       100000.00, 'ACTIVE'
FROM n;

INSERT INTO bank_transaction
  (transaction_id, type, source_account, destination_account, amount,
   status, reason, error_category, created_at)
WITH RECURSIVE n AS (SELECT 1 AS i UNION ALL SELECT i + 1 FROM n WHERE i < 100000)
SELECT
  CONCAT('SEED', LPAD(i, 7, '0')),
  ELT(1 + (i MOD 3), 'DEPOSIT', 'WITHDRAWAL', 'TRANSFER'),
  CASE WHEN i MOD 3 = 0 THEN NULL
       ELSE CONCAT('SA', LPAD(1 + ((i * 7919) MOD 200), 4, '0')) END,
  CASE WHEN i MOD 3 = 1 THEN NULL
       ELSE CONCAT('SA', LPAD(1 + ((i * 7919 + 1 + (i MOD 199)) MOD 200), 4, '0')) END,
  ROUND(10 + ((i * 37) MOD 500000) / 100, 2),
  CASE WHEN i MOD 100 < 90 THEN 'SUCCESS'
       WHEN i MOD 100 < 97 THEN 'FAILED'
       ELSE 'REJECTED' END,
  CASE WHEN i MOD 100 < 90 THEN 'Seeded transaction'
       WHEN i MOD 100 < 97 THEN IF(i MOD 2 = 0, 'Insufficient balance (seeded)', 'Account not found (seeded)')
       ELSE 'Invalid request (seeded)' END,
  CASE WHEN i MOD 100 < 90 THEN NULL
       WHEN i MOD 100 < 97 THEN IF(i MOD 2 = 0, 'InsufficientBalanceException', 'AccountNotFoundException')
       ELSE 'InvalidTransactionException' END,
  NOW() - INTERVAL (i MOD 43200) MINUTE
FROM n;

INSERT INTO failed_transaction (transaction_id, error_category, reason)
SELECT transaction_id, error_category, reason
FROM bank_transaction
WHERE transaction_id LIKE 'SEED%' AND status <> 'SUCCESS';

ANALYZE TABLE bank_transaction;

SELECT status, COUNT(*) AS n FROM bank_transaction
WHERE transaction_id LIKE 'SEED%' GROUP BY status;