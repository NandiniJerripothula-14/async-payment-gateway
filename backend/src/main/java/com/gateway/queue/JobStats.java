package com.gateway.queue;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JobStats {
    private long pending;
    private long processing;
    private long completed;
    private long failed;
}
