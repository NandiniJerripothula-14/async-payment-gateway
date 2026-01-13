package com.gateway.jobs;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeliverWebhookJob {
    private String merchantId;
    private String eventType;
    private String payload;
}
