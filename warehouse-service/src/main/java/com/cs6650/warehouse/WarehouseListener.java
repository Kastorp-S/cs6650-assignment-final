package com.cs6650.warehouse;

import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.atomic.LongAdder;

/**
 * Consumes ship messages from RabbitMQ after successful checkout.
 * This is the async, fire-and-forget leg of the Warehouse's hybrid pattern.
 *
 * Uses manual acknowledgement: messages are only ACK'd after successful processing.
 * Failed messages are NACK'd with requeue so they can be retried.
 */
@Component
public class WarehouseListener {

    private static final Logger logger = LoggerFactory.getLogger(WarehouseListener.class);

    private final InventoryManager inventoryManager;
    private final LongAdder totalShipments = new LongAdder();

    public WarehouseListener(InventoryManager inventoryManager) {
        this.inventoryManager = inventoryManager;
    }

    @RabbitListener(queues = "${ship.queue}", concurrency = "${consumer.concurrency:4}")
    public void onShipMessage(ShipMessage message, Channel channel,
                              @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        try {
            totalShipments.increment();
            logger.info("Processing shipment: orderId={}, items={}",
                    message.orderId(), message.items().size());

            for (ShipMessage.Item item : message.items()) {
                inventoryManager.ship(item.productId(), item.quantity());
            }

            channel.basicAck(deliveryTag, false);

        } catch (Exception e) {
            logger.error("Failed to process shipment orderId={}: {}",
                    message.orderId(), e.getMessage());
            channel.basicNack(deliveryTag, false, true);
        }
    }

    @jakarta.annotation.PreDestroy
    public void onShutdown() {
        logger.info("Warehouse shutting down. Total shipments processed: {}", totalShipments.sum());
    }
}
