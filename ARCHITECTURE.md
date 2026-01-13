# Async Payment Gateway - Architecture Document

## System Overview

The Async Payment Gateway is a production-ready system designed to handle payment processing at scale with asynchronous job processing, reliable webhook delivery, and secure idempotent operations.

### Core Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                        Merchant Website                          │
│                    (Merchant's Domain)                           │
└────────────────────────────────────┬────────────────────────────┘
                                     │
                    ┌────────────────┴────────────────┐
                    │                                 │
            ┌───────▼────────┐            ┌──────────▼─────────┐
            │  Dashboard     │            │  Checkout Page    │
            │  (React)       │            │  (React + SDK)    │
            │  Port: 3000    │            │  Port: 3001       │
            └───────┬────────┘            └──────────┬─────────┘
                    │                                 │
                    └────────────────┬────────────────┘
                                     │ HTTP/JSON
                    ┌────────────────▼────────────────┐
                    │   API Gateway Service           │
                    │   (Spring Boot REST API)        │
                    │   Port: 8000                    │
                    │                                 │
                    │  Controllers:                   │
                    │  - PaymentController            │
                    │  - RefundController             │
                    │  - WebhookController            │
                    │  - TestController               │
                    └───────────┬──────────┬──────────┘
                                │          │
                    ┌───────────▼┐  ┌─────▼──────────┐
                    │ PostgreSQL │  │ Redis Job     │
                    │ Database   │  │ Queue         │
                    │ Port:5432  │  │ Port: 6379    │
                    │            │  │               │
                    │ - payments │  │ - pending     │
                    │ - orders   │  │ - processing  │
                    │ - refunds  │  │ - completed   │
                    │ - webhooks │  │ - failed      │
                    │ - keys     │  │               │
                    └────────────┘  └──────┬────────┘
                                           │
                    ┌──────────────────────▼──────────────┐
                    │   Worker Service                    │
                    │   (Java Spring Boot)                │
                    │   Single/Multi-instance            │
                    │                                     │
                    │   Processors:                       │
                    │   - PaymentWorker                   │
                    │   - RefundWorker                    │
                    │   - WebhookWorker                   │
                    └──────────────────────┬──────────────┘
                                           │
                    ┌──────────────────────▼──────────────┐
                    │   Webhook Endpoints                 │
                    │   (Merchant URLs)                   │
                    │   Over HTTPS                        │
                    └─────────────────────────────────────┘
```

## Component Breakdown

### 1. API Service (Spring Boot)

**Responsibilities:**
- Validate incoming requests and credentials
- Create payment records with 'pending' status
- Create refund requests
- Enqueue async jobs to Redis
- Return immediate responses (don't wait for processing)
- Implement idempotency key checking

**Key Endpoints:**
```
POST   /api/v1/payments              → Create payment (enqueue job)
POST   /api/v1/payments/{id}/capture → Capture payment
POST   /api/v1/payments/{id}/refunds → Create refund (enqueue job)
GET    /api/v1/refunds/{id}          → Get refund status
GET    /api/v1/webhooks              → List webhook logs
POST   /api/v1/webhooks/{id}/retry   → Manually retry webhook
GET    /api/v1/test/jobs/status      → Get job queue statistics
GET    /api/v1/health                → Health check
```

**Database Access:**
- Repositories for all models (Payment, Order, Refund, WebhookLog, IdempotencyKey, Merchant)
- JPA/Hibernate ORM layer
- Flyway database migrations

### 2. Worker Service (Spring Boot)

**Responsibilities:**
- Continuously poll Redis for pending jobs
- Execute jobs based on type
- Handle failures and retries
- Update database with results
- Enqueue downstream jobs (e.g., webhook delivery after payment)
- Send periodic heartbeats to indicate status

**Job Processing Loop:**
```java
while (true) {
    JobData job = jobQueue.dequeueJob();
    if (job == null) {
        sleep(1000);
        continue;
    }
    
    try {
        if ("process_payment".equals(job.type)) {
            processPayment(job);
        } else if ("deliver_webhook".equals(job.type)) {
            deliverWebhook(job);
        } else if ("process_refund".equals(job.type)) {
            processRefund(job);
        }
        jobQueue.markJobComplete(job.id);
    } catch (Exception e) {
        jobQueue.markJobFailed(job.id);
    }
}
```

**Processing Details:**

**ProcessPaymentJob:**
1. Fetch payment from database
2. Simulate processing delay (5-10s or configurable)
3. Determine outcome: 90% success for UPI, 95% for card
4. Update payment status (success/failed)
5. Enqueue webhook delivery job

**ProcessRefundJob:**
1. Fetch refund from database
2. Verify payment is refundable
3. Simulate processing (3-5s)
4. Mark refund as processed
5. Trigger webhook

**DeliverWebhookJob:**
1. Fetch merchant webhook URL and secret
2. Generate HMAC-SHA256 signature
3. POST to webhook URL with signature header
4. Log attempt and response
5. If failed and attempts < 5: schedule retry
6. If 5+ attempts: mark as permanently failed

### 3. Redis Job Queue

**Data Structure:**

```
Redis Keys:
├── job_queue:pending_jobs        (List - jobs waiting)
├── job_queue:processing_jobs     (List - jobs being processed)
├── job_queue:completed_jobs      (List - completed jobs)
├── job_queue:failed_jobs         (List - failed jobs)
├── job:{jobId}                   (String - job data JSON)
└── worker:status                 (String - worker heartbeat timestamp)

Sample Job Structure:
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "type": "process_payment",
  "payload": "{\"paymentId\":\"pay_xyz\"}",
  "status": "pending",
  "createdAt": 1705315800000,
  "attempts": 0
}
```

**Operations:**
- `dequeue()`: RPOPLPUSH from pending to processing
- `markComplete()`: LREM from processing, LPUSH to completed
- `markFailed()`: LREM from processing, LPUSH to failed
- `getStats()`: LLEN on all queues

### 4. Database Schema

#### Merchants Table
```sql
merchants
├── id (UUID, PK)
├── email (unique)
├── api_key (unique)
├── api_secret
├── webhook_url
├── webhook_secret
└── timestamps
```

#### Orders Table
```sql
orders
├── id (VARCHAR 64, PK, format: order_*)
├── merchant_id (FK)
├── amount (BIGINT)
├── currency (default: INR)
├── receipt
├── status (pending/paid/cancelled)
└── timestamps
```

#### Payments Table
```sql
payments
├── id (VARCHAR 64, PK, format: pay_*)
├── order_id (FK)
├── merchant_id (FK)
├── amount (BIGINT)
├── currency
├── method (upi/card/etc)
├── vpa (for UPI)
├── status (pending/success/failed)
├── captured (BOOLEAN)
├── error_code
├── error_description
└── timestamps

