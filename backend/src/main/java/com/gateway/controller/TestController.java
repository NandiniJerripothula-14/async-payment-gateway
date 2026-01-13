package com.gateway.controller;

import com.gateway.queue.JobQueue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/test")
@RequiredArgsConstructor
@Slf4j
public class TestController {
    private final JobQueue jobQueue;

    @GetMapping("/jobs/status")
    public ResponseEntity<?> getJobStatus() {
        try {
            var stats = jobQueue.getStats();
            boolean workerRunning = jobQueue.isWorkerRunning();
            
            return ResponseEntity.ok(Map.of(
                "pending", stats.getPending(),
                "processing", stats.getProcessing(),
                "completed", stats.getCompleted(),
                "failed", stats.getFailed(),
                "worker_status", workerRunning ? "running" : "stopped"
            ));
        } catch (Exception e) {
            log.error("Error getting job status", e);
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }
}
