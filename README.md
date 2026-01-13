# Async Payment Gateway - Production-Ready Implementation

A complete, scalable payment processing system with asynchronous job processing, webhook delivery, embeddable SDK, and refund management. Built with Java Spring Boot, React, Redis, and PostgreSQL.

## Features

### Core Functionality
- **Asynchronous Payment Processing**: Payments processed in background via Redis job queue
- **Webhook System**: Secure event delivery with HMAC-SHA256 signatures and automatic retries
- **Embeddable SDK**: JavaScript SDK for cross-origin payments via modal/iframe
- **Refund Management**: Full and partial refunds with async processing
- **Idempotency Support**: Prevent duplicate charges with 24-hour key expiration
- **Job Queue Status**: Real-time visibility into job queue state

### Architecture
- **Backend**: Java 17 with Spring Boot 3.2
- **Frontend**: React 18 for Dashboard and Checkout pages
- **Message Queue**: Redis with custom job queue implementation
- **Database**: PostgreSQL with Flyway migrations
- **Worker**: Separate worker service for background job processing

## Quick Start

### Prerequisites
- Docker & Docker Compose
- Java 17+ (for local development)
- Node.js 18+ (for frontend development)
- Maven 3.9+

### Running the Application

```bash
# Start all services
docker-compose up -d

# Wait for services to start (approximately 30 seconds)
sleep 30

# Verify services are running
curl http://localhost:8000/api/v1/health
docker-compose ps
```

### Access Points
- **API Server**: http://localhost:8000
- **Dashboard**: http://localhost:3000 (Credentials: `key_test_abc123` / `secret_test_xyz789`)
- **Checkout**: http://localhost:3001
- **Redis**: localhost:6379
- **PostgreSQL**: localhost:5432

## API Documentation

### Authentication
All API endpoints require these headers:
```
X-Api-Key: key_test_abc123
X-Api-Secret: secret_test_xyz789
```

### Create Payment
```bash
POST /api/v1/payments
Content-Type: application/json
X-Api-Key: key_test_abc123
X-Api-Secret: secret_test_xyz789
Idempotency-Key: unique_request_id_123 (optional)

{
  "order_id": "order_NXhj67fGH2jk9mPq",
  "method": "upi",
  "vpa": "user@paytm"
}
```

Response:
```json
{
  "id": "pay_H8sK3jD9s2L1pQr",
  "order_id": "order_NXhj67fGH2jk9mPq",
  "amount": 50000,
  "currency": "INR",
  "method": "upi",
  "vpa": "user@paytm",
  "status": "pending",
  "created_at": "2024-01-15T10:31:00Z"
}
```

### Capture Payment
```bash
POST /api/v1/payments/{payment_id}/capture
Content-Type: application/json

{
  "amount": 50000
}
```

### Create Refund
```bash
POST /api/v1/payments/{payment_id}/refunds
Content-Type: application/json

{
  "amount": 50000,
  "reason": "Customer requested refund"
}
```

### Get Refund
```bash
GET /api/v1/refunds/{refund_id}
```

### List Webhook Logs
```bash
GET /api/v1/webhooks?limit=10&offset=0
```

### Retry Webhook
```bash
POST /api/v1/webhooks/{webhook_id}/retry
```

### Job Queue Status
```bash
GET /api/v1/test/jobs/status
```

Response:
```json
{
  "pending": 5,
  "processing": 2,
  "completed": 100,
  "failed": 0,
  "worker_status": "running"
}
```

## Webhook System

### Events
- `payment.created` - Payment record created
- `payment.pending` - Payment in pending state
- `payment.success` - Payment successful
- `payment.failed` - Payment failed
- `refund.created` - Refund initiated
- `refund.processed` - Refund completed

### Webhook Payload Format
```json
{
  "event": "payment.success",
  "timestamp": 1705315870,
  "data": {
    "payment": {
      "id": "pay_H8sK3jD9s2L1pQr",
      "order_id": "order_NXhj67fGH2jk9mPq",
      "amount": 50000,
      "currency": "INR",
      "method": "upi",
      "status": "success",
      "created_at": "2024-01-15T10:31:00Z"
    }
  }
}
```