Indexes:
├── merchant_id
├── order_id
└── status
```

#### Refunds Table
```sql
refunds
├── id (VARCHAR 64, PK, format: rfnd_*)
├── payment_id (FK)
├── merchant_id (FK)
├── amount (BIGINT)
├── reason (TEXT)
├── status (pending/processed/failed)
├── processed_at
└── created_at

Indexes:
├── payment_id
└── merchant_id
```

#### Webhook Logs Table
```sql
webhook_logs
├── id (UUID, PK)
├── merchant_id (FK)
├── event (VARCHAR 50)
├── payload (JSONB)
├── status (pending/success/failed)
├── attempts (INTEGER)
├── last_attempt_at
├── next_retry_at
├── response_code
├── response_body
└── created_at

Indexes:
├── merchant_id
├── status
└── next_retry_at (WHERE status='pending')
```

#### Idempotency Keys Table
```sql
idempotency_keys
├── key (VARCHAR 255, PK1)
├── merchant_id (UUID, PK2, FK)
├── response (JSONB)
├── created_at
└── expires_at (created_at + 24h)

Indexes:
└── merchant_id
```

## Data Flows

### Payment Processing Flow

```
1. Merchant creates order
   POST /api/v1/orders → 201 Created
   
2. Merchant initiates payment
   POST /api/v1/payments
   ├─ Validate credentials
   ├─ Fetch order
   ├─ Check idempotency key
   ├─ Create payment (status: pending)
   ├─ Enqueue ProcessPaymentJob
   ├─ Store idempotency key
   └─ Return 201 (status: pending)
   
3. Worker processes payment (async)
   ├─ Fetch payment from DB
   ├─ Sleep 5-10 seconds (or configurable)
   ├─ Randomize outcome (90% UPI, 95% card)
   ├─ Update payment (success/failed)
   ├─ Enqueue webhook delivery job
   └─ Mark job as complete
   
4. Worker delivers webhook (async)
   ├─ Fetch merchant and webhook URL
   ├─ Generate HMAC-SHA256 signature
   ├─ POST to webhook URL
   ├─ Log attempt
   ├─ If success (200-299): mark as success
   ├─ If failed and < 5 attempts: schedule retry
   └─ If 5+ attempts: mark as failed
   
