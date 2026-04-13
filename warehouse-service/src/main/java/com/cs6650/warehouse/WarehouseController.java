package com.cs6650.warehouse;

import com.cs6650.common.util.DelayUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Synchronous HTTP endpoints for the Warehouse service.
 *
 * Assignment 5 requires three communication patterns for the Warehouse:
 *   1. GET  /warehouse/inventory/{productId}  — check stock (used during add-to-cart)
 *   2. POST /warehouse/reserve                — reserve stock during checkout (can fail)
 *   3. POST /warehouse/release                — release reserved stock on checkout rollback
 *
 * The third pattern (async ship via RabbitMQ) is handled by {@link WarehouseListener}.
 */
@RestController
@RequestMapping("/warehouse")
public class WarehouseController {

    private final InventoryManager inventoryManager;

    @Value("${delay.use-log-normal:true}")
    private boolean useLogNormal;

    public WarehouseController(InventoryManager inventoryManager) {
        this.inventoryManager = inventoryManager;
    }

    // =========================================================================
    // Request/response DTOs
    // =========================================================================

    public record ReserveRequest(List<ReserveItem> items) {
        public record ReserveItem(Long productId, Integer quantity) {}
    }

    public record ReleaseRequest(List<ReleaseItem> items) {
        public record ReleaseItem(Long productId, Integer quantity) {}
    }

    // =========================================================================
    // Endpoints
    // =========================================================================

    /**
     * Check available inventory for a single product.
     * Used by ShoppingCart during "add to cart" to verify stock before adding.
     * This is a soft check — stock may change before checkout.
     */
    @GetMapping("/inventory/{productId}")
    public ResponseEntity<Map<String, Object>> checkInventory(@PathVariable Long productId) {
        DelayUtil.simulateBusinessLogic(useLogNormal);

        if (productId == null || productId <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid product ID"));
        }

        int available = inventoryManager.getAvailableQuantity(productId);
        return ResponseEntity.ok(Map.of(
                "product_id", productId,
                "available_quantity", available));
    }

    /**
     * Reserve inventory for all items in a checkout request.
     * This is an all-or-nothing operation: if any item has insufficient stock,
     * all previously reserved items in this request are rolled back.
     */
    @PostMapping("/reserve")
    public ResponseEntity<Map<String, Object>> reserveInventory(
            @RequestBody ReserveRequest request) {

        DelayUtil.simulateBusinessLogic(useLogNormal);

        if (request.items() == null || request.items().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No items to reserve"));
        }

        // Track what we've reserved so we can rollback on partial failure
        int reservedCount = 0;

        for (ReserveRequest.ReserveItem item : request.items()) {
            boolean success = inventoryManager.reserve(item.productId(), item.quantity());
            if (!success) {
                // Rollback all previously reserved items in this batch
                rollbackReservations(request.items(), reservedCount);
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                        "error", "Insufficient inventory",
                        "product_id", item.productId(),
                        "requested", item.quantity(),
                        "available", inventoryManager.getAvailableQuantity(item.productId())));
            }
            reservedCount++;
        }

        return ResponseEntity.ok(Map.of("status", "reserved", "item_count", reservedCount));
    }

    /**
     * Release previously reserved inventory.
     * Called when a checkout is aborted (e.g., credit card declined).
     */
    @PostMapping("/release")
    public ResponseEntity<Map<String, Object>> releaseInventory(
            @RequestBody ReleaseRequest request) {

        if (request.items() == null || request.items().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No items to release"));
        }

        for (ReleaseRequest.ReleaseItem item : request.items()) {
            inventoryManager.release(item.productId(), item.quantity());
        }

        return ResponseEntity.ok(Map.of("status", "released"));
    }

    @GetMapping({"/health", "/warehouse/health"})
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("Warehouse Service is running");
    }

    // =========================================================================
    // Internal helpers
    // =========================================================================

    /**
     * Rolls back the first {@code count} items from the reserve request.
     * Used when a later item in the batch fails to reserve.
     */
    private void rollbackReservations(List<ReserveRequest.ReserveItem> items, int count) {
        for (int i = 0; i < count; i++) {
            ReserveRequest.ReserveItem item = items.get(i);
            inventoryManager.release(item.productId(), item.quantity());
        }
    }
}
