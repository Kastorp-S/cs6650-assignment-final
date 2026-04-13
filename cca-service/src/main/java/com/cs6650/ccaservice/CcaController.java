package com.cs6650.ccaservice;

import com.cs6650.common.util.DelayUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/**
 * Credit Card Authorizer mock service.
 *
 * Randomly approves 90% of charge requests and declines 10%,
 * as required by Assignments 3 and 5.
 */
@RestController
public class CcaController {

    private static final Pattern CARD_PATTERN = Pattern.compile("^\\d{4}-\\d{4}-\\d{4}-\\d{4}$");

    @Value("${delay.use-log-normal:true}")
    private boolean useLogNormal;

    public record AuthorizeRequest(String creditCard, String credit_card_number) {}
    public record AuthorizeResponse(String result) {}

    @PostMapping({"/credit-card/authorize", "/credit-card-authorizer/authorize"})
    public ResponseEntity<AuthorizeResponse> authorize(@RequestBody AuthorizeRequest request) {
        DelayUtil.simulateBusinessLogic(useLogNormal);

        String cardNumber = extractCardNumber(request);
        if (cardNumber == null || !CARD_PATTERN.matcher(cardNumber).matches()) {
            return ResponseEntity.badRequest().body(new AuthorizeResponse("Bad Request"));
        }

        // 90% authorized, 10% declined
        if (ThreadLocalRandom.current().nextInt(100) < 90) {
            return ResponseEntity.ok(new AuthorizeResponse("Authorized"));
        } else {
            return ResponseEntity.status(402).body(new AuthorizeResponse("Declined"));
        }
    }

    @GetMapping({"/health", "/credit-card/health", "/credit-card-authorizer/health"})
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("CCA Service is running");
    }

    private String extractCardNumber(AuthorizeRequest request) {
        if (request == null) return null;
        if (request.credit_card_number() != null && !request.credit_card_number().isBlank()) {
            return request.credit_card_number();
        }
        return request.creditCard();
    }
}