5. Merchant receives webhook
   ├─ Verify X-Webhook-Signature header
   ├─ Parse event
   └─ Update order status
```

### Refund Flow

```
1. Merchant creates refund
   POST /api/v1/payments/{id}/refunds
   ├─ Validate credentials
   ├─ Fetch payment
   ├─ Verify payment status is 'success'
   ├─ Calculate total refunded amount
   ├─ Verify refund amount <= available amount
   ├─ Create refund (status: pending)
   ├─ Enqueue ProcessRefundJob
   └─ Return 201
   
2. Worker processes refund (async)
   ├─ Fetch refund from DB
   ├─ Verify payment is refundable
   ├─ Sleep 3-5 seconds
   ├─ Update refund (status: processed)
   ├─ Enqueue webhook delivery job
   └─ Mark job as complete
   
3. Worker delivers webhook
   ├─ (Same as payment webhook flow)
```

### Webhook Retry Flow

```
Failed Webhook Delivery (attempts: N)
    ↓
Log response (code, body)
    ↓
N >= 5?
├─ YES: Mark as 'failed', stop
└─ NO: Calculate next_retry_at
       ├─ Attempt 1 → 0 sec
       ├─ Attempt 2 → 1 min
       ├─ Attempt 3 → 5 min
       ├─ Attempt 4 → 30 min
       ├─ Attempt 5 → 2 hours
       └─ Update DB, set status: 'pending'

Later, worker checks:
    SELECT * FROM webhook_logs
    WHERE status = 'pending' AND next_retry_at <= NOW()
    ↓
