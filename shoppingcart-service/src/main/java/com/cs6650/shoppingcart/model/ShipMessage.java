package com.cs6650.shoppingcart.model;

import java.util.List;

/**
 * Message published to RabbitMQ after successful checkout.
 * Consumed by the Warehouse service for shipment processing.
 *
 * The JSON field names must match the consumer-side ShipMessage in warehouse-service.
 */
public record ShipMessage(
        String orderId,
        Long customerId,
        List<Item> items,
        long createdAtEpochMs
) {
    public record Item(Long productId, Integer quantity) {}
}
