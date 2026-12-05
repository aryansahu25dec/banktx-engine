package com.banktx.banktx.service;

import com.banktx.banktx.dto.TransactionRequest;
import com.banktx.banktx.dto.TransactionResult;
import com.banktx.banktx.exception.*;
import com.banktx.banktx.model.Account;
import com.banktx.banktx.model.BankTransaction;
import com.banktx.banktx.repository.AccountRepository;
import com.banktx.banktx.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Set;

@Service
public class TransactionService {

    private static final Logger log = LoggerFactory.getLogger(TransactionService.class);
    private static final Set<String> TYPES = Set.of("DEPOSIT", "WITHDRAWAL", "TRANSFER");

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final TransactionTemplate tx;

    public TransactionService(AccountRepository accounts,
                              TransactionRepository transactions,
                              TransactionTemplate tx) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.tx = tx;
    }

    /** Entry point: tags every log line of this request with txn=<id>, then logs the outcome. */
    public TransactionResult process(TransactionRequest req) {
        if (req.transactionId() != null) {
            MDC.put("txnId", req.transactionId());
        }
        long start = System.nanoTime();
        try {
            log.debug("received type={} source={} destination={} amount={}",
                    req.type(), req.sourceAccount(), req.destinationAccount(), req.amount());

            TransactionResult result = doProcess(req, start);

            if ("SUCCESS".equals(result.status())) {
                log.info("finished status=SUCCESS durationMs={}", elapsedMs(start));
            } else {
                log.warn("finished status={} category={} reason={} durationMs={}",
                        result.status(), result.errorCategory(), result.reason(), elapsedMs(start));
            }
            return result;
        } finally {
            MDC.remove("txnId");   // threads are reused, so always clean up
        }
    }

    private TransactionResult doProcess(TransactionRequest req, long start) {
        if (req.transactionId() == null || req.transactionId().isBlank()) {
            return new TransactionResult("REJECTED", "transactionId is required",
                    "InvalidTransactionException");
        }
        if (req.type() == null || !TYPES.contains(req.type())) {
            return new TransactionResult("REJECTED",
                    "Unsupported transaction type: " + req.type(),
                    "InvalidTransactionException");
        }

        try {
            validate(req);
            if (transactions.existsByTransactionId(req.transactionId())) {
                throw new DuplicateTransactionException("duplicate");
            }
            // One DB transaction: row locks, balance change, SUCCESS row and audit row
            // commit together or not at all
            String message = tx.execute(status -> {
                String msg = apply(req);
                transactions.insert(row(req, "SUCCESS", msg, null));
                transactions.insertAudit(req.transactionId(), threadName(), req.type(),
                        "SUCCESS", elapsedMs(start));
                return msg;
            });
            return new TransactionResult("SUCCESS", message, null);

        } catch (DuplicateTransactionException | DuplicateKeyException e) {
            return duplicate(req, start);
        } catch (InvalidTransactionException e) {
            return record(req, "REJECTED", e.getMessage(), "InvalidTransactionException", start);
        } catch (AccountNotFoundException e) {
            return record(req, "FAILED", e.getMessage(), "AccountNotFoundException", start);
        } catch (InsufficientBalanceException e) {
            return record(req, "FAILED", e.getMessage(), "InsufficientBalanceException", start);
        } catch (DataAccessException e) {
            log.error("database error while processing transaction", e);
            return record(req, "FAILED", "Database error: " + e.getClass().getSimpleName(),
                    "DatabaseException", start);
        }
    }

    // ---------- business rules ----------

    private void validate(TransactionRequest r) {
        if (r.amount() == null || r.amount().signum() <= 0) {
            throw new InvalidTransactionException("Amount must be greater than zero");
        }
        if (!r.type().equals("DEPOSIT") && isBlank(r.sourceAccount())) {
            throw new InvalidTransactionException("sourceAccount is required for " + r.type());
        }
        if (!r.type().equals("WITHDRAWAL") && isBlank(r.destinationAccount())) {
            throw new InvalidTransactionException("destinationAccount is required for " + r.type());
        }
    }

    /** Runs inside the DB transaction. Every account is read with a row lock (SELECT ... FOR UPDATE). */
    private String apply(TransactionRequest r) {
        BigDecimal amt = r.amount();

        if (r.type().equals("DEPOSIT")) {
            Account dst = lock(r.destinationAccount());
            requireActive(dst);
            accounts.updateBalance(dst.accountId(), dst.balance().add(amt));
            return "Credited " + amt + " to " + dst.accountId();
        }

        if (r.type().equals("WITHDRAWAL")) {
            Account src = lock(r.sourceAccount());
            requireActive(src);
            requireFunds(src, amt);
            accounts.updateBalance(src.accountId(), src.balance().subtract(amt));
            return "Debited " + amt + " from " + src.accountId();
        }

        // TRANSFER
        if (r.sourceAccount().equals(r.destinationAccount())) {
            throw new InvalidTransactionException("Source and destination accounts cannot be identical");
        }
        // Deterministic lock order: lower account ID first, whatever the direction of the transfer.
        // Two opposite transfers (A to B and B to A) then queue up instead of deadlocking.
        boolean sourceFirst = r.sourceAccount().compareTo(r.destinationAccount()) < 0;
        Account first = lock(sourceFirst ? r.sourceAccount() : r.destinationAccount());
        Account second = lock(sourceFirst ? r.destinationAccount() : r.sourceAccount());
        Account src = sourceFirst ? first : second;
        Account dst = sourceFirst ? second : first;

        requireActive(src);
        requireActive(dst);
        requireFunds(src, amt);
        accounts.updateBalance(src.accountId(), src.balance().subtract(amt));
        accounts.updateBalance(dst.accountId(), dst.balance().add(amt));
        return "Transferred " + amt + " from " + src.accountId() + " to " + dst.accountId();
    }

    private Account lock(String accountId) {
        log.debug("locking account {}", accountId);
        return accounts.findByIdForUpdate(accountId).orElseThrow(
                () -> new AccountNotFoundException("Account " + accountId + " not found"));
    }

    private void requireActive(Account a) {
        if (!"ACTIVE".equals(a.status())) {
            throw new InvalidTransactionException("Account " + a.accountId() + " is " + a.status());
        }
    }

    private void requireFunds(Account a, BigDecimal amt) {
        if (a.balance().compareTo(amt) < 0) {
            throw new InsufficientBalanceException("Insufficient balance on " + a.accountId()
                    + " (available: " + a.balance() + ")");
        }
    }

    // ---------- recording outcomes ----------

    /** Stores a FAILED/REJECTED attempt (transaction row, failure row, audit row) in its own DB transaction. */
    private TransactionResult record(TransactionRequest req, String status,
                                     String reason, String category, long start) {
        try {
            tx.executeWithoutResult(s -> {
                transactions.insert(row(req, status, reason, category));
                transactions.insertFailure(req.transactionId(), category, reason);
                transactions.insertAudit(req.transactionId(), threadName(), req.type(),
                        status, elapsedMs(start));
            });
        } catch (DuplicateKeyException e) {
            return duplicate(req, start);
        }
        return new TransactionResult(status, reason, category);
    }

    /** A repeated ID changes no balance, but the attempt itself is still audited. */
    private TransactionResult duplicate(TransactionRequest req, long start) {
        try {
            tx.executeWithoutResult(s -> transactions.insertAudit(req.transactionId(),
                    threadName(), req.type(), "DUPLICATE", elapsedMs(start)));
        } catch (DataAccessException e) {
            log.warn("could not write audit row for duplicate: {}", e.getClass().getSimpleName());
        }
        return new TransactionResult("REJECTED",
                "Duplicate transactionId (" + req.transactionId() + ") - no balance change applied.",
                "DuplicateTransactionException");
    }

    private BankTransaction row(TransactionRequest r, String status,
                                String reason, String category) {
        BigDecimal amt = r.amount() == null ? BigDecimal.ZERO : r.amount();
        return new BankTransaction(r.transactionId(), r.sourceAccount(), r.destinationAccount(),
                amt, r.type(), status, reason, category, null);
    }

    private String threadName() { return Thread.currentThread().getName(); }

    private int elapsedMs(long start) { return (int) ((System.nanoTime() - start) / 1_000_000); }

    private boolean isBlank(String s) { return s == null || s.isBlank(); }
}