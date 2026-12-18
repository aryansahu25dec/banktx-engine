package com.banktx.banktx.service;

import ch.qos.logback.classic.Level;
import com.banktx.banktx.dto.BenchmarkResult;
import com.banktx.banktx.dto.TransactionRequest;
import com.banktx.banktx.dto.TransactionResult;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class BenchmarkService {

    private static final Logger log = LoggerFactory.getLogger(BenchmarkService.class);
    private static final int ACCOUNTS = 200; // SA0001 .. SA0200 from seed-explain-data.sql
    private static final BigDecimal START_BALANCE = new BigDecimal("1000000.00");

    private final TransactionService transactionService;
    private final JdbcTemplate jdbc;
    private final DataSource dataSource;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public BenchmarkService(TransactionService transactionService, JdbcTemplate jdbc, DataSource dataSource) {
        this.transactionService = transactionService;
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    public BenchmarkResult run(int threads, int count, boolean quiet) throws InterruptedException {
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("A benchmark is already running");
        }
        ch.qos.logback.classic.Logger appLogger = null;
        Level oldLevel = null;
        try {
            prepareAccounts();
            // quiet = true: skip per-transaction log lines so file/console writing does not distort the timing
            if (quiet && LoggerFactory.getLogger("com.banktx") instanceof ch.qos.logback.classic.Logger l) {
                appLogger = l;
                oldLevel = l.getLevel();
                l.setLevel(Level.WARN);
            }
            return execute(threads, count);
        } finally {
            if (appLogger != null) {
                appLogger.setLevel(oldLevel);
            }
            running.set(false);
        }
    }

    private BenchmarkResult execute(int threads, int count) throws InterruptedException {
        String runId = Long.toString(System.currentTimeMillis(), 36);
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger bad = new AtomicInteger();
        AtomicReference<String> firstFailure = new AtomicReference<>();

        List<Callable<Void>> tasks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            final int n = i;
            tasks.add(() -> {
                runOne(runId, n, ok, bad, firstFailure);
                return null;
            });
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        long start = System.nanoTime();
        pool.invokeAll(tasks); // returns when every task has finished
        long elapsedMs = Math.max(1, (System.nanoTime() - start) / 1_000_000);
        pool.shutdown();

        double tps = Math.round(count / (elapsedMs / 1000.0) * 10) / 10.0;
        log.info("benchmark finished threads={} count={} timeMs={} ok={} failed={} tps={}",
                threads, count, elapsedMs, ok.get(), bad.get(), tps);
        return new BenchmarkResult(threads, count, elapsedMs, ok.get(), bad.get(), tps,
                hint(threads, bad.get()), firstFailure.get());
    }

    private void runOne(String runId, int n, AtomicInteger ok, AtomicInteger bad,
                        AtomicReference<String> firstFailure) {
        try {
            TransactionResult r = transactionService.process(buildRequest(runId, n));
            if ("SUCCESS".equals(String.valueOf(r.status()))) {
                ok.incrementAndGet();
            } else {
                bad.incrementAndGet();
                firstFailure.compareAndSet(null, r.status() + ": " + r.reason());
            }
        } catch (Exception e) {
            bad.incrementAndGet();
            firstFailure.compareAndSet(null, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    // 50% transfers, 30% deposits, 20% withdrawals, on random accounts so threads collide on the same rows
    private TransactionRequest buildRequest(String runId, int n) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        String id = "BM" + runId + "-" + n;
        BigDecimal amount = BigDecimal.valueOf(rnd.nextInt(100, 50000), 2); // 1.00 .. 499.99
        int a = rnd.nextInt(1, ACCOUNTS + 1);
        int roll = rnd.nextInt(10);
        if (roll < 5) {
            int b = rnd.nextInt(1, ACCOUNTS); // pick a different account than a
            if (b >= a) {
                b++;
            }
            return new TransactionRequest(id, "TRANSFER", account(a), account(b), amount);
        } else if (roll < 8) {
            return new TransactionRequest(id, "DEPOSIT", null, account(a), amount);
        }
        return new TransactionRequest(id, "WITHDRAWAL", account(a), null, amount);
    }

    private String account(int n) {
        return String.format("SA%04d", n);
    }

    private void prepareAccounts() {
        Integer found = jdbc.queryForObject(
                "SELECT COUNT(*) FROM account WHERE account_id LIKE 'SA%'", Integer.class);
        if (found == null || found < ACCOUNTS) {
            throw new IllegalStateException("Expected " + ACCOUNTS
                    + " seeded accounts (SA0001-SA0200) but found " + found
                    + ". Run sql/seed-explain-data.sql first.");
        }
        jdbc.update("UPDATE account SET balance = ?, status = 'ACTIVE' WHERE account_id LIKE 'SA%'",
                START_BALANCE);
    }

    // A hint only. The real conclusion must come from the numbers.
    private String hint(int threads, int failed) {
        int pool = dataSource instanceof HikariDataSource h ? h.getMaximumPoolSize() : -1;
        if (pool > 0 && threads > pool) {
            return "Threads (" + threads + ") exceed the DB connection pool (" + pool
                    + "): extra threads wait for a free connection";
        }
        if (failed > 0) {
            return "Some transactions failed: see firstFailure and logs/banktx.log";
        }
        return "Pool limit not hit; limit is probably database row locks and commit (disk) time";
    }
}