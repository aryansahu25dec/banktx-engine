# Design Note

## 1. Problem and goals
The system processes deposits, withdrawals and transfers between accounts while many requests run at the same time. Here, "correct" means three things hold no matter how many threads are running:
- **No lost updates:** if two transactions change the same balance, both changes are applied and neither overwrites the other.
- **No double-applied transactions:** a request that is retried or sent twice moves money only once.
- **No negative balances:** a withdrawal or transfer that would take an account below zero is rejected, and nothing is changed.

## 2. Concurrency control
Before reading a balance it is going to change, the service locks that account's row with `SELECT ... FOR UPDATE` inside a database transaction. Any other transaction that wants the same row waits until the first one commits or rolls back, so the read, the check and the write happen as one step that nothing can interrupt.

I chose this pessimistic locking over optimistic locking (a version column, with a retry if the version changed) for three reasons. Money operations on the same account are expected to collide often under load, and with optimistic locking every collision becomes a failed attempt and a retry. Retries need extra code and can starve a request that keeps losing. And the balance check (no negative balance) has to happen against a value that can't change underneath it, which a row lock gives directly. The cost is lower throughput on very busy accounts (see section 8).

## 3. Deadlock avoidance
A transfer locks two accounts. Suppose transfer A→B locks A first and then waits for B, while at the same moment transfer B→A has locked B and waits for A. Each is holding what the other needs, so neither can continue: that is a deadlock. MySQL would detect it and kill one transaction, but that means failed requests and wasted work.

To prevent this, every transfer locks the account with the lower ID first and the higher ID second, whichever direction the money is going. Both transfers above would then try to lock A first, so one gets it and the other waits at the very first step while holding nothing. A cycle of waiting can't form, so this kind of deadlock can't happen.

## 4. Idempotency
Every request carries a client-supplied transaction ID. Two mechanisms make sure the same ID is applied only once:
- **An explicit check:** before doing any work, the service looks up the ID. If it was already processed, it returns the original result without touching any balance. This handles the common case (a client retrying after a timeout) quickly and with a clear response.
- **A UNIQUE key on the transaction ID column:** the check alone has a race. Two copies of the same request arriving at the same moment can both pass the check before either one has saved its record. The UNIQUE constraint is the final guarantee: the second insert fails, its database transaction rolls back (including any balance change), and the request is treated as a duplicate.

The check gives the normal path and a friendly response. The constraint is the safety net that the database enforces even when the timing is unlucky.

## 5. Failure handling and audit trail
When a transaction is rejected (for example, insufficient funds or an unknown account) or fails partway, the main database transaction is rolled back so that no balance changes. The service then writes a record of the attempt: transaction ID, type, accounts, amount, status (such as `REJECTED` or `FAILED`) and the reason.

That record is written in a **separate transaction**. If it were part of the main transaction, the rollback would erase it along with the balance changes, and the failure would leave no trace. Keeping it separate means every failed attempt still shows up in the audit trail.

Some early rejections are **not** audited: requests with a blank transaction ID or an unsupported transaction type are refused during input validation, before any database work starts. A request with no valid ID can't be recorded or deduplicated reliably, and audit rows for malformed input would mostly add noise. These requests get an error response and a log line, but no audit row.

## 6. Logging
Every log line produced while a request is being handled includes its `txnId` (put into the logging context when the request starts and cleared when it ends). With many threads running, log lines from different transactions are mixed together. Filtering by one `txnId` pulls out the complete story of a single transaction: when it arrived, which locks it waited for, whether it was a duplicate, and how it ended. That makes it possible to debug one problem request without reading through everything else.

## 7. Performance findings
I ran the same workload of about 50,000 transactions with 1, 5, 10 and 20 concurrent threads (full results in the [README table](README.md#performance)).

| Threads | Time (s) | Throughput (tps) | Speed-up vs 1 thread |
|---|---|---|---|
| 1 | 256.7 | 194.7 | 1.0x |
| 5 | 67.3 | 743.4 | 3.8x |
| 10 | 42.3 | 1183.0 | 6.1x |
| 20 | 44.2 | 1130.4 | 5.8x |

Throughput grew strongly from 1 to 10 threads, from about 195 to about 1,183 transactions per second. The gains were less than linear, though: 5 threads gave a 3.8x speed-up instead of 5x, and 10 threads gave 6.1x instead of 10x. Going from 10 to 20 threads gave no gain at all, and throughput dipped slightly (1,183 → 1,130 tps). In every run, final balances matched the expected totals and no transaction was applied twice.

**What this shows:** the locking scheme stays correct under concurrency, and on this setup the best throughput is reached at around 10 threads. Adding more threads after that only adds waiting.

**What it does not show:** *why* throughput stops growing. It isn't the connection pool: the maximum pool size was 20, so even at 20 threads no thread had to wait for a connection. More likely causes are row-lock contention (more threads means more transactions waiting on the same hot accounts), MySQL's own limits on concurrent work (disk writes on commit, internal locks), or the laptop running out of CPU cores, since the app, the load generator and MySQL all shared one machine. I didn't profile the runs, so I can't say which of these is the bottleneck. Each configuration was also run only once, so the small drop at 20 threads may be partly noise. All numbers are from a single laptop and may not match a real server.

## 8. Trade-offs and limitations
- **Row locks cost throughput on busy accounts:** all transactions on one popular account are processed one at a time.
- **No authentication or authorisation:** any caller can move money between any accounts. This is out of scope for the project, but it would be required for real use.
- **Single MySQL server:** no replication or failover, so the database is a single point of failure, and the locking scheme relies on everything sharing one database.
- **Test-only endpoints:** some endpoints (for example, resetting data or seeding accounts) exist only for testing and must be disabled or removed in any real deployment.
- **Measured on one laptop:** performance results are indicative only, as noted in section 7.

## 9. What I would do next
1. **Find the plateau's cause:** the connection pool (max 20) is already ruled out. Next I would repeat the 10- and 20-thread runs while watching CPU usage and MySQL lock wait times, and run a version spread across many accounts so lock contention is low. If throughput still flattens with low contention, the limit is the machine or the database, not the locking.
2. **Add authentication and remove test endpoints:** secure the API (for example with JWT or OAuth2) and put test-only endpoints behind a profile that is off in production.
3. **Test on a more realistic setup:** run the database on its own server and test with many accounts as well as a few "hot" ones, to see how contention changes the results.