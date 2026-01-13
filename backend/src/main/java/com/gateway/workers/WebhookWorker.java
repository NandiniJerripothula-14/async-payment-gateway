package com.gateway.workers;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gateway.jobs.DeliverWebhookJob;
import com.gateway.model.Merchant;
import com.gateway.model.WebhookLog;
import com.gateway.repository.MerchantRepository;
import com.gateway.repository.WebhookLogRepository;
import com.gateway.service.WebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class WebhookWorker {
    private final WebhookLogRepository webhookLogRepository;
    private final MerchantRepository merchantRepository;
    private final WebhookService webhookService;
    private final ObjectMapper objectMapper;

    public void deliverWebhook(DeliverWebhookJob job) throws Exception {
        log.info("Delivering webhook for event: {}", job.getEventType());

        Optional<Merchant> merchantOpt = merchantRepository.findById(job.getMerchantId());
        if (merchantOpt.isEmpty()) {
            log.error("Merchant not found: {}", job.getMerchantId());
            return;
        }

        Merchant merchant = merchantOpt.get();
        if (merchant.getWebhookUrl() == null || merchant.getWebhookUrl().isEmpty()) {
            log.debug("Webhook URL not configured for merchant {}", job.getMerchantId());
            return;
        }

        // Find or create webhook log
        // For now, we'll create a new one - in production, you'd link to existing
        WebhookLog log = WebhookLog.builder()
                .merchantId(job.getMerchantId())
                .event(job.getEventType())
                .payload(job.getPayload())
                .status("pending")
                .attempts(1)
                .build();

        try {
            // Generate signature
            String signature = webhookService.generateWebhookSignature(job.getPayload(), merchant.getWebhookSecret());

            // Send webhook
            OkHttpClient client = new OkHttpClient.Builder()
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .readTimeout(5, TimeUnit.SECONDS)
                    .build();

            RequestBody body = RequestBody.create(job.getPayload(), okhttp3.MediaType.parse("application/json"));
            Request request = new Request.Builder()
                    .url(merchant.getWebhookUrl())
                    .addHeader("Content-Type", "application/json")
                    .addHeader("X-Webhook-Signature", signature)
                    .post(body)
                    .build();

            try (Response response = client.newCall(request).execute()) {
                log.info("Webhook delivery response: {} {}", response.code(), response.message());
                
                log.setResponseCode(response.code());
                log.setResponseBody(response.body() != null ? response.body().string() : "");
                log.setLastAttemptAt(java.time.LocalDateTime.now());

                if (response.code() >= 200 && response.code() < 300) {
                    log.setStatus("success");
                    log.setAttempts(1);
                } else {
                    log.setStatus("pending");
                    log.setAttempts(log.getAttempts() + 1);
                    
                    if (log.getAttempts() < 5) {
                        webhookService.scheduleRetry(log.getId().toString(), log.getAttempts());
                    } else {
                        log.setStatus("failed");
                    }
                }
            }
        } catch (Exception e) {
            log.error("Error delivering webhook", e);
            log.setStatus("pending");
            log.setAttempts(log.getAttempts() + 1);
            log.setLastAttemptAt(java.time.LocalDateTime.now());
            
            if (log.getAttempts() < 5) {
                webhookService.scheduleRetry(log.getId().toString(), log.getAttempts());
            } else {
                log.setStatus("failed");
            }
        }

        webhookLogRepository.save(log);
    }
}
