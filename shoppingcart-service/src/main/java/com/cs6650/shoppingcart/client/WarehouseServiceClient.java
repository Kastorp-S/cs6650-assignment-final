package com.cs6650.shoppingcart.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cs6650.shoppingcart.model.CartItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

/**
 * HTTP client for the Warehouse Service.
 * Handles inventory checks (add-to-cart), reservations (checkout),
 * and releases (checkout rollback).
 */
public class WarehouseServiceClient {

    private static final Logger logger = LoggerFactory.getLogger(WarehouseServiceClient.class);

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String baseUrl;

    public WarehouseServiceClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    /**
     * Checks available inventory for a product (soft check, no decrement).
     *
     * @return available quantity, or -1 on error
     */
    public int checkInventory(long productId) {
        try {
            String json = restTemplate.getForObject(
                    baseUrl + "/warehouse/inventory/{id}", String.class, productId);

            JsonNode node = objectMapper.readTree(json);
            return node.get("available_quantity").asInt();

        } catch (Exception e) {
            logger.error("Inventory check failed for product={}: {}", productId, e.getMessage());
            return -1;
        }
    }

    /**
     * Reserves inventory for all items in a cart during checkout.
     *
     * @return true if all items were reserved, false if insufficient stock
     */
    public boolean reserveItems(List<CartItem> items) {
        try {
            List<Map<String, Object>> itemMaps = items.stream()
                    .map(item -> Map.<String, Object>of(
                            "productId", item.getProductId(),
                            "quantity", item.getQuantity()))
                    .toList();

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(
                    Map.of("items", itemMaps), headers);

            ResponseEntity<String> response = restTemplate.postForEntity(
                    baseUrl + "/warehouse/reserve", entity, String.class);

            return response.getStatusCode().is2xxSuccessful();

        } catch (HttpClientErrorException e) {
            // 409 Conflict = insufficient inventory
            logger.warn("Warehouse reserve failed ({}): {}", e.getStatusCode(), e.getResponseBodyAsString());
            return false;
        } catch (Exception e) {
            logger.error("Warehouse reserve error: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Releases previously reserved inventory (compensating action for failed checkout).
     */
    public void releaseItems(List<CartItem> items) {
        try {
            List<Map<String, Object>> itemMaps = items.stream()
                    .map(item -> Map.<String, Object>of(
                            "productId", item.getProductId(),
                            "quantity", item.getQuantity()))
                    .toList();

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(
                    Map.of("items", itemMaps), headers);

            restTemplate.postForEntity(baseUrl + "/warehouse/release", entity, String.class);

        } catch (Exception e) {
            logger.error("Warehouse release failed: {}", e.getMessage());
        }
    }
}
