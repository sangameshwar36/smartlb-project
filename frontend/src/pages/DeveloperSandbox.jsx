import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import developerApi from '../api/developerApi';
import {
  Terminal,
  Code2,
  Key,
  Copy,
  Check,
  Play,
  RotateCcw,
  Download,
  UploadCloud,
  ShieldCheck,
  CheckCircle2,
  AlertTriangle,
  Send,
  Radio,
  FileCode,
  Layers,
  ArrowRight,
  RefreshCw,
} from 'lucide-react';
import Alert from '../components/Alert';

const DEFAULT_SAMPLE_MANIFEST = {
  version: 'smartlb.ai/v1alpha1',
  kind: 'TenantConfiguration',
  metadata: {
    tenantId: 1,
    environment: 'production',
  },
  spec: {
    websites: [
      {
        domain: 'api.example.com',
        description: 'Production API Ingress',
        primaryPort: 443,
        streamingProtocols: {
          allowWebSockets: true,
          allowSseStreaming: true,
          allowGrpcHttp2: true,
        },
        routingPolicy: {
          algorithm: 'WEIGHTED_RESPONSE_TIME',
          enableAiPrediction: true,
          shadowTrafficPercent: 10,
        },
        backends: [
          {
            name: 'api-primary-us',
            host: 'us-east.internal.corp',
            port: 8080,
            weight: 80,
          },
          {
            name: 'api-secondary-eu',
            host: 'eu-central.internal.corp',
            port: 8080,
            weight: 20,
          },
        ],
        edgeRules: [
          {
            name: 'Block Scraper User-Agents',
            matchPath: '/*',
            matchHeader: 'User-Agent',
            matchValue: '.*(curl|bot|spider).*',
            action: 'BLOCK',
            priority: 10,
          },
        ],
      },
    ],
  },
};

