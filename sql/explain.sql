USE banktx;

SELECT '=== Q1: top 10 accounts by volume ===' AS query_name;
EXPLAIN ANALYZE
SELECT account_id, COUNT(*) AS tx_count, SUM(amount) AS total_volume
FROM (
    SELECT source_account AS account_id, amount
    FROM bank_transaction
    WHERE status = 'SUCCESS' AND source_account IS NOT NULL
    UNION ALL
    SELECT destination_account, amount
    FROM bank_transaction
    WHERE status = 'SUCCESS' AND destination_account IS NOT NULL
) legs
GROUP BY account_id
ORDER BY total_volume DESC
LIMIT 10;

SELECT '=== Q3: daily amount by type ===' AS query_name;
EXPLAIN ANALYZE
SELECT DATE(created_at) AS tx_date, type,
       COUNT(*) AS tx_count, SUM(amount) AS total_amount
FROM bank_transaction
WHERE status = 'SUCCESS'
GROUP BY DATE(created_at), type
ORDER BY tx_date DESC, type;

SELECT '=== Q5a: customer history, JOIN with OR ===' AS query_name;
EXPLAIN ANALYZE
SELECT DISTINCT t.transaction_id, t.type, t.source_account, t.destination_account,
       t.amount, t.status, t.reason, t.created_at
FROM bank_transaction t
JOIN account a
  ON a.account_id = t.source_account OR a.account_id = t.destination_account
WHERE a.customer_id = 'SEEDC001'
ORDER BY t.created_at DESC;

SELECT '=== Q5b: customer history, UNION ===' AS query_name;
EXPLAIN ANALYZE
SELECT transaction_id, type, source_account, destination_account,
       amount, status, reason, created_at
FROM bank_transaction
WHERE source_account IN (SELECT account_id FROM account WHERE customer_id = 'SEEDC001')
UNION
SELECT transaction_id, type, source_account, destination_account,
       amount, status, reason, created_at
FROM bank_transaction
WHERE destination_account IN (SELECT account_id FROM account WHERE customer_id = 'SEEDC001')
ORDER BY created_at DESC;