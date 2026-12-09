package com.banktx.banktx.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public class ReportRepository {

    public record TopAccount(String accountId, long txCount, BigDecimal totalVolume) {}
    public record FailureGroup(String errorCategory, String reason, long failureCount) {}
    public record DailyTotal(String txDate, String type, long txCount, BigDecimal totalAmount) {}
    public record AccountCount(String accountId, long txCount) {}

    private final JdbcTemplate jdbc;

    public ReportRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Report 1 */
    public List<TopAccount> topAccounts() {
        return jdbc.query("""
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
                LIMIT 10
                """,
                (rs, i) -> new TopAccount(rs.getString("account_id"),
                        rs.getLong("tx_count"), rs.getBigDecimal("total_volume")));
    }

    /** Report 2 */
    public List<FailureGroup> failedByReason() {
        return jdbc.query("""
                SELECT error_category, MIN(reason) AS reason, COUNT(*) AS failure_count
                FROM failed_transaction
                GROUP BY error_category
                ORDER BY failure_count DESC
                """,
                (rs, i) -> new FailureGroup(rs.getString("error_category"),
                        rs.getString("reason"), rs.getLong("failure_count")));
    }

    /** Report 3 */
    public List<DailyTotal> dailyByType() {
        return jdbc.query("""
                SELECT DATE(created_at) AS tx_date, type,
                       COUNT(*) AS tx_count, SUM(amount) AS total_amount
                FROM bank_transaction
                WHERE status = 'SUCCESS'
                GROUP BY DATE(created_at), type
                ORDER BY tx_date DESC, type
                """,
                (rs, i) -> new DailyTotal(rs.getString("tx_date"), rs.getString("type"),
                        rs.getLong("tx_count"), rs.getBigDecimal("total_amount")));
    }

    /** Report 4 */
    public List<AccountCount> accountsAbove(int n) {
        return jdbc.query("""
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
                HAVING COUNT(*) > ?
                ORDER BY tx_count DESC
                """,
                (rs, i) -> new AccountCount(rs.getString("account_id"), rs.getLong("tx_count")), n);
    }
}