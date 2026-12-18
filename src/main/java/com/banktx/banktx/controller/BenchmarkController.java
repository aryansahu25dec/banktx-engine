package com.banktx.banktx.controller;

import com.banktx.banktx.service.BenchmarkService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/benchmark")
public class BenchmarkController {

    private final BenchmarkService benchmarkService;

    public BenchmarkController(BenchmarkService benchmarkService) {
        this.benchmarkService = benchmarkService;
    }

    @PostMapping
    public ResponseEntity<?> run(@RequestParam int threads,
                                 @RequestParam int count,
                                 @RequestParam(defaultValue = "true") boolean quiet)
            throws InterruptedException {
        if (threads < 1 || threads > 50 || count < 1 || count > 200000) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "threads must be 1-50 and count must be 1-200000"));
        }
        try {
            return ResponseEntity.ok(benchmarkService.run(threads, count, quiet));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of("error", e.getMessage()));
        }
    }
}