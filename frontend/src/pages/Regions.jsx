import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import regionsApi from '../api/regionsApi';
import apiClient from '../api/client';
import {
  Globe2,
  Compass,
  Plus,
  RefreshCw,
  Server,
  Zap,
  Activity,
  ShieldCheck,
  ShieldAlert,
  AlertTriangle,
  RotateCcw,
  CheckCircle2,
  XCircle,
  HelpCircle,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const Regions = () => {
  const { activeTenant, user } = useAuth();
  const isAdmin = user?.role === 'ADMIN' || user?.roles?.includes('ROLE_ADMIN');

  const [activeTab, setActiveTab] = useState('topology'); // topology, gtm, failover, analytics
  const [regions, setRegions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // GTM Config State
  const [gtmConfig, setGtmConfig] = useState({
    strategy: 'PRIMARY_SECONDARY',
    primaryRegionId: 'us-east-1',
    secondaryRegionId: 'eu-central-1',
    failoverThreshold: 3,
    cooldownSeconds: 300,
  });
  const [routingDecision, setRoutingDecision] = useState(null);

  // Failover History
  const [failovers, setFailovers] = useState([]);

  // Tenant Analytics
  const [regionalAnalytics, setRegionalAnalytics] = useState(null);

  // Create Region Modal
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [formData, setFormData] = useState({
    regionId: '',
    name: '',
    geographicLocation: '',
    publicEntryPoint: '',
    managementEndpoint: '',
    priority: 1,
    weight: 50,
    maxRpsCapacity: 5000,
  });

  const loadData = async () => {
    setLoading(true);
    setError('');
    try {
      if (isAdmin) {
        const [regRes, gtmRes, failRes] = await Promise.all([
          regionsApi.adminListRegions(),
          regionsApi.adminGetGlobalRoutingConfig(),
          regionsApi.adminGetFailoverHistory({ page: 0, size: 20 }),
        ]);
        setRegions(regRes.data || []);
        if (gtmRes.data) setGtmConfig(gtmRes.data);
        setFailovers(failRes.data.content || []);
      } else {
        const [regRes, anaRes] = await Promise.all([
          regionsApi.getPermittedRegions(activeTenant?.id),
          regionsApi.getRegionalAnalytics(activeTenant?.id),
        ]);
        setRegions(regRes.data || []);
        setRegionalAnalytics(anaRes.data);
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load regional data.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [activeTenant?.id, isAdmin]);

  const handleCreateRegion = async (e) => {
    e.preventDefault();
    try {
      await regionsApi.adminCreateRegion(formData);
      setSuccess('Region registered successfully.');
      setIsCreateOpen(false);
      setFormData({
        regionId: '',
        name: '',
        geographicLocation: '',
        publicEntryPoint: '',
        managementEndpoint: '',
        priority: 1,
        weight: 50,
        maxRpsCapacity: 5000,
      });
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to register region.');
    }
  };

  const handleToggleMaintenance = async (regionId, currentStatus) => {
    try {
      const isMaint = currentStatus === 'MAINTENANCE';
      await regionsApi.adminToggleMaintenance(regionId, !isMaint);
      setSuccess(`Maintenance mode ${isMaint ? 'disabled' : 'enabled'}.`);
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to toggle maintenance mode.');
    }
  };

  const handleSaveGtmConfig = async (e) => {
    e.preventDefault();
    try {
      await regionsApi.adminSaveGlobalRoutingConfig(gtmConfig);
      setSuccess('Global Traffic Management policy updated.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to save GTM policy.');
    }
  };

  const handleTestDecision = async () => {
    try {
      const res = await regionsApi.adminTestRoutingDecision();
      setRoutingDecision(res.data);
    } catch (err) {
      setError(err.response?.data?.message || 'Decision simulation failed.');
    }
  };

  const handleReverseFailover = async (failoverId) => {
    try {
      await regionsApi.adminReverseFailover(failoverId);
      setSuccess('Failover reversed; traffic returned to primary region.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failover reversal failed.');
    }
  };

  const getStatusBadge = (status) => {
    switch (status) {
      case 'ACTIVE':
        return (
          <span style={{ padding: '4px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 600, backgroundColor: 'var(--success-bg)', color: 'var(--success)' }}>
            ACTIVE
          </span>
        );
      case 'DEGRADED':
        return (
          <span style={{ padding: '4px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 600, backgroundColor: 'var(--warning-bg)', color: 'var(--warning)' }}>
            DEGRADED
          </span>
        );
      case 'UNAVAILABLE':
        return (
          <span style={{ padding: '4px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 600, backgroundColor: 'var(--danger-bg)', color: 'var(--danger)' }}>
            UNAVAILABLE
          </span>
        );
      case 'MAINTENANCE':
        return (
          <span style={{ padding: '4px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 600, backgroundColor: 'var(--bg-secondary)', color: 'var(--info)' }}>
            MAINTENANCE
          </span>
        );
      default:
        return (
          <span style={{ padding: '4px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 600, backgroundColor: 'var(--bg-secondary)', color: 'var(--text-muted)' }}>
            {status}
          </span>
        );
    }
  };

  return (
    <div className="animate-fade-in" style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      {/* Header */}
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>
            Multi-Region High Availability & Global Traffic
          </h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Geographically distributed load balancer clusters, automated failover & cross-region capacity
          </p>
        </div>

        <div style={{ display: 'flex', gap: '10px' }}>
          {isAdmin && (
            <button onClick={() => setIsCreateOpen(true)} className="btn btn-primary">
              <Plus size={16} />
              <span>Register Region</span>
            </button>
          )}
          <button onClick={loadData} className="btn btn-secondary" title="Refresh">
            <RefreshCw size={16} className={loading ? 'animate-spin' : ''} />
          </button>
        </div>
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />
      <Alert type="success" message={success} onClose={() => setSuccess('')} />

      {/* Navigation Tabs */}
      <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--border-color)', paddingBottom: '8px' }}>
        {[
          { id: 'topology', label: 'Region Topology', icon: Globe2 },
          ...(isAdmin
            ? [
                { id: 'gtm', label: 'Global Traffic Management (GTM)', icon: Compass },
                { id: 'failover', label: 'Failover Operations', icon: ShieldAlert },
              ]
            : [{ id: 'analytics', label: 'Tenant Regional Performance', icon: Activity }]),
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
                padding: '8px 16px',
                borderRadius: 'var(--radius-sm)',
                border: 'none',
                background: isActive ? 'var(--primary)' : 'transparent',
                color: isActive ? '#fff' : 'var(--text-secondary)',
                fontWeight: isActive ? 600 : 500,
                fontSize: '0.85rem',
                cursor: 'pointer',
                transition: 'var(--transition)',
              }}
            >
              <Icon size={16} />
              <span>{tab.label}</span>
            </button>
          );
        })}
      </div>

      {/* TAB 1: REGION TOPOLOGY */}
      {activeTab === 'topology' && (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(320px, 1fr))', gap: '16px' }}>
          {regions.map((r) => (
            <div key={r.id || r.regionId} className="card" style={{ padding: '20px', display: 'flex', flexDirection: 'column', gap: '14px' }}>
              <div style={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between' }}>
                <div>
                  <h3 style={{ fontSize: '1.1rem', fontWeight: 600, color: '#fff' }}>{r.name}</h3>
                  <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)', fontFamily: 'monospace' }}>
                    {r.regionId} • {r.geographicLocation}
                  </div>
                </div>
                {getStatusBadge(r.status)}
              </div>

              <div style={{ fontSize: '0.82rem', color: 'var(--text-secondary)' }}>
                Entry Point: <a href={r.publicEntryPoint} target="_blank" rel="noreferrer" style={{ color: 'var(--primary)' }}>{r.publicEntryPoint}</a>
              </div>

              {/* Metrics Grid */}
              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '8px', padding: '10px', backgroundColor: 'var(--bg-secondary)', borderRadius: 'var(--radius-sm)', fontSize: '0.8rem' }}>
                <div>
                  <span style={{ color: 'var(--text-muted)' }}>Avg Latency:</span>{' '}
                  <strong style={{ color: (r.avgLatencyMs || 0) > 100 ? 'var(--warning)' : '#fff' }}>{r.avgLatencyMs?.toFixed(1)} ms</strong>
                </div>
                <div>
                  <span style={{ color: 'var(--text-muted)' }}>Current RPS:</span>{' '}
                  <strong>{r.currentRps?.toFixed(1)}</strong>
                </div>
                <div>
                  <span style={{ color: 'var(--text-muted)' }}>Weight:</span>{' '}
                  <strong>{r.weight}</strong>
                </div>
                <div>
                  <span style={{ color: 'var(--text-muted)' }}>Priority:</span>{' '}
                  <strong>P{r.priority}</strong>
                </div>
              </div>

              {/* Maintenance Toggle */}
              {isAdmin && (
                <div style={{ display: 'flex', justifyContent: 'flex-end', borderTop: '1px solid var(--border-color)', paddingTop: '10px' }}>
                  <button
                    onClick={() => handleToggleMaintenance(r.id, r.status)}
                    className="btn btn-secondary"
                    style={{ fontSize: '0.78rem', padding: '5px 10px' }}
                  >
                    {r.status === 'MAINTENANCE' ? 'Exit Maintenance' : 'Set Maintenance'}
                  </button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      {/* TAB 2: GLOBAL TRAFFIC MANAGEMENT (GTM) */}
      {activeTab === 'gtm' && isAdmin && (
        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '20px' }}>
          {/* Policy Config Form */}
          <div className="card" style={{ padding: '24px' }}>
            <h3 style={{ fontSize: '1.15rem', fontWeight: 600, marginBottom: '16px' }}>Global Traffic Routing Policy</h3>
            <form onSubmit={handleSaveGtmConfig} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
              <div>
                <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                  Routing Strategy *
                </label>
                <select
                  value={gtmConfig.strategy}
                  onChange={(e) => setGtmConfig({ ...gtmConfig, strategy: e.target.value })}
                  style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
                >
                  <option value="PRIMARY_SECONDARY">PRIMARY_SECONDARY (Active-Passive)</option>
                  <option value="LATENCY_AWARE">LATENCY_AWARE (Proximity / RTT)</option>
                  <option value="WEIGHTED">WEIGHTED (Ratio-Based Distribution)</option>
                  <option value="CAPACITY_AWARE">CAPACITY_AWARE (Headroom-Based)</option>
                  <option value="FAILOVER">FAILOVER (Emergency Evacuation)</option>
                </select>
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
                <div>
                  <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                    Primary Region *
                  </label>
                  <select
                    value={gtmConfig.primaryRegionId}
                    onChange={(e) => setGtmConfig({ ...gtmConfig, primaryRegionId: e.target.value })}
                    style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
                  >
                    {regions.map((r) => (
                      <option key={r.regionId} value={r.regionId}>
                        {r.name} ({r.regionId})
                      </option>
                    ))}
                  </select>
                </div>

                <div>
                  <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                    Secondary / Failover Region
                  </label>
                  <select
                    value={gtmConfig.secondaryRegionId || ''}
                    onChange={(e) => setGtmConfig({ ...gtmConfig, secondaryRegionId: e.target.value })}
                    style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
                  >
                    <option value="">None (Auto-Elect)</option>
                    {regions.map((r) => (
                      <option key={r.regionId} value={r.regionId}>
                        {r.name} ({r.regionId})
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
                <div>
                  <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                    Failure Debounce Threshold
                  </label>
                  <input
                    type="number"
                    min="1"
                    max="10"
                    value={gtmConfig.failoverThreshold}
                    onChange={(e) => setGtmConfig({ ...gtmConfig, failoverThreshold: Number(e.target.value) })}
                    style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
                  />
                </div>

                <div>
                  <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                    Failover Cooldown (Seconds)
                  </label>
                  <input
                    type="number"
                    min="30"
                    max="3600"
                    value={gtmConfig.cooldownSeconds}
                    onChange={(e) => setGtmConfig({ ...gtmConfig, cooldownSeconds: Number(e.target.value) })}
                    style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
                  />
                </div>
              </div>

              <button type="submit" className="btn btn-primary" style={{ marginTop: '10px' }}>
                Apply Policy
              </button>
            </form>
          </div>

          {/* Test Routing Decision Box */}
          <div className="card" style={{ padding: '24px', display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <h3 style={{ fontSize: '1.15rem', fontWeight: 600 }}>Simulate Global Routing Decision</h3>
            <p style={{ fontSize: '0.82rem', color: 'var(--text-secondary)' }}>
              Evaluate live GTM arbitration for an incoming client request under current regional conditions.
            </p>

            <button onClick={handleTestDecision} className="btn btn-secondary">
              <Zap size={16} />
              <span>Evaluate Decision</span>
            </button>

            {routingDecision && (
              <div style={{ padding: '16px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)', border: '1px solid var(--border-color)', display: 'flex', flexDirection: 'column', gap: '10px' }}>
                <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
                  <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Selected Destination</span>
                  {routingDecision.isFailoverRoute ? (
                    <span style={{ fontSize: '0.75rem', color: 'var(--danger)', fontWeight: 700 }}>FAILOVER ROUTE</span>
                  ) : (
                    <span style={{ fontSize: '0.75rem', color: 'var(--success)', fontWeight: 700 }}>NOMINAL ROUTE</span>
                  )}
                </div>

                <div style={{ fontSize: '1.25rem', fontWeight: 700, color: '#fff' }}>
                  {routingDecision.selectedRegionName} ({routingDecision.selectedRegionId})
                </div>

                <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>
                  Reason: {routingDecision.decisionReason}
                </div>

                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                  Public Ingress: <code>{routingDecision.publicEntryPoint}</code>
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 3: FAILOVER OPERATIONS */}
      {activeTab === 'failover' && isAdmin && (
        <div className="card" style={{ padding: '20px' }}>
          <h3 style={{ fontSize: '1.15rem', fontWeight: 600, marginBottom: '14px' }}>Regional Failover Event History</h3>
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem' }}>
            <thead>
              <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
                <th style={{ padding: '10px' }}>Detected At</th>
                <th style={{ padding: '10px' }}>Source Region</th>
                <th style={{ padding: '10px' }}>Failover Destination</th>
                <th style={{ padding: '10px' }}>Trigger</th>
                <th style={{ padding: '10px' }}>Reason</th>
                <th style={{ padding: '10px' }}>Status</th>
                <th style={{ padding: '10px', textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {failovers.map((f) => (
                <tr key={f.id} style={{ borderBottom: '1px solid rgba(255,255,255,0.04)' }}>
                  <td style={{ padding: '10px', color: 'var(--text-secondary)' }}>{new Date(f.detectedAt).toLocaleString()}</td>
                  <td style={{ padding: '10px', fontWeight: 600, color: 'var(--danger)' }}>{f.sourceRegionId}</td>
                  <td style={{ padding: '10px', fontWeight: 600, color: 'var(--success)' }}>{f.destinationRegionId}</td>
                  <td style={{ padding: '10px' }}>{f.triggerType}</td>
                  <td style={{ padding: '10px', color: 'var(--text-secondary)' }}>{f.reason}</td>
                  <td style={{ padding: '10px' }}>
                    <span style={{ fontWeight: 600, color: f.status === 'SUCCEEDED' ? 'var(--success)' : f.status === 'REVERSED' ? 'var(--info)' : 'var(--warning)' }}>
                      {f.status}
                    </span>
                  </td>
                  <td style={{ padding: '10px', textAlign: 'right' }}>
                    {f.status === 'SUCCEEDED' && (
                      <button
                        onClick={() => handleReverseFailover(f.id)}
                        className="btn btn-secondary"
                        style={{ padding: '5px 10px', fontSize: '0.78rem', display: 'inline-flex', alignItems: 'center', gap: '4px' }}
                      >
                        <RotateCcw size={13} />
                        <span>Failback</span>
                      </button>
                    )}
                  </td>
                </tr>
              ))}
              {failovers.length === 0 && (
                <tr>
                  <td colSpan="7" style={{ textAlign: 'center', padding: '32px', color: 'var(--text-muted)' }}>
                    No regional failover events recorded. All deployment regions are operating nominally.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      )}

      {/* TAB 4: TENANT REGIONAL ANALYTICS */}
      {activeTab === 'analytics' && !isAdmin && regionalAnalytics && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div className="card" style={{ padding: '20px' }}>
            <h3 style={{ fontSize: '1.1rem', fontWeight: 600, marginBottom: '14px' }}>Tenant Website Regional Distribution</h3>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '16px' }}>
              {Object.entries(regionalAnalytics.requestsByRegion || {}).map(([reg, reqs]) => (
                <div key={reg} style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)', border: '1px solid var(--border-color)' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Region: {reg}</div>
                  <div style={{ fontSize: '1.4rem', fontWeight: 700, color: '#fff', marginTop: '4px' }}>
                    {reqs.toLocaleString()} reqs
                  </div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                    Latency: {regionalAnalytics.latencyByRegionMs?.[reg]?.toFixed(1)} ms
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Register Region Modal */}
      <Modal isOpen={isCreateOpen} onClose={() => setIsCreateOpen(false)} title="Register Platform Deployment Region">
        <form onSubmit={handleCreateRegion} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
              Region Identifier (e.g. ap-southeast-1) *
            </label>
            <input
              type="text"
              required
              placeholder="e.g. ap-southeast-1"
              value={formData.regionId}
              onChange={(e) => setFormData({ ...formData, regionId: e.target.value })}
              style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
            />
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
              Region Display Name *
            </label>
            <input
              type="text"
              required
              placeholder="e.g. Asia Pacific (Singapore)"
              value={formData.name}
              onChange={(e) => setFormData({ ...formData, name: e.target.value })}
              style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
            />
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
              Geographic Location *
            </label>
            <input
              type="text"
              required
              placeholder="e.g. Asia Pacific"
              value={formData.geographicLocation}
              onChange={(e) => setFormData({ ...formData, geographicLocation: e.target.value })}
              style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
            />
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Public Entry Point *
              </label>
              <input
                type="text"
                required
                placeholder="https://sg.smartlb.net"
                value={formData.publicEntryPoint}
                onChange={(e) => setFormData({ ...formData, publicEntryPoint: e.target.value })}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Management Endpoint *
              </label>
              <input
                type="text"
                required
                placeholder="http://backend-sg:8080"
                value={formData.managementEndpoint}
                onChange={(e) => setFormData({ ...formData, managementEndpoint: e.target.value })}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              />
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '10px' }}>
            <button type="button" onClick={() => setIsCreateOpen(false)} className="btn btn-secondary">
              Cancel
            </button>
            <button type="submit" className="btn btn-primary">
              Register Region
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};

export default Regions;

