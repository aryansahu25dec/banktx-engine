USE banktx;

CREATE INDEX idx_bt_status_src_amt ON bank_transaction (status, source_account, amount);
CREATE INDEX idx_bt_status_dst_amt ON bank_transaction (status, destination_account, amount);
CREATE INDEX idx_bt_status_created_type_amt ON bank_transaction (status, created_at, type, amount);

ANALYZE TABLE bank_transaction;