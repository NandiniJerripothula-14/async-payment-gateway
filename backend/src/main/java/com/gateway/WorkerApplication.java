package com.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gateway.jobs.DeliverWebhookJob;
import com.gateway.jobs.ProcessPaymentJob;
import com.gateway.jobs.ProcessRefundJob;
import com.gateway.queue.JobQueue;
import com.gateway.queue.JobData;
import com.gateway.workers.PaymentWorker;
import com.gateway.workers.RefundWorker;
import com.gateway.workers.WebhookWorker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ApplicationContext;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

@SpringBootApplication
@Slf4j
public class WorkerApplication {
    public static void main(String[] args) {
        ApplicationContext context = SpringApplication.run(WorkerApplication.class, args);
        
        // Start worker loop
        JobQueue jobQueue = context.getBean(JobQueue.class);
        PaymentWorker paymentWorker = context.getBean(PaymentWorker.class);
        RefundWorker refundWorker = context.getBean(RefundWorker.class);
        WebhookWorker webhookWorker = context.getBean(WebhookWorker.class);
        JedisPool jedisPool = context.getBean(JedisPool.class);
        ObjectMapper objectMapper = context.getBean(ObjectMapper.class);

        log.info("Worker service starting...");
        startWorkerLoop(jobQueue, paymentWorker, refundWorker, webhookWorker, jedisPool, objectMapper);
    }

    private static void startWorkerLoop(JobQueue jobQueue, PaymentWorker paymentWorker, 
                                       RefundWorker refundWorker, WebhookWorker webhookWorker,
                                       JedisPool jedisPool, ObjectMapper objectMapper) {
        Thread workerThread = new Thread(() -> {
            while (true) {
                try {
                    // Send heartbeat to Redis
                    try (Jedis jedis = jedisPool.getResource()) {
                        jedis.set("worker:status", String.valueOf(System.currentTimeMillis()));
                        jedis.expire("worker:status", 120);
                    }

                    JobData job = jobQueue.dequeueJob();
                    if (job == null) {
                        Thread.sleep(1000); // Wait before checking again
                        continue;
                    }

                    log.info("Processing job: {} (type: {})", job.getId(), job.getType());

                    try {
                        if ("process_payment".equals(job.getType())) {
                            ProcessPaymentJob paymentJob = objectMapper.readValue(job.getPayload(), ProcessPaymentJob.class);
                            paymentWorker.processPayment(paymentJob);
                        } else if ("deliver_webhook".equals(job.getType())) {
                            DeliverWebhookJob webhookJob = objectMapper.readValue(job.getPayload(), DeliverWebhookJob.class);
                            webhookWorker.deliverWebhook(webhookJob);
                        } else if ("process_refund".equals(job.getType())) {
                            ProcessRefundJob refundJob = objectMapper.readValue(job.getPayload(), ProcessRefundJob.class);
                            refundWorker.processRefund(refundJob);
                        }

                        jobQueue.markJobComplete(job.getId());
                        log.info("Job completed: {}", job.getId());
                    } catch (Exception e) {
                        log.error("Error processing job: {}", job.getId(), e);
                        jobQueue.markJobFailed(job.getId());
                    }
                } catch (InterruptedException e) {
                    log.info("Worker thread interrupted");
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("Worker error", e);
                    try {
                        Thread.sleep(5000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
            log.info("Worker service stopped");
        });

        workerThread.setName("JobWorker");
        workerThread.setDaemon(false);
        workerThread.start();
    }
}
