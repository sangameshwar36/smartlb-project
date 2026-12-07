import React, { useState, useEffect } from 'react';
import {
  KeyRound,
  Shield,
  Users,
  Lock,
  Plus,
  Trash2,
  Copy,
  Check,
  RefreshCw,
  ExternalLink,
  CheckCircle2,
  AlertTriangle,
  Info,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import Alert from '../components/Alert';

const PERMISSION_SCOPES = [
  { value: 'websites:read', label: 'Websites: Read', category: 'Websites & Routing', description: 'Read website configs and metadata' },
  { value: 'websites:write', label: 'Websites: Write', category: 'Websites & Routing', description: 'Create, update, and delete websites' },
  { value: 'servers:read', label: 'Servers: Read', category: 'Websites & Routing', description: 'Read backend server status and metrics' },
  { value: 'servers:write', label: 'Servers: Write', category: 'Websites & Routing', description: 'Register and configure backend servers' },
  { value: 'policies:read', label: 'Policies: Read', category: 'Traffic & Policies', description: 'Read routing policies and traffic configs' },
  { value: 'policies:write', label: 'Policies: Write', category: 'Traffic & Policies', description: 'Modify load balancing and routing policies' },
  { value: 'edge_rules:read', label: 'Edge Rules: Read', category: 'Edge & Security', description: 'Read L7 edge rules and rate limits' },
  { value: 'edge_rules:write', label: 'Edge Rules: Write', category: 'Edge & Security', description: 'Create, edit, or purge L7 edge rules' },
  { value: 'canary:deploy', label: 'Canary: Deploy', category: 'Traffic & Policies', description: 'Trigger canary deployments and rollbacks' },
  { value: 'finops:read', label: 'FinOps: Read', category: 'FinOps & Governance', description: 'View cloud spend, telemetry, and tenant billing' },
  { value: 'audit:read', label: 'Audit: Read', category: 'FinOps & Governance', description: 'View governance audit logs and security events' },
  { value: 'streaming:config', label: 'Streaming: Config', category: 'Traffic & Policies', description: 'Configure WebSocket, SSE, and gRPC routes' },
  { value: 'iam:manage', label: 'IAM: Manage', category: 'Enterprise IAM', description: 'Manage SSO IdPs, SCIM tokens, and custom RBAC' },
];

const EnterpriseIam = () => {
  const { user } = useAuth();
  const [activeTab, setActiveTab] = useState('sso'); // 'sso' | 'scim' | 'rbac'
  const [loading, setLoading] = useState(false);
  const [message, setMessage] = useState({ type: '', text: '' });

  // Current Tenant ID (defaulting to user tenant or 1)
  const tenantId = user?.tenantId || 1;

  // 1. SSO IdP State
  const [ssoConfig, setSsoConfig] = useState({
    protocol: 'SAML2',
    corporateEmailDomain: 'acmecorp.com',
    displayName: 'Acme Corp Okta SSO',
    enabled: true,
    jitProvisioningEnabled: true,
    // SAML
    entityId: 'https://idp.acme.corp',
    ssoUrl: 'https://idp.acme.corp/sso',
    x509Certificate: '-----BEGIN CERTIFICATE-----\nMIICXzCCAcagAwIBAg...\n-----END CERTIFICATE-----',
    // OIDC
    issuerUrl: 'https://login.microsoftonline.com/tenant-id/v2.0',
    clientId: 'smartlb-oidc-client-id',
    clientSecret: '',
    authorizationEndpoint: 'https://login.microsoftonline.com/tenant-id/oauth2/v2.0/authorize',
    tokenEndpoint: 'https://login.microsoftonline.com/tenant-id/oauth2/v2.0/token',
    jwksUri: 'https://login.microsoftonline.com/tenant-id/discovery/v2.0/keys',
  });

  // 2. SCIM Tokens State
  const [scimTokens, setScimTokens] = useState([
    {
      id: 1,
      name: 'Okta Enterprise Provisioner',
      tokenPrefix: 'scim_live_9a8b7c6d',
      active: true,
      createdAt: new Date().toISOString(),
      lastUsedAt: new Date().toISOString(),
    },
  ]);
  const [showTokenModal, setShowTokenModal] = useState(false);
  const [newTokenName, setNewTokenName] = useState('');
  const [generatedRawToken, setGeneratedRawToken] = useState(null);
  const [copiedToken, setCopiedToken] = useState(false);

  // 3. Custom Roles State
  const [customRoles, setCustomRoles] = useState([
    {
      id: 1,
      tenantId: 1,
      name: 'SRE & Platform Engineer',
      description: 'Can manage canary traffic, policies, and view FinOps telemetry',
      permissions: ['websites:read', 'canary:deploy', 'policies:write', 'finops:read', 'streaming:config'],
    },
    {
      id: 2,
      tenantId: 1,
      name: 'Security Analyst',
      description: 'Can audit security events, inspect edge rules, and read website configs',
      permissions: ['websites:read', 'edge_rules:read', 'audit:read'],
    },
  ]);
  const [showRoleModal, setShowRoleModal] = useState(false);
  const [roleForm, setRoleForm] = useState({ name: '', description: '', permissions: [] });

  useEffect(() => {
    fetchIamData();
  }, [tenantId]);

  const fetchIamData = async () => {
    setLoading(true);
    try {
      // Load SSO IdP Config
      const ssoRes = await apiClient.get(`/tenants/${tenantId}/iam/sso-config`).catch(() => null);
      if (ssoRes?.data) {
        setSsoConfig((prev) => ({ ...prev, ...ssoRes.data }));
      }

      // Load SCIM Tokens
      const tokensRes = await apiClient.get(`/tenants/${tenantId}/iam/scim-tokens`).catch(() => null);
      if (tokensRes?.data && Array.isArray(tokensRes.data)) {
        setScimTokens(tokensRes.data);
      }

      // Load Custom Roles
      const rolesRes = await apiClient.get(`/tenants/${tenantId}/iam/custom-roles`).catch(() => null);
      if (rolesRes?.data && Array.isArray(rolesRes.data)) {
        setCustomRoles(rolesRes.data);
      }
    } catch (err) {
      console.warn('Failed to fetch full IAM details:', err);
    } finally {
      setLoading(false);
    }
  };

  const handleSaveSso = async (e) => {
    e.preventDefault();
    setLoading(true);
    setMessage({ type: '', text: '' });
    try {
      const res = await apiClient.put(`/tenants/${tenantId}/iam/sso-config`, ssoConfig);
      if (res.data) setSsoConfig(res.data);
      setMessage({ type: 'success', text: 'Enterprise Identity Provider configuration saved successfully.' });
    } catch (err) {
      setMessage({ type: 'error', text: err.response?.data?.message || 'Failed to save SSO configuration.' });
    } finally {
      setLoading(false);
    }
  };

  const handleCreateToken = async (e) => {
    e.preventDefault();
    if (!newTokenName.trim()) return;
    try {
      const res = await apiClient.post(`/tenants/${tenantId}/iam/scim-tokens`, { name: newTokenName.trim() });
      if (res.data) {
        setGeneratedRawToken(res.data.rawToken);
        setScimTokens((prev) => [res.data, ...prev]);
        setNewTokenName('');
      }
    } catch (err) {
      setMessage({ type: 'error', text: err.response?.data?.message || 'Failed to create SCIM token.' });
    }
  };

  const handleRevokeToken = async (tokenId) => {
    if (!window.confirm('Are you sure you want to revoke this SCIM token? Automated provisioning from IdP will be rejected.')) return;
    try {
      await apiClient.delete(`/tenants/${tenantId}/iam/scim-tokens/${tokenId}`);
      setScimTokens((prev) => prev.map((t) => (t.id === tokenId ? { ...t, active: false } : t)));
      setMessage({ type: 'success', text: 'SCIM token revoked successfully.' });
    } catch (err) {
      setMessage({ type: 'error', text: err.response?.data?.message || 'Failed to revoke SCIM token.' });
    }
  };

  const handleSaveRole = async (e) => {
    e.preventDefault();
    if (!roleForm.name.trim() || roleForm.permissions.length === 0) {
      setMessage({ type: 'error', text: 'Role name and at least one permission are required.' });
      return;
    }
    try {
      const res = await apiClient.post(`/tenants/${tenantId}/iam/custom-roles`, roleForm);
      if (res.data) {
        setCustomRoles((prev) => [...prev, res.data]);
        setShowRoleModal(false);
        setRoleForm({ name: '', description: '', permissions: [] });
        setMessage({ type: 'success', text: `Custom Role '${res.data.name}' created successfully.` });
      }
    } catch (err) {
      setMessage({ type: 'error', text: err.response?.data?.message || 'Failed to create custom role.' });
    }
  };

  const handleDeleteRole = async (roleId) => {
    if (!window.confirm('Are you sure you want to delete this custom role?')) return;
    try {
      await apiClient.delete(`/tenants/${tenantId}/iam/custom-roles/${roleId}`);
      setCustomRoles((prev) => prev.filter((r) => r.id !== roleId));
      setMessage({ type: 'success', text: 'Custom role deleted successfully.' });
    } catch (err) {
      setMessage({ type: 'error', text: err.response?.data?.message || 'Failed to delete custom role.' });
    }
  };

  const copyToClipboard = (text) => {
    navigator.clipboard.writeText(text);
    setCopiedToken(true);
    setTimeout(() => setCopiedToken(false), 2000);
  };

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <div style={{ padding: '8px', borderRadius: '8px', background: 'rgba(99, 102, 241, 0.1)', color: '#6366f1' }}>
              <KeyRound size={26} />
            </div>
            <div>
              <h1 style={{ fontSize: '1.6rem', fontWeight: 700, margin: 0, color: 'var(--text-primary)' }}>
                Enterprise IAM, SSO & Custom RBAC
              </h1>
              <p style={{ margin: 0, fontSize: '0.875rem', color: 'var(--text-secondary)' }}>
                Manage SAML 2.0 / OIDC identity federation, SCIM 2.0 automated provisioning, and tenant custom roles.
              </p>
            </div>
          </div>
        </div>

        <button
          className="btn btn-secondary"
          onClick={fetchIamData}
          disabled={loading}
          style={{ display: 'flex', alignItems: 'center', gap: '6px' }}
        >
          <RefreshCw size={16} className={loading ? 'animate-spin' : ''} />
          <span>Refresh</span>
        </button>
      </div>

      {message.text && (
        <Alert type={message.type} message={message.text} onClose={() => setMessage({ type: '', text: '' })} />
      )}

      {/* KPI Cards */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '16px' }}>
        <div className="card" style={{ padding: '16px' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px', color: 'var(--text-secondary)', marginBottom: '8px' }}>
            <Shield size={18} style={{ color: '#6366f1' }} />
            <span style={{ fontSize: '0.85rem', fontWeight: 600 }}>IdP Federation</span>
          </div>
          <div style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-primary)' }}>
            {ssoConfig.enabled ? ssoConfig.protocol : 'Disabled'}
          </div>
          <span style={{ fontSize: '0.75rem', color: ssoConfig.enabled ? '#10b981' : 'var(--text-muted)' }}>
            {ssoConfig.enabled ? `Active for @${ssoConfig.corporateEmailDomain}` : 'Not federated'}
          </span>
        </div>

        <div className="card" style={{ padding: '16px' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px', color: 'var(--text-secondary)', marginBottom: '8px' }}>
            <Users size={18} style={{ color: '#10b981' }} />
            <span style={{ fontSize: '0.85rem', fontWeight: 600 }}>SCIM Provisioning</span>
          </div>
          <div style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-primary)' }}>
            {scimTokens.filter((t) => t.active).length} Active Tokens
          </div>
          <span style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>
            Endpoints /scim/v2/Users, /Groups
          </span>
        </div>

        <div className="card" style={{ padding: '16px' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px', color: 'var(--text-secondary)', marginBottom: '8px' }}>
            <Lock size={18} style={{ color: '#f59e0b' }} />
            <span style={{ fontSize: '0.85rem', fontWeight: 600 }}>Custom Roles</span>
          </div>
          <div style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-primary)' }}>
            {customRoles.length} Roles
          </div>
          <span style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>
            13 Fine-grained Scopes Available
          </span>
        </div>
      </div>

      {/* Tabs */}
      <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--border-color)', paddingBottom: '2px' }}>
        <button
          className={`btn ${activeTab === 'sso' ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => setActiveTab('sso')}
          style={{ display: 'flex', alignItems: 'center', gap: '8px' }}
        >
          <Shield size={16} />
          <span>SAML 2.0 & OIDC SSO</span>
        </button>

        <button
          className={`btn ${activeTab === 'scim' ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => setActiveTab('scim')}
          style={{ display: 'flex', alignItems: 'center', gap: '8px' }}
        >
          <Users size={16} />
          <span>SCIM 2.0 Provisioning</span>
        </button>

        <button
          className={`btn ${activeTab === 'rbac' ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => setActiveTab('rbac')}
          style={{ display: 'flex', alignItems: 'center', gap: '8px' }}
        >
          <Lock size={16} />
          <span>Custom RBAC & Scopes</span>
        </button>
      </div>

      {/* Tab 1: SAML 2.0 & OIDC SSO */}
      {activeTab === 'sso' && (
        <div className="card" style={{ padding: '24px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
            <div>
              <h2 style={{ fontSize: '1.15rem', fontWeight: 600, color: 'var(--text-primary)', margin: 0 }}>
                Enterprise Identity Provider Configuration
              </h2>
              <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', margin: '4px 0 0' }}>
                Federate corporate identity with Okta, Azure Active Directory, Google Workspace, or Ping Identity.
              </p>
            </div>
            <span
              className="badge"
              style={{
                background: ssoConfig.enabled ? 'rgba(16, 185, 129, 0.15)' : 'rgba(239, 68, 68, 0.15)',
                color: ssoConfig.enabled ? '#10b981' : '#ef4444',
                padding: '4px 10px',
                borderRadius: '12px',
                fontWeight: 600,
                fontSize: '0.75rem',
              }}
            >
              {ssoConfig.enabled ? 'SSO ACTIVE' : 'SSO DISABLED'}
            </span>
          </div>

          <form onSubmit={handleSaveSso} className="space-y-4">
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '16px' }}>
              <div>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, color: 'var(--text-secondary)', marginBottom: '6px' }}>
                  Federation Protocol
                </label>
                <select
                  className="input-field"
                  value={ssoConfig.protocol}
                  onChange={(e) => setSsoConfig({ ...ssoConfig, protocol: e.target.value })}
                >
                  <option value="SAML2">SAML 2.0 (Security Assertion Markup Language)</option>
                  <option value="OIDC">OpenID Connect 1.0 (OAuth 2.0 + JWT)</option>
                </select>
              </div>

              <div>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, color: 'var(--text-secondary)', marginBottom: '6px' }}>
                  Corporate Email Domain
                </label>
                <input
                  type="text"
                  className="input-field"
                  placeholder="acmecorp.com"
                  value={ssoConfig.corporateEmailDomain}
                  onChange={(e) => setSsoConfig({ ...ssoConfig, corporateEmailDomain: e.target.value })}
                  required
                />
              </div>

              <div>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, color: 'var(--text-secondary)', marginBottom: '6px' }}>
                  Display Name
                </label>
                <input
                  type="text"
                  className="input-field"
                  placeholder="Acme Corp Okta SSO"
                  value={ssoConfig.displayName}
                  onChange={(e) => setSsoConfig({ ...ssoConfig, displayName: e.target.value })}
                />
              </div>

              <div style={{ display: 'flex', alignItems: 'center', gap: '16px', marginTop: '24px' }}>
                <label style={{ display: 'flex', alignItems: 'center', gap: '8px', cursor: 'pointer', fontSize: '0.85rem', color: 'var(--text-primary)' }}>
                  <input
                    type="checkbox"
                    checked={ssoConfig.enabled}
                    onChange={(e) => setSsoConfig({ ...ssoConfig, enabled: e.target.checked })}
                  />
                  <span>Enable SSO Federation</span>
                </label>

                <label style={{ display: 'flex', alignItems: 'center', gap: '8px', cursor: 'pointer', fontSize: '0.85rem', color: 'var(--text-primary)' }}>
                  <input
                    type="checkbox"
                    checked={ssoConfig.jitProvisioningEnabled}
                    onChange={(e) => setSsoConfig({ ...ssoConfig, jitProvisioningEnabled: e.target.checked })}
                  />
                  <span>Just-In-Time (JIT) Provisioning</span>
                </label>
              </div>
            </div>

            {/* Protocol Specific Fields */}
            {ssoConfig.protocol === 'SAML2' ? (
              <div style={{ marginTop: '20px', padding: '16px', background: 'rgba(255,255,255,0.02)', borderRadius: '8px', border: '1px solid var(--border-color)' }}>
                <h3 style={{ fontSize: '0.95rem', fontWeight: 600, color: 'var(--text-primary)', marginBottom: '14px' }}>
                  SAML 2.0 Identity Provider Settings
                </h3>

                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '16px', marginBottom: '14px' }}>
                  <div>
                    <label style={{ display: 'block', fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '6px' }}>
                      IdP Entity ID / Issuer URL
                    </label>
                    <input
                      type="url"
                      className="input-field"
                      placeholder="https://idp.acme.corp"
                      value={ssoConfig.entityId || ''}
                      onChange={(e) => setSsoConfig({ ...ssoConfig, entityId: e.target.value })}
                    />
                  </div>

                  <div>
                    <label style={{ display: 'block', fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '6px' }}>
                      IdP Single Sign-On (SSO) URL
                    </label>
                    <input
                      type="url"
                      className="input-field"
                      placeholder="https://idp.acme.corp/sso"
                      value={ssoConfig.ssoUrl || ''}
                      onChange={(e) => setSsoConfig({ ...ssoConfig, ssoUrl: e.target.value })}
                    />
                  </div>
                </div>

                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '6px' }}>
                    IdP Public X.509 Certificate (PEM Format)
                  </label>
                  <textarea
                    className="input-field"
                    rows={4}
                    style={{ fontFamily: 'monospace', fontSize: '0.8rem' }}
                    placeholder="-----BEGIN CERTIFICATE-----&#10;...&#10;-----END CERTIFICATE-----"
                    value={ssoConfig.x509Certificate || ''}
                    onChange={(e) => setSsoConfig({ ...ssoConfig, x509Certificate: e.target.value })}
                  />
                </div>

                {/* SmartLB SP Details */}
                <div style={{ marginTop: '16px', padding: '12px', background: 'rgba(99, 102, 241, 0.05)', borderRadius: '6px', border: '1px solid rgba(99, 102, 241, 0.2)' }}>
                  <div style={{ fontSize: '0.85rem', fontWeight: 600, color: '#6366f1', marginBottom: '6px' }}>
                    SmartLB-AI Service Provider (SP) Metadata
                  </div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', display: 'grid', gridTemplateColumns: '1fr', gap: '4px' }}>
                    <div><strong>SP Entity ID:</strong> https://auth.smartlb.ai/saml/sp</div>
                    <div><strong>Assertion Consumer Service (ACS):</strong> https://api.smartlb.ai/api/v1/auth/sso/saml/acs</div>
                    <div><strong>SP Metadata Endpoint:</strong> /api/v1/auth/sso/saml/metadata/{tenantId}</div>
                  </div>
                </div>
              </div>
            ) : (
              <div style={{ marginTop: '20px', padding: '16px', background: 'rgba(255,255,255,0.02)', borderRadius: '8px', border: '1px solid var(--border-color)' }}>
                <h3 style={{ fontSize: '0.95rem', fontWeight: 600, color: 'var(--text-primary)', marginBottom: '14px' }}>
                  OpenID Connect (OIDC) Settings
                </h3>

                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '16px', marginBottom: '14px' }}>
                  <div>
                    <label style={{ display: 'block', fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '6px' }}>
                      OIDC Issuer URL
                    </label>
                    <input
                      type="url"
                      className="input-field"
                      placeholder="https://login.microsoftonline.com/tenant-id/v2.0"
                      value={ssoConfig.issuerUrl || ''}
                      onChange={(e) => setSsoConfig({ ...ssoConfig, issuerUrl: e.target.value })}
                    />
                  </div>

                  <div>
                    <label style={{ display: 'block', fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '6px' }}>
                      OAuth 2.0 Client ID
                    </label>
                    <input
                      type="text"
                      className="input-field"
                      placeholder="client-id"
                      value={ssoConfig.clientId || ''}
                      onChange={(e) => setSsoConfig({ ...ssoConfig, clientId: e.target.value })}
                    />
                  </div>

                  <div>
                    <label style={{ display: 'block', fontSize: '0.85rem', color: 'var(--text-secondary)', marginBottom: '6px' }}>
                      Client Secret (Masked at Rest)
                    </label>
                    <input
                      type="password"
                      className="input-field"
                      placeholder="••••••••••••••••"
                      value={ssoConfig.clientSecret || ''}
                      onChange={(e) => setSsoConfig({ ...ssoConfig, clientSecret: e.target.value })}
                    />
                  </div>
                </div>
              </div>
            )}

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '20px' }}>
              <button type="submit" className="btn btn-primary" disabled={loading}>
                {loading ? 'Saving...' : 'Save SSO Configuration'}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Tab 2: SCIM 2.0 Automated Provisioning */}
      {activeTab === 'scim' && (
        <div className="card" style={{ padding: '24px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '18px', flexWrap: 'wrap', gap: '12px' }}>
            <div>
              <h2 style={{ fontSize: '1.15rem', fontWeight: 600, color: 'var(--text-primary)', margin: 0 }}>
                SCIM 2.0 Inbound Provisioning
              </h2>
              <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', margin: '4px 0 0' }}>
                RFC 7643 / RFC 7644 compliant automated user sync and lifecycle deprovisioning.
              </p>
            </div>

            <button
              className="btn btn-primary"
              onClick={() => setShowTokenModal(true)}
              style={{ display: 'flex', alignItems: 'center', gap: '6px' }}
            >
              <Plus size={16} />
              <span>Generate SCIM Bearer Token</span>
            </button>
          </div>

          {/* SCIM Endpoints Info Banner */}
          <div style={{ padding: '14px', borderRadius: '8px', background: 'rgba(16, 185, 129, 0.05)', border: '1px solid rgba(16, 185, 129, 0.2)', marginBottom: '20px' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '6px' }}>
              <Info size={18} style={{ color: '#10b981' }} />
              <span style={{ fontWeight: 600, color: '#10b981', fontSize: '0.9rem' }}>
                SCIM 2.0 Integration Endpoints
              </span>
            </div>
            <div style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '8px' }}>
              <div><strong>SCIM Base URL:</strong> <code>https://api.smartlb.ai/scim/v2</code></div>
              <div><strong>Users Endpoint:</strong> <code>/scim/v2/Users</code></div>
              <div><strong>Groups Endpoint:</strong> <code>/scim/v2/Groups</code></div>
            </div>
          </div>

          {/* Tokens Table */}
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '0.875rem' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)', color: 'var(--text-secondary)' }}>
                  <th style={{ padding: '10px' }}>Token Name</th>
                  <th style={{ padding: '10px' }}>Prefix</th>
                  <th style={{ padding: '10px' }}>Status</th>
                  <th style={{ padding: '10px' }}>Created</th>
                  <th style={{ padding: '10px' }}>Last Used</th>
                  <th style={{ padding: '10px', textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {scimTokens.map((token) => (
                  <tr key={token.id} style={{ borderBottom: '1px solid var(--border-color)' }}>
                    <td style={{ padding: '12px 10px', fontWeight: 600, color: 'var(--text-primary)' }}>
                      {token.name}
                    </td>
                    <td style={{ padding: '12px 10px', fontFamily: 'monospace', color: 'var(--text-muted)' }}>
                      {token.tokenPrefix}...
                    </td>
                    <td style={{ padding: '12px 10px' }}>
                      <span
                        className="badge"
                        style={{
                          background: token.active ? 'rgba(16, 185, 129, 0.15)' : 'rgba(239, 68, 68, 0.15)',
                          color: token.active ? '#10b981' : '#ef4444',
                          padding: '2px 8px',
                          borderRadius: '12px',
                          fontSize: '0.75rem',
                          fontWeight: 600,
                        }}
                      >
                        {token.active ? 'Active' : 'Revoked'}
                      </span>
                    </td>
                    <td style={{ padding: '12px 10px', color: 'var(--text-secondary)', fontSize: '0.8rem' }}>
                      {new Date(token.createdAt).toLocaleDateString()}
                    </td>
                    <td style={{ padding: '12px 10px', color: 'var(--text-secondary)', fontSize: '0.8rem' }}>
                      {token.lastUsedAt ? new Date(token.lastUsedAt).toLocaleDateString() : 'Never'}
                    </td>
                    <td style={{ padding: '12px 10px', textAlign: 'right' }}>
                      {token.active && (
                        <button
                          className="btn btn-secondary"
                          onClick={() => handleRevokeToken(token.id)}
                          style={{ padding: '4px 8px', fontSize: '0.8rem', color: '#ef4444' }}
                          title="Revoke Token"
                        >
                          <Trash2 size={14} />
                          <span>Revoke</span>
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {/* New Token Modal */}
          {showTokenModal && (
            <div
              style={{
                position: 'fixed',
                top: 0,
                left: 0,
                right: 0,
                bottom: 0,
                backgroundColor: 'rgba(0, 0, 0, 0.75)',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                zIndex: 9999,
                padding: '16px',
              }}
            >
              <div
                className="card animate-fade-in"
                style={{ width: '100%', maxWidth: '480px', padding: '24px', background: 'var(--bg-card)' }}
              >
                <h3 style={{ fontSize: '1.15rem', fontWeight: 600, color: 'var(--text-primary)', marginBottom: '14px' }}>
                  {generatedRawToken ? 'SCIM Bearer Token Generated' : 'Create SCIM 2.0 Bearer Token'}
                </h3>

                {!generatedRawToken ? (
                  <form onSubmit={handleCreateToken}>
                    <div style={{ marginBottom: '16px' }}>
                      <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                        Token Integration Name
                      </label>
                      <input
                        type="text"
                        className="input-field"
                        placeholder="e.g. Azure AD SCIM Provisioning"
                        value={newTokenName}
                        onChange={(e) => setNewTokenName(e.target.value)}
                        required
                        autoFocus
                      />
                    </div>

                    <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
                      <button type="button" className="btn btn-secondary" onClick={() => setShowTokenModal(false)}>
                        Cancel
                      </button>
                      <button type="submit" className="btn btn-primary">
                        Generate Token
                      </button>
                    </div>
                  </form>
                ) : (
                  <div>
                    <div style={{ padding: '12px', background: 'rgba(245, 158, 11, 0.1)', borderRadius: '6px', border: '1px solid rgba(245, 158, 11, 0.3)', marginBottom: '16px' }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '6px', color: '#f59e0b', fontWeight: 600, fontSize: '0.85rem', marginBottom: '4px' }}>
                        <AlertTriangle size={16} />
                        <span>Copy your SCIM token now</span>
                      </div>
                      <p style={{ margin: 0, fontSize: '0.8rem', color: 'var(--text-secondary)' }}>
                        This token will NEVER be shown again. If you lose it, you will need to generate a new token.
                      </p>
                    </div>

                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '16px' }}>
                      <input
                        type="text"
                        readOnly
                        value={generatedRawToken}
                        className="input-field"
                        style={{ fontFamily: 'monospace', fontSize: '0.85rem' }}
                      />
                      <button
                        type="button"
                        className="btn btn-secondary"
                        onClick={() => copyToClipboard(generatedRawToken)}
                        style={{ padding: '8px 12px' }}
                      >
                        {copiedToken ? <Check size={16} style={{ color: '#10b981' }} /> : <Copy size={16} />}
                      </button>
                    </div>

                    <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                      <button
                        type="button"
                        className="btn btn-primary"
                        onClick={() => {
                          setShowTokenModal(false);
                          setGeneratedRawToken(null);
                        }}
                      >
                        Done
                      </button>
                    </div>
                  </div>
                )}
              </div>
            </div>
          )}
        </div>
      )}

      {/* Tab 3: Custom RBAC & Permissions */}
      {activeTab === 'rbac' && (
        <div className="card" style={{ padding: '24px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '18px', flexWrap: 'wrap', gap: '12px' }}>
            <div>
              <h2 style={{ fontSize: '1.15rem', fontWeight: 600, color: 'var(--text-primary)', margin: 0 }}>
                Tenant Custom Roles & Scopes
              </h2>
              <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', margin: '4px 0 0' }}>
                Define tailored role permission profiles beyond OWNER and standard MEMBER.
              </p>
            </div>

            <button
              className="btn btn-primary"
              onClick={() => {
                setRoleForm({ name: '', description: '', permissions: [] });
                setShowRoleModal(true);
              }}
              style={{ display: 'flex', alignItems: 'center', gap: '6px' }}
            >
              <Plus size={16} />
              <span>Create Custom Role</span>
            </button>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: '16px' }}>
            {customRoles.map((role) => (
              <div
                key={role.id}
                style={{
                  padding: '16px',
                  borderRadius: '8px',
                  background: 'rgba(255,255,255,0.02)',
                  border: '1px solid var(--border-color)',
                  display: 'flex',
                  flexDirection: 'column',
                  justifyContent: 'space-between',
                }}
              >
                <div>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '6px' }}>
                    <h3 style={{ fontSize: '1rem', fontWeight: 600, color: 'var(--text-primary)', margin: 0 }}>
                      {role.name}
                    </h3>
                    <button
                      className="btn btn-secondary"
                      onClick={() => handleDeleteRole(role.id)}
                      style={{ padding: '4px 6px', color: '#ef4444' }}
                      title="Delete Role"
                    >
                      <Trash2 size={14} />
                    </button>
                  </div>
                  <p style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', margin: '0 0 12px 0' }}>
                    {role.description || 'No description provided.'}
                  </p>

                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px' }}>
                    {role.permissions?.map((perm) => (
                      <span
                        key={perm}
                        className="badge"
                        style={{
                          background: 'rgba(99, 102, 241, 0.12)',
                          color: '#818cf8',
                          padding: '2px 8px',
                          borderRadius: '6px',
                          fontSize: '0.75rem',
                          fontFamily: 'monospace',
                        }}
                      >
                        {perm}
                      </span>
                    ))}
                  </div>
                </div>
              </div>
            ))}
          </div>

          {/* Create Custom Role Modal */}
          {showRoleModal && (
            <div
              style={{
                position: 'fixed',
                top: 0,
                left: 0,
                right: 0,
                bottom: 0,
                backgroundColor: 'rgba(0, 0, 0, 0.75)',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                zIndex: 9999,
                padding: '16px',
              }}
            >
              <div
                className="card animate-fade-in"
                style={{
                  width: '100%',
                  maxWidth: '560px',
                  padding: '24px',
                  background: 'var(--bg-card)',
                  maxHeight: '90vh',
                  overflowY: 'auto',
                }}
              >
                <h3 style={{ fontSize: '1.15rem', fontWeight: 600, color: 'var(--text-primary)', marginBottom: '14px' }}>
                  Create New Custom Role
                </h3>

                <form onSubmit={handleSaveRole}>
                  <div style={{ marginBottom: '14px' }}>
                    <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                      Role Name
                    </label>
                    <input
                      type="text"
                      className="input-field"
                      placeholder="e.g. Traffic Operator"
                      value={roleForm.name}
                      onChange={(e) => setRoleForm({ ...roleForm, name: e.target.value })}
                      required
                    />
                  </div>

                  <div style={{ marginBottom: '16px' }}>
                    <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                      Description
                    </label>
                    <input
                      type="text"
                      className="input-field"
                      placeholder="Brief summary of duties..."
                      value={roleForm.description}
                      onChange={(e) => setRoleForm({ ...roleForm, description: e.target.value })}
                    />
                  </div>

                  <div style={{ marginBottom: '20px' }}>
                    <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 600, marginBottom: '8px', color: 'var(--text-primary)' }}>
                      Permission Scopes Checklist
                    </label>
                    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '8px', maxHeight: '240px', overflowY: 'auto', padding: '4px' }}>
                      {PERMISSION_SCOPES.map((scope) => {
                        const checked = roleForm.permissions.includes(scope.value);
                        return (
                          <label
                            key={scope.value}
                            style={{
                              display: 'flex',
                              alignItems: 'flex-start',
                              gap: '8px',
                              padding: '8px',
                              borderRadius: '6px',
                              background: checked ? 'rgba(99, 102, 241, 0.1)' : 'rgba(255,255,255,0.02)',
                              border: `1px solid ${checked ? '#6366f1' : 'var(--border-color)'}`,
                              cursor: 'pointer',
                              fontSize: '0.8rem',
                            }}
                          >
                            <input
                              type="checkbox"
                              checked={checked}
                              onChange={(e) => {
                                if (e.target.checked) {
                                  setRoleForm({ ...roleForm, permissions: [...roleForm.permissions, scope.value] });
                                } else {
                                  setRoleForm({ ...roleForm, permissions: roleForm.permissions.filter((p) => p !== scope.value) });
                                }
                              }}
                              style={{ marginTop: '2px' }}
                            />
                            <div>
                              <div style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{scope.label}</div>
                              <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{scope.description}</div>
                            </div>
                          </label>
                        );
                      })}
                    </div>
                  </div>

                  <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
                    <button type="button" className="btn btn-secondary" onClick={() => setShowRoleModal(false)}>
                      Cancel
                    </button>
                    <button type="submit" className="btn btn-primary">
                      Save Role
                    </button>
                  </div>
                </form>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};

export default EnterpriseIam;
