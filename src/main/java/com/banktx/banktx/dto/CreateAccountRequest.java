package com.banktx.banktx.dto;

import java.math.BigDecimal;

public record CreateAccountRequest(String accountId, String customerName, BigDecimal balance) {}