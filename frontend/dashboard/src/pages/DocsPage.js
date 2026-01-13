import React from 'react';

export default function DocsPage() {
    return (
        <div data-test-id="api-docs" style={{ maxWidth: '800px', margin: '0 auto', padding: '20px' }}>
            <h2>Integration Guide</h2>
            
            <section data-test-id="section-create-order" style={{ marginBottom: '40px' }}>
                <h3>1. Create Order</h3>
                <pre data-test-id="code-snippet-create-order" style={{ background: '#f5f5f5', padding: '15px', borderRadius: '4px', overflow: 'auto' }}>
<code>{`curl -X POST http://localhost:8000/api/v1/orders \\
  -H "X-Api-Key: key_test_abc123" \\
  -H "X-Api-Secret: secret_test_xyz789" \\
  -H "Content-Type: application/json" \\
  -d '{
    "amount": 50000,
    "currency": "INR",
    "receipt": "receipt_123"
  }'`}</code>
                </pre>
                <p>This creates a new order that can be paid using the payment gateway.</p>
            </section>
            
            <section data-test-id="section-sdk-integration" style={{ marginBottom: '40px' }}>
                <h3>2. SDK Integration</h3>
                <pre data-test-id="code-snippet-sdk" style={{ background: '#f5f5f5', padding: '15px', borderRadius: '4px', overflow: 'auto' }}>
<code>{`<script src="http://localhost:3001/checkout.js"></script>
<script>
const checkout = new PaymentGateway({
  key: 'key_test_abc123',
  orderId: 'order_xyz',
  onSuccess: (response) => {
    console.log('Payment ID:', response.paymentId);
  },
  onFailure: (error) => {
    console.log('Error:', error);
  }
});
checkout.open();
</script>`}</code>
                </pre>
                <p>Include the SDK in your website and create a new PaymentGateway instance to handle payments.</p>
            </section>
            
            <section data-test-id="section-webhook-verification" style={{ marginBottom: '40px' }}>
                <h3>3. Verify Webhook Signature</h3>
                <pre data-test-id="code-snippet-webhook" style={{ background: '#f5f5f5', padding: '15px', borderRadius: '4px', overflow: 'auto' }}>
<code>{`const crypto = require('crypto');

function verifyWebhook(payload, signature, secret) {
  const expectedSignature = crypto
    .createHmac('sha256', secret)
    .update(JSON.stringify(payload))
    .digest('hex');
  
  return signature === expectedSignature;
}

// Usage
const isValid = verifyWebhook(req.body, req.headers['x-webhook-signature'], 'whsec_test_abc123');
if (!isValid) {
  return res.status(401).send('Invalid signature');
}

console.log('Webhook verified:', req.body.event);`}</code>
                </pre>
                <p>Always verify the webhook signature to ensure the webhook came from our server.</p>
            </section>

            <section data-test-id="section-payment-endpoints" style={{ marginBottom: '40px' }}>
                <h3>4. Payment Endpoints</h3>
                <h4>Create Payment</h4>
                <pre data-test-id="code-snippet-create-payment" style={{ background: '#f5f5f5', padding: '15px', borderRadius: '4px', overflow: 'auto' }}>
<code>{`POST /api/v1/payments
Header: X-Api-Key: key_test_abc123
Header: X-Api-Secret: secret_test_xyz789
Header: Idempotency-Key: unique_key_123

{
  "order_id": "order_NXhj67fGH2jk9mPq",
  "method": "upi",
  "vpa": "user@paytm"
}`}</code>
                </pre>

                <h4>Capture Payment</h4>
                <pre style={{ background: '#f5f5f5', padding: '15px', borderRadius: '4px', overflow: 'auto' }}>
<code>{`POST /api/v1/payments/{payment_id}/capture
Header: X-Api-Key: key_test_abc123
Header: X-Api-Secret: secret_test_xyz789

{
  "amount": 50000
}`}</code>
                </pre>

                <h4>Create Refund</h4>
                <pre style={{ background: '#f5f5f5', padding: '15px', borderRadius: '4px', overflow: 'auto' }}>
<code>{`POST /api/v1/payments/{payment_id}/refunds
Header: X-Api-Key: key_test_abc123
Header: X-Api-Secret: secret_test_xyz789

{
  "amount": 50000,
  "reason": "Customer requested refund"
}`}</code>
                </pre>
            </section>

            <section data-test-id="section-webhook-events" style={{ marginBottom: '40px' }}>
                <h3>5. Webhook Events</h3>
                <p>The following events are triggered:</p>
                <ul>
                    <li><code>payment.created</code> - When payment record is created</li>
                    <li><code>payment.pending</code> - When payment enters pending state</li>
                    <li><code>payment.success</code> - When payment succeeds</li>
                    <li><code>payment.failed</code> - When payment fails</li>
                    <li><code>refund.created</code> - When refund is initiated</li>
                    <li><code>refund.processed</code> - When refund completes</li>
                </ul>
            </section>
        </div>
    );
}
