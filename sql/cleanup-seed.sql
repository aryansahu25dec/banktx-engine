USE banktx;
DELETE FROM transaction_audit WHERE transaction_id LIKE 'SEED%';
DELETE FROM failed_transaction WHERE transaction_id LIKE 'SEED%';
DELETE FROM bank_transaction WHERE transaction_id LIKE 'SEED%';
DELETE FROM account WHERE account_id LIKE 'SA____';
DELETE FROM customer WHERE customer_id LIKE 'SEEDC%';
