package com.gateway.queue;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class JobQueue {
    private final JedisPool jedisPool;
    private final ObjectMapper objectMapper;

    private static final String QUEUE_PREFIX = "job_queue:";
    private static final String JOB_PREFIX = "job:";
    private static final String PENDING_QUEUE = "pending_jobs";
    private static final String PROCESSING_QUEUE = "processing_jobs";
    private static final String COMPLETED_QUEUE = "completed_jobs";
    private static final String FAILED_QUEUE = "failed_jobs";

    public String enqueueJob(String jobType, Object payload) {
        try (Jedis jedis = jedisPool.getResource()) {
            String jobId = UUID.randomUUID().toString();
            String jobKey = JOB_PREFIX + jobId;
            
            JobData jobData = JobData.builder()
                    .id(jobId)
                    .type(jobType)
                    .payload(objectMapper.writeValueAsString(payload))
                    .status("pending")
                    .createdAt(System.currentTimeMillis())
                    .build();
            
            jedis.set(jobKey, objectMapper.writeValueAsString(jobData));
            jedis.lpush(QUEUE_PREFIX + PENDING_QUEUE, jobId);
            
            log.info("Enqueued job {} of type {}", jobId, jobType);
            return jobId;
        }
    }

    public JobData dequeueJob() {
        try (Jedis jedis = jedisPool.getResource()) {
            String jobId = jedis.rpoplpush(QUEUE_PREFIX + PENDING_QUEUE, QUEUE_PREFIX + PROCESSING_QUEUE);
            if (jobId == null) {
                return null;
            }
            
            String jobKey = JOB_PREFIX + jobId;
            String jobJson = jedis.get(jobKey);
            if (jobJson == null) {
                return null;
            }
            
            return objectMapper.readValue(jobJson, JobData.class);
        } catch (Exception e) {
            log.error("Error dequeueing job", e);
            return null;
        }
    }

    public void markJobComplete(String jobId) {
        try (Jedis jedis = jedisPool.getResource()) {
            jedis.lrem(QUEUE_PREFIX + PROCESSING_QUEUE, 1, jobId);
            jedis.lpush(QUEUE_PREFIX + COMPLETED_QUEUE, jobId);
            log.info("Job {} marked as complete", jobId);
        }
    }

    public void markJobFailed(String jobId) {
        try (Jedis jedis = jedisPool.getResource()) {
            jedis.lrem(QUEUE_PREFIX + PROCESSING_QUEUE, 1, jobId);
            jedis.lpush(QUEUE_PREFIX + FAILED_QUEUE, jobId);
            log.error("Job {} marked as failed", jobId);
        }
    }

    public JobStats getStats() {
        try (Jedis jedis = jedisPool.getResource()) {
            long pending = jedis.llen(QUEUE_PREFIX + PENDING_QUEUE);
            long processing = jedis.llen(QUEUE_PREFIX + PROCESSING_QUEUE);
            long completed = jedis.llen(QUEUE_PREFIX + COMPLETED_QUEUE);
            long failed = jedis.llen(QUEUE_PREFIX + FAILED_QUEUE);
            
            return JobStats.builder()
                    .pending(pending)
                    .processing(processing)
                    .completed(completed)
                    .failed(failed)
                    .build();
        }
    }

    public boolean isWorkerRunning() {
        try (Jedis jedis = jedisPool.getResource()) {
            String workerKey = "worker:status";
            String workerStatus = jedis.get(workerKey);
            if (workerStatus == null) {
                return false;
            }
            long lastHeartbeat = Long.parseLong(workerStatus);
            long now = System.currentTimeMillis();
            return (now - lastHeartbeat) < 60000; // Worker alive if heartbeat within last 60 seconds
        } catch (Exception e) {
            return false;
        }
    }
}
