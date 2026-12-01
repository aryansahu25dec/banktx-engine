package com.banktx.banktx.controller;

import com.banktx.banktx.repository.AccountRepository;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/test")
public class TestController {

    private final AccountRepository accounts;

    public TestController(AccountRepository accounts) { this.accounts = accounts; }

    /** Test-only: puts ACC3009 back to Rs 10,000.00 and ACTIVE before each concurrency round. */
    @PostMapping("/reset-concurrency")
    public Map<String, Object> resetConcurrency() {
        accounts.resetForTest("ACC3009", new BigDecimal("10000.00"));
        return Map.<String, Object>of("accountId", "ACC3009",
                "balance", new BigDecimal("10000.00"), "status", "ACTIVE");
    }
}
