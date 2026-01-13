package com.gateway.workers;

import com.gateway.jobs.ProcessRefundJob;
import com.gateway.model.Payment;
import com.gateway.model.Refund;
import com.gateway.queue.JobQueue;
import com.gateway.repository.PaymentRepository;
import com.gateway.repository.RefundRepository;
import com.gateway.service.WebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Random;

@Component
@RequiredArgsConstructor
@Slf4j
public class RefundWorker {
    private final RefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final WebhookService webhookService;

    public void processRefund(ProcessRefundJob job) throws Exception {
        log.info("Processing refund: {}", job.getRefundId());

        Optional<Refund> refundOpt = refundRepository.findById(job.getRefundId());
        if (refundOpt.isEmpty()) {
            log.error("Refund not found: {}", job.getRefundId());
            return;
        }

        Refund refund = refundOpt.get();

        // Fetch payment
        Optional<Payment> paymentOpt = paymentRepository.findById(refund.getPaymentId());
        if (paymentOpt.isEmpty()) {
            log.error("Payment not found for refund: {}", refund.getPaymentId());
            refund.setStatus("failed");
            refundRepository.save(refund);
            return;
        }

        Payment payment = paymentOpt.get();

        // Verify payment is refundable
        if (!"success".equals(payment.getStatus())) {
            log.error("Payment {} is not refundable (status: {})", refund.getPaymentId(), payment.getStatus());
            refund.setStatus("failed");
            refundRepository.save(refund);
            return;
        }

        // Simulate refund processing delay
        long delayMs = 3000 + new Random().nextInt(2001); // 3-5 seconds
        log.debug("Refund {} processing with delay: {}ms", job.getRefundId(), delayMs);
        Thread.sleep(delayMs);

        // Update refund status
        refund.setStatus("processed");
        refund.setProcessedAt(LocalDateTime.now());
        refundRepository.save(refund);
        log.info("Refund {} processed", job.getRefundId());

        // Trigger webhook
        webhookService.triggerWebhook(payment.getMerchantId(), "refund.processed", payment);
    }
}
