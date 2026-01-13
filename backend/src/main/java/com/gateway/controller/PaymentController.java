package com.gateway.controller;

import com.gateway.model.Payment;
import com.gateway.model.Refund;
import com.gateway.repository.MerchantRepository;
import com.gateway.repository.PaymentRepository;
import com.gateway.repository.RefundRepository;
import com.gateway.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Slf4j
public class PaymentController {
    private final PaymentService paymentService;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final MerchantRepository merchantRepository;

    @PostMapping("/payments")
    public ResponseEntity<?> createPayment(
            @RequestHeader(value = "X-Api-Key") String apiKey,
            @RequestHeader(value = "X-Api-Secret") String apiSecret,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody Map<String, Object> body) {
        
        try {
            // Validate credentials
            var merchant = merchantRepository.findByApiKey(apiKey);
            if (merchant.isEmpty() || !merchant.get().getApiSecret().equals(apiSecret)) {
                return ResponseEntity.status(401).body(Map.of("error", "Invalid credentials"));
            }

            String orderId = (String) body.get("order_id");
            String method = (String) body.get("method");
            String vpa = (String) body.get("vpa");

            Payment payment = paymentService.createPayment(orderId, method, vpa, merchant.get().getId(), idempotencyKey);
            
            return ResponseEntity.status(201).body(buildPaymentResponse(payment));
        } catch (Exception e) {
            log.error("Error creating payment", e);
            return ResponseEntity.status(400).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/payments/{payment_id}/capture")
    public ResponseEntity<?> capturePayment(
            @PathVariable("payment_id") String paymentId,
            @RequestHeader(value = "X-Api-Key") String apiKey,
            @RequestHeader(value = "X-Api-Secret") String apiSecret,
            @RequestBody Map<String, Object> body) {
        
        try {
            var merchant = merchantRepository.findByApiKey(apiKey);
            if (merchant.isEmpty() || !merchant.get().getApiSecret().equals(apiSecret)) {
                return ResponseEntity.status(401).body(Map.of("error", "Invalid credentials"));
            }

            Payment payment = paymentService.capturePayment(paymentId);
            return ResponseEntity.ok(buildPaymentResponse(payment));
        } catch (Exception e) {
            log.error("Error capturing payment", e);
            return ResponseEntity.status(400).body(Map.of(
                "error", Map.of(
                    "code", "BAD_REQUEST_ERROR",
                    "description", e.getMessage()
                )
            ));
        }
    }

    @PostMapping("/payments/{payment_id}/refunds")
    public ResponseEntity<?> createRefund(
            @PathVariable("payment_id") String paymentId,
            @RequestHeader(value = "X-Api-Key") String apiKey,
            @RequestHeader(value = "X-Api-Secret") String apiSecret,
            @RequestBody Map<String, Object> body) {
        
        try {
            var merchant = merchantRepository.findByApiKey(apiKey);
            if (merchant.isEmpty() || !merchant.get().getApiSecret().equals(apiSecret)) {
                return ResponseEntity.status(401).body(Map.of("error", "Invalid credentials"));
            }

            var payment = paymentRepository.findById(paymentId);
            if (payment.isEmpty() || !payment.get().getMerchantId().equals(merchant.get().getId())) {
                return ResponseEntity.status(404).body(Map.of("error", "Payment not found"));
            }

            if (!"success".equals(payment.get().getStatus())) {
                return ResponseEntity.status(400).body(Map.of(
                    "error", Map.of(
                        "code", "BAD_REQUEST_ERROR",
                        "description", "Payment not in refundable state"
                    )
                ));
            }

            Long refundAmount = ((Number) body.get("amount")).longValue();
            Long totalRefunded = refundRepository.getTotalRefundedAmount(paymentId);
            
            if (refundAmount + totalRefunded > payment.get().getAmount()) {
                return ResponseEntity.status(400).body(Map.of(
                    "error", Map.of(
                        "code", "BAD_REQUEST_ERROR",
                        "description", "Refund amount exceeds available amount"
                    )
                ));
            }

            String refundId = "rfnd_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            String reason = (String) body.get("reason");

            Refund refund = Refund.builder()
                    .id(refundId)
                    .paymentId(paymentId)
                    .merchantId(merchant.get().getId())
                    .amount(refundAmount)
                    .reason(reason)
                    .status("pending")
                    .build();

            refundRepository.save(refund);
            
            return ResponseEntity.status(201).body(buildRefundResponse(refund));
        } catch (Exception e) {
            log.error("Error creating refund", e);
            return ResponseEntity.status(400).body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/refunds/{refund_id}")
    public ResponseEntity<?> getRefund(
            @PathVariable("refund_id") String refundId,
            @RequestHeader(value = "X-Api-Key") String apiKey,
            @RequestHeader(value = "X-Api-Secret") String apiSecret) {
        
        try {
            var merchant = merchantRepository.findByApiKey(apiKey);
            if (merchant.isEmpty() || !merchant.get().getApiSecret().equals(apiSecret)) {
                return ResponseEntity.status(401).body(Map.of("error", "Invalid credentials"));
            }

            var refund = refundRepository.findById(refundId);
            if (refund.isEmpty() || !refund.get().getMerchantId().equals(merchant.get().getId())) {
                return ResponseEntity.status(404).body(Map.of("error", "Refund not found"));
            }

            return ResponseEntity.ok(buildRefundResponse(refund.get()));
        } catch (Exception e) {
            log.error("Error fetching refund", e);
            return ResponseEntity.status(400).body(Map.of("error", e.getMessage()));
        }
    }

    private Map<String, Object> buildPaymentResponse(Payment payment) {
        return Map.of(
            "id", payment.getId(),
            "order_id", payment.getOrderId(),
            "amount", payment.getAmount(),
            "currency", payment.getCurrency(),
            "method", payment.getMethod(),
            "vpa", payment.getVpa() != null ? payment.getVpa() : "",
            "status", payment.getStatus(),
            "created_at", payment.getCreatedAt().toString()
        );
    }

    private Map<String, Object> buildRefundResponse(Refund refund) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", refund.getId());
        map.put("payment_id", refund.getPaymentId());
        map.put("amount", refund.getAmount());
        map.put("reason", refund.getReason());
        map.put("status", refund.getStatus());
        map.put("created_at", refund.getCreatedAt().toString());
        if (refund.getProcessedAt() != null) {
            map.put("processed_at", refund.getProcessedAt().toString());
        }
        return map;
    }
}
