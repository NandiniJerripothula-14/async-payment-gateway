import React, { useState } from 'react';
import './checkout.css';
import WebhooksPage from './pages/WebhooksPage';
import DocsPage from './pages/DocsPage';
import OrdersPage from './pages/OrdersPage';
import LoginPage from './pages/LoginPage';

export default function App() {
    const [authenticated, setAuthenticated] = useState(false);
    const [currentPage, setCurrentPage] = useState('orders');

    if (!authenticated) {
        return <LoginPage onSuccess={() => setAuthenticated(true)} />;
    }

    return (
        <div className="app">
            <nav className="navbar">
                <h1>Payment Gateway Dashboard</h1>
                <ul>
                    <li><a href="#" onClick={() => setCurrentPage('orders')} className={currentPage === 'orders' ? 'active' : ''}>Orders</a></li>
                    <li><a href="#" onClick={() => setCurrentPage('webhooks')} className={currentPage === 'webhooks' ? 'active' : ''}>Webhooks</a></li>
                    <li><a href="#" onClick={() => setCurrentPage('docs')} className={currentPage === 'docs' ? 'active' : ''}>API Docs</a></li>
                </ul>
            </nav>

            <div className="content">
                {currentPage === 'orders' && <OrdersPage />}
                {currentPage === 'webhooks' && <WebhooksPage />}
                {currentPage === 'docs' && <DocsPage />}
            </div>
        </div>
    );
}
