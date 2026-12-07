package com.banktx.banktx.service;

import com.banktx.banktx.dto.CreateAccountRequest;
import com.banktx.banktx.exception.InvalidTransactionException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AccountServiceTest {

    private CreateAccountRequest req(String id, String name, String balance) {
        return new CreateAccountRequest(id, name, balance == null ? null : new BigDecimal(balance));
    }

    @Test
    void cleansUpIdNameAndBalance() {
        CreateAccountRequest n = AccountService.normalize(req(" acc5001 ", "  Asha Rao ", "2500"));
        assertEquals("ACC5001", n.accountId());
        assertEquals("Asha Rao", n.customerName());
        assertEquals(0, n.balance().compareTo(new BigDecimal("2500.00")));
    }

    @Test
    void rejectsIdThatIsTooShort() {
        assertThrows(InvalidTransactionException.class,
                () -> AccountService.normalize(req("A1", "Asha", "100")));
    }

    @Test
    void rejectsIdWithSymbols() {
        assertThrows(InvalidTransactionException.class,
                () -> AccountService.normalize(req("ACC-5001", "Asha", "100")));
    }

    @Test
    void rejectsBlankName() {
        assertThrows(InvalidTransactionException.class,
                () -> AccountService.normalize(req("ACC5001", "   ", "100")));
    }

    @Test
    void rejectsNegativeBalance() {
        assertThrows(InvalidTransactionException.class,
                () -> AccountService.normalize(req("ACC5001", "Asha", "-1")));
    }

    @Test
    void rejectsMissingBalance() {
        assertThrows(InvalidTransactionException.class,
                () -> AccountService.normalize(req("ACC5001", "Asha", null)));
    }

    @Test
    void rejectsMoreThanTwoDecimals() {
        assertThrows(InvalidTransactionException.class,
                () -> AccountService.normalize(req("ACC5001", "Asha", "10.123")));
    }
}