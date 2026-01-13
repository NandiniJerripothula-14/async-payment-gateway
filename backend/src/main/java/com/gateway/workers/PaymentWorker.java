package com.gateway.workers;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gateway.jobs.ProcessPaymentJob;
import com.gateway.model.Payment;
import com.gateway.queue.JobQueue;
import com.gateway.repository.PaymentRepository;
import com.gateway.service.WebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Random;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentWorker {
    private final PaymentRepository paymentRepository;
    private final WebhookService webhookService;
    private final ObjectMapper objectMapper;

    public void processPayment(ProcessPaymentJob job) throws Exception {
        log.info("Processing payment: {}", job.getPaymentId());
        
        Optional<Payment> paymentOpt = paymentRepository.findById(job.getPaymentId());
        if (paymentOpt.isEmpty()) {
            log.error("Payment not found: {}", job.getPaymentId());
            return;
        }

        Payment payment = paymentOpt.get();

        // Simulate payment processing delay
        long delayMs;
        String testModeStr = System.getenv("TEST_MODE");
        if ("true".equals(testModeStr)) {
            String testDelayStr = System.getenv("TEST_PROCESSING_DELAY");
            delayMs = testDelayStr != null ? Long.parseLong(testDelayStr) : 1000;
        } else {
            delayMs = 5000 + new Random().nextInt(5001); // 5-10 seconds
        }

        log.debug("Payment {} processing with delay: {}ms", job.getPaymentId(), delayMs);
        Thread.sleep(delayMs);

        // Determine outcome based on payment method
        boolean success;
        String testModePaymentStr = System.getenv("TEST_PAYMENT_SUCCESS");
        if ("true".equals(testModeStr)) {
            success = !"false".equals(testModePaymentStr);
        } else {
            Random rand = new Random();
            float successRate = "upi".equalsIgnoreCase(payment.getMethod()) ? 0.9f : 0.95f;
            success = rand.nextFloat() < successRate;
        }

        // Update payment status
        if (success) {
            payment.setStatus("success");
            log.info("Payment {} succeeded", job.getPaymentId());
        } else {
            payment.setStatus("failed");
            payment.setErrorCode("PAYMENT_DECLINED");
            payment.setErrorDescription("Payment processing failed");
            log.warn("Payment {} failed", job.getPaymentId());
        }

        paymentRepository.save(payment);

        // Trigger webhook
        String event = success ? "payment.success" : "payment.failed";
        webhookService.triggerWebhook(payment.getMerchantId(), event, payment);
    }
}
