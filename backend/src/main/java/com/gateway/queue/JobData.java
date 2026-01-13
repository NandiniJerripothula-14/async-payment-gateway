package com.gateway.queue;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JobData {
    private String id;
    private String type;
    private String payload;
    private String status;
    private long createdAt;
    private int attempts;
}
