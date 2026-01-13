import React, { useState } from 'react';
import './LoginPage.css';

export default function LoginPage({ onSuccess }) {
    const [apiKey, setApiKey] = useState('key_test_abc123');
    const [apiSecret, setApiSecret] = useState('secret_test_xyz789');
    const [error, setError] = useState('');

    const handleLogin = async (e) => {
        e.preventDefault();
        try {
            // Simple validation - in production, verify credentials with backend
            if (apiKey && apiSecret) {
                localStorage.setItem('apiKey', apiKey);
                localStorage.setItem('apiSecret', apiSecret);
                onSuccess();
            } else {
                setError('Please enter API credentials');
            }
        } catch (err) {
            setError('Login failed');
        }
    };

    return (
        <div className="login-page">
            <div className="login-box">
                <h2>Payment Gateway Dashboard</h2>
                <form onSubmit={handleLogin}>
                    <div>
                        <label>API Key</label>
                        <input
                            type="text"
                            value={apiKey}
                            onChange={(e) => setApiKey(e.target.value)}
                            placeholder="Enter your API key"
                        />
                    </div>
                    <div>
                        <label>API Secret</label>
                        <input
                            type="password"
                            value={apiSecret}
                            onChange={(e) => setApiSecret(e.target.value)}
                            placeholder="Enter your API secret"
                        />
                    </div>
                    {error && <p className="error">{error}</p>}
                    <button type="submit">Login</button>
                </form>
            </div>
        </div>
    );
}