### Signature Verification
All webhooks are signed with HMAC-SHA256. Verify with:

```javascript
const crypto = require('crypto');

function verifyWebhook(payload, signature, secret) {
  const expectedSignature = crypto
    .createHmac('sha256', secret)
    .update(JSON.stringify(payload))
    .digest('hex');
  
  return signature === expectedSignature;
}

// Verify incoming webhook
const signature = req.headers['x-webhook-signature'];
if (!verifyWebhook(req.body, signature, 'whsec_test_abc123')) {
  return res.status(401).send('Invalid signature');
}
```

### Retry Logic
Webhooks are automatically retried up to 5 times:
- Attempt 1: Immediate
- Attempt 2: After 1 minute
- Attempt 3: After 5 minutes
- Attempt 4: After 30 minutes
- Attempt 5: After 2 hours

After 5 failed attempts, the webhook is marked as failed. Manual retry available via dashboard or API.

## Embeddable SDK

### Installation
Include the SDK in your website:

```html
<script src="http://localhost:3001/checkout.js"></script>
```

### Usage
```javascript
const checkout = new PaymentGateway({
  key: 'key_test_abc123',
  orderId: 'order_xyz',
  onSuccess: function(response) {
    console.log('Payment successful:', response.paymentId);
  },
  onFailure: function(error) {
    console.log('Payment failed:', error);
  },
  onClose: function() {
    console.log('Modal closed');
  }
});

// Open payment modal
checkout.open();
```

### Features
- Modal overlay with responsive design
- Iframe-based checkout to avoid redirect
- Cross-origin message passing for secure communication
- Auto-closing on success
- Customizable callbacks

## Database Schema

### Payments Table
```sql
CREATE TABLE payments (
  id VARCHAR(64) PRIMARY KEY,
  order_id VARCHAR(64) NOT NULL,
  merchant_id UUID NOT NULL,
  amount BIGINT NOT NULL,
  currency VARCHAR(3),
  method VARCHAR(20),
  vpa VARCHAR(255),
  status VARCHAR(20),
  captured BOOLEAN DEFAULT FALSE,
  error_code VARCHAR(100),
  error_description TEXT,
  created_at TIMESTAMP,
  updated_at TIMESTAMP
);
```

### Refunds Table
```sql
CREATE TABLE refunds (
  id VARCHAR(64) PRIMARY KEY,
  payment_id VARCHAR(64) NOT NULL,
  merchant_id UUID NOT NULL,
  amount BIGINT NOT NULL,
  reason TEXT,
  status VARCHAR(20),
  created_at TIMESTAMP,
  processed_at TIMESTAMP
);
```

### Webhook Logs Table
```sql
CREATE TABLE webhook_logs (
  id UUID PRIMARY KEY,
  merchant_id UUID NOT NULL,
  event VARCHAR(50),
  payload JSONB,
  status VARCHAR(20),
  attempts INTEGER,
  last_attempt_at TIMESTAMP,
  next_retry_at TIMESTAMP,
  response_code INTEGER,
  response_body TEXT,
  created_at TIMESTAMP
);
```

### Idempotency Keys Table
```sql
CREATE TABLE idempotency_keys (
  key VARCHAR(255) NOT NULL,
  merchant_id UUID NOT NULL,
  response JSONB,
  created_at TIMESTAMP,
  expires_at TIMESTAMP,
  PRIMARY KEY (key, merchant_id)
);
```

## Job Queue System

### Implementation
- **Queue Type**: Redis lists
- **Job Format**: JSON
- **Processing**: Single-threaded worker service
- **Persistence**: Data persisted in PostgreSQL

### Job Types
1. **ProcessPaymentJob**: Simulates payment processing with configured delay
2. **DeliverWebhookJob**: Sends webhook to merchant URL with signature
3. **ProcessRefundJob**: Processes refund with async delay

