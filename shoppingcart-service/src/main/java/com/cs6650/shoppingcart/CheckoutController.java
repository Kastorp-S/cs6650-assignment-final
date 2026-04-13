package com.cs6650.shoppingcart;

import com.cs6650.common.client.KvDbClient;
import com.cs6650.common.util.DelayUtil;
import com.cs6650.shoppingcart.client.WarehouseServiceClient;
import com.cs6650.shoppingcart.model.CartItem;
import com.cs6650.shoppingcart.model.ShipMessage;
import com.cs6650.shoppingcart.model.ShoppingCart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Implements "Customer Checks-Out Shopping Cart" use case.
 *
 * Transaction boundary (from assignment spec):
 *
 *   begin_transaction
 *       ├─ Reserve inventory         ── FAIL ──► abort_transaction ──► "Out of Stock"
 *       │       │ SUCCESS
 *       ├─ Charge credit card        ── DECLINE ─► abort_transaction + release ──► "Payment Declined"
 *       │       │ SUCCESS
 *       ├─ Commit order to DB
 *   end_transaction
 *       │
 *       └─ Queue ship message (async, outside transaction)
 */
@RestController
@RequestMapping("/shopping-cart")
public class CheckoutController {

    private static final Logger logger = LoggerFactory.getLogger(CheckoutController.class);
    private static final String CART_KEY_PREFIX = "cart:";
    private static final String ORDER_KEY_PREFIX = "order:";

    private final KvDbClient kvDbClient;
    private final WarehouseServiceClient warehouseClient;
    private final RestTemplate restTemplate = new RestTemplate();
    private final RabbitTemplate rabbitTemplate;
    private final String ccaBaseUrl;
    private final String queueName;

    @Value("${delay.use-log-normal:true}")
    private boolean useLogNormal;

    public CheckoutController(
            @Value("${kvdb.base-url}") String kvDbBaseUrl,
            @Value("${warehouse-service.base-url}") String warehouseBaseUrl,
            @Value("${cca-service.base-url}") String ccaBaseUrl,
            @Value("${ship.queue}") String queueName,
            RabbitTemplate rabbitTemplate) {
        this.kvDbClient = new KvDbClient(kvDbBaseUrl);
        this.warehouseClient = new WarehouseServiceClient(warehouseBaseUrl);
        this.ccaBaseUrl = ccaBaseUrl;
        this.queueName = queueName;
        this.rabbitTemplate = rabbitTemplate;
    }

    public record CheckoutRequest(String creditCardNumber) {}

    @PostMapping("/{customerId}/checkout")
    public ResponseEntity<?> checkout(
            @PathVariable Long customerId,
            @RequestBody CheckoutRequest request) {

        DelayUtil.simulateBusinessLogic(useLogNormal);

        // ── Load the cart ────────────────────────────────────────────────
        String cartKey = CART_KEY_PREFIX + customerId;
        ShoppingCart cart = kvDbClient.get(cartKey, ShoppingCart.class);
        if (cart == null || cart.getItems().isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Cart is empty or does not exist"));
        }

        // ── BEGIN TRANSACTION ────────────────────────────────────────────
        String transactionId = kvDbClient.beginTransaction();
        if (transactionId == null) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("error", "Failed to begin transaction"));
        }
        logger.info("Checkout started: customer={}, txn={}", customerId, transactionId);

        // ── Step 1: Reserve inventory ────────────────────────────────────
        boolean reserved = warehouseClient.reserveItems(cart.getItems());
        if (!reserved) {
            kvDbClient.abortTransaction(transactionId);
            logger.warn("Checkout ABORTED (inventory): customer={}, txn={}", customerId, transactionId);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Out of Stock", "transaction_id", transactionId));
        }

        // ── Step 2: Authorize credit card ────────────────────────────────
        boolean authorized = authorizeCreditCard(request.creditCardNumber());
        if (!authorized) {
            // Compensating action: release the reserved inventory
            warehouseClient.releaseItems(cart.getItems());
            kvDbClient.abortTransaction(transactionId);
            logger.warn("Checkout ABORTED (payment declined): customer={}, txn={}", customerId, transactionId);
            return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED)
                    .body(Map.of("error", "Payment Declined", "transaction_id", transactionId));
        }

        // ── Step 3: Commit order to database ─────────────────────────────
        String orderId = UUID.randomUUID().toString();
        Map<String, Object> order = Map.of(
                "order_id", orderId,
                "customer_id", customerId,
                "items", cart.getItems(),
                "timestamp", System.currentTimeMillis());
        kvDbClient.put(ORDER_KEY_PREFIX + orderId, order);

        // ── END TRANSACTION ──────────────────────────────────────────────
        kvDbClient.endTransaction(transactionId);
        logger.info("Checkout COMMITTED: customer={}, order={}, txn={}", customerId, orderId, transactionId);

        // ── Post-transaction: async ship (outside transaction boundary) ──
        publishShipMessage(orderId, customerId, cart);

        // Clear the cart after successful checkout
        kvDbClient.put(cartKey, new ShoppingCart(customerId));

        return ResponseEntity.ok(Map.of(
                "order_id", orderId,
                "customer_id", customerId,
                "item_count", cart.getItems().size(),
                "transaction_id", transactionId));
    }

    @GetMapping({"/health", "/shopping-cart/health"})
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("ShoppingCart Service is running");
    }

    // =====================================================================
    // Private helpers
    // =====================================================================

    /**
     * Calls the Credit Card Authorizer service.
     * Returns true if authorized (200), false if declined (402) or on error.
     */
    private boolean authorizeCreditCard(String cardNumber) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, String>> entity = new HttpEntity<>(
                    Map.of("credit_card_number", cardNumber), headers);

            ResponseEntity<String> response = restTemplate.postForEntity(
                    ccaBaseUrl + "/credit-card-authorizer/authorize",
                    entity, String.class);

            return response.getStatusCode().is2xxSuccessful();

        } catch (HttpClientErrorException e) {
            // 402 = declined (business logic, not a system error)
            logger.info("Credit card declined: status={}", e.getStatusCode());
            return false;
        } catch (Exception e) {
            logger.error("CCA service error: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Publishes a ship message to RabbitMQ with publisher confirms.
     * This happens outside the transaction boundary (fire-and-forget).
     */
    private void publishShipMessage(String orderId, Long customerId, ShoppingCart cart) {
        ShipMessage message = new ShipMessage(
                orderId,
                customerId,
                cart.getItems().stream()
                        .map(item -> new ShipMessage.Item(item.getProductId(), item.getQuantity()))
                        .toList(),
                System.currentTimeMillis());

        CorrelationData correlationData = new CorrelationData(orderId);
        rabbitTemplate.convertAndSend("", queueName, message, correlationData);

        try {
            CorrelationData.Confirm confirm =
                    correlationData.getFuture().get(5, TimeUnit.SECONDS);
            if (confirm == null || !confirm.isAck()) {
                logger.warn("RabbitMQ publish not confirmed for order={}", orderId);
            }
        } catch (Exception e) {
            logger.warn("RabbitMQ confirm timeout for order={}: {}", orderId, e.getMessage());
        }
    }
}
