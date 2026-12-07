package com.banktx.banktx.service;

import com.banktx.banktx.dto.CreateAccountRequest;
import com.banktx.banktx.exception.AccountNotFoundException;
import com.banktx.banktx.exception.DuplicateAccountException;
import com.banktx.banktx.exception.InvalidTransactionException;
import com.banktx.banktx.model.Account;
import com.banktx.banktx.repository.AccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);
    private static final Pattern ACCOUNT_ID = Pattern.compile("^[A-Z0-9]{3,20}$");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "INACTIVE");

    private final AccountRepository accounts;
    private final TransactionTemplate tx;

    public AccountService(AccountRepository accounts, TransactionTemplate tx) {
        this.accounts = accounts;
        this.tx = tx;
    }

    /** Checks and cleans the input. Pure logic, so it can be unit tested without a database. */
    static CreateAccountRequest normalize(CreateAccountRequest r) {
        String id = r.accountId() == null ? "" : r.accountId().trim().toUpperCase();
        String name = r.customerName() == null ? "" : r.customerName().trim();
        BigDecimal balance = r.balance();

        if (!ACCOUNT_ID.matcher(id).matches()) {
            throw new InvalidTransactionException(
                    "Account ID must be 3 to 20 letters or digits, for example ACC5001");
        }
        if (name.isEmpty() || name.length() > 100) {
            throw new InvalidTransactionException("Customer name is required (maximum 100 characters)");
        }
        if (balance == null || balance.signum() < 0) {
            throw new InvalidTransactionException("Opening balance must be zero or more");
        }
        if (balance.stripTrailingZeros().scale() > 2) {
            throw new InvalidTransactionException("Opening balance can have at most 2 decimal places");
        }
        return new CreateAccountRequest(id, name, balance.setScale(2));
    }

    public Account create(CreateAccountRequest request) {
        CreateAccountRequest r = normalize(request);
        if (accounts.findById(r.accountId()).isPresent()) {
            throw new DuplicateAccountException("Account " + r.accountId() + " already exists");
        }
        try {
            // customer row and account row are saved together or not at all
            tx.executeWithoutResult(s -> {
                String customerId = accounts.nextCustomerId();
                accounts.insertCustomer(customerId, r.customerName());
                accounts.insertAccount(r.accountId(), customerId, r.balance());
            });
        } catch (DuplicateKeyException e) {
            throw new DuplicateAccountException("Account " + r.accountId() + " already exists");
        }
        log.info("account created accountId={} openingBalance={}", r.accountId(), r.balance());
        return accounts.findById(r.accountId()).orElseThrow();
    }

    public Account setStatus(String accountId, String status) {
        String next = status == null ? "" : status.trim().toUpperCase();
        if (!STATUSES.contains(next)) {
            throw new InvalidTransactionException("Status must be ACTIVE or INACTIVE");
        }
        accounts.findById(accountId).orElseThrow(
                () -> new AccountNotFoundException("Account " + accountId + " not found"));
        accounts.updateStatus(accountId, next);
        log.info("account status changed accountId={} status={}", accountId, next);
        return accounts.findById(accountId).orElseThrow();
    }
}