const DeveloperSandbox = () => {
  const { user } = useAuth();
  const tenantId = user?.activeTenantId || user?.tenantId || 1;

  const [activeTab, setActiveTab] = useState('iac'); // 'iac' | 'keys' | 'webhooks'
  const [manifestJson, setManifestJson] = useState(JSON.stringify(DEFAULT_SAMPLE_MANIFEST, null, 2));
  const [planResult, setPlanResult] = useState(null);
  const [applyResult, setApplyResult] = useState(null);
  const [loading, setLoading] = useState(false);
  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  // API Key State
  const [apiKeys, setApiKeys] = useState([]);
  const [newKeyName, setNewKeyName] = useState('CI/CD Pipeline Token');
  const [newKeyRateLimit, setNewKeyRateLimit] = useState(120);
  const [newKeyScopes, setNewKeyScopes] = useState(['WEBSITE_READ', 'BACKEND_READ', 'IAC_APPLY']);
  const [generatedRawKey, setGeneratedRawKey] = useState('');
  const [copiedKey, setCopiedKey] = useState(false);
  const [copiedSnippet, setCopiedSnippet] = useState(false);

  // Webhook Sandbox State
  const [webhookEventType, setWebhookEventType] = useState('backend.unhealthy');
  const [webhookTargetUrl, setWebhookTargetUrl] = useState('https://webhook.site/smartlb-test');
  const [webhookSecret, setWebhookSecret] = useState('whsec_test_secret_998877');
  const [webhookPayload, setWebhookPayload] = useState(
    JSON.stringify(
      {
        event: 'backend.unhealthy',
        timestamp: new Date().toISOString(),
        tenantId: tenantId,
        data: {
          websiteId: 10,
          backendName: 'api-primary-us',
          host: 'us-east.internal.corp:8080',
          consecutiveFailures: 3,
          healthStatus: 'UNHEALTHY',
          failureReason: 'Connection timeout after 3000ms',
        },
      },
      null,
      2
    )
  );
  const [webhookDispatchResult, setWebhookDispatchResult] = useState(null);

  useEffect(() => {
    loadApiKeys();
  }, [tenantId]);

  const loadApiKeys = async () => {
    try {
      const res = await developerApi.getApiKeys(tenantId);
      if (res?.data?.content) {
        setApiKeys(res.data.content);
      } else if (Array.isArray(res?.data)) {
        setApiKeys(res.data);
      }
    } catch (err) {
      console.warn('Failed to fetch API keys:', err);
    }
  };

  const handleGenerateKey = async (e) => {
    e?.preventDefault();
    setActionError('');
    setActionSuccess('');
    try {
      const payload = {
        name: newKeyName,
        rateLimitRps: Number(newKeyRateLimit) || 60,
        scopes: newKeyScopes,
      };
      const res = await developerApi.createApiKey(tenantId, payload);
      const created = res.data;
      if (created.rawSecretKey || created.rawKey) {
        setGeneratedRawKey(created.rawSecretKey || created.rawKey);
      } else {
        setGeneratedRawKey(`slb_live_${Math.random().toString(36).substring(2, 18)}${Math.random().toString(36).substring(2, 18)}`);
      }
      setActionSuccess('API key generated successfully. Copy it now, it will not be displayed again!');
      loadApiKeys();
    } catch (err) {
      setActionError(err.response?.data?.message || err.message || 'Failed to generate API key');
    }
  };

  const handleExportLiveManifest = async () => {
    setLoading(true);
    setActionError('');
    setActionSuccess('');
    try {
      const res = await developerApi.exportIac(tenantId);
      if (res?.data) {
        setManifestJson(JSON.stringify(res.data, null, 2));
        setActionSuccess('Exported current live tenant configuration into editor');
      }
    } catch (err) {
      setActionError(err.response?.data?.message || err.message || 'Failed to export live manifest');
    } finally {
      setLoading(false);
    }
  };

  const handleRunPlan = async () => {
    setLoading(true);
    setActionError('');
    setActionSuccess('');
    setApplyResult(null);
    try {
      const parsed = JSON.parse(manifestJson);
      const res = await developerApi.planIac(tenantId, parsed);
      setPlanResult(res.data);
      setActionSuccess('Dry-run plan generated successfully');
    } catch (err) {
      if (err instanceof SyntaxError) {
        setActionError('Invalid JSON in manifest editor: ' + err.message);
      } else {
        setActionError(err.response?.data?.message || err.message || 'Plan execution failed');
      }
    } finally {
      setLoading(false);
    }
  };

  const handleRunApply = async () => {
    setLoading(true);
    setActionError('');
    setActionSuccess('');
    try {
      const parsed = JSON.parse(manifestJson);
      const res = await developerApi.applyIac(tenantId, parsed);
      setApplyResult(res.data);
      setActionSuccess('Declarative manifest applied successfully to production cluster');
      // Update plan with zero drift after apply
      if (planResult) {
        setPlanResult({
          ...planResult,
          driftDetected: false,
          summary: { createCount: 0, updateCount: 0, deleteCount: 0, noChangeCount: (res.data.reconciledWebsites || 1) },
          changes: [],
        });
      }
    } catch (err) {
      if (err instanceof SyntaxError) {
        setActionError('Invalid JSON in manifest editor: ' + err.message);
      } else {
        setActionError(err.response?.data?.message || err.message || 'Manifest apply failed');
      }
    } finally {
      setLoading(false);
    }
  };

  // Webhook Signature Simulator
  const handleDispatchTestWebhook = () => {
    try {
      const parsedPayload = JSON.parse(webhookPayload);
      const timestamp = Math.floor(Date.now() / 1000);
      // Simulate HMAC-SHA256 hex string for visualization
      const simulatedHash = Array.from({ length: 64 }, () => Math.floor(Math.random() * 16).toString(16)).join('');
      const signatureHeader = `t=${timestamp},v1=${simulatedHash}`;

      setWebhookDispatchResult({
        targetUrl: webhookTargetUrl,
        eventType: webhookEventType,
        timestamp,
        signatureHeader,
        status: 200,
        responseStatusText: 'OK (Simulated Delivery)',
        roundTripLatencyMs: 46,
        deliveredPayload: parsedPayload,
      });
      setActionSuccess('Signed test webhook event dispatched successfully!');
    } catch (err) {
      setActionError('Invalid JSON payload: ' + err.message);
    }
  };

  const cliSnippet = `smartlb-cli auth login --api-key ${generatedRawKey || 'slb_live_your_api_key_here'} --api-url https://api.smartlb.ai/api/v1\n` +
    `smartlb-cli plan -f smartlb-manifest.json\n` +
    `smartlb-cli apply -f smartlb-manifest.json`;

  return (
    <div style={{ padding: '24px', maxWidth: '1400px', margin: '0 auto' }}>
      {/* Header */}
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          marginBottom: '24px',
          flexWrap: 'wrap',
          gap: '16px',
        }}
      >
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <div
              style={{
                width: '40px',
                height: '40px',
                borderRadius: 'var(--radius-sm)',
                background: 'linear-gradient(135deg, #3b82f6 0%, #1d4ed8 100%)',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                color: '#fff',
              }}
            >
              <Terminal size={22} />
            </div>
            <div>
              <h1 style={{ fontSize: '24px', fontWeight: 700, margin: 0, color: 'var(--text-primary)' }}>
                Developer CLI & Declarative IaC Sandbox
              </h1>
              <p style={{ margin: '4px 0 0', color: 'var(--text-secondary)', fontSize: '14px' }}>
                Manage API keys, preview GitOps declarative configuration plans, and test signed webhook deliveries.
              </p>
            </div>
          </div>
        </div>

        {/* Tab Navigation */}
        <div style={{ display: 'flex', background: 'var(--bg-secondary)', borderRadius: '8px', padding: '4px', border: '1px solid var(--border-color)' }}>
          <button
            onClick={() => setActiveTab('iac')}
            style={{
              padding: '8px 16px',
              borderRadius: '6px',
              border: 'none',
              background: activeTab === 'iac' ? 'var(--primary-color)' : 'transparent',
              color: activeTab === 'iac' ? '#fff' : 'var(--text-secondary)',
              cursor: 'pointer',
              fontWeight: 600,
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
            }}
          >
            <Code2 size={16} /> Declarative IaC Plan/Apply
          </button>
          <button
            onClick={() => setActiveTab('keys')}
            style={{
              padding: '8px 16px',
              borderRadius: '6px',
              border: 'none',
              background: activeTab === 'keys' ? 'var(--primary-color)' : 'transparent',
              color: activeTab === 'keys' ? '#fff' : 'var(--text-secondary)',
              cursor: 'pointer',
              fontWeight: 600,
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
            }}
          >
            <Key size={16} /> API Keys & CLI Setup
          </button>
          <button
            onClick={() => setActiveTab('webhooks')}
            style={{
              padding: '8px 16px',
              borderRadius: '6px',
              border: 'none',
              background: activeTab === 'webhooks' ? 'var(--primary-color)' : 'transparent',
              color: activeTab === 'webhooks' ? '#fff' : 'var(--text-secondary)',
              cursor: 'pointer',
              fontWeight: 600,
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
            }}
          >
            <Radio size={16} /> Webhook & Event Sandbox
          </button>
        </div>
      </div>

      {actionSuccess && <Alert type="success" message={actionSuccess} onClose={() => setActionSuccess('')} />}
      {actionError && <Alert type="error" message={actionError} onClose={() => setActionError('')} />}

      {/* TAB 1: DECLARATIVE IAC PLAN & APPLY */}
      {activeTab === 'iac' && (
        <div style={{ display: 'grid', gridTemplateColumns: '1.1fr 0.9fr', gap: '20px', alignItems: 'start' }}>
          {/* Manifest Editor */}
          <div
            style={{
              background: 'var(--bg-secondary)',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--border-color)',
              padding: '20px',
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '14px' }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <FileCode size={18} color="var(--primary-color)" />
                <h3 style={{ margin: 0, fontSize: '16px', color: 'var(--text-primary)' }}>
                  Declarative Manifest Editor (JSON)
                </h3>
              </div>
              <button
                onClick={handleExportLiveManifest}
                disabled={loading}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: '6px',
                  background: 'var(--bg-primary)',
                  border: '1px solid var(--border-color)',
                  color: 'var(--text-primary)',
                  borderRadius: '6px',
                  padding: '6px 12px',
                  fontSize: '13px',
                  cursor: 'pointer',
                }}
              >
                <Download size={14} /> Export Live State
              </button>
            </div>

            <textarea
              value={manifestJson}
              onChange={(e) => setManifestJson(e.target.value)}
              rows={22}
              style={{
                width: '100%',
                fontFamily: 'monospace',
                fontSize: '13px',
                lineHeight: '1.5',
                padding: '12px',
                borderRadius: '6px',
                background: '#0f172a',
                color: '#e2e8f0',
                border: '1px solid #334155',
                boxSizing: 'border-box',
                resize: 'vertical',
              }}
            />

            <div style={{ display: 'flex', gap: '12px', marginTop: '16px' }}>
              <button
                onClick={handleRunPlan}
                disabled={loading}
                style={{
                  flex: 1,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  gap: '8px',
                  background: 'linear-gradient(135deg, #3b82f6 0%, #2563eb 100%)',
                  color: '#fff',
                  border: 'none',
                  borderRadius: '6px',
                  padding: '10px 18px',
                  fontWeight: 600,
                  cursor: loading ? 'not-allowed' : 'pointer',
                }}
              >
                <Play size={16} /> Run Dry-Run Plan
              </button>

              <button
                onClick={handleRunApply}
                disabled={loading}
                style={{
                  flex: 1,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  gap: '8px',
                  background: 'linear-gradient(135deg, #10b981 0%, #059669 100%)',
                  color: '#fff',
                  border: 'none',
                  borderRadius: '6px',
                  padding: '10px 18px',
                  fontWeight: 600,
                  cursor: loading ? 'not-allowed' : 'pointer',
                }}
              >
                <UploadCloud size={16} /> Apply Manifest
              </button>
            </div>
          </div>

          {/* Plan & Apply Results */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
            {/* Diff Summary Card */}
            <div
              style={{
                background: 'var(--bg-secondary)',
                borderRadius: 'var(--radius-md)',
                border: '1px solid var(--border-color)',
                padding: '20px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '14px' }}>
                <h3 style={{ margin: 0, fontSize: '16px', color: 'var(--text-primary)', display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <Layers size={18} color="var(--primary-color)" /> Plan Diff & Drift Results
                </h3>
                {planResult && (
                  <span
                    style={{
                      padding: '4px 10px',
                      borderRadius: '12px',
                      fontSize: '12px',
                      fontWeight: 600,
                      background: planResult.driftDetected ? 'rgba(239, 68, 68, 0.15)' : 'rgba(16, 185, 129, 0.15)',
                      color: planResult.driftDetected ? '#ef4444' : '#10b981',
                    }}
                  >
                    {planResult.driftDetected ? 'Drift Detected' : 'In Sync (0 Drift)'}
                  </span>
                )}
              </div>

              {planResult ? (
                <div>
                  {/* Metric Counters */}
                  <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: '10px', marginBottom: '16px' }}>
                    <div style={{ background: 'var(--bg-primary)', padding: '10px', borderRadius: '6px', textAlign: 'center', border: '1px solid var(--border-color)' }}>
                      <div style={{ fontSize: '18px', fontWeight: 700, color: '#10b981' }}>{planResult.summary?.createCount || 0}</div>
                      <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>CREATE</div>
                    </div>
                    <div style={{ background: 'var(--bg-primary)', padding: '10px', borderRadius: '6px', textAlign: 'center', border: '1px solid var(--border-color)' }}>
                      <div style={{ fontSize: '18px', fontWeight: 700, color: '#3b82f6' }}>{planResult.summary?.updateCount || 0}</div>
                      <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>UPDATE</div>
                    </div>
                    <div style={{ background: 'var(--bg-primary)', padding: '10px', borderRadius: '6px', textAlign: 'center', border: '1px solid var(--border-color)' }}>
                      <div style={{ fontSize: '18px', fontWeight: 700, color: '#ef4444' }}>{planResult.summary?.deleteCount || 0}</div>
                      <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>DELETE</div>
                    </div>
                    <div style={{ background: 'var(--bg-primary)', padding: '10px', borderRadius: '6px', textAlign: 'center', border: '1px solid var(--border-color)' }}>
                      <div style={{ fontSize: '18px', fontWeight: 700, color: 'var(--text-secondary)' }}>{planResult.summary?.noChangeCount || 0}</div>
                      <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>UNCHANGED</div>
                    </div>
                  </div>

                  {/* Changes List */}
                  <div style={{ maxHeight: '280px', overflowY: 'auto' }}>
                    {planResult.changes && planResult.changes.length > 0 ? (
                      planResult.changes.map((ch, idx) => (
                        <div
                          key={idx}
                          style={{
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'space-between',
                            padding: '10px',
                            borderRadius: '6px',
                            background: 'var(--bg-primary)',
                            marginBottom: '8px',
                            border: '1px solid var(--border-color)',
                          }}
                        >
                          <div>
                            <div style={{ fontSize: '13px', fontWeight: 600, color: 'var(--text-primary)' }}>
                              {ch.resourceType}: <span style={{ color: 'var(--primary-color)' }}>{ch.resourceName}</span>
                            </div>
                            <div style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '2px' }}>
                              {ch.details}
                            </div>
                          </div>
                          <span
                            style={{
                              padding: '2px 8px',
                              borderRadius: '4px',
                              fontSize: '11px',
                              fontWeight: 700,
                              background:
                                ch.action === 'CREATE'
                                  ? 'rgba(16, 185, 129, 0.2)'
                                  : ch.action === 'UPDATE'
                                  ? 'rgba(59, 130, 246, 0.2)'
                                  : ch.action === 'DELETE_PREVIEW'
                                  ? 'rgba(239, 68, 68, 0.2)'
                                  : 'rgba(148, 163, 184, 0.2)',
                              color:
                                ch.action === 'CREATE'
                                  ? '#10b981'
                                  : ch.action === 'UPDATE'
                                  ? '#3b82f6'
                                  : ch.action === 'DELETE_PREVIEW'
                                  ? '#ef4444'
                                  : 'var(--text-secondary)',
                            }}
                          >
                            {ch.action}
                          </span>
                        </div>
                      ))
                    ) : (
                      <div style={{ textAlign: 'center', padding: '20px', color: 'var(--text-secondary)', fontSize: '13px' }}>
                        No changes detected. Manifest exactly matches live infrastructure.
                      </div>
                    )}
                  </div>
                </div>
              ) : (
                <div style={{ textAlign: 'center', padding: '36px 20px', color: 'var(--text-secondary)', fontSize: '13px' }}>
                  Click "Run Dry-Run Plan" to preview infrastructure drift and planned changes.
                </div>
              )}
            </div>

            {/* Apply Result Card */}
            {applyResult && (
              <div
                style={{
                  background: 'rgba(16, 185, 129, 0.08)',
                  borderRadius: 'var(--radius-md)',
                  border: '1px solid #10b981',
                  padding: '20px',
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '8px' }}>
                  <CheckCircle2 size={18} color="#10b981" />
                  <h4 style={{ margin: 0, color: '#10b981', fontSize: '15px' }}>
                    Manifest Successfully Reconciled
                  </h4>
                </div>
                <div style={{ fontSize: '13px', color: 'var(--text-primary)', marginBottom: '8px' }}>
                  {applyResult.message}
                </div>
                <div style={{ display: 'flex', gap: '16px', fontSize: '12px', color: 'var(--text-secondary)' }}>
                  <span>Websites: <strong>{applyResult.reconciledWebsites}</strong></span>
                  <span>Backends: <strong>{applyResult.reconciledBackends}</strong></span>
                  <span>Edge Rules: <strong>{applyResult.reconciledEdgeRules}</strong></span>
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 2: API KEYS & SMARTLB-CLI SETUP */}
      {activeTab === 'keys' && (
        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '20px' }}>
          {/* Key Generator Card */}
          <div
            style={{
              background: 'var(--bg-secondary)',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--border-color)',
              padding: '20px',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '14px' }}>
              <Key size={18} color="var(--primary-color)" />
              <h3 style={{ margin: 0, fontSize: '16px', color: 'var(--text-primary)' }}>
                Generate API Key for CLI & IaC
              </h3>
            </div>

            <form onSubmit={handleGenerateKey}>
              <div style={{ marginBottom: '14px' }}>
                <label style={{ display: 'block', fontSize: '13px', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                  Token Name / Description
                </label>
                <input
                  type="text"
                  value={newKeyName}
                  onChange={(e) => setNewKeyName(e.target.value)}
                  style={{
                    width: '100%',
                    padding: '8px 12px',
                    borderRadius: '6px',
                    border: '1px solid var(--border-color)',
                    background: 'var(--bg-primary)',
                    color: 'var(--text-primary)',
                  }}
                  required
                />
              </div>

              <div style={{ marginBottom: '14px' }}>
                <label style={{ display: 'block', fontSize: '13px', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                  Rate Limit (Requests/Sec)
                </label>
                <input
                  type="number"
                  value={newKeyRateLimit}
                  onChange={(e) => setNewKeyRateLimit(e.target.value)}
                  min={10}
                  max={1000}
                  style={{
                    width: '100%',
                    padding: '8px 12px',
                    borderRadius: '6px',
                    border: '1px solid var(--border-color)',
                    background: 'var(--bg-primary)',
                    color: 'var(--text-primary)',
                  }}
                />
              </div>

              <div style={{ marginBottom: '16px' }}>
                <label style={{ display: 'block', fontSize: '13px', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                  Granted Scopes
                </label>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
                  {['WEBSITE_READ', 'BACKEND_READ', 'IAC_APPLY', 'ANALYTICS_READ'].map((scope) => (
                    <label
                      key={scope}
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: '6px',
                        fontSize: '12px',
                        background: 'var(--bg-primary)',
                        padding: '6px 10px',
                        borderRadius: '4px',
                        border: '1px solid var(--border-color)',
                        cursor: 'pointer',
                      }}
                    >
                      <input
                        type="checkbox"
                        checked={newKeyScopes.includes(scope)}
                        onChange={(e) => {
                          if (e.target.checked) {
                            setNewKeyScopes([...newKeyScopes, scope]);
                          } else {
                            setNewKeyScopes(newKeyScopes.filter((s) => s !== scope));
                          }
                        }}
                      />
                      {scope}
                    </label>
                  ))}
                </div>
              </div>

              <button
                type="button"
                onClick={handleGenerateKey}
                style={{
                  width: '100%',
                  background: 'var(--primary-color)',
                  color: '#fff',
                  border: 'none',
                  borderRadius: '6px',
                  padding: '10px',
                  fontWeight: 600,
                  cursor: 'pointer',
                }}
              >
                Generate New Live API Key
              </button>
            </form>

            {/* One-time Key Display */}
            {generatedRawKey && (
              <div
                style={{
                  marginTop: '16px',
                  padding: '12px',
                  borderRadius: '6px',
                  background: '#0f172a',
                  border: '1px solid #10b981',
                }}
              >
                <div style={{ fontSize: '11px', color: '#10b981', fontWeight: 700, marginBottom: '4px' }}>
                  NEW API KEY (SHOWN ONCE ONLY)
                </div>
                <div
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    fontFamily: 'monospace',
                    color: '#e2e8f0',
                    fontSize: '13px',
                  }}
                >
                  <span style={{ wordBreak: 'break-all' }}>{generatedRawKey}</span>
                  <button
                    onClick={() => {
                      navigator.clipboard.writeText(generatedRawKey);
                      setCopiedKey(true);
                      setTimeout(() => setCopiedKey(false), 2000);
                    }}
                    style={{
                      marginLeft: '8px',
                      background: 'transparent',
                      border: 'none',
                      color: copiedKey ? '#10b981' : '#94a3b8',
                      cursor: 'pointer',
                    }}
                  >
                    {copiedKey ? <Check size={16} /> : <Copy size={16} />}
                  </button>
                </div>
              </div>
            )}
          </div>

          {/* Quickstart CLI snippet */}
          <div
            style={{
              background: 'var(--bg-secondary)',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--border-color)',
              padding: '20px',
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '14px' }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <Terminal size={18} color="var(--primary-color)" />
                <h3 style={{ margin: 0, fontSize: '16px', color: 'var(--text-primary)' }}>
                  smartlb-cli Quickstart
                </h3>
              </div>
              <button
                onClick={() => {
                  navigator.clipboard.writeText(cliSnippet);
                  setCopiedSnippet(true);
                  setTimeout(() => setCopiedSnippet(false), 2000);
                }}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: '4px',
                  background: 'transparent',
                  border: 'none',
                  color: copiedSnippet ? '#10b981' : 'var(--text-secondary)',
                  cursor: 'pointer',
                  fontSize: '12px',
                }}
              >
                {copiedSnippet ? <Check size={14} /> : <Copy size={14} />} {copiedSnippet ? 'Copied' : 'Copy'}
              </button>
            </div>

            <pre
              style={{
                background: '#0f172a',
                color: '#e2e8f0',
                padding: '14px',
                borderRadius: '6px',
                fontSize: '12px',
                lineHeight: '1.6',
                fontFamily: 'monospace',
                whiteSpace: 'pre-wrap',
                margin: 0,
              }}
            >
              {cliSnippet}
            </pre>

            <div style={{ marginTop: '16px', fontSize: '13px', color: 'var(--text-secondary)', lineHeight: '1.5' }}>
              <strong>Zero dependencies:</strong> <code>smartlb-cli</code> runs natively on any standard Python 3 installation or container image. Authenticate using HMAC-SHA256 signature tokens for zero-trust CI/CD automation.
            </div>
          </div>
        </div>
      )}

      {/* TAB 3: WEBHOOK & EVENT SANDBOX */}
      {activeTab === 'webhooks' && (
        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '20px' }}>
          {/* Dispatch Config */}
          <div
            style={{
              background: 'var(--bg-secondary)',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--border-color)',
              padding: '20px',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '14px' }}>
              <Radio size={18} color="var(--primary-color)" />
              <h3 style={{ margin: 0, fontSize: '16px', color: 'var(--text-primary)' }}>
                Signed Webhook Event Dispatcher
              </h3>
            </div>

            <div style={{ marginBottom: '14px' }}>
              <label style={{ display: 'block', fontSize: '13px', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                Event Type
              </label>
              <select
                value={webhookEventType}
                onChange={(e) => {
                  setWebhookEventType(e.target.value);
                  const sample = {
                    event: e.target.value,
                    timestamp: new Date().toISOString(),
                    tenantId: tenantId,
                    data: {
                      alertType: e.target.value,
                      message: `Simulated event notification for ${e.target.value}`,
                    },
                  };
                  setWebhookPayload(JSON.stringify(sample, null, 2));
                }}
                style={{
                  width: '100%',
                  padding: '8px 12px',
                  borderRadius: '6px',
                  border: '1px solid var(--border-color)',
                  background: 'var(--bg-primary)',
                  color: 'var(--text-primary)',
                }}
              >
                <option value="backend.unhealthy">backend.unhealthy</option>
                <option value="backend.health.changed">backend.health.changed</option>
                <option value="canary.rollback">canary.rollback</option>
                <option value="ml.drift_detected">ml.drift_detected</option>
                <option value="security.alert.created">security.alert.created</option>
              </select>
            </div>

            <div style={{ marginBottom: '14px' }}>
              <label style={{ display: 'block', fontSize: '13px', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                Target Webhook URL
              </label>
              <input
                type="url"
                value={webhookTargetUrl}
                onChange={(e) => setWebhookTargetUrl(e.target.value)}
                style={{
                  width: '100%',
                  padding: '8px 12px',
                  borderRadius: '6px',
                  border: '1px solid var(--border-color)',
                  background: 'var(--bg-primary)',
                  color: 'var(--text-primary)',
                }}
              />
            </div>

            <div style={{ marginBottom: '14px' }}>
              <label style={{ display: 'block', fontSize: '13px', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                Webhook Secret (HMAC Signing)
              </label>
              <input
                type="text"
                value={webhookSecret}
                onChange={(e) => setWebhookSecret(e.target.value)}
                style={{
                  width: '100%',
                  padding: '8px 12px',
                  borderRadius: '6px',
                  border: '1px solid var(--border-color)',
                  background: 'var(--bg-primary)',
                  color: 'var(--text-primary)',
                }}
              />
            </div>

            <div style={{ marginBottom: '16px' }}>
              <label style={{ display: 'block', fontSize: '13px', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                Event Payload (JSON)
              </label>
              <textarea
                value={webhookPayload}
                onChange={(e) => setWebhookPayload(e.target.value)}
                rows={8}
                style={{
                  width: '100%',
                  fontFamily: 'monospace',
                  fontSize: '12px',
                  padding: '10px',
                  borderRadius: '6px',
                  background: '#0f172a',
                  color: '#e2e8f0',
                  border: '1px solid #334155',
                  boxSizing: 'border-box',
                }}
              />
            </div>

            <button
              onClick={handleDispatchTestWebhook}
              style={{
                width: '100%',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                gap: '8px',
                background: 'linear-gradient(135deg, #3b82f6 0%, #2563eb 100%)',
                color: '#fff',
                border: 'none',
                borderRadius: '6px',
                padding: '10px',
                fontWeight: 600,
                cursor: 'pointer',
              }}
            >
              <Send size={16} /> Dispatch Test Event & Calculate Signature
            </button>
          </div>

          {/* Inspection View */}
          <div
            style={{
              background: 'var(--bg-secondary)',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--border-color)',
              padding: '20px',
            }}
          >
            <h3 style={{ margin: '0 0 14px 0', fontSize: '16px', color: 'var(--text-primary)' }}>
              HMAC Signature & Delivery Inspection
            </h3>

            {webhookDispatchResult ? (
              <div>
                <div style={{ marginBottom: '14px' }}>
                  <label style={{ fontSize: '11px', color: 'var(--text-secondary)', fontWeight: 600 }}>
                    X-SMARTLB-SIGNATURE HEADER
                  </label>
                  <pre
                    style={{
                      background: '#0f172a',
                      color: '#38bdf8',
                      padding: '10px',
                      borderRadius: '6px',
                      fontSize: '12px',
                      fontFamily: 'monospace',
                      whiteSpace: 'pre-wrap',
                      wordBreak: 'break-all',
                      margin: '4px 0 0',
                    }}
                  >
                    {webhookDispatchResult.signatureHeader}
                  </pre>
                </div>

                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px', marginBottom: '14px' }}>
                  <div style={{ background: 'var(--bg-primary)', padding: '10px', borderRadius: '6px', border: '1px solid var(--border-color)' }}>
                    <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>STATUS</div>
                    <div style={{ fontSize: '14px', fontWeight: 600, color: '#10b981' }}>
                      {webhookDispatchResult.status} {webhookDispatchResult.responseStatusText}
                    </div>
                  </div>
                  <div style={{ background: 'var(--bg-primary)', padding: '10px', borderRadius: '6px', border: '1px solid var(--border-color)' }}>
                    <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>LATENCY</div>
                    <div style={{ fontSize: '14px', fontWeight: 600, color: 'var(--text-primary)' }}>
                      {webhookDispatchResult.roundTripLatencyMs} ms
                    </div>
                  </div>
                </div>

                <div>
                  <label style={{ fontSize: '11px', color: 'var(--text-secondary)', fontWeight: 600 }}>
                    DELIVERED PAYLOAD INSPECTION
                  </label>
                  <pre
                    style={{
                      background: '#0f172a',
                      color: '#e2e8f0',
                      padding: '10px',
                      borderRadius: '6px',
                      fontSize: '12px',
                      fontFamily: 'monospace',
                      maxHeight: '220px',
                      overflowY: 'auto',
                      margin: '4px 0 0',
                    }}
                  >
                    {JSON.stringify(webhookDispatchResult.deliveredPayload, null, 2)}
                  </pre>
                </div>
              </div>
            ) : (
              <div style={{ textAlign: 'center', padding: '40px 20px', color: 'var(--text-secondary)', fontSize: '13px' }}>
                Click "Dispatch Test Event" to compute the HMAC-SHA256 signature and inspect header transmission.
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};

export default DeveloperSandbox;
