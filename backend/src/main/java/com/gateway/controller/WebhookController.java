package com.gateway.controller;

import com.gateway.queue.JobQueue;
import com.gateway.repository.WebhookLogRepository;
import com.gateway.model.WebhookLog;
import com.gateway.service.WebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Sort;

import java.util.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {
    private final WebhookLogRepository webhookLogRepository;
    private final WebhookService webhookService;
    private final JobQueue jobQueue;

    @GetMapping("/webhooks")
    public ResponseEntity<?> listWebhookLogs(
            @RequestHeader(value = "X-Api-Key") String apiKey,
            @RequestHeader(value = "X-Api-Secret") String apiSecret,
            @RequestParam(defaultValue = "10") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        
        try {
            // TODO: Validate credentials
            // For now, return sample data
            Pageable pageable = PageRequest.of(offset / limit, limit, Sort.by(Sort.Direction.DESC, "createdAt"));
            Page<WebhookLog> page = webhookLogRepository.findAll(pageable);
            
            List<Map<String, Object>> data = new ArrayList<>();
            for (WebhookLog log : page.getContent()) {
                data.add(Map.of(
                    "id", log.getId().toString(),
                    "event", log.getEvent(),
                    "status", log.getStatus(),
                    "attempts", log.getAttempts(),
                    "created_at", log.getCreatedAt().toString(),
                    "last_attempt_at", log.getLastAttemptAt() != null ? log.getLastAttemptAt().toString() : "",
                    "response_code", log.getResponseCode() != null ? log.getResponseCode() : 0
                ));
            }

            return ResponseEntity.ok(Map.of(
                "data", data,
                "total", page.getTotalElements(),
                "limit", limit,
                "offset", offset
            ));
        } catch (Exception e) {
            log.error("Error listing webhooks", e);
            return ResponseEntity.status(400).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/webhooks/{webhook_id}/retry")
    public ResponseEntity<?> retryWebhook(
            @PathVariable("webhook_id") String webhookId,
            @RequestHeader(value = "X-Api-Key") String apiKey,
            @RequestHeader(value = "X-Api-Secret") String apiSecret) {
        
        try {
            Optional<WebhookLog> logOpt = webhookLogRepository.findById(UUID.fromString(webhookId));
            if (logOpt.isEmpty()) {
                return ResponseEntity.status(404).body(Map.of("error", "Webhook not found"));
            }

            WebhookLog log = logOpt.get();
            log.setAttempts(0);
            log.setStatus("pending");
            webhookLogRepository.save(log);

            return ResponseEntity.ok(Map.of(
                "id", log.getId().toString(),
                "status", "pending",
                "message", "Webhook retry scheduled"
            ));
        } catch (Exception e) {
            log.error("Error retrying webhook", e);
            return ResponseEntity.status(400).body(Map.of("error", e.getMessage()));
        }
    }
}
