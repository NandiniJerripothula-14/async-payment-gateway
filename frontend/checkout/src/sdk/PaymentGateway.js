class PaymentGateway {
    constructor(options) {
        if (!options.key) {
            throw new Error('API key is required');
        }
        if (!options.orderId) {
            throw new Error('Order ID is required');
        }

        this.key = options.key;
        this.orderId = options.orderId;
        this.onSuccess = options.onSuccess || (() => {});
        this.onFailure = options.onFailure || (() => {});
        this.onClose = options.onClose || (() => {});
        this.apiUrl = options.apiUrl || 'http://localhost:8000';
        this.checkoutUrl = options.checkoutUrl || 'http://localhost:3001';
        
        this.modal = null;
        this.iframe = null;
        this.messageListener = null;
    }

    open() {
        // Create modal overlay
        const modalHtml = `
            <div id="payment-gateway-modal" data-test-id="payment-modal" style="position: fixed; top: 0; left: 0; width: 100%; height: 100%; background: rgba(0, 0, 0, 0.5); display: flex; align-items: center; justify-content: center; z-index: 9999;">
                <div class="modal-content" style="position: relative; width: 90%; max-width: 500px; background: white; border-radius: 8px; box-shadow: 0 4px 6px rgba(0, 0, 0, 0.1);">
                    <button 
                        data-test-id="close-modal-button" 
                        class="close-button" 
                        style="position: absolute; top: 10px; right: 10px; background: none; border: none; font-size: 24px; cursor: pointer; z-index: 10000;"
                    >
                        ×
                    </button>
                    <iframe 
                        data-test-id="payment-iframe"
                        src="${this.checkoutUrl}/checkout?order_id=${this.orderId}&embedded=true&key=${this.key}"
                        style="width: 100%; height: 500px; border: none; border-radius: 8px; display: block;"
                    ></iframe>
                </div>
            </div>
        `;

        // Create modal element
        const modalContainer = document.createElement('div');
        modalContainer.innerHTML = modalHtml;
        this.modal = modalContainer.firstElementChild;
        
        // Add close button handler
        const closeButton = this.modal.querySelector('[data-test-id="close-modal-button"]');
        closeButton.addEventListener('click', () => this.close());

        // Attach modal to body
        document.body.appendChild(this.modal);

        // Set up message listener for iframe communication
        this.messageListener = (event) => this.handleMessage(event);
        window.addEventListener('message', this.messageListener);
    }

    handleMessage(event) {
        // In production, validate event.origin
        const data = event.data;

        if (data.type === 'payment_success') {
            this.onSuccess(data.data);
            this.close();
        } else if (data.type === 'payment_failed') {
            this.onFailure(data.data);
        } else if (data.type === 'close_modal') {
            this.close();
        }
    }

    close() {
        if (this.modal) {
            document.body.removeChild(this.modal);
            this.modal = null;
        }
        
        if (this.messageListener) {
            window.removeEventListener('message', this.messageListener);
            this.messageListener = null;
        }

        this.onClose();
    }
}

// Expose globally
window.PaymentGateway = PaymentGateway;