Retry delivery (back to webhook delivery flow)
```

## Key Design Patterns

### 1. Asynchronous Processing
- **Pattern**: Producer-Consumer with Message Queue
- **Benefit**: Decouples payment initiation from processing
- **Implementation**: Redis lists for job queues

### 2. Idempotency
- **Pattern**: Idempotency Keys stored in database
- **Benefit**: Prevents duplicate charges from network retries
- **Scope**: Merchant ID + Request ID
- **Expiry**: 24 hours

### 3. HMAC Signatures
- **Pattern**: HMAC-SHA256 for webhook authentication
- **Benefit**: Secure, tamper-proof webhook delivery
- **Implementation**: Merchant secret key in database

### 4. Exponential Backoff Retry
- **Pattern**: Fixed interval retry schedule
- **Benefit**: Handles temporary merchant endpoint failures
- **Intervals**: 1min, 5min, 30min, 2hrs (over 5 attempts)
- **Persistence**: Stored in `next_retry_at` field

### 5. Separation of Concerns
- **Pattern**: Microservices-like architecture
- **Components**:
  - API: Request handling and validation
  - Worker: Long-running jobs
  - Database: State persistence
  - Redis: Job queuing

### 6. Test Mode Support
- **Pattern**: Environment variable-driven testing
- **Features**:
  - Configurable processing delays
  - Deterministic outcomes
  - Shorter retry intervals
  - Used for automated evaluation

## Security Considerations

### Authentication
- **Method**: API Key + API Secret (HTTP headers)
- **Scope**: Per-merchant credentials
- **Storage**: Hashed secrets in database
- **Transport**: HTTPS only (production)

### Authorization
- **Scope**: Merchant can only access own data
- **Validation**: Verify merchant_id in all operations
- **Isolation**: Database queries filtered by merchant_id

### Webhook Security
- **Signature**: HMAC-SHA256
- **Header**: X-Webhook-Signature
- **Verification**: Merchant must verify before processing
- **URL**: Must be HTTPS in production

### Idempotency
- **Prevention**: Duplicate charge prevention via idempotency keys
- **Scope**: Merchant ID + Request ID
- **Expiry**: 24-hour expiration to allow key reuse

### Data Protection
- **Database**: Encrypted connections (production)
- **Secrets**: Environment variables, not hardcoded
- **Logs**: Exclude sensitive data (credentials, card numbers)
- **API Responses**: Minimal data exposure

## Scalability Considerations

### Horizontal Scaling
1. **API Service**: Stateless, can run multiple instances
2. **Worker Service**: Can run multiple instances
   - Each instance consumes from same Redis queue
   - No coordination needed (atomic RPOPLPUSH)
3. **Database**: Requires read replicas for scaling
4. **Redis**: Can use clustering for high availability

### Vertical Scaling
1. **API Service**: Increase JVM heap, thread pools
2. **Worker Service**: Increase processing capacity
3. **Database**: More CPU, memory, storage
4. **Redis**: More memory for larger queue

### Performance Optimization
1. **Database Queries**:
   - Index on frequently queried columns
   - Batch operations where possible
   - Archive old webhook logs

2. **Redis**:
   - Persistence (RDB/AOF) for durability
   - Memory management (eviction policy)
   - Connection pooling (JedisPool)

3. **API**:
   - Response caching for read endpoints
   - Batch payment creation
   - Async response processing

4. **Worker**:
   - Configurable concurrency
   - Batch job processing
   - Circuit breaker for webhook delivery

## Monitoring and Observability

### Metrics to Track
1. **Job Queue Stats**
   - Pending jobs count
   - Processing jobs count
   - Completed jobs count
   - Failed jobs count

2. **Payment Metrics**
   - Payments created (rate)
   - Payment success rate
   - Average processing time
   - Payment errors by type

3. **Webhook Metrics**
   - Webhooks sent (rate)
   - Webhook success rate
   - Average delivery time
   - Webhook failures by reason

4. **Database Metrics**
   - Query execution time
   - Connection pool utilization
   - Slow query logs

5. **Infrastructure Metrics**
   - API response time (p50, p95, p99)
   - Error rate
   - CPU utilization
   - Memory utilization
   - Redis memory usage

### Health Checks
1. **API Service**: `/api/v1/health`
2. **Job Queue**: Query Redis and check responsiveness
3. **Database**: Run simple SELECT query
4. **Worker**: Check heartbeat timestamp in Redis

### Logging
1. **API Service**: Request/response logging, error tracking
2. **Worker**: Job processing logs, error details
3. **Database**: Query logs, slow queries
4. **Webhooks**: Delivery attempts, responses

## Disaster Recovery

### Backup Strategy
1. **Database**: Daily snapshots, WAL archiving
2. **Redis**: RDB snapshots, AOF persistence
3. **Application**: Version control (Git)

### Recovery Procedures
1. **Database Corruption**:
   - Restore from latest backup
   - Replay transaction logs
   - Verify data integrity

2. **Worker Failure**:
   - Restart worker service
   - Reprocesses jobs from Redis queue
   - No data loss (jobs persisted)

3. **Redis Data Loss**:
   - Job queue resets
   - Rebuild from database state
   - Manual job re-enqueuing if needed

## Deployment

### Production Checklist
- [ ] HTTPS/TLS enabled
- [ ] Database backups configured
- [ ] Redis persistence enabled
- [ ] Monitoring/alerting setup
- [ ] Log aggregation setup
- [ ] Secrets management (AWS Secrets Manager/Vault)
- [ ] Rate limiting enabled
- [ ] CORS policies configured
- [ ] Load balancer setup
- [ ] Auto-scaling policies
- [ ] Disaster recovery plan
- [ ] Security audit completed

### Kubernetes Deployment
```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: payment-gateway-api
spec:
  replicas: 3
  template:
    spec:
      containers:
      - name: api
        image: payment-gateway:latest
        resources:
          requests:
            memory: "512Mi"
            cpu: "500m"
          limits:
            memory: "1Gi"
            cpu: "1000m"

---
apiVersion: apps/v1
kind: Deployment
metadata:
  name: payment-gateway-worker
spec:
  replicas: 2
  template:
    spec:
      containers:
      - name: worker
        image: payment-gateway-worker:latest
        resources:
          requests:
            memory: "512Mi"
            cpu: "500m"
          limits:
            memory: "1Gi"
            cpu: "1000m"
```

## Testing Strategy

### Unit Tests
- Service layer: PaymentService, WebhookService
- Repository: Mock database queries
- Job processing: Mock external dependencies

### Integration Tests
- API endpoints: Full request/response cycle
- Database operations: Flyway migrations
- Redis operations: Job queue operations

### E2E Tests
- Complete payment flow: Create payment → Process → Webhook
- Refund flow: Create refund → Process → Webhook
- Retry logic: Failed webhook → Automatic retry

### Load Testing
- Concurrent payment creation (100s/sec)
- Job processing throughput (1000s jobs/sec)
- Webhook delivery under load
- Database query performance

## Conclusion

This architecture provides a scalable, reliable, and secure payment processing system suitable for production workloads. The separation of concerns, asynchronous processing, and comprehensive error handling make it resilient to failures and capable of handling high transaction volumes.
