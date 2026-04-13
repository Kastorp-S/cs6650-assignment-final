package com.cs6650.warehouse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe in-memory inventory tracker.
 *
 * Per assignment requirements:
 * - Each product is initialized to 100 units when first queried.
 * - No persistent database; all state is in memory.
 * - Reserve must atomically check-and-decrement (fails if insufficient stock).
 * - Release adds stock back (compensating action for failed checkout).
 * - Ship decrements stock for the final delivery confirmation.
 */
@Component
public class InventoryManager {

    private static final Logger logger = LoggerFactory.getLogger(InventoryManager.class);
    private static final int INITIAL_STOCK = 100;

    private final ConcurrentHashMap<Long, AtomicInteger> inventory = new ConcurrentHashMap<>();

    /**
     * Returns the current available quantity for a product.
     * Lazily initializes to 100 units on first access.
     */
    public int getAvailableQuantity(long productId) {
        return getOrInitStock(productId).get();
    }

    /**
     * Atomically reserves (decrements) inventory for a product.
     * Uses a CAS loop to prevent the brief negative-stock window that
     * addAndGet-then-rollback would create under high concurrency.
     *
     * @return true if the reservation succeeded, false if insufficient stock
     */
    public boolean reserve(long productId, int quantity) {
        if (quantity <= 0) return false;

        AtomicInteger stock = getOrInitStock(productId);
        while (true) {
            int current = stock.get();
            if (current < quantity) {
                logger.info("Reserve FAILED: product={}, requested={}, available={}",
                        productId, quantity, current);
                return false;
            }
            if (stock.compareAndSet(current, current - quantity)) {
                logger.info("Reserve OK: product={}, reserved={}, remaining={}",
                        productId, quantity, current - quantity);
                return true;
            }
            // CAS failed — another thread modified stock; retry
        }
    }

    /**
     * Releases previously reserved inventory back to available stock.
     * Called when a checkout is rolled back (e.g., credit card declined).
     */
    public void release(long productId, int quantity) {
        if (quantity <= 0) return;

        AtomicInteger stock = getOrInitStock(productId);
        int updated = stock.addAndGet(quantity);
        logger.info("Release: product={}, released={}, now_available={}", productId, quantity, updated);
    }

    /**
     * Decrements inventory when a ship message is processed.
     * This is the final confirmation that items have left the warehouse.
     *
     * Note: In the current A5 flow, stock is already decremented by reserve()
     * during checkout. The ship handler only logs the event. If the design
     * changes to defer decrement until shipping, this method would be used.
     */
    public void ship(long productId, int quantity) {
        logger.info("Ship: product={}, quantity={}", productId, quantity);
    }

    private AtomicInteger getOrInitStock(long productId) {
        return inventory.computeIfAbsent(productId, id -> {
            logger.info("Initializing stock for product={} with {} units", id, INITIAL_STOCK);
            return new AtomicInteger(INITIAL_STOCK);
        });
    }
}
