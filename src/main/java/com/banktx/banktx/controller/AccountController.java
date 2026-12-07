package com.banktx.banktx.controller;

import com.banktx.banktx.dto.CreateAccountRequest;
import com.banktx.banktx.dto.StatusRequest;
import com.banktx.banktx.exception.AccountNotFoundException;
import com.banktx.banktx.model.Account;
import com.banktx.banktx.model.BankTransaction;
import com.banktx.banktx.repository.AccountRepository;
import com.banktx.banktx.repository.TransactionRepository;
import com.banktx.banktx.service.AccountService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final AccountService service;

    public AccountController(AccountRepository accounts, TransactionRepository transactions,
                             AccountService service) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.service = service;
    }

    @GetMapping
    public List<Account> all() { return accounts.findAll(); }

    @PostMapping
    public ResponseEntity<Account> create(@RequestBody CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PutMapping("/{id}/status")
    public Account setStatus(@PathVariable("id") String id, @RequestBody StatusRequest request) {
        return service.setStatus(id, request.status());
    }

    @GetMapping("/{id}/transactions")
    public List<BankTransaction> history(@PathVariable("id") String id,
                                         @RequestParam(name = "limit", defaultValue = "50") int limit) {
        accounts.findById(id).orElseThrow(
                () -> new AccountNotFoundException("Account " + id + " not found"));
        return transactions.findByAccount(id, Math.min(Math.max(limit, 1), 500));
    }
}