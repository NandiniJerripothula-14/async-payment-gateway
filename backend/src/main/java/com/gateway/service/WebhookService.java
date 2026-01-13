package com.gateway.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gateway.jobs.DeliverWebhookJob;
import com.gateway.model.Merchant;
import com.gateway.model.Payment;
import com.gateway.model.WebhookLog;
import com.gateway.queue.JobQueue;
import com.gateway.repository.MerchantRepository;
import com.gateway.repository.WebhookLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.apache.commons.codec.digest.HmacAlgorithms;
import org.apache.commons.codec.digest.HmacUtils;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class WebhookService {
    private final WebhookLogRepository webhookLogRepository;
    private final MerchantRepository merchantRepository;
    private final JobQueue jobQueue;
    private final ObjectMapper objectMapper;

    public void triggerWebhook(String merchantId, String event, Payment payment) {
        Optional<Merchant> merchantOpt = merchantRepository.findById(merchantId);
        if (merchantOpt.isEmpty()) {
            log.warn("Merchant {} not found for webhook", merchantId);
            return;
        }

        Merchant merchant = merchantOpt.get();
        if (merchant.getWebhookUrl() == null || merchant.getWebhookUrl().isEmpty()) {
            log.debug("Webhook URL not configured for merchant {}", merchantId);
            return;
        }

        try {
            String payload = buildWebhookPayload(event, payment);
            
            WebhookLog log = WebhookLog.builder()
                    .merchantId(merchantId)
                    .event(event)
                    .payload(payload)
                    .status("pending")
                    .attempts(0)
                    .build();
            
            webhookLogRepository.save(log);

            DeliverWebhookJob job = DeliverWebhookJob.builder()
                    .merchantId(merchantId)
                    .eventType(event)
                    .payload(payload)
                    .build();
            
            jobQueue.enqueueJob("deliver_webhook", job);
            log.info("Webhook job enqueued for event: {}", event);
        } catch (Exception e) {
            log.error("Error triggering webhook for event: {}", event, e);
        }
    }

    private String buildWebhookPayload(String event, Payment payment) throws Exception {
        long timestamp = System.currentTimeMillis() / 1000;
        
        String payload = String.format(
            "{\"event\":\"%s\",\"timestamp\":%d,\"data\":{\"payment\":{\"id\":\"%s\",\"order_id\":\"%s\",\"amount\":%d,\"currency\":\"%s\",\"method\":\"%s\",\"status\":\"%s\",\"created_at\":\"%s\"}}}",
            event,
            timestamp,
            payment.getId(),
            payment.getOrderId(),
            payment.getAmount(),
            payment.getCurrency(),
            payment.getMethod(),
            payment.getStatus(),
            payment.getCreatedAt()
        );
        
        return payload;
    }

    public String generateWebhookSignature(String payload, String webhookSecret) {
        HmacUtils hmac = new HmacUtils(HmacAlgorithms.HMAC_SHA_256, webhookSecret);
        return hmac.hexDigest(payload);
    }

    public void scheduleRetry(String webhookLogId, int attempt) {
        Optional<WebhookLog> logOpt = webhookLogRepository.findById(java.util.UUID.fromString(webhookLogId));
        if (logOpt.isEmpty()) {
            return;
        }

        WebhookLog log = logOpt.get();
        boolean useTestIntervals = Boolean.parseBoolean(System.getenv("WEBHOOK_RETRY_INTERVALS_TEST"));
        
        LocalDateTime nextRetryAt;
        if (useTestIntervals) {
            nextRetryAt = switch (attempt) {
                case 1 -> LocalDateTime.now(); // 0 seconds
                case 2 -> LocalDateTime.now().plusSeconds(5);
                case 3 -> LocalDateTime.now().plusSeconds(10);
                case 4 -> LocalDateTime.now().plusSeconds(15);
                case 5 -> LocalDateTime.now().plusSeconds(20);
                default -> LocalDateTime.now().plusMinutes(1);
            };
        } else {
            nextRetryAt = switch (attempt) {
                case 1 -> LocalDateTime.now(); // immediate
                case 2 -> LocalDateTime.now().plusMinutes(1);
                case 3 -> LocalDateTime.now().plusMinutes(5);
                case 4 -> LocalDateTime.now().plusMinutes(30);
                case 5 -> LocalDateTime.now().plusHours(2);
                default -> LocalDateTime.now().plusHours(24);
            };
        }

        log.setNextRetryAt(nextRetryAt);
        webhookLogRepository.save(log);
    }
}
