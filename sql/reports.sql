USE banktx;

-- Report 1: Top 10 accounts by transaction volume
-- An account takes part in a transaction as source and/or destination,
-- so both sides are counted (UNION ALL keeps both).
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

-- Report 2: Failed transactions grouped by reason (error category)
-- reason text contains balances and IDs, so we group by category
-- and show one sample reason for each.
SELECT error_category, MIN(reason) AS reason, COUNT(*) AS failure_count
FROM failed_transaction
GROUP BY error_category
ORDER BY failure_count DESC;

-- Report 3: Daily transaction amount by type
SELECT DATE(created_at) AS tx_date, type,
       COUNT(*) AS tx_count, SUM(amount) AS total_amount
FROM bank_transaction
WHERE status = 'SUCCESS'
GROUP BY DATE(created_at), type
ORDER BY tx_date DESC, type;

-- Report 4: Accounts with more than N transactions (here N = 5)
SELECT account_id, COUNT(*) AS tx_count
FROM (
    SELECT source_account AS account_id
    FROM bank_transaction
    WHERE status = 'SUCCESS' AND source_account IS NOT NULL
    UNION ALL
    SELECT destination_account
    FROM bank_transaction
    WHERE status = 'SUCCESS' AND destination_account IS NOT NULL
) legs
GROUP BY account_id
HAVING COUNT(*) > 5
ORDER BY tx_count DESC;

-- Report 5: Complete transaction history for one customer (here CUST01)
-- Two index-friendly lookups joined with UNION, instead of one JOIN with OR,
-- which MySQL cannot serve well from an index.
SELECT transaction_id, type, source_account, destination_account,
       amount, status, reason, created_at
FROM bank_transaction
WHERE source_account IN (SELECT account_id FROM account WHERE customer_id = 'CUST01')
UNION
SELECT transaction_id, type, source_account, destination_account,
       amount, status, reason, created_at
FROM bank_transaction
WHERE destination_account IN (SELECT account_id FROM account WHERE customer_id = 'CUST01')
ORDER BY created_at DESC;