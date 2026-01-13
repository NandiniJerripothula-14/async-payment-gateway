package com.gateway.service;

import com.gateway.jobs.ProcessPaymentJob;
import com.gateway.model.IdempotencyKey;
import com.gateway.model.Merchant;
import com.gateway.model.Order;
import com.gateway.model.Payment;
import com.gateway.queue.JobQueue;
import com.gateway.repository.IdempotencyKeyRepository;
import com.gateway.repository.MerchantRepository;
import com.gateway.repository.OrderRepository;
import com.gateway.repository.PaymentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final MerchantRepository merchantRepository;
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final JobQueue jobQueue;
    private final ObjectMapper objectMapper;

    public Payment createPayment(String orderId, String method, String vpa, String merchantId, String idempotencyKey) throws Exception {
        // Handle idempotency key
        if (idempotencyKey != null && !idempotencyKey.isEmpty()) {
            Optional<IdempotencyKey> existingKey = idempotencyKeyRepository.findByKeyAndMerchantId(idempotencyKey, merchantId);
            if (existingKey.isPresent()) {
                IdempotencyKey key = existingKey.get();
                if (key.getExpiresAt().isAfter(LocalDateTime.now())) {
                    // Return cached response
                    return objectMapper.readValue(key.getResponse(), Payment.class);
                } else {
                    // Expired, delete and continue
                    idempotencyKeyRepository.delete(key);
                }
            }
        }

        // Fetch order and validate
        Optional<Order> orderOpt = orderRepository.findById(orderId);
        if (orderOpt.isEmpty()) {
            throw new IllegalArgumentException("Order not found");
        }

        Order order = orderOpt.get();
        if (!order.getMerchantId().toString().equals(merchantId)) {
            throw new IllegalArgumentException("Order does not belong to merchant");
        }

        // Generate payment ID
        String paymentId = generatePaymentId();

        // Create payment with status 'pending'
        Payment payment = Payment.builder()
                .id(paymentId)
                .orderId(orderId)
                .merchantId(merchantId)
                .amount(order.getAmount())
                .currency(order.getCurrency())
                .method(method)
                .vpa(vpa)
                .status("pending")
                .captured(false)
                .build();

        paymentRepository.save(payment);
        log.info("Payment created: {}", paymentId);

        // Enqueue async processing job
        ProcessPaymentJob job = ProcessPaymentJob.builder()
                .paymentId(paymentId)
                .build();
        jobQueue.enqueueJob("process_payment", job);

        // Store idempotency key if provided
        if (idempotencyKey != null && !idempotencyKey.isEmpty()) {
            String responseJson = objectMapper.writeValueAsString(payment);
            IdempotencyKey key = IdempotencyKey.builder()
                    .key(idempotencyKey)
                    .merchantId(merchantId)
                    .response(responseJson)
                    .createdAt(LocalDateTime.now())
                    .expiresAt(LocalDateTime.now().plusHours(24))
                    .build();
            idempotencyKeyRepository.save(key);
        }

        return payment;
    }

    public Payment capturePayment(String paymentId) {
        Optional<Payment> paymentOpt = paymentRepository.findById(paymentId);
        if (paymentOpt.isEmpty()) {
            throw new IllegalArgumentException("Payment not found");
        }

        Payment payment = paymentOpt.get();
        if (!"success".equals(payment.getStatus())) {
            throw new IllegalArgumentException("Payment not in capturable state");
        }

        payment.setCaptured(true);
        paymentRepository.save(payment);
        log.info("Payment captured: {}", paymentId);
        return payment;
    }

    private String generatePaymentId() {
        return "pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}
