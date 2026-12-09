package com.banktx.banktx.controller;

import com.banktx.banktx.exception.InvalidTransactionException;
import com.banktx.banktx.model.BankTransaction;
import com.banktx.banktx.repository.ReportRepository;
import com.banktx.banktx.repository.ReportRepository.AccountCount;
import com.banktx.banktx.repository.ReportRepository.DailyTotal;
import com.banktx.banktx.repository.ReportRepository.FailureGroup;
import com.banktx.banktx.repository.ReportRepository.TopAccount;
import com.banktx.banktx.repository.TransactionRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private static final int CUSTOMER_HISTORY_LIMIT = 1000;

    private final ReportRepository reports;
    private final TransactionRepository transactions;

    public ReportController(ReportRepository reports, TransactionRepository transactions) {
        this.reports = reports;
        this.transactions = transactions;
    }

    @GetMapping("/top-accounts")
    public List<TopAccount> topAccounts() { return reports.topAccounts(); }

    @GetMapping("/failed-by-reason")
    public List<FailureGroup> failedByReason() { return reports.failedByReason(); }

    @GetMapping("/daily-by-type")
    public List<DailyTotal> dailyByType() { return reports.dailyByType(); }

    @GetMapping("/accounts-above")
    public List<AccountCount> accountsAbove(@RequestParam(name = "n", defaultValue = "0") int n) {
        if (n < 0) {
            throw new InvalidTransactionException("n must be zero or more");
        }
        return reports.accountsAbove(n);
    }

    @GetMapping("/customer-history")
    public List<BankTransaction> customerHistory(
            @RequestParam(name = "customerId", defaultValue = "") String customerId) {
        if (customerId.isBlank()) {
            throw new InvalidTransactionException("customerId is required");
        }
        return transactions.findByCustomer(customerId.trim(), CUSTOMER_HISTORY_LIMIT);
    }
}