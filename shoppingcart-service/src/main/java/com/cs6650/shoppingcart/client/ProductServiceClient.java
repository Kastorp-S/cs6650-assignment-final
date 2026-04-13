package com.cs6650.shoppingcart.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestTemplate;

/**
 * HTTP client for the Product Service.
 * Used during add-to-cart to retrieve the product weight.
 */
public class ProductServiceClient {

    private static final Logger logger = LoggerFactory.getLogger(ProductServiceClient.class);

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String baseUrl;

    public ProductServiceClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    /**
     * Fetches the weight (in grams) of a product.
     *
     * @return the weight, or null if the product doesn't exist or the service is down
     */
    public Integer getProductWeight(long productId) {
        try {
            String json = restTemplate.getForObject(
                    baseUrl + "/product/{id}", String.class, productId);

            JsonNode node = objectMapper.readTree(json);
            if (node.has("weight")) {
                return node.get("weight").asInt();
            }
            return null;

        } catch (Exception e) {
            logger.error("Failed to get product weight for id={}: {}", productId, e.getMessage());
            return null;
        }
    }
}
