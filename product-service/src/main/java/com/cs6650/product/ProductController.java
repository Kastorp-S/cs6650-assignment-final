package com.cs6650.product;

import com.cs6650.common.client.KvDbClient;
import com.cs6650.common.util.DelayUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Product catalog service backed by the distributed KV database.
 *
 * Products are stored with key "product:{id}" and value as a JSON string.
 * The ShoppingCart service calls GET /product/{id} to retrieve the product
 * weight during the "add to cart" use case.
 */
@RestController
public class ProductController {

    private static final Logger logger = LoggerFactory.getLogger(ProductController.class);
    private static final String KEY_PREFIX = "product:";

    private final KvDbClient kvDbClient;
    private final AtomicLong productIdCounter = new AtomicLong(1);

    @Value("${delay.use-log-normal:true}")
    private boolean useLogNormal;

    public ProductController(@Value("${kvdb.base-url}") String kvDbBaseUrl) {
        this.kvDbClient = new KvDbClient(kvDbBaseUrl);
    }

    /**
     * Create a new product and persist it in the KV database.
     * Used by the product initialization script (1000 random products).
     */
    @PostMapping("/product")
    public ResponseEntity<?> createProduct(@RequestBody Product product) {
        DelayUtil.simulateBusinessLogic(useLogNormal);

        // Assign an ID if the caller didn't provide one
        if (product.getProductId() == null || product.getProductId() <= 0) {
            product.setProductId(productIdCounter.getAndIncrement());
        } else {
            // Advance the counter past any explicitly provided ID
            productIdCounter.updateAndGet(current ->
                    Math.max(current, product.getProductId() + 1));
        }

        if (product.getWeight() == null || product.getWeight() < 1000 || product.getWeight() > 10000) {
            return ResponseEntity.badRequest().body(Map.of("error", "Weight must be between 1000 and 10000 grams"));
        }

        String key = KEY_PREFIX + product.getProductId();
        var putResponse = kvDbClient.put(key, product);
        if (putResponse == null) {
            logger.error("Failed to store product {} in KV database", product.getProductId());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("error", "Database unavailable"));
        }

        logger.info("Created product: id={}, weight={}", product.getProductId(), product.getWeight());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("product_id", product.getProductId()));
    }

    /**
     * Retrieve a product by ID from the KV database.
     * Called by ShoppingCart to get the product weight during add-to-cart.
     */
    @GetMapping("/product/{productId}")
    public ResponseEntity<?> getProduct(@PathVariable Long productId) {
        DelayUtil.simulateBusinessLogic(useLogNormal);

        if (productId == null || productId <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid product ID"));
        }

        String key = KEY_PREFIX + productId;
        Product product = kvDbClient.get(key, Product.class);
        if (product == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Product not found", "product_id", productId));
        }

        return ResponseEntity.ok(product);
    }

    @GetMapping({"/health", "/product/health"})
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("Product Service is running");
    }
}