### Example Job Payload
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "type": "process_payment",
  "payload": "{\"paymentId\":\"pay_xyz\"}",
  "status": "pending",
  "createdAt": 1705315800000,
  "attempts": 0
}
```

## Environment Variables

### Backend
```env
DATABASE_URL=postgresql://gateway_user:gateway_pass@postgres:5432/payment_gateway
REDIS_URL=redis://redis:6379
REDIS_HOST=redis
REDIS_PORT=6379
TEST_MODE=false
TEST_PROCESSING_DELAY=1000
TEST_PAYMENT_SUCCESS=true
WEBHOOK_RETRY_INTERVALS_TEST=false
```

### Frontend
```env
REACT_APP_API_URL=http://localhost:8000
```

## Testing

### Test Credentials
- **API Key**: `key_test_abc123`
- **API Secret**: `secret_test_xyz789`
- **Webhook Secret**: `whsec_test_abc123`
- **Merchant Email**: `test@example.com`

### Test Mode
Enable deterministic testing:

```bash
docker-compose down
TEST_MODE=true TEST_PAYMENT_SUCCESS=true WEBHOOK_RETRY_INTERVALS_TEST=true docker-compose up -d
```

### Sample Test Flow
```bash
# 1. Create order
curl -X POST http://localhost:8000/api/v1/orders \
  -H "X-Api-Key: key_test_abc123" \
  -H "X-Api-Secret: secret_test_xyz789" \
  -H "Content-Type: application/json" \
  -d '{
    "amount": 50000,
    "currency": "INR",
    "receipt": "receipt_123"
  }'

# 2. Create payment
curl -X POST http://localhost:8000/api/v1/payments \
  -H "X-Api-Key: key_test_abc123" \
  -H "X-Api-Secret: secret_test_xyz789" \
  -H "Idempotency-Key: unique_123" \
  -H "Content-Type: application/json" \
  -d '{
    "order_id": "order_NXhj67fGH2jk9mPq",
    "method": "upi",
    "vpa": "user@paytm"
  }'

# 3. Check job queue status
curl http://localhost:8000/api/v1/test/jobs/status

# 4. Create refund (after payment succeeds)
curl -X POST http://localhost:8000/api/v1/payments/pay_H8sK3jD9s2L1pQr/refunds \
  -H "X-Api-Key: key_test_abc123" \
  -H "X-Api-Secret: secret_test_xyz789" \
  -H "Content-Type: application/json" \
  -d '{
    "amount": 25000,
    "reason": "Partial refund"
  }'
```

## Architecture Overview

### System Components
1. **API Service** (Port 8000)
   - Spring Boot REST API
   - Handles payment, refund, and order endpoints
   - Enqueues jobs to Redis

2. **Worker Service** (Background)
   - Consumes jobs from Redis
   - Processes payments, refunds, and webhooks
   - Updates database with results

3. **Dashboard** (Port 3000)
   - React-based management UI
   - Webhook configuration and logs
   - API documentation

4. **Checkout** (Port 3001)
   - React checkout page
   - Embeddable SDK
   - Modal/iframe for payments

5. **Redis** (Port 6379)
   - Job queue storage
   - Pending, processing, completed, failed lists

6. **PostgreSQL** (Port 5432)
   - Master data store
   - Payments, orders, refunds, webhooks, idempotency keys

### Data Flow - Payment Processing
```
1. POST /api/v1/payments
   ↓
2. Create Payment (status: pending)
   ↓
3. Enqueue ProcessPaymentJob to Redis
   ↓
4. Return immediately (201)
   ↓
5. Worker picks up job
   ↓
6. Simulate processing (5-10 seconds)
   ↓
7. Update Payment (status: success/failed)
   ↓
8. Enqueue DeliverWebhookJob
   ↓
9. Worker sends webhook to merchant
   ↓
