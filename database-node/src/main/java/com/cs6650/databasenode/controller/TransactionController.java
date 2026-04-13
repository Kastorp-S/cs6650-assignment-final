package com.cs6650.databasenode.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/**
 * Simulated ACID transaction endpoints for Assignment 5.
 *
 * These endpoints only print log messages — they do not implement real two-phase
 * commit or any form of isolation. Their purpose is to demonstrate that the
 * checkout flow calls begin/end/abort at the correct points:
 *
 *   begin_transaction
 *       ├─ reserve inventory
 *       ├─ charge credit card
 *       ├─ commit order to DB
 *   end_transaction
 *       └─ queue ship message (outside transaction)
 *
 * On failure at any step, abort_transaction is called instead of end_transaction.
 */
@RestController
@RequestMapping("/db")
public class TransactionController {

    private static final Logger logger = LoggerFactory.getLogger(TransactionController.class);

    @PostMapping("/begin_transaction")
    public ResponseEntity<Map<String, String>> beginTransaction() {
        String transactionId = UUID.randomUUID().toString();
        logger.info("[TXN BEGIN] transaction_id={}", transactionId);
        return ResponseEntity.ok(Map.of("transaction_id", transactionId));
    }

    @PostMapping("/end_transaction")
    public ResponseEntity<Map<String, String>> endTransaction(
            @RequestBody Map<String, String> request) {

        String transactionId = request.getOrDefault("transaction_id", "unknown");
        logger.info("[TXN COMMIT] transaction_id={}", transactionId);
        return ResponseEntity.ok(Map.of(
                "status", "committed",
                "transaction_id", transactionId));
    }

    @PostMapping("/abort_transaction")
    public ResponseEntity<Map<String, String>> abortTransaction(
            @RequestBody Map<String, String> request) {

        String transactionId = request.getOrDefault("transaction_id", "unknown");
        logger.warn("[TXN ROLLBACK] transaction_id={}", transactionId);
        return ResponseEntity.ok(Map.of(
                "status", "aborted",
                "transaction_id", transactionId));
    }
}
