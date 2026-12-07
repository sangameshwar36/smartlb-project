import React, { useState, useEffect, useMemo } from 'react';
import { useAuth } from '../context/AuthContext';
import developerApi from '../api/developerApi';
import {
  Key,
  Webhook,
  Code2,
  Activity,
  FileCode,
  List,
  Copy,
  Check,
  Plus,
  RefreshCw,
  Trash2,
  RotateCw,
  Send,
  AlertTriangle,
  CheckCircle2,
  XCircle,
  ExternalLink,
  Shield,
  Clock,
  Layers,
  Terminal,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const SCOPES_LIST = [
  { id: 'WEBSITE_READ', label: 'Websites (Read)' },
  { id: 'WEBSITE_WRITE', label: 'Websites (Write)' },
  { id: 'BACKEND_READ', label: 'Backends (Read)' },
  { id: 'BACKEND_WRITE', label: 'Backends (Write)' },
  { id: 'ANALYTICS_READ', label: 'Analytics (Read)' },
  { id: 'ROUTING_READ', label: 'Routing (Read)' },
  { id: 'ROUTING_WRITE', label: 'Routing (Write)' },
  { id: 'SCALING_READ', label: 'Scaling (Read)' },
  { id: 'SCALING_WRITE', label: 'Scaling (Write)' },
  { id: 'BILLING_READ', label: 'Billing (Read)' },
];

const WEBHOOK_EVENTS = [
  'backend.health.changed',
  'backend.failed',
  'backend.recovered',
  'website.created',
  'website.updated',
  'routing.strategy.changed',
  'scaling.started',
  'scaling.completed',
  'scaling.failed',
  'security.alert.created',
  'billing.payment.succeeded',
  'billing.payment.failed',
];

const DeveloperPortal = () => {
  const { user } = useAuth();
  const tenantId = user?.activeTenantId || user?.tenantId || 1;

  const [activeTab, setActiveTab] = useState('overview'); // overview, apikeys, webhooks, analytics, sdk, openapi, logs
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [copiedKey, setCopiedKey] = useState(null);

  // API Keys state
  const [apiKeys, setApiKeys] = useState([]);
  const [showCreateKeyModal, setShowCreateKeyModal] = useState(false);
  const [createdKeySecret, setCreatedKeySecret] = useState(null);
  const [keyFormData, setKeyFormData] = useState({
    name: '',
    description: '',
    scopes: ['WEBSITE_READ', 'BACKEND_READ', 'ANALYTICS_READ'],
    expiresInDays: 90,
    rateLimitRps: 60,
  });

  // Webhooks state
  const [webhooks, setWebhooks] = useState([]);
  const [deliveries, setDeliveries] = useState([]);
  const [showCreateWebhookModal, setShowCreateWebhookModal] = useState(false);
  const [createdWebhookSecret, setCreatedWebhookSecret] = useState(null);
  const [webhookFormData, setWebhookFormData] = useState({
    targetUrl: '',
    description: '',
    subscribedEvents: ['backend.health.changed', 'scaling.completed'],
  });

  // Analytics & Logs state
  const [analytics, setAnalytics] = useState(null);
  const [usageLogs, setUsageLogs] = useState([]);
  const [openApiSpec, setOpenApiSpec] = useState(null);
  const [sdkLanguage, setSdkLanguage] = useState('javascript');

  const copyToClipboard = (text, id) => {
    navigator.clipboard.writeText(text);
    setCopiedKey(id);
    setTimeout(() => setCopiedKey(null), 2500);
  };

  const loadData = async () => {
    setLoading(true);
    setError('');
    try {
      if (activeTab === 'overview' || activeTab === 'analytics') {
        const res = await developerApi.getAnalytics(tenantId, 7);
        setAnalytics(res.data);
      }
      if (activeTab === 'overview' || activeTab === 'apikeys') {
        const res = await developerApi.getApiKeys(tenantId);
        setApiKeys(res.data?.content || res.data || []);
      }
      if (activeTab === 'overview' || activeTab === 'webhooks') {
        const [whRes, delRes] = await Promise.all([
          developerApi.getWebhooks(tenantId),
          developerApi.getDeliveries(tenantId, { page: 0, size: 20 }),
        ]);
        setWebhooks(whRes.data?.content || whRes.data || []);
        setDeliveries(delRes.data?.content || delRes.data || []);
      }
      if (activeTab === 'openapi') {
        const res = await developerApi.getOpenApiSpec(tenantId);
        setOpenApiSpec(res.data);
      }
      if (activeTab === 'logs') {
        const res = await developerApi.getUsageLogs(tenantId, { page: 0, size: 30 });
        setUsageLogs(res.data?.content || res.data || []);
      }
    } catch (err) {
      console.error('Error loading developer portal data:', err);
      setError(err.response?.data?.message || 'Failed to load developer portal information.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [activeTab, tenantId]);

  // Handlers for API Keys
  const handleCreateApiKey = async (e) => {
    e.preventDefault();
    try {
      const res = await developerApi.createApiKey(tenantId, keyFormData);
      setCreatedKeySecret(res.data.rawApiKey);
      setSuccess('API key generated successfully!');
      setShowCreateKeyModal(false);
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to create API key');
    }
  };

  const handleRevokeKey = async (keyId) => {
    if (!window.confirm('Are you sure you want to revoke this API key? This action is immediate and cannot be undone.')) return;
    try {
      await developerApi.revokeApiKey(tenantId, keyId);
      setSuccess('API key revoked.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to revoke API key');
    }
  };

  const handleRotateKey = async (keyId) => {
    if (!window.confirm('Rotating this key will create a new secret and immediately invalidate the old secret. Continue?')) return;
    try {
      const res = await developerApi.rotateApiKey(tenantId, keyId);
      setCreatedKeySecret(res.data.rawApiKey);
      setSuccess('API key rotated. Save the new secret immediately.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to rotate API key');
    }
  };

  // Handlers for Webhooks
  const handleCreateWebhook = async (e) => {
    e.preventDefault();
    try {
      const res = await developerApi.createWebhook(tenantId, webhookFormData);
      setCreatedWebhookSecret(res.data.rawSigningSecret);
      setSuccess('Webhook endpoint registered.');
      setShowCreateWebhookModal(false);
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to register webhook');
    }
  };

  const handleTestPing = async (webhookId) => {
    try {
      await developerApi.sendTestPing(tenantId, webhookId);
      setSuccess('Test ping dispatched. Check delivery logs below.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to send test ping');
    }
  };

  const handleDeleteWebhook = async (webhookId) => {
    if (!window.confirm('Delete this webhook endpoint?')) return;
    try {
      await developerApi.deleteWebhook(tenantId, webhookId);
      setSuccess('Webhook endpoint deleted.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to delete webhook');
    }
  };

  const handleRetryDelivery = async (deliveryId) => {
    try {
      await developerApi.retryDelivery(tenantId, deliveryId);
      setSuccess('Webhook retry dispatched.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to retry delivery');
    }
  };

  return (
    <div style={{ padding: '24px 32px', maxWidth: '1440px', margin: '0 auto', color: 'var(--text-primary)' }}>
      {/* Header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '24px' }}>
        <div>
          <h1 style={{ fontSize: '1.8rem', fontWeight: 700, margin: '0 0 6px 0', display: 'flex', alignItems: 'center', gap: '10px' }}>
            <Terminal color="var(--primary)" size={28} /> Developer Platform & API Management
          </h1>
          <p style={{ color: 'var(--text-secondary)', margin: 0 }}>
            Programmatic access keys, Webhook subscriptions, OpenAPI 3.0 specs, and SDK integrations.
          </p>
        </div>
        <button
          onClick={loadData}
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: '8px',
            padding: '8px 16px',
            borderRadius: 'var(--radius-sm)',
            border: '1px solid var(--border-color)',
            background: 'var(--bg-secondary)',
            color: 'var(--text-primary)',
            cursor: 'pointer',
          }}
        >
          <RefreshCw size={16} className={loading ? 'animate-spin' : ''} /> Refresh
        </button>
      </div>

      {error && <Alert type="error" message={error} onClose={() => setError('')} style={{ marginBottom: '16px' }} />}
      {success && <Alert type="success" message={success} onClose={() => setSuccess('')} style={{ marginBottom: '16px' }} />}

      {/* Secret Modals for Displaying Raw Secrets Once */}
      {createdKeySecret && (
        <div style={{
          backgroundColor: '#0f172a',
          border: '1px solid #3b82f6',
          borderRadius: '8px',
          padding: '20px',
          marginBottom: '24px',
          boxShadow: '0 4px 14px rgba(59, 130, 246, 0.25)',
        }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px', color: '#60a5fa', fontWeight: 600, marginBottom: '8px' }}>
            <Shield size={20} /> Generated API Key (Save it now!)
          </div>
          <p style={{ fontSize: '0.88rem', color: '#cbd5e1', margin: '0 0 12px 0' }}>
            For your security, this raw key will <strong>never be shown again</strong>. Store it safely in an environment variable or secrets vault.
          </p>
          <div style={{
            display: 'flex',
            alignItems: 'center',
            backgroundColor: '#1e293b',
            padding: '10px 14px',
            borderRadius: '6px',
            gap: '12px',
          }}>
            <code style={{ fontFamily: 'monospace', fontSize: '1rem', color: '#38bdf8', flex: 1, wordBreak: 'break-all' }}>
              {createdKeySecret}
            </code>
            <button
              onClick={() => copyToClipboard(createdKeySecret, 'api-secret')}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '6px',
                padding: '8px 14px',
                borderRadius: '6px',
                border: 'none',
                background: '#3b82f6',
                color: '#fff',
                cursor: 'pointer',
                fontWeight: 600,
              }}
            >
              {copiedKey === 'api-secret' ? <Check size={16} /> : <Copy size={16} />}
              {copiedKey === 'api-secret' ? 'Copied' : 'Copy Key'}
            </button>
            <button
              onClick={() => setCreatedKeySecret(null)}
              style={{
                padding: '8px 14px',
                borderRadius: '6px',
                border: '1px solid #475569',
                background: 'transparent',
                color: '#94a3b8',
                cursor: 'pointer',
              }}
            >
              Done
            </button>
          </div>
        </div>
      )}

      {createdWebhookSecret && (
        <div style={{
          backgroundColor: '#0f172a',
          border: '1px solid #10b981',
          borderRadius: '8px',
          padding: '20px',
          marginBottom: '24px',
          boxShadow: '0 4px 14px rgba(16, 185, 129, 0.25)',
        }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px', color: '#34d399', fontWeight: 600, marginBottom: '8px' }}>
            <Webhook size={20} /> Webhook Signing Secret (HMAC-SHA256)
          </div>
          <p style={{ fontSize: '0.88rem', color: '#cbd5e1', margin: '0 0 12px 0' }}>
            Use this secret to verify incoming webhooks via the <code>X-SmartLB-Signature</code> header.
          </p>
          <div style={{
            display: 'flex',
            alignItems: 'center',
            backgroundColor: '#1e293b',
            padding: '10px 14px',
            borderRadius: '6px',
            gap: '12px',
          }}>
            <code style={{ fontFamily: 'monospace', fontSize: '1rem', color: '#10b981', flex: 1, wordBreak: 'break-all' }}>
              {createdWebhookSecret}
            </code>
            <button
              onClick={() => copyToClipboard(createdWebhookSecret, 'wh-secret')}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '6px',
                padding: '8px 14px',
                borderRadius: '6px',
                border: 'none',
                background: '#10b981',
                color: '#fff',
                cursor: 'pointer',
                fontWeight: 600,
              }}
            >
              {copiedKey === 'wh-secret' ? <Check size={16} /> : <Copy size={16} />}
              {copiedKey === 'wh-secret' ? 'Copied' : 'Copy Secret'}
            </button>
            <button
              onClick={() => setCreatedWebhookSecret(null)}
              style={{
                padding: '8px 14px',
                borderRadius: '6px',
                border: '1px solid #475569',
                background: 'transparent',
                color: '#94a3b8',
                cursor: 'pointer',
              }}
            >
              Done
            </button>
          </div>
        </div>
      )}

      {/* Navigation Tabs */}
      <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--border-color)', marginBottom: '24px', overflowX: 'auto' }}>
        {[
          { id: 'overview', label: 'Overview & Quickstart', icon: Terminal },
          { id: 'apikeys', label: 'API Keys', icon: Key },
          { id: 'webhooks', label: 'Webhooks & Events', icon: Webhook },
          { id: 'analytics', label: 'Usage & Rate Limits', icon: Activity },
          { id: 'sdk', label: 'SDK & Code Examples', icon: Code2 },
          { id: 'openapi', label: 'OpenAPI Spec', icon: FileCode },
          { id: 'logs', label: 'Activity Logs', icon: List },
        ].map((tab) => {
          const Icon = tab.icon;
          const isActive = activeTab === tab.id;
          return (
            <button
              key={tab.id}
              onClick={() => setActiveTab(tab.id)}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                padding: '12px 18px',
                border: 'none',
                background: 'none',
                borderBottom: isActive ? '2px solid var(--primary)' : '2px solid transparent',
                color: isActive ? 'var(--primary)' : 'var(--text-secondary)',
                fontWeight: isActive ? 600 : 500,
                cursor: 'pointer',
                whiteSpace: 'nowrap',
                transition: 'all 0.2s',
              }}
            >
              <Icon size={18} /> {tab.label}
            </button>
          );
        })}
      </div>

      {/* TAB 1: OVERVIEW & QUICKSTART */}
      {activeTab === 'overview' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
          {/* Quick Metrics Cards */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: '16px' }}>
            <div style={{ background: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
              <div style={{ color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Total API Requests (7d)</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, margin: '8px 0 4px 0', color: 'var(--primary)' }}>
                {analytics?.totalRequests?.toLocaleString() || '0'}
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                Avg Latency: {analytics?.averageLatencyMs ? `${analytics.averageLatencyMs.toFixed(1)} ms` : '—'}
              </div>
            </div>
            <div style={{ background: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
              <div style={{ color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Active API Keys</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, margin: '8px 0 4px 0', color: '#10b981' }}>
                {apiKeys.filter((k) => !k.revoked).length}
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                Total registered: {apiKeys.length}
              </div>
            </div>
            <div style={{ background: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
              <div style={{ color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Webhook Subscriptions</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, margin: '8px 0 4px 0', color: '#8b5cf6' }}>
                {webhooks.filter((w) => w.active).length}
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                Success rate: {deliveries.length > 0 ? `${Math.round((deliveries.filter(d => d.status === 'SUCCESS').length / deliveries.length) * 100)}%` : '100%'}
              </div>
            </div>
            <div style={{ background: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
              <div style={{ color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Rate Limit Violations (429)</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, margin: '8px 0 4px 0', color: analytics?.rateLimitViolations > 0 ? '#ef4444' : '#10b981' }}>
                {analytics?.rateLimitViolations || 0}
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                Enforced by token bucket limiter
              </div>
            </div>
          </div>

          {/* Quickstart Guide Card */}
          <div style={{ background: 'var(--bg-secondary)', padding: '24px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
            <h3 style={{ margin: '0 0 12px 0', fontSize: '1.2rem', display: 'flex', alignItems: 'center', gap: '8px' }}>
              <Terminal size={20} color="var(--primary)" /> API Quickstart & Authentication
            </h3>
            <p style={{ color: 'var(--text-secondary)', lineHeight: 1.6, margin: '0 0 16px 0' }}>
              All programmatic API requests must be authenticated using an API Key. You can pass the key in either the <code>X-API-Key</code> custom header or as a Bearer token in the standard <code>Authorization</code> header.
            </p>

            <div style={{ background: '#0f172a', borderRadius: '8px', padding: '16px', position: 'relative' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
                <span style={{ fontSize: '0.8rem', color: '#94a3b8', textTransform: 'uppercase', letterSpacing: '0.05em' }}>cURL Quickstart</span>
                <button
                  onClick={() => copyToClipboard('curl -X GET "https://api.smartlb.ai/api/v1/websites" \\\n  -H "X-API-Key: slb_live_your_key_here" \\\n  -H "Content-Type: application/json"', 'curl-quick')}
                  style={{ background: 'transparent', border: 'none', color: '#38bdf8', cursor: 'pointer', display: 'flex', alignItems: 'center', gap: '4px', fontSize: '0.85rem' }}
                >
                  {copiedKey === 'curl-quick' ? <Check size={14} /> : <Copy size={14} />} {copiedKey === 'curl-quick' ? 'Copied' : 'Copy'}
                </button>
              </div>
              <pre style={{ margin: 0, fontFamily: 'monospace', color: '#e2e8f0', fontSize: '0.9rem', overflowX: 'auto' }}>
{`curl -X GET "https://api.smartlb.ai/api/v1/websites" \\
  -H "X-API-Key: slb_live_your_key_here" \\
  -H "Content-Type: application/json"`}
              </pre>
            </div>
          </div>
        </div>
      )}

      {/* TAB 2: API KEYS */}
      {activeTab === 'apikeys' && (
        <div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
            <h3 style={{ margin: 0, fontSize: '1.2rem' }}>Programmatic API Keys</h3>
            <button
              onClick={() => setShowCreateKeyModal(true)}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                padding: '10px 18px',
                borderRadius: '6px',
                background: 'var(--primary)',
                color: '#fff',
                border: 'none',
                fontWeight: 600,
                cursor: 'pointer',
              }}
            >
              <Plus size={18} /> Generate New API Key
            </button>
          </div>

          <div style={{ background: 'var(--bg-secondary)', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)', overflow: 'hidden' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)', background: 'rgba(255,255,255,0.02)' }}>
                  <th style={{ padding: '14px 18px', color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Name & Prefix</th>
                  <th style={{ padding: '14px 18px', color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Scopes</th>
                  <th style={{ padding: '14px 18px', color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Rate Limit</th>
                  <th style={{ padding: '14px 18px', color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Created / Expires</th>
                  <th style={{ padding: '14px 18px', color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Status</th>
                  <th style={{ padding: '14px 18px', color: 'var(--text-secondary)', fontSize: '0.85rem', textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {apiKeys.length === 0 ? (
                  <tr>
                    <td colSpan={6} style={{ padding: '32px', textAlign: 'center', color: 'var(--text-muted)' }}>
                      No API keys generated yet. Click "Generate New API Key" to create your first programmatic token.
                    </td>
                  </tr>
                ) : (
                  apiKeys.map((key) => (
                    <tr key={key.id} style={{ borderBottom: '1px solid var(--border-color)', opacity: key.revoked ? 0.6 : 1 }}>
                      <td style={{ padding: '14px 18px' }}>
                        <div style={{ fontWeight: 600 }}>{key.name}</div>
                        <div style={{ fontFamily: 'monospace', fontSize: '0.8rem', color: 'var(--primary)' }}>{key.keyPrefix}</div>
                      </td>
                      <td style={{ padding: '14px 18px' }}>
                        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px', maxWidth: '280px' }}>
                          {key.scopes && Array.from(key.scopes).map((sc) => (
                            <span key={sc} style={{ fontSize: '0.72rem', padding: '2px 6px', borderRadius: '4px', background: 'rgba(99,102,241,0.15)', color: '#818cf8' }}>
                              {sc}
                            </span>
                          ))}
                        </div>
                      </td>
                      <td style={{ padding: '14px 18px', fontSize: '0.88rem' }}>
                        {key.rateLimitRps ? `${key.rateLimitRps} RPS` : 'Default'}
                      </td>
                      <td style={{ padding: '14px 18px', fontSize: '0.82rem', color: 'var(--text-muted)' }}>
                        <div>Created: {key.createdAt ? new Date(key.createdAt).toLocaleDateString() : '—'}</div>
                        <div>Expires: {key.expiresAt ? new Date(key.expiresAt).toLocaleDateString() : 'Never'}</div>
                      </td>
                      <td style={{ padding: '14px 18px' }}>
                        {key.revoked ? (
                          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', color: '#ef4444', fontSize: '0.82rem', fontWeight: 600 }}>
                            <XCircle size={14} /> Revoked
                          </span>
                        ) : (
                          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', color: '#10b981', fontSize: '0.82rem', fontWeight: 600 }}>
                            <CheckCircle2 size={14} /> Active
                          </span>
                        )}
                      </td>
                      <td style={{ padding: '14px 18px', textAlign: 'right' }}>
                        {!key.revoked && (
                          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px' }}>
                            <button
                              onClick={() => handleRotateKey(key.id)}
                              title="Rotate Key"
                              style={{
                                display: 'flex',
                                alignItems: 'center',
                                gap: '4px',
                                padding: '6px 10px',
                                borderRadius: '4px',
                                border: '1px solid var(--border-color)',
                                background: 'transparent',
                                color: 'var(--text-secondary)',
                                cursor: 'pointer',
                                fontSize: '0.8rem',
                              }}
                            >
                              <RotateCw size={13} /> Rotate
                            </button>
                            <button
                              onClick={() => handleRevokeKey(key.id)}
                              title="Revoke Key"
                              style={{
                                display: 'flex',
                                alignItems: 'center',
                                gap: '4px',
                                padding: '6px 10px',
                                borderRadius: '4px',
                                border: '1px solid rgba(239, 68, 68, 0.3)',
                                background: 'rgba(239, 68, 68, 0.1)',
                                color: '#ef4444',
                                cursor: 'pointer',
                                fontSize: '0.8rem',
                              }}
                            >
                              <Trash2 size={13} /> Revoke
                            </button>
                          </div>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* TAB 3: WEBHOOKS & EVENTS */}
      {activeTab === 'webhooks' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div>
              <h3 style={{ margin: 0, fontSize: '1.2rem' }}>Outgoing Webhook Subscriptions</h3>
              <p style={{ margin: '4px 0 0 0', color: 'var(--text-secondary)', fontSize: '0.88rem' }}>
                Receive real-time notifications for infrastructure health changes, autoscaling, and security events.
              </p>
            </div>
            <button
              onClick={() => setShowCreateWebhookModal(true)}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                padding: '10px 18px',
                borderRadius: '6px',
                background: 'var(--primary)',
                color: '#fff',
                border: 'none',
                fontWeight: 600,
                cursor: 'pointer',
              }}
            >
              <Plus size={18} /> Add Webhook Endpoint
            </button>
          </div>

          {/* Webhooks Table */}
          <div style={{ background: 'var(--bg-secondary)', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)', overflow: 'hidden' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)', background: 'rgba(255,255,255,0.02)' }}>
                  <th style={{ padding: '14px 18px', color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Destination URL</th>
                  <th style={{ padding: '14px 18px', color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Subscribed Events</th>
                  <th style={{ padding: '14px 18px', color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Status / Failures</th>
                  <th style={{ padding: '14px 18px', color: 'var(--text-secondary)', fontSize: '0.85rem', textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {webhooks.length === 0 ? (
                  <tr>
                    <td colSpan={4} style={{ padding: '32px', textAlign: 'center', color: 'var(--text-muted)' }}>
                      No webhooks configured. Click "Add Webhook Endpoint" to subscribe to automated events.
                    </td>
                  </tr>
                ) : (
                  webhooks.map((wh) => (
                    <tr key={wh.id} style={{ borderBottom: '1px solid var(--border-color)' }}>
                      <td style={{ padding: '14px 18px' }}>
                        <div style={{ fontFamily: 'monospace', fontWeight: 600, color: 'var(--text-primary)' }}>{wh.targetUrl}</div>
                        {wh.description && <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>{wh.description}</div>}
                      </td>
                      <td style={{ padding: '14px 18px' }}>
                        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px', maxWidth: '360px' }}>
                          {wh.subscribedEvents && Array.from(wh.subscribedEvents).map((ev) => (
                            <span key={ev} style={{ fontSize: '0.72rem', padding: '2px 6px', borderRadius: '4px', background: 'rgba(16,185,129,0.15)', color: '#34d399' }}>
                              {ev}
                            </span>
                          ))}
                        </div>
                      </td>
                      <td style={{ padding: '14px 18px' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                          {wh.active ? (
                            <span style={{ color: '#10b981', fontSize: '0.82rem', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '4px' }}>
                              <CheckCircle2 size={14} /> Active
                            </span>
                          ) : (
                            <span style={{ color: '#ef4444', fontSize: '0.82rem', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '4px' }}>
                              <XCircle size={14} /> Suspended
                            </span>
                          )}
                          {wh.failureCount > 0 && (
                            <span style={{ fontSize: '0.75rem', color: '#f59e0b' }}>
                              ({wh.failureCount} fails)
                            </span>
                          )}
                        </div>
                      </td>
                      <td style={{ padding: '14px 18px', textAlign: 'right' }}>
                        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px' }}>
                          <button
                            onClick={() => handleTestPing(wh.id)}
                            style={{
                              display: 'flex',
                              alignItems: 'center',
                              gap: '4px',
                              padding: '6px 12px',
                              borderRadius: '4px',
                              border: '1px solid var(--border-color)',
                              background: 'transparent',
                              color: 'var(--primary)',
                              cursor: 'pointer',
                              fontSize: '0.8rem',
                              fontWeight: 500,
                            }}
                          >
                            <Send size={13} /> Test Ping
                          </button>
                          <button
                            onClick={() => handleDeleteWebhook(wh.id)}
                            style={{
                              display: 'flex',
                              alignItems: 'center',
                              padding: '6px 8px',
                              borderRadius: '4px',
                              border: '1px solid rgba(239, 68, 68, 0.3)',
                              background: 'rgba(239, 68, 68, 0.1)',
                              color: '#ef4444',
                              cursor: 'pointer',
                            }}
                          >
                            <Trash2 size={13} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>

          {/* Delivery Logs */}
          <div style={{ marginTop: '16px' }}>
            <h4 style={{ margin: '0 0 12px 0', fontSize: '1.1rem' }}>Recent Webhook Deliveries</h4>
            <div style={{ background: 'var(--bg-secondary)', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)', overflow: 'hidden' }}>
              <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
                <thead>
                  <tr style={{ borderBottom: '1px solid var(--border-color)', background: 'rgba(255,255,255,0.02)' }}>
                    <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem' }}>Timestamp</th>
                    <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem' }}>Event</th>
                    <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem' }}>HTTP Status</th>
                    <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem' }}>Attempts</th>
                    <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem' }}>Response Summary</th>
                    <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem', textAlign: 'right' }}>Action</th>
                  </tr>
                </thead>
                <tbody>
                  {deliveries.length === 0 ? (
                    <tr>
                      <td colSpan={6} style={{ padding: '24px', textAlign: 'center', color: 'var(--text-muted)' }}>
                        No delivery attempts logged yet.
                      </td>
                    </tr>
                  ) : (
                    deliveries.map((del) => (
                      <tr key={del.id} style={{ borderBottom: '1px solid var(--border-color)' }}>
                        <td style={{ padding: '12px 16px', fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                          {new Date(del.dispatchedAt).toLocaleTimeString()}
                        </td>
                        <td style={{ padding: '12px 16px', fontSize: '0.85rem', fontWeight: 600 }}>
                          {del.eventType}
                        </td>
                        <td style={{ padding: '12px 16px' }}>
                          <span style={{
                            fontSize: '0.75rem',
                            fontWeight: 700,
                            padding: '2px 6px',
                            borderRadius: '4px',
                            background: del.status === 'SUCCESS' ? 'rgba(16,185,129,0.15)' : 'rgba(239,68,68,0.15)',
                            color: del.status === 'SUCCESS' ? '#10b981' : '#ef4444',
                          }}>
                            {del.responseStatusCode ? `${del.responseStatusCode} ${del.status}` : del.status}
                          </span>
                        </td>
                        <td style={{ padding: '12px 16px', fontSize: '0.85rem' }}>
                          {del.attemptCount}
                        </td>
                        <td style={{ padding: '12px 16px', fontSize: '0.78rem', color: 'var(--text-muted)', maxWidth: '300px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                          {del.responseBodySnippet || '—'}
                        </td>
                        <td style={{ padding: '12px 16px', textAlign: 'right' }}>
                          {del.status === 'FAILED' && (
                            <button
                              onClick={() => handleRetryDelivery(del.id)}
                              style={{
                                padding: '4px 8px',
                                borderRadius: '4px',
                                border: '1px solid var(--border-color)',
                                background: 'transparent',
                                color: 'var(--text-secondary)',
                                cursor: 'pointer',
                                fontSize: '0.75rem',
                              }}
                            >
                              Retry
                            </button>
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* TAB 4: USAGE & RATE LIMITS */}
      {activeTab === 'analytics' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '20px' }}>
            {/* Endpoints Breakdown */}
            <div style={{ background: 'var(--bg-secondary)', padding: '24px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
              <h4 style={{ margin: '0 0 16px 0', fontSize: '1rem', color: 'var(--text-secondary)' }}>Top API Endpoints</h4>
              {analytics?.requestsByEndpoint && Object.keys(analytics.requestsByEndpoint).length > 0 ? (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                  {Object.entries(analytics.requestsByEndpoint).map(([ep, count]) => (
                    <div key={ep} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                      <code style={{ fontSize: '0.85rem', color: 'var(--text-primary)' }}>{ep}</code>
                      <span style={{ fontSize: '0.85rem', fontWeight: 600, color: 'var(--primary)' }}>{count}</span>
                    </div>
                  ))}
                </div>
              ) : (
                <div style={{ color: 'var(--text-muted)', fontSize: '0.88rem' }}>No endpoint traffic recorded yet.</div>
              )}
            </div>

            {/* Status Codes Breakdown */}
            <div style={{ background: 'var(--bg-secondary)', padding: '24px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
              <h4 style={{ margin: '0 0 16px 0', fontSize: '1rem', color: 'var(--text-secondary)' }}>Status Code Distribution</h4>
              {analytics?.requestsByStatusCode && Object.keys(analytics.requestsByStatusCode).length > 0 ? (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                  {Object.entries(analytics.requestsByStatusCode).map(([code, count]) => (
                    <div key={code} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                      <span style={{
                        fontSize: '0.85rem',
                        fontWeight: 600,
                        color: code.startsWith('2') ? '#10b981' : code.startsWith('4') ? '#f59e0b' : '#ef4444'
                      }}>
                        HTTP {code}
                      </span>
                      <span style={{ fontSize: '0.85rem', fontWeight: 600 }}>{count}</span>
                    </div>
                  ))}
                </div>
              ) : (
                <div style={{ color: 'var(--text-muted)', fontSize: '0.88rem' }}>No status code logs recorded.</div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* TAB 5: SDK & CODE EXAMPLES */}
      {activeTab === 'sdk' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          {/* Sub-tabs for Language */}
          <div style={{ display: 'flex', gap: '8px' }}>
            {[
              { id: 'javascript', label: 'JavaScript / TypeScript SDK' },
              { id: 'curl', label: 'cURL' },
              { id: 'python', label: 'Python' },
              { id: 'java', label: 'Java' },
            ].map((lang) => (
              <button
                key={lang.id}
                onClick={() => setSdkLanguage(lang.id)}
                style={{
                  padding: '8px 16px',
                  borderRadius: '6px',
                  border: '1px solid var(--border-color)',
                  background: sdkLanguage === lang.id ? 'var(--primary)' : 'var(--bg-secondary)',
                  color: sdkLanguage === lang.id ? '#fff' : 'var(--text-secondary)',
                  cursor: 'pointer',
                  fontWeight: 500,
                }}
              >
                {lang.label}
              </button>
            ))}
          </div>

          <div style={{ background: '#0f172a', borderRadius: '8px', padding: '20px', border: '1px solid #1e293b' }}>
            {sdkLanguage === 'javascript' && (
              <div>
                <h4 style={{ margin: '0 0 12px 0', color: '#38bdf8' }}>SmartLB-AI Official JavaScript / TypeScript SDK</h4>
                <p style={{ color: '#94a3b8', fontSize: '0.88rem', margin: '0 0 16px 0' }}>
                  Install via npm or import directly from <code>src/sdk/smartlb-sdk.js</code>.
                </p>
                <pre style={{ margin: 0, fontFamily: 'monospace', color: '#e2e8f0', fontSize: '0.88rem', overflowX: 'auto', lineHeight: 1.5 }}>
{`import { SmartLbClient } from './sdk/smartlb-sdk';

const client = new SmartLbClient({
  apiKey: process.env.SMARTLB_API_KEY,
  baseUrl: 'https://api.smartlb.ai/api/v1'
});

// 1. List websites
const websites = await client.getWebsites();
console.log('Registered websites:', websites);

// 2. Register a new backend server
const newBackend = await client.registerBackend(websites[0].id, {
  ipAddress: '10.0.4.15',
  port: 8080,
  weight: 5
});

// 3. Verify incoming webhook signatures
const isValid = await SmartLbClient.verifyWebhookSignature(
  rawRequestBody,
  req.headers['x-smartlb-signature'],
  process.env.SMARTLB_WEBHOOK_SECRET
);`}
                </pre>
              </div>
            )}

            {sdkLanguage === 'curl' && (
              <div>
                <h4 style={{ margin: '0 0 12px 0', color: '#38bdf8' }}>cURL API Requests</h4>
                <pre style={{ margin: 0, fontFamily: 'monospace', color: '#e2e8f0', fontSize: '0.88rem', overflowX: 'auto', lineHeight: 1.5 }}>
{`# 1. Authenticate with X-API-Key header
curl -X GET "https://api.smartlb.ai/api/v1/websites" \\
  -H "X-API-Key: slb_live_your_key_here"

# 2. Or authenticate using Bearer token
curl -X GET "https://api.smartlb.ai/api/v1/websites/1/backends" \\
  -H "Authorization: Bearer slb_live_your_key_here"

# 3. Create a new website
curl -X POST "https://api.smartlb.ai/api/v1/websites" \\
  -H "X-API-Key: slb_live_your_key_here" \\
  -H "Content-Type: application/json" \\
  -d '{
    "domain": "app.example.com",
    "loadBalancingAlgorithm": "WEIGHTED_ROUND_ROBIN"
  }'`}
                </pre>
              </div>
            )}

            {sdkLanguage === 'python' && (
              <div>
                <h4 style={{ margin: '0 0 12px 0', color: '#38bdf8' }}>Python (requests + hmac verification)</h4>
                <pre style={{ margin: 0, fontFamily: 'monospace', color: '#e2e8f0', fontSize: '0.88rem', overflowX: 'auto', lineHeight: 1.5 }}>
{`import hmac
import hashlib
import time
import requests

API_KEY = "slb_live_your_key_here"
BASE_URL = "https://api.smartlb.ai/api/v1"

headers = {
    "X-API-Key": API_KEY,
    "Content-Type": "application/json"
}

# Fetch websites
res = requests.get(f"{BASE_URL}/websites", headers=headers)
print("Websites:", res.json())

# Webhook signature verification function
def verify_webhook(payload: str, signature_header: str, secret: str, tolerance: int = 300) -> bool:
    parts = dict(x.split("=") for x in signature_header.split(","))
    ts = int(parts.get("t", 0))
    expected_sig = parts.get("v1", "")

    if abs(time.time() - ts) > tolerance:
        return False

    signed_payload = f"{ts}.{payload}".encode("utf-8")
    computed = hmac.new(secret.encode("utf-8"), signed_payload, hashlib.sha256).hexdigest()
    return hmac.compare_digest(computed, expected_sig)`}
                </pre>
              </div>
            )}

            {sdkLanguage === 'java' && (
              <div>
                <h4 style={{ margin: '0 0 12px 0', color: '#38bdf8' }}>Java (java.net.http.HttpClient)</h4>
                <pre style={{ margin: 0, fontFamily: 'monospace', color: '#e2e8f0', fontSize: '0.88rem', overflowX: 'auto', lineHeight: 1.5 }}>
{`import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class SmartLbExample {
    public static void main(String[] args) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("https://api.smartlb.ai/api/v1/websites"))
            .header("X-API-Key", "slb_live_your_key_here")
            .header("Accept", "application/json")
            .GET()
            .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        System.out.println("Response Status: " + response.statusCode());
        System.out.println("Payload: " + response.body());
    }
}`}
                </pre>
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 6: OPENAPI 3.0 SPEC */}
      {activeTab === 'openapi' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h3 style={{ margin: 0, fontSize: '1.2rem' }}>OpenAPI 3.0 Specification</h3>
            <button
              onClick={() => {
                const blob = new Blob([JSON.stringify(openApiSpec, null, 2)], { type: 'application/json' });
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = 'smartlb-ai-openapi.json';
                a.click();
              }}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                padding: '8px 16px',
                borderRadius: '6px',
                border: '1px solid var(--border-color)',
                background: 'var(--bg-secondary)',
                color: 'var(--text-primary)',
                cursor: 'pointer',
              }}
            >
              <ExternalLink size={16} /> Download JSON
            </button>
          </div>

          <div style={{ background: '#0f172a', borderRadius: '8px', padding: '20px', border: '1px solid #1e293b' }}>
            <pre style={{ margin: 0, fontFamily: 'monospace', color: '#e2e8f0', fontSize: '0.85rem', overflowX: 'auto', maxHeight: '500px' }}>
              {openApiSpec ? JSON.stringify(openApiSpec, null, 2) : 'Loading specification...'}
            </pre>
          </div>
        </div>
      )}

      {/* TAB 7: ACTIVITY LOGS */}
      {activeTab === 'logs' && (
        <div>
          <h3 style={{ margin: '0 0 16px 0', fontSize: '1.2rem' }}>Real-Time API Activity Records</h3>
          <div style={{ background: 'var(--bg-secondary)', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)', overflow: 'hidden' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)', background: 'rgba(255,255,255,0.02)' }}>
                  <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem' }}>Timestamp</th>
                  <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem' }}>Method / Endpoint</th>
                  <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem' }}>Status</th>
                  <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem' }}>Latency</th>
                  <th style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.82rem' }}>Client IP</th>
                </tr>
              </thead>
              <tbody>
                {usageLogs.length === 0 ? (
                  <tr>
                    <td colSpan={5} style={{ padding: '24px', textAlign: 'center', color: 'var(--text-muted)' }}>
                      No API invocations recorded in this period.
                    </td>
                  </tr>
                ) : (
                  usageLogs.map((log) => (
                    <tr key={log.id} style={{ borderBottom: '1px solid var(--border-color)' }}>
                      <td style={{ padding: '12px 16px', fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                        {new Date(log.timestamp).toLocaleTimeString()}
                      </td>
                      <td style={{ padding: '12px 16px' }}>
                        <span style={{ fontWeight: 600, color: 'var(--primary)', marginRight: '6px' }}>{log.httpMethod}</span>
                        <code style={{ fontSize: '0.85rem' }}>{log.endpoint}</code>
                      </td>
                      <td style={{ padding: '12px 16px' }}>
                        <span style={{
                          fontSize: '0.75rem',
                          fontWeight: 700,
                          padding: '2px 6px',
                          borderRadius: '4px',
                          background: log.statusCode >= 200 && log.statusCode < 300 ? 'rgba(16,185,129,0.15)' : 'rgba(239,68,68,0.15)',
                          color: log.statusCode >= 200 && log.statusCode < 300 ? '#10b981' : '#ef4444',
                        }}>
                          {log.statusCode}
                        </span>
                      </td>
                      <td style={{ padding: '12px 16px', fontSize: '0.82rem' }}>
                        {log.latencyMs} ms
                      </td>
                      <td style={{ padding: '12px 16px', fontSize: '0.82rem', fontFamily: 'monospace', color: 'var(--text-muted)' }}>
                        {log.clientIp || '—'}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* CREATE API KEY MODAL */}
      {showCreateKeyModal && (
        <Modal isOpen={showCreateKeyModal} title="Generate New API Key" onClose={() => setShowCreateKeyModal(false)}>
          <form onSubmit={handleCreateApiKey} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', fontWeight: 600 }}>Key Name</label>
              <input
                type="text"
                required
                placeholder="e.g. CI/CD Pipeline Key"
                value={keyFormData.name}
                onChange={(e) => setKeyFormData({ ...keyFormData, name: e.target.value })}
                style={{ width: '100%', padding: '10px', borderRadius: '6px', border: '1px solid var(--border-color)', background: 'var(--bg-primary)', color: 'var(--text-primary)' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', fontWeight: 600 }}>Description</label>
              <input
                type="text"
                placeholder="Optional description of usage"
                value={keyFormData.description}
                onChange={(e) => setKeyFormData({ ...keyFormData, description: e.target.value })}
                style={{ width: '100%', padding: '10px', borderRadius: '6px', border: '1px solid var(--border-color)', background: 'var(--bg-primary)', color: 'var(--text-primary)' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', fontWeight: 600 }}>Scopes & Permissions</label>
              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '8px', maxHeight: '160px', overflowY: 'auto' }}>
                {SCOPES_LIST.map((sc) => (
                  <label key={sc.id} style={{ display: 'flex', alignItems: 'center', gap: '6px', fontSize: '0.82rem', cursor: 'pointer' }}>
                    <input
                      type="checkbox"
                      checked={keyFormData.scopes.includes(sc.id)}
                      onChange={(e) => {
                        const next = e.target.checked
                          ? [...keyFormData.scopes, sc.id]
                          : keyFormData.scopes.filter((s) => s !== sc.id);
                        setKeyFormData({ ...keyFormData, scopes: next });
                      }}
                    />
                    {sc.label}
                  </label>
                ))}
              </div>
            </div>
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
              <div>
                <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', fontWeight: 600 }}>Expiration (Days)</label>
                <select
                  value={keyFormData.expiresInDays}
                  onChange={(e) => setKeyFormData({ ...keyFormData, expiresInDays: parseInt(e.target.value) })}
                  style={{ width: '100%', padding: '10px', borderRadius: '6px', border: '1px solid var(--border-color)', background: 'var(--bg-primary)', color: 'var(--text-primary)' }}
                >
                  <option value={30}>30 Days</option>
                  <option value={60}>60 Days</option>
                  <option value={90}>90 Days</option>
                  <option value={365}>1 Year</option>
                </select>
              </div>
              <div>
                <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', fontWeight: 600 }}>Rate Limit (RPS)</label>
                <input
                  type="number"
                  min="1"
                  max="1000"
                  value={keyFormData.rateLimitRps}
                  onChange={(e) => setKeyFormData({ ...keyFormData, rateLimitRps: parseInt(e.target.value) })}
                  style={{ width: '100%', padding: '10px', borderRadius: '6px', border: '1px solid var(--border-color)', background: 'var(--bg-primary)', color: 'var(--text-primary)' }}
                />
              </div>
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '12px' }}>
              <button
                type="button"
                onClick={() => setShowCreateKeyModal(false)}
                style={{ padding: '8px 16px', borderRadius: '6px', border: '1px solid var(--border-color)', background: 'transparent', color: 'var(--text-secondary)', cursor: 'pointer' }}
              >
                Cancel
              </button>
              <button
                type="submit"
                style={{ padding: '8px 16px', borderRadius: '6px', border: 'none', background: 'var(--primary)', color: '#fff', fontWeight: 600, cursor: 'pointer' }}
              >
                Generate Key
              </button>
            </div>
          </form>
        </Modal>
      )}

      {/* CREATE WEBHOOK MODAL */}
      {showCreateWebhookModal && (
        <Modal isOpen={showCreateWebhookModal} title="Add Webhook Endpoint" onClose={() => setShowCreateWebhookModal(false)}>
          <form onSubmit={handleCreateWebhook} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', fontWeight: 600 }}>Destination URL</label>
              <input
                type="url"
                required
                placeholder="https://your-domain.com/webhooks/smartlb"
                value={webhookFormData.targetUrl}
                onChange={(e) => setWebhookFormData({ ...webhookFormData, targetUrl: e.target.value })}
                style={{ width: '100%', padding: '10px', borderRadius: '6px', border: '1px solid var(--border-color)', background: 'var(--bg-primary)', color: 'var(--text-primary)' }}
              />
              <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '4px' }}>
                Must be an active public HTTPS/HTTP URL. Private IP subnets and localhost are blocked by SSRF filters.
              </div>
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', fontWeight: 600 }}>Description</label>
              <input
                type="text"
                placeholder="e.g. Production Slack Alert Integration"
                value={webhookFormData.description}
                onChange={(e) => setWebhookFormData({ ...webhookFormData, description: e.target.value })}
                style={{ width: '100%', padding: '10px', borderRadius: '6px', border: '1px solid var(--border-color)', background: 'var(--bg-primary)', color: 'var(--text-primary)' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', fontWeight: 600 }}>Subscribed Events</label>
              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '8px', maxHeight: '160px', overflowY: 'auto' }}>
                {WEBHOOK_EVENTS.map((ev) => (
                  <label key={ev} style={{ display: 'flex', alignItems: 'center', gap: '6px', fontSize: '0.82rem', cursor: 'pointer' }}>
                    <input
                      type="checkbox"
                      checked={webhookFormData.subscribedEvents.includes(ev)}
                      onChange={(e) => {
                        const next = e.target.checked
                          ? [...webhookFormData.subscribedEvents, ev]
                          : webhookFormData.subscribedEvents.filter((s) => s !== ev);
                        setWebhookFormData({ ...webhookFormData, subscribedEvents: next });
                      }}
                    />
                    {ev}
                  </label>
                ))}
              </div>
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '12px' }}>
              <button
                type="button"
                onClick={() => setShowCreateWebhookModal(false)}
                style={{ padding: '8px 16px', borderRadius: '6px', border: '1px solid var(--border-color)', background: 'transparent', color: 'var(--text-secondary)', cursor: 'pointer' }}
              >
                Cancel
              </button>
              <button
                type="submit"
                style={{ padding: '8px 16px', borderRadius: '6px', border: 'none', background: 'var(--primary)', color: '#fff', fontWeight: 600, cursor: 'pointer' }}
              >
                Register Webhook
              </button>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
};

export default DeveloperPortal;
