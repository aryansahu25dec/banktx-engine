package com.banktx.banktx.service;

import com.banktx.banktx.dto.TransactionRequest;
import com.banktx.banktx.dto.TransactionResult;
import com.banktx.banktx.repository.AccountRepository;
import com.banktx.banktx.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** Bad requests must be rejected before any money or lock is touched. Fake repositories, no database. */
class TransactionValidationTest {

    private final TransactionService service = new TransactionService(
            mock(AccountRepository.class), mock(TransactionRepository.class),
            mock(TransactionTemplate.class));

    private TransactionResult send(String id, String type, String src, String dst, String amount) {
        return service.process(new TransactionRequest(id, type, src, dst,
                amount == null ? null : new BigDecimal(amount)));
    }

    @Test
    void zeroAmountIsRejected() {
        TransactionResult r = send("T1", "DEPOSIT", null, "ACC1001", "0");
        assertEquals("REJECTED", r.status());
        assertTrue(r.reason().contains("greater than zero"));
    }

    @Test
    void negativeAmountIsRejected() {
        assertEquals("REJECTED", send("T2", "DEPOSIT", null, "ACC1001", "-50").status());
    }

    @Test
    void missingAmountIsRejected() {
        assertEquals("REJECTED", send("T3", "DEPOSIT", null, "ACC1001", null).status());
    }

    @Test
    void withdrawalNeedsSourceAccount() {
        TransactionResult r = send("T4", "WITHDRAWAL", null, null, "100");
        assertEquals("REJECTED", r.status());
        assertTrue(r.reason().contains("sourceAccount"));
    }

    @Test
    void depositNeedsDestinationAccount() {
        TransactionResult r = send("T5", "DEPOSIT", null, null, "100");
        assertEquals("REJECTED", r.status());
        assertTrue(r.reason().contains("destinationAccount"));
    }

    @Test
    void unknownTypeIsRejected() {
        TransactionResult r = send("T6", "REFUND", "ACC1001", null, "100");
        assertEquals("REJECTED", r.status());
        assertTrue(r.reason().contains("Unsupported"));
    }

    @Test
    void blankTransactionIdIsRejected() {
        TransactionResult r = send("  ", "DEPOSIT", null, "ACC1001", "100");
        assertEquals("REJECTED", r.status());
        assertTrue(r.reason().contains("transactionId"));
    }
}