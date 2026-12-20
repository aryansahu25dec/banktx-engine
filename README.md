# BankTx Engine: Multi-Threaded Banking Transaction Processing System

## Overview
This project is a transaction processing system that handles payments and transfers between accounts and stays correct when many requests arrive at once. It is built for developers and businesses that run apps like wallets, banking tools or e-commerce checkouts, where balances must always be right. The main problem it solves is concurrency: when two or more transactions touch the same account at the same moment, a naive system can lose money (one update overwrites another) or duplicate it (a retried request gets processed twice). To prevent this, the system uses safe locking and atomic database transactions so each operation either fully completes or doesn't happen at all, and it uses idempotency checks so a retried request is only processed once.

## Tech stack
- Java 17, Spring Boot 4.2.0 (Maven Wrapper included)
- Spring JDBC (`JdbcTemplate`) with HikariCP connection pool (max 20 connections)
- MySQL 8
- SLF4J + Logback (structured key=value logs, rolling file `logs/banktx.log`)
- JUnit 5 and Mockito
- Plain HTML/JavaScript frontend (`frontend/index.html`)

## Setup (Windows, Command Prompt)
1. Install Java 17+ and MySQL 8.
2. Create the database and load the sample data:
   ```
   mysql -u root -p < sql\schema.sql
   mysql -u root -p banktx < sql\seed.sql
   ```
   Warning: `schema.sql` drops and recreates the `banktx` database.
3. Set your MySQL password for this window (it is never stored in the repo):
   ```
   set DB_PASSWORD=your-mysql-password
   ```
4. Start the backend: `mvnw.cmd spring-boot:run`. It runs on http://localhost:8080.
5. Open `frontend\index.html` in a browser to use the UI (API mode).

Run the tests with `mvnw.cmd test` (MySQL must be running and `DB_PASSWORD` set; the concurrency tests use the real database).

Note: the tests write rows to the same database. To get a clean demo again, re-run
`mysql -u root -p < sql\schema.sql` and `mysql -u root -p banktx < sql\seed.sql`.


## API endpoints
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/accounts` | List accounts |
| POST | `/api/accounts` | Create a customer and account |
| PUT | `/api/accounts/{id}/status` | Set an account ACTIVE or INACTIVE |
| GET | `/api/accounts/{id}/transactions?limit=` | Recent transactions of one account |
| POST | `/api/transactions` | Process a DEPOSIT, WITHDRAWAL or TRANSFER |
| GET | `/api/transactions?limit=` | Recent transactions (default 100, max 500) |
| GET | `/api/reports/top-accounts` | Report: top accounts by volume |
| GET | `/api/reports/failed-by-reason` | Report: failed transactions by reason |
| GET | `/api/reports/daily-by-type` | Report: daily totals by type |
| GET | `/api/reports/accounts-above?n=` | Report: accounts with more than n transactions |
| GET | `/api/reports/customer-history?customerId=` | Report: full history of a customer |
| POST | `/api/benchmark?threads=&count=&quiet=` | Performance test (testing only) |
| POST | `/api/test/reset-concurrency` | Resets data for the concurrency tests (testing only) |

Transaction results map to HTTP codes: SUCCESS 200, REJECTED 400, duplicate transaction ID 409, FAILED 422.

## Design decisions
- **Row-level locks on balances:** Before changing an account's balance, the system locks that account's row (for example with `SELECT ... FOR UPDATE`). Any other thread that wants the same account has to wait until the first transaction commits, so two updates can never overwrite each other.
- **Consistent lock ordering for transfers:** A transfer touches two accounts, and if two transfers lock them in opposite orders they can deadlock. To avoid this, the system always locks the account with the lower ID first, so every transfer takes locks in the same order and no waiting cycle can form.
- **Idempotency with a UNIQUE transaction ID:** Every request carries a transaction ID, and that column has a UNIQUE constraint in the database. If a client retries the same request, the second insert fails on the constraint and the system returns the original result, so the money moves only once.
- **Atomic transactions:** The debit, the credit and the transaction record are all written in one database transaction. If any step fails, everything rolls back, so money is never taken from one account without arriving in the other.
- **Failures logged in a separate transaction:** When a transaction fails (for example from insufficient funds), the main transaction is rolled back. The failure is written in its own separate transaction so the rollback doesn't erase it, which keeps a reliable audit trail of every attempt.

## Database and reports
- Tables: `customer`, `account`, `bank_transaction`, `transaction_audit`, `failed_transaction`.
- The five SQL reports are in `sql\reports.sql`.
- Query plans and the index experiment: `docs\explain-notes.md` (raw output in `docs\explain-*.txt`).

## Performance results
50,000 transactions per run on 200 seeded accounts (mix: 50% transfers, 30% deposits, 20% withdrawals, random accounts), per-transaction logging off (`quiet=true`), connection pool of 20, run on a single laptop with MySQL on the same machine. One run per row; no transaction failed in any run.

| Threads | Time (s) | Throughput (tps) | Speed-up vs 1 thread |
|---|---|---|---|
| 1 | 256.7 | 194.7 | 1.0x |
| 5 | 67.3 | 743.4 | 3.8x |
| 10 | 42.3 | 1183.0 | 6.1x |
| 20 | 44.2 | 1130.4 | 5.8x |

Throughput grew up to about 10 threads and then stayed flat. The connection pool (20) was not the limit. The exact cause was not verified. Raw results: `docs\benchmark-results.txt`.

To repeat the benchmark, load the 200 benchmark accounts first, then call the endpoint:
```
mysql -u root -p banktx < sql\seed-explain-data.sql
curl -X POST "http://localhost:8080/api/benchmark?threads=10&count=50000"
```
`seed-explain-data.sql` also adds 100,000 sample transactions used for the EXPLAIN analysis. Run `schema.sql` and `seed.sql` again to return to clean demo data.

## Testing-only endpoints
`/api/benchmark` and `/api/test/reset-concurrency` change or fill data on purpose. They exist for testing and should not be exposed in a real deployment.

## Diagrams

ER diagram and architecture diagram: [docs/diagrams.md](docs/diagrams.md)
Design note: [docs/design-note.md](docs/design-note.md)


\## Progress log

\- Day 1: Spring Boot project, MySQL schema, seed data, CORS config

\- Day 2: models, custom exceptions, JDBC repositories, GET /api/accounts

\- Day 3: transaction service (deposit/withdraw/transfer), POST /api/transactions
      
\- Frontend: single-page UI (frontend/index.html) wired to the REST API

\- Day 4: SELECT ... FOR UPDATE row locking, ordered locking for transfers, concurrency reset endpoint

\- Day 5: JUnit concurrency tests (competing withdrawals, duplicate ID, opposite transfers)

\- Day 6: structured logging with transaction id, global exception handler, audit rows

\- Day 7: account create/status/history endpoints, validation unit tests

\- Day 8 (part 1): five SQL reports and report endpoints
         \ (part 2): seeded 100k rows, tested 3 indexes with EXPLAIN ANALYZE (no gain, dropped)

\- Day 9: benchmark endpoint, 50,000 transactions at 1/5/10/20 threads (peak about 1180 tps at 10 threads)