package com.cs6650.common.client;

import com.cs6650.common.dto.GetResponse;
import com.cs6650.common.dto.PutRequest;
import com.cs6650.common.dto.PutResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * HTTP client for interacting with the Assignment 4 distributed KV database.
 *
 * The KV database stores key→value pairs where both are strings. Complex objects
 * (Product, ShoppingCart) are serialized to JSON strings before storage and
 * deserialized on read.
 *
 * Usage: Each microservice creates an instance with the appropriate KV cluster
 * base URL (e.g., Product Service → product-db-leader:8080, ShoppingCart → cart-db-leader:8080).
 *
 * This class also provides methods for the simulated ACID transaction endpoints
 * required by Assignment 5.
 */
public class KvDbClient {

    private static final Logger logger = LoggerFactory.getLogger(KvDbClient.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String baseUrl;

    public KvDbClient(String baseUrl) {
        this.baseUrl = baseUrl;
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    // =========================================================================
    // Core KV operations
    // =========================================================================

    /**
     * Stores a Java object in the KV database, serialized as a JSON string.
     *
     * @param key    the storage key (e.g., "product:42", "cart:customer-7")
     * @param value  any Java object to serialize
     * @return the PutResponse from the KV database, or null on failure
     */
    public PutResponse put(String key, Object value) {
        try {
            String jsonValue = objectMapper.writeValueAsString(value);
            PutRequest request = new PutRequest(key, jsonValue);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<PutRequest> entity = new HttpEntity<>(request, headers);

            ResponseEntity<PutResponse> response = restTemplate.exchange(
                    baseUrl + "/kv",
                    HttpMethod.PUT,
                    entity,
                    PutResponse.class);

            return response.getBody();

        } catch (JsonProcessingException e) {
            logger.error("Failed to serialize value for key={}: {}", key, e.getMessage());
            return null;
        } catch (ResourceAccessException e) {
            logger.error("KV database unreachable at {}: {}", baseUrl, e.getMessage());
            return null;
        } catch (Exception e) {
            logger.error("Unexpected error writing key={} to KV DB: {}", key, e.getMessage());
            return null;
        }
    }

    /**
     * Reads a value from the KV database and deserializes it to the given type.
     *
     * @param key   the storage key
     * @param clazz the target Java type for deserialization
     * @return the deserialized object, or null if the key doesn't exist or on error
     */
    public <T> T get(String key, Class<T> clazz) {
        try {
            ResponseEntity<GetResponse> response = restTemplate.getForEntity(
                    baseUrl + "/kv?key={key}",
                    GetResponse.class,
                    key);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                return null;
            }

            String jsonValue = response.getBody().getValue();
            return objectMapper.readValue(jsonValue, clazz);

        } catch (ResourceAccessException e) {
            logger.error("KV database unreachable at {}: {}", baseUrl, e.getMessage());
            return null;
        } catch (Exception e) {
            // 404 from the KV DB comes as an HttpClientErrorException — treat as "key absent"
            logger.debug("Key={} not found or read error: {}", key, e.getMessage());
            return null;
        }
    }

    /**
     * Reads the raw string value without deserialization.
     * Useful when the caller just needs to check existence or pass the value along.
     */
    public String getRaw(String key) {
        try {
            ResponseEntity<GetResponse> response = restTemplate.getForEntity(
                    baseUrl + "/kv?key={key}",
                    GetResponse.class,
                    key);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                return null;
            }
            return response.getBody().getValue();

        } catch (Exception e) {
            logger.debug("Key={} not found or read error: {}", key, e.getMessage());
            return null;
        }
    }

    // =========================================================================
    // Simulated ACID transaction endpoints (Assignment 5 requirement)
    // =========================================================================

    /**
     * Begins a simulated transaction. The KV database returns a transaction ID
     * and prints a log message; no actual isolation or locking is performed.
     *
     * @return the transaction ID string, or null on failure
     */
    @SuppressWarnings("unchecked")
    public String beginTransaction() {
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    baseUrl + "/db/begin_transaction",
                    null,
                    Map.class);

            if (response.getBody() != null) {
                return (String) response.getBody().get("transaction_id");
            }
            return null;

        } catch (Exception e) {
            logger.error("Failed to begin transaction at {}: {}", baseUrl, e.getMessage());
            return null;
        }
    }

    /**
     * Commits a simulated transaction. The KV database prints a commit log message.
     */
    public void endTransaction(String transactionId) {
        try {
            restTemplate.postForEntity(
                    baseUrl + "/db/end_transaction",
                    Map.of("transaction_id", transactionId),
                    Void.class);
        } catch (Exception e) {
            logger.error("Failed to end transaction {}: {}", transactionId, e.getMessage());
        }
    }

    /**
     * Aborts a simulated transaction. The KV database prints a rollback log message.
     */
    public void abortTransaction(String transactionId) {
        try {
            restTemplate.postForEntity(
                    baseUrl + "/db/abort_transaction",
                    Map.of("transaction_id", transactionId),
                    Void.class);
        } catch (Exception e) {
            logger.error("Failed to abort transaction {}: {}", transactionId, e.getMessage());
        }
    }
}
