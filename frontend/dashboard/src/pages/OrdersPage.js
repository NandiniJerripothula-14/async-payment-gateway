import React, { useState, useEffect } from 'react';

export default function OrdersPage() {
    const [orders, setOrders] = useState([]);
    const [loading, setLoading] = useState(false);

    useEffect(() => {
        fetchOrders();
    }, []);

    const fetchOrders = async () => {
        setLoading(true);
        try {
            const apiKey = localStorage.getItem('apiKey') || 'key_test_abc123';
            const apiSecret = localStorage.getItem('apiSecret') || 'secret_test_xyz789';
            
            const response = await fetch('/api/v1/orders', {
                headers: {
                    'X-Api-Key': apiKey,
                    'X-Api-Secret': apiSecret
                }
            });
            
            if (response.ok) {
                const data = await response.json();
                setOrders(data.orders || []);
            }
        } catch (error) {
            console.error('Error fetching orders:', error);
        } finally {
            setLoading(false);
        }
    };

    return (
        <div>
            <h2>Orders</h2>
            {loading && <p>Loading...</p>}
            {!loading && orders.length === 0 && <p>No orders found.</p>}
            {!loading && orders.length > 0 && (
                <table>
                    <thead>
                        <tr>
                            <th>Order ID</th>
                            <th>Amount</th>
                            <th>Currency</th>
                            <th>Status</th>
                            <th>Created At</th>
                        </tr>
                    </thead>
                    <tbody>
                        {orders.map((order) => (
                            <tr key={order.id}>
                                <td>{order.id}</td>
                                <td>{order.amount}</td>
                                <td>{order.currency}</td>
                                <td>{order.status}</td>
                                <td>{order.created_at}</td>
                            </tr>
                        ))}
                    </tbody>
                </table>
            )}
        </div>
    );
}
