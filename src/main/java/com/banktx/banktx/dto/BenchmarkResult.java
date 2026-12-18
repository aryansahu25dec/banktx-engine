package com.banktx.banktx.dto;

public record BenchmarkResult(
        int threads,
        int count,
        long totalTimeMs,
        int successful,
        int failed,
        double tps,
        String bottleneck,
        String firstFailure) {}
        