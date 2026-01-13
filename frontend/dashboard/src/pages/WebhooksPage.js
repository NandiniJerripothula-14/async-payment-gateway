import React, { useState, useEffect } from 'react';

export default function WebhooksPage() {
    const [webhookUrl, setWebhookUrl] = useState('');
    const [webhookSecret, setWebhookSecret] = useState('whsec_test_abc123');
    const [webhookLogs, setWebhookLogs] = useState([]);
    const [loading, setLoading] = useState(false);

    useEffect(() => {
        fetchWebhookLogs();
    }, []);

    const fetchWebhookLogs = async () => {
        setLoading(true);
        try {
            const response = await fetch('/api/v1/webhooks?limit=10&offset=0', {
                headers: {
                    'X-Api-Key': 'key_test_abc123',
                    'X-Api-Secret': 'secret_test_xyz789'
                }
            });
            const data = await response.json();
            setWebhookLogs(data.data || []);
        } catch (error) {
            console.error('Error fetching webhook logs:', error);
        } finally {
            setLoading(false);
        }
    };

    const handleSaveWebhook = async (e) => {
        e.preventDefault();
        // This would save webhook configuration to backend
        console.log('Saving webhook:', { webhookUrl, webhookSecret });
    };

    const handleRegenerateSecret = () => {
        const newSecret = 'whsec_' + Math.random().toString(36).substring(2, 15);
        setWebhookSecret(newSecret);
    };

    const handleRetryWebhook = async (webhookId) => {
        try {
            const response = await fetch(`/api/v1/webhooks/${webhookId}/retry`, {
                method: 'POST',
                headers: {
                    'X-Api-Key': 'key_test_abc123',
                    'X-Api-Secret': 'secret_test_xyz789'
                }
            });
            if (response.ok) {
                fetchWebhookLogs(); // Refresh logs
            }
        } catch (error) {
            console.error('Error retrying webhook:', error);
        }
    };

    return (
        <div data-test-id="webhook-config">
            <h2>Webhook Configuration</h2>
            
            <form data-test-id="webhook-config-form" onSubmit={handleSaveWebhook}>
                <div style={{ marginBottom: '20px' }}>
                    <label style={{ display: 'block', marginBottom: '8px', fontWeight: 'bold' }}>Webhook URL</label>
                    <input 
                        data-test-id="webhook-url-input"
                        type="url"
                        placeholder="https://yoursite.com/webhook"
                        value={webhookUrl}
                        onChange={(e) => setWebhookUrl(e.target.value)}
                        style={{ width: '100%', padding: '8px', borderRadius: '4px', border: '1px solid #ccc' }}
                    />
                </div>
                
                <div style={{ marginBottom: '20px' }}>
                    <label style={{ display: 'block', marginBottom: '8px', fontWeight: 'bold' }}>Webhook Secret</label>
                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                        <span data-test-id="webhook-secret" style={{ padding: '8px', background: '#f0f0f0', borderRadius: '4px', flex: 1 }}>
                            {webhookSecret}
                        </span>
                        <button 
                            data-test-id="regenerate-secret-button"
                            type="button"
                            onClick={handleRegenerateSecret}
                            style={{ padding: '8px 16px', background: '#007bff', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer' }}
                        >
                            Regenerate
                        </button>
                    </div>
                </div>
                
                <button 
                    data-test-id="save-webhook-button" 
                    type="submit"
                    style={{ padding: '10px 20px', background: '#28a745', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer', marginRight: '10px' }}
                >
                    Save Configuration
                </button>
                
                <button 
                    data-test-id="test-webhook-button" 
                    type="button"
                    style={{ padding: '10px 20px', background: '#17a2b8', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer' }}
                >
                    Send Test Webhook
                </button>
            </form>

            <h3 style={{ marginTop: '40px' }}>Webhook Logs</h3>
            <table data-test-id="webhook-logs-table" style={{ width: '100%', borderCollapse: 'collapse', marginTop: '20px' }}>
                <thead>
                    <tr style={{ background: '#f5f5f5', borderBottom: '2px solid #ddd' }}>
                        <th style={{ padding: '12px', textAlign: 'left' }}>Event</th>
                        <th style={{ padding: '12px', textAlign: 'left' }}>Status</th>
                        <th style={{ padding: '12px', textAlign: 'left' }}>Attempts</th>
                        <th style={{ padding: '12px', textAlign: 'left' }}>Last Attempt</th>
                        <th style={{ padding: '12px', textAlign: 'left' }}>Response Code</th>
                        <th style={{ padding: '12px', textAlign: 'left' }}>Actions</th>
                    </tr>
                </thead>
                <tbody>
                    {webhookLogs.map((log) => (
                        <tr key={log.id} data-test-id="webhook-log-item" data-webhook-id={log.id} style={{ borderBottom: '1px solid #ddd' }}>
                            <td data-test-id="webhook-event" style={{ padding: '12px' }}>{log.event}</td>
                            <td data-test-id="webhook-status" style={{ padding: '12px' }}>{log.status}</td>
                            <td data-test-id="webhook-attempts" style={{ padding: '12px' }}>{log.attempts}</td>
                            <td data-test-id="webhook-last-attempt" style={{ padding: '12px' }}>
                                {log.last_attempt_at ? new Date(log.last_attempt_at).toLocaleString() : '-'}
                            </td>
                            <td data-test-id="webhook-response-code" style={{ padding: '12px' }}>{log.response_code || '-'}</td>
                            <td style={{ padding: '12px' }}>
                                <button 
                                    data-test-id="retry-webhook-button"
                                    data-webhook-id={log.id}
                                    onClick={() => handleRetryWebhook(log.id)}
                                    style={{ padding: '6px 12px', background: '#ffc107', color: 'black', border: 'none', borderRadius: '4px', cursor: 'pointer' }}
                                >
                                    Retry
                                </button>
                            </td>
                        </tr>
                    ))}
                </tbody>
            </table>

            {loading && <p>Loading...</p>}
            {!loading && webhookLogs.length === 0 && <p>No webhook logs found.</p>}
        </div>
    );
}