10. Store webhook result (success/retry/failed)
```

### Data Flow - Webhook Retry
```
Webhook delivery fails
   ↓
Calculate next_retry_at based on attempt #
   ↓
Increment attempts, set status to 'pending'
   ↓
Worker checks for pending webhooks with next_retry_at <= now
   ↓
Retry delivery
   ↓
After 5 attempts → Mark as failed
```

## Deployment

### Production Considerations
1. **Environment Variables**: Use secrets management (AWS Secrets Manager, HashiCorp Vault)
2. **HTTPS/TLS**: Enable HTTPS for all endpoints
3. **API Authentication**: Implement OAuth 2.0 or JWT tokens
4. **Database Backups**: Configure automated PostgreSQL backups
5. **Redis Persistence**: Enable RDB or AOF for Redis durability
6. **Worker Scaling**: Run multiple worker instances with load balancing
7. **Monitoring**: Integrate with Prometheus, DataDog, or similar
8. **Logging**: Centralize logs with ELK Stack or CloudWatch
9. **Rate Limiting**: Implement request throttling
10. **CORS**: Configure appropriate CORS policies

## Troubleshooting

### Worker Not Processing Jobs
1. Check worker service is running: `docker-compose ps`
2. Check logs: `docker-compose logs worker`
3. Verify Redis connectivity: `docker-compose exec redis redis-cli ping`
4. Check job queue status: `curl http://localhost:8000/api/v1/test/jobs/status`

### Webhooks Not Being Delivered
1. Verify webhook URL is configured in dashboard
2. Check webhook logs for failed attempts
3. Review response code and body in webhook log
4. Ensure merchant webhook endpoint is accessible
5. Verify HMAC signature generation

### Payment Processing Stuck
1. Check database for payment record: `SELECT * FROM payments WHERE id = 'pay_xxx'`
2. Check if job exists in Redis: `docker-compose exec redis redis-cli lrange job_queue:pending_jobs 0 -1`
3. Review worker logs for errors
4. Check available disk space and memory

### Database Connection Issues
1. Verify PostgreSQL is running: `docker-compose exec postgres pg_isready`
2. Check connection string in application.properties
3. Verify database user credentials
4. Review PostgreSQL logs: `docker-compose logs postgres`

## Development

### Building Locally
```bash
# Backend
cd backend
mvn clean compile
mvn spring-boot:run  # Runs GatewayApplication
mvn exec:java -Dexec.mainClass="com.gateway.WorkerApplication"  # Runs worker

# Frontend
cd frontend/dashboard
npm install
npm start

cd frontend/checkout
npm install
npm start
```

### Code Structure
```
backend/
├── src/main/java/com/gateway/
│   ├── controller/     # REST endpoints
│   ├── model/          # JPA entities
│   ├── repository/     # Data access layer
│   ├── service/        # Business logic
│   ├── jobs/           # Job definitions
│   ├── workers/        # Job processors
│   ├── queue/          # Redis job queue
│   ├── config/         # Spring configuration
│   ├── GatewayApplication.java
│   └── WorkerApplication.java
├── src/main/resources/
│   ├── application.properties
│   └── db/migration/   # Flyway SQL migrations
├── Dockerfile
├── Dockerfile.worker
└── pom.xml

frontend/
├── dashboard/          # React dashboard UI
│   ├── src/
│   │   ├── pages/      # Page components
│   │   ├── App.jsx
│   │   └── index.js
│   └── Dockerfile
└── checkout/           # Checkout page and SDK
    ├── src/
    │   ├── sdk/        # PaymentGateway.js
    │   ├── App.jsx
    │   └── index.js
    └── Dockerfile
```

## License

This project is provided as-is for educational purposes.

## Support

For issues and questions:
1. Check the troubleshooting section
2. Review Docker logs: `docker-compose logs -f [service-name]`
3. Check database directly: `docker-compose exec postgres psql -U gateway_user -d payment_gateway`
4. Verify Redis: `docker-compose exec redis redis-cli`
