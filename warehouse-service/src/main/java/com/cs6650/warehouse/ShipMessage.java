package com.cs6650.warehouse;

import java.util.List;

/**
 * Message sent via RabbitMQ from ShoppingCart to Warehouse after successful checkout.
 * This is the fire-and-forget async shipment request (outside the transaction boundary).
 */
public record ShipMessage(
        String orderId,
        Long customerId,
        List<Item> items,
        long createdAtEpochMs
) {
    public record Item(Long productId, Integer quantity) {}
}
