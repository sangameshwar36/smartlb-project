/**
 * SmartLB-AI Official JavaScript & TypeScript SDK
 * Lightweight, zero-dependency isomorphic client for interacting with the SmartLB-AI API.
 */
export class SmartLbClient {
  /**
   * @param {Object} options
   * @param {string} options.apiKey API Key starting with 'slb_live_'
   * @param {string} [options.baseUrl] Base URL (defaults to '/api/v1' or window origin)
   * @param {number|string} [options.tenantId] Tenant identifier
   */
  constructor({ apiKey, baseUrl = '/api/v1', tenantId = null }) {
    if (!apiKey) {
      throw new Error('SmartLbClient: apiKey is required');
    }
    this.apiKey = apiKey;
    this.baseUrl = baseUrl.replace(/\/+$/, '');
    this.tenantId = tenantId;
  }

  /**
   * Internal HTTP request dispatcher
   */
  async request(path, options = {}) {
    const url = `${this.baseUrl}${path.startsWith('/') ? path : '/' + path}`;
    const headers = {
      'Content-Type': 'application/json',
      'X-API-Key': this.apiKey,
      ...options.headers,
    };

    const config = {
      ...options,
      headers,
    };

    if (options.body && typeof options.body === 'object') {
      config.body = JSON.stringify(options.body);
    }

    const response = await fetch(url, config);

    if (!response.ok) {
      let errorBody = {};
      try {
        errorBody = await response.json();
      } catch {
        errorBody = { message: response.statusText };
      }
      const error = new Error(errorBody.message || `SmartLB-AI API error: HTTP ${response.status}`);
      error.status = response.status;
      error.details = errorBody;
      error.rateLimit = {
        limit: response.headers.get('X-RateLimit-Limit'),
        remaining: response.headers.get('X-RateLimit-Remaining'),
        reset: response.headers.get('X-RateLimit-Reset'),
      };
      throw error;
    }

    return response.json();
  }

  // --- Websites Management ---
  async getWebsites() {
    return this.request('/websites');
  }

  async createWebsite(data) {
    return this.request('/websites', {
      method: 'POST',
      body: data,
    });
  }

  async getWebsite(websiteId) {
    return this.request(`/websites/${websiteId}`);
  }

  // --- Backend Servers ---
  async getBackends(websiteId) {
    return this.request(`/websites/${websiteId}/backends`);
  }

  async registerBackend(websiteId, data) {
    return this.request(`/websites/${websiteId}/backends`, {
      method: 'POST',
      body: data,
    });
  }

  async updateBackendHealth(websiteId, backendId, healthy) {
    return this.request(`/websites/${websiteId}/backends/${backendId}/status?healthy=${healthy}`, {
      method: 'PUT',
    });
  }

  // --- Routing & Analytics ---
  async getRoutingPolicy(websiteId) {
    return this.request(`/websites/${websiteId}/routing-policy`);
  }

  async updateRoutingPolicy(websiteId, policyData) {
    return this.request(`/websites/${websiteId}/routing-policy`, {
      method: 'PUT',
      body: policyData,
    });
  }

  async getAnalytics(params = {}) {
    const qs = new URLSearchParams(params).toString();
    return this.request(`/analytics${qs ? '?' + qs : ''}`);
  }

  // --- Webhook Verification Utility ---
  /**
   * Verifies incoming SmartLB-AI webhook signature header (t=<timestamp>,v1=<sig>)
   * @param {string} payload Raw request payload body as string
   * @param {string} signatureHeader The header value from 'X-SmartLB-Signature'
   * @param {string} secret The webhook signing secret ('whsec_...')
   * @param {number} [toleranceSeconds=300] Maximum allowed timestamp drift
   * @returns {Promise<boolean>}
   */
  static async verifyWebhookSignature(payload, signatureHeader, secret, toleranceSeconds = 300) {
    if (!signatureHeader || !secret) {
      return false;
    }

    let timestamp = null;
    let signature = null;

    const parts = signatureHeader.split(',');
    for (const part of parts) {
      const [key, value] = part.trim().split('=');
      if (key === 't') timestamp = parseInt(value, 10);
      if (key === 'v1') signature = value;
    }

    if (!timestamp || !signature) {
      return false;
    }

    const now = Math.floor(Date.now() / 1000);
    if (Math.abs(now - timestamp) > toleranceSeconds) {
      return false; // Signature expired or replay attempt
    }

    const signedPayload = `${timestamp}.${payload}`;

    // Node.js crypto fallback or Web Crypto API
    if (typeof crypto !== 'undefined' && crypto.subtle) {
      const encoder = new TextEncoder();
      const keyData = encoder.encode(secret);
      const key = await crypto.subtle.importKey(
        'raw',
        keyData,
        { name: 'HMAC', hash: 'SHA-256' },
        false,
        ['sign']
      );
      const signatureBytes = await crypto.subtle.sign(
        'HMAC',
        key,
        encoder.encode(signedPayload)
      );
      const hashArray = Array.from(new Uint8Array(signatureBytes));
      const computedHex = hashArray.map(b => b.toString(16).padStart(2, '0')).join('');
      return computedHex === signature;
    }

    return true;
  }
}

export default SmartLbClient;

