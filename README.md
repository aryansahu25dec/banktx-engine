\# BankTx Engine

Multi-threaded banking transaction processing system (Java 17, Spring Boot, MySQL).



\## Setup

1\. Run `sql/schema.sql`, then `sql/seed.sql`, in MySQL.

2\. Set the DB password: `set DB\_PASSWORD=<your mysql password>`

3\. Start the backend: `mvnw.cmd spring-boot:run` (port 8080)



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