package com.cs6650.shoppingcart;

import com.cs6650.common.client.KvDbClient;
import com.cs6650.common.util.DelayUtil;
import com.cs6650.shoppingcart.client.ProductServiceClient;
import com.cs6650.shoppingcart.client.WarehouseServiceClient;
import com.cs6650.shoppingcart.model.CartItem;
import com.cs6650.shoppingcart.model.ShoppingCart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Implements "Customer Adds Item to Shopping Cart" use case.
 *
 * Steps (from assignment spec):
 *   1. Customer selects a product and quantity.
 *   2. System retrieves product weight from Product Service.
 *   3. System checks Warehouse has sufficient quantity (does not decrement).
 *   4. System adds the item to the active shopping cart (stored in KV DB).
 *
 * Errors:
 *   - No active cart → create one.
 *   - Insufficient warehouse stock → 409 Conflict.
 *   - Invalid product or quantity → 400 Bad Request.
 */
@RestController
@RequestMapping("/shopping-cart")
public class ShoppingCartController {

    private static final Logger logger = LoggerFactory.getLogger(ShoppingCartController.class);
    private static final String CART_KEY_PREFIX = "cart:";

    private final KvDbClient kvDbClient;
    private final ProductServiceClient productClient;
    private final WarehouseServiceClient warehouseClient;

    @Value("${delay.use-log-normal:true}")
    private boolean useLogNormal;

    public ShoppingCartController(
            @Value("${kvdb.base-url}") String kvDbBaseUrl,
            @Value("${product-service.base-url}") String productBaseUrl,
            @Value("${warehouse-service.base-url}") String warehouseBaseUrl) {
        this.kvDbClient = new KvDbClient(kvDbBaseUrl);
        this.productClient = new ProductServiceClient(productBaseUrl);
        this.warehouseClient = new WarehouseServiceClient(warehouseBaseUrl);
    }

    public record AddItemRequest(Long productId, Integer quantity) {}

    @PostMapping("/{customerId}/items")
    public ResponseEntity<?> addItem(
            @PathVariable Long customerId,
            @RequestBody AddItemRequest request) {

        DelayUtil.simulateBusinessLogic(useLogNormal);

        // Input validation
        if (request.productId() == null || request.productId() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid product ID"));
        }
        if (request.quantity() == null || request.quantity() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "Quantity must be positive"));
        }

        // Step 1: Retrieve product weight from Product Service
        Integer weight = productClient.getProductWeight(request.productId());
        if (weight == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Product not found", "product_id", request.productId()));
        }

        // Step 2: Check warehouse has sufficient inventory (soft check, no decrement)
        int available = warehouseClient.checkInventory(request.productId());
        if (available < request.quantity()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of(
                            "error", "Insufficient inventory",
                            "product_id", request.productId(),
                            "requested", request.quantity(),
                            "available", available));
        }

        // Step 3: Load or create the shopping cart from KV DB
        String cartKey = CART_KEY_PREFIX + customerId;
        ShoppingCart cart = kvDbClient.get(cartKey, ShoppingCart.class);
        if (cart == null) {
            cart = new ShoppingCart(customerId);
            logger.info("Created new cart for customer={}", customerId);
        }

        // Step 4: Add item with calculated weight
        CartItem item = new CartItem(request.productId(), request.quantity(), weight);
        cart.addItem(item);

        // Step 5: Persist updated cart to KV DB
        var putResult = kvDbClient.put(cartKey, cart);
        if (putResult == null) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("error", "Failed to save cart to database"));
        }

        logger.info("Added item to cart: customer={}, product={}, qty={}, weight={}g",
                customerId, request.productId(), request.quantity(), item.getTotalWeight());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of(
                        "customer_id", customerId,
                        "product_id", request.productId(),
                        "quantity", request.quantity(),
                        "item_weight", item.getTotalWeight(),
                        "cart_size", cart.getItems().size()));
    }

    @GetMapping("/{customerId}")
    public ResponseEntity<?> getCart(@PathVariable Long customerId) {
        String cartKey = CART_KEY_PREFIX + customerId;
        ShoppingCart cart = kvDbClient.get(cartKey, ShoppingCart.class);
        if (cart == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "No cart found", "customer_id", customerId));
        }
        return ResponseEntity.ok(cart);
    }
}
