package com.banktx.banktx;

import com.banktx.banktx.dto.TransactionRequest;
import com.banktx.banktx.dto.TransactionResult;
import com.banktx.banktx.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class ConcurrencyTest {

    @Autowired
    TransactionService service;

    @Autowired
    JdbcTemplate jdbc;

    // ---------- helpers ----------

    /** Short unique ID (10 chars) so it fits the transaction_id column. */
    private String newId() {
        return "T" + UUID.randomUUID().toString().replace("-", "").substring(0, 9);
    }

    private TransactionRequest req(String type, String src, String dst, String amount) {
        return new TransactionRequest(newId(), type, src, dst, new BigDecimal(amount));
    }

    private void reset(String accountId, String balance) {
        jdbc.update("UPDATE account SET balance=?, status='ACTIVE' WHERE account_id=?",
                new BigDecimal(balance), accountId);
    }

    private BigDecimal balance(String accountId) {
        return jdbc.queryForObject("SELECT balance FROM account WHERE account_id=?",
                BigDecimal.class, accountId);
    }

    /** Starts all tasks at the same instant and returns their results. */
    private List<TransactionResult> runTogether(List<Callable<TransactionResult>> tasks)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        List<Future<TransactionResult>> futures = new ArrayList<>();

        for (Callable<TransactionResult> task : tasks) {
            futures.add(pool.submit(() -> {
                ready.countDown();   // "I am ready"
                go.await();          // wait for the starting gun
                return task.call();  // all threads fire together
            }));
        }

        ready.await();   // wait until every thread is waiting at the gate
        go.countDown();  // fire

        List<TransactionResult> results = new ArrayList<>();
        for (Future<TransactionResult> f : futures) {
            results.add(f.get(30, TimeUnit.SECONDS)); // timeout = deadlock detector
        }
        pool.shutdown();
        return results;
    }

    // ---------- tests ----------

    // MANDATORY SCENARIO: balance 10,000; withdraw 7,000 and 5,000 at the same time
    @Test
    void twoWithdrawalsOnlyOneSucceeds() throws Exception {
        for (int round = 1; round <= 20; round++) {
            reset("ACC3009", "10000.00");

            List<TransactionResult> results = runTogether(List.of(
                    () -> service.process(req("WITHDRAWAL", "ACC3009", null, "7000")),
                    () -> service.process(req("WITHDRAWAL", "ACC3009", null, "5000"))));

            long successes = results.stream()
                    .filter(r -> "SUCCESS".equals(r.status())).count();
            assertEquals(1, successes, "round " + round + ": exactly one must succeed");

            BigDecimal b = balance("ACC3009");
            assertTrue(b.compareTo(BigDecimal.ZERO) >= 0, "balance went negative: " + b);
            assertTrue(b.compareTo(new BigDecimal("3000")) == 0
                            || b.compareTo(new BigDecimal("5000")) == 0,
                    "unexpected balance: " + b);
        }
    }

    // IDEMPOTENCY: the same transaction ID sent 10 times at once
    @Test
    void sameTransactionIdAppliedOnce() throws Exception {
        reset("ACC2004", "32500.00");
        String id = newId();

        List<Callable<TransactionResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> service.process(new TransactionRequest(
                    id, "DEPOSIT", null, "ACC2004", new BigDecimal("1000"))));
        }
        List<TransactionResult> results = runTogether(tasks);

        long successes = results.stream()
                .filter(r -> "SUCCESS".equals(r.status())).count();
        assertEquals(1, successes, "only one copy may be applied");
        assertEquals(0, balance("ACC2004").compareTo(new BigDecimal("33500.00")),
                "balance should rise by 1000 exactly once");
    }

    // DEADLOCK + CONSERVATION: opposite transfers at the same time
    @Test
    void oppositeTransfersNoDeadlockAndMoneyConserved() throws Exception {
        reset("ACC1001", "50000.00");
        reset("ACC2004", "32500.00");
        BigDecimal before = balance("ACC1001").add(balance("ACC2004"));

        List<Callable<TransactionResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> service.process(req("TRANSFER", "ACC1001", "ACC2004", "100")));
            tasks.add(() -> service.process(req("TRANSFER", "ACC2004", "ACC1001", "100")));
        }
        runTogether(tasks); // would time out here if a deadlock happened

        BigDecimal after = balance("ACC1001").add(balance("ACC2004"));
        assertEquals(0, before.compareTo(after), "money was created or destroyed");
    }
}