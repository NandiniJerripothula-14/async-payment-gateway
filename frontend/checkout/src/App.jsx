import React, { useState, useEffect } from 'react';
import './App.jsx';
import './checkout.css';

export default function App() {
    const [orderId, setOrderId] = useState('');
    const [apiKey, setApiKey] = useState('');
    const [paymentStatus, setPaymentStatus] = useState('');

    useEffect(() => {
        // Get parameters from URL
        const params = new URLSearchParams(window.location.search);
        const oId = params.get('order_id');
        const key = params.get('key');
        const embedded = params.get('embedded');

        if (oId) setOrderId(oId);
        if (key) setApiKey(key);

        if (embedded === 'true') {
            // Running in iframe
            document.body.style.margin = '0';
            document.body.style.padding = '0';
        }

        // Listen for messages from parent
        window.addEventListener('message', (event) => {
            console.log('Checkout received message:', event.data);
        });
    }, []);

    const handlePayment = async (method) => {
        try {
            setPaymentStatus('processing');

            // Create payment
            const response = await fetch('http://localhost:8000/api/v1/payments', {
                method: 'POST',
                headers: {
                    'X-Api-Key': apiKey,
                    'X-Api-Secret': 'secret_test_xyz789',
                    'Content-Type': 'application/json'
                },
                body: JSON.stringify({
                    order_id: orderId,
                    method: method,
                    vpa: method === 'upi' ? 'user@paytm' : undefined
                })
            });

            const payment = await response.json();

            if (response.ok) {
                setPaymentStatus('success');
                // Send message to parent window
                if (window.parent !== window) {
                    window.parent.postMessage({
                        type: 'payment_success',
                        data: {
                            paymentId: payment.id,
                            orderId: payment.order_id,
                            status: payment.status
                        }
                    }, '*');
                }
            } else {
                setPaymentStatus('failed');
                if (window.parent !== window) {
                    window.parent.postMessage({
                        type: 'payment_failed',
                        data: { error: payment.error }
                    }, '*');
                }
            }
        } catch (error) {
            console.error('Payment error:', error);
            setPaymentStatus('failed');
            if (window.parent !== window) {
                window.parent.postMessage({
                    type: 'payment_failed',
                    data: { error: error.message }
                }, '*');
            }
        }
    };

    return (
        <div className="checkout">
            <h2>Payment Checkout</h2>
            {paymentStatus === 'processing' && <p>Processing payment...</p>}
            {paymentStatus === 'success' && <p style={{ color: 'green' }}>Payment successful!</p>}
            {paymentStatus === 'failed' && <p style={{ color: 'red' }}>Payment failed. Please try again.</p>}
            
            {!paymentStatus && (
                <div>
                    <p>Order ID: {orderId}</p>
                    <button onClick={() => handlePayment('upi')}>Pay with UPI</button>
                    <button onClick={() => handlePayment('card')}>Pay with Card</button>
                </div>
            )}
        </div>
    );
}
