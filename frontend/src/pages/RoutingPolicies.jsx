import React, { useState, useEffect } from 'react';
import { useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import {
  Shuffle,
  Globe,
  CheckCircle2,
  Sliders,
  Save,
  Info,
  Layers,
} from 'lucide-react';
import Alert from '../components/Alert';

const STRATEGIES = [
  {
    id: 'ROUND_ROBIN',
    name: 'Round Robin',
    tagline: 'Sequential and balanced request distribution',
    description:
      'Distributes incoming HTTP traffic sequentially across all available backend servers in order. Best suited for stateless clusters with servers of equal hardware capacity.',
  },
  {
    id: 'LEAST_CONNECTIONS',
    name: 'Least Connections',
    tagline: 'Optimized for dynamic and long-lived sessions',
    description:
      'Directs requests to the backend server with the lowest number of active active connections. Ideal for workloads where transactions take varying amounts of time.',
  },
  {
    id: 'WEIGHTED_ROUND_ROBIN',
    name: 'Weighted Round Robin',
    tagline: 'Proportional routing based on server capacities',
    description:
      'Distributes traffic proportionally based on the custom integer weight (1–100) assigned to each registered server instance. Perfect for heterogeneous server pools.',
  },
  {
    id: 'INTELLIGENT',
    name: 'Intelligent (Adaptive)',
    tagline: 'Multi-signal dynamic load balancing based on real-time telemetry',
    description:
      'Dynamically balances traffic by evaluating real-time active connections, response latency, and error rates to select the optimal backend server.',
  },
];

const RoutingPolicies = () => {
  const { activeTenant } = useAuth();
  const location = useLocation();

  const [websites, setWebsites] = useState([]);
  const [selectedWebsiteId, setSelectedWebsiteId] = useState(location.state?.websiteId || '');
  const [currentPolicy, setCurrentPolicy] = useState(null);
  const [selectedStrategy, setSelectedStrategy] = useState('ROUND_ROBIN');
  const [enabled, setEnabled] = useState(true);

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Load tenant's websites
  useEffect(() => {
    if (!activeTenant) return;
    const fetchWebsites = async () => {
      try {
        const res = await apiClient.get(`/tenants/${activeTenant.id}/websites?page=0&size=50`);
        const list = res.data.content || [];
        setWebsites(list);
        if (list.length > 0) {
          if (!selectedWebsiteId || !list.some((w) => w.id.toString() === selectedWebsiteId.toString())) {
            setSelectedWebsiteId(list[0].id.toString());
          }
        } else {
          setSelectedWebsiteId('');
        }
      } catch (err) {
        setError(err.response?.data?.message || 'Failed to load websites.');
      }
    };
    fetchWebsites();
  }, [activeTenant?.id]);

  // Load routing policy for selected website
  const loadPolicy = async () => {
    if (!activeTenant || !selectedWebsiteId) {
      setCurrentPolicy(null);
      setLoading(false);
      return;
    }

    setLoading(true);
    setError('');

    try {
      const res = await apiClient.get(
        `/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/routing-policy`
      );
      setCurrentPolicy(res.data);
      setSelectedStrategy(res.data.strategy);
      setEnabled(res.data.enabled);
    } catch (err) {
      // If 404, default to ROUND_ROBIN
      if (err.response?.status === 404) {
        setSelectedStrategy('ROUND_ROBIN');
        setEnabled(true);
        setCurrentPolicy(null);
      } else {
        setError(err.response?.data?.message || 'Failed to load routing policy.');
      }
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadPolicy();
  }, [activeTenant?.id, selectedWebsiteId]);

  const handleSavePolicy = async () => {
    if (!activeTenant || !selectedWebsiteId) return;
    setSaving(true);
    setError('');
    setSuccess('');

    try {
      const res = await apiClient.put(
        `/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/routing-policy`,
        {
          strategy: selectedStrategy,
          enabled,
        }
      );
      setCurrentPolicy(res.data);
      setSuccess(`Routing policy for this website updated to ${selectedStrategy}.`);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to save routing policy.');
    } finally {
      setSaving(false);
    }
  };

  const currentWebsite = websites.find((w) => w.id.toString() === selectedWebsiteId?.toString());

  if (!activeTenant) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: '36px' }}>
        <p style={{ color: 'var(--text-secondary)' }}>Select an active tenant to configure routing policies.</p>
      </div>
    );
  }

  return (
    <div className="animate-fade-in">
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '24px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>Routing Policy Configuration</h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Configure load-balancing strategies for your applications
          </p>
        </div>

        {selectedWebsiteId && (
          <button
            onClick={handleSavePolicy}
            className="btn btn-primary"
            disabled={saving}
          >
            <Save size={16} />
            <span>{saving ? 'Saving...' : 'Save Configuration'}</span>
          </button>
        )}
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />
      <Alert type="success" message={success} onClose={() => setSuccess('')} />

      {/* Website Selector */}
      <div
        className="card"
        style={{
          display: 'flex',
          alignItems: 'center',
          gap: '16px',
          marginBottom: '24px',
          padding: '16px 20px',
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', color: 'var(--text-muted)' }}>
          <Globe size={18} />
          <span style={{ fontSize: '0.85rem', fontWeight: 500 }}>Target Application:</span>
        </div>

        {websites.length > 0 ? (
          <select
            value={selectedWebsiteId}
            onChange={(e) => setSelectedWebsiteId(e.target.value)}
            style={{
              backgroundColor: 'var(--bg-surface)',
              color: 'var(--text-primary)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-sm)',
              padding: '6px 12px',
              fontSize: '0.875rem',
              fontWeight: 600,
              cursor: 'pointer',
              outline: 'none',
              minWidth: '220px',
            }}
          >
            {websites.map((w) => (
              <option key={w.id} value={w.id}>
                {w.name} ({w.domain})
              </option>
            ))}
          </select>
        ) : (
          <span style={{ fontSize: '0.85rem', color: 'var(--warning)' }}>
            No websites available. Register a website first.
          </span>
        )}
      </div>

      {websites.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: '48px 20px', color: 'var(--text-muted)' }}>
          <Shuffle size={40} style={{ margin: '0 auto 12px', opacity: 0.4 }} />
          <p style={{ fontSize: '1rem', color: 'var(--text-secondary)' }}>No websites found in this tenant</p>
          <p style={{ fontSize: '0.85rem', marginTop: '6px' }}>
            Create a website first before configuring its routing policy.
          </p>
        </div>
      ) : (
        <div style={{ display: 'grid', gridTemplateColumns: '1fr', gap: '24px' }}>
          {/* Policy Enabled Toggle */}
          <div className="card" style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
            <div>
              <h3 style={{ fontSize: '1rem', fontWeight: 600, color: '#fff' }}>Policy Operational State</h3>
              <p style={{ fontSize: '0.82rem', color: 'var(--text-secondary)', marginTop: '2px' }}>
                Toggle whether the load balancing policy is administratively active for {currentWebsite?.domain}.
              </p>
            </div>

            <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
              <input
                type="checkbox"
                id="policyEnabled"
                checked={enabled}
                onChange={(e) => setEnabled(e.target.checked)}
                style={{ width: '18px', height: '18px', accentColor: 'var(--primary)' }}
              />
              <label htmlFor="policyEnabled" style={{ fontSize: '0.9rem', fontWeight: 600, color: enabled ? 'var(--success)' : 'var(--text-muted)', cursor: 'pointer' }}>
                {enabled ? 'Active' : 'Disabled'}
              </label>
            </div>
          </div>

          {/* Strategy Selection Cards */}
          <div>
            <h2 style={{ fontSize: '1.1rem', fontWeight: 600, color: '#fff', marginBottom: '14px' }}>
              Select Load Balancing Strategy
            </h2>

            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: '18px' }}>
              {STRATEGIES.map((strat) => {
                const isSelected = selectedStrategy === strat.id;
                return (
                  <div
                    key={strat.id}
                    className="card"
                    onClick={() => setSelectedStrategy(strat.id)}
                    style={{
                      cursor: 'pointer',
                      borderColor: isSelected ? 'var(--primary)' : 'var(--border-color)',
                      boxShadow: isSelected ? '0 0 0 1px var(--primary), 0 4px 20px var(--primary-glow)' : 'var(--shadow-card)',
                      transition: 'var(--transition)',
                      position: 'relative',
                      display: 'flex',
                      flexDirection: 'column',
                      justifyContent: 'space-between',
                    }}
                  >
                    <div>
                      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '12px' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                          <div
                            style={{
                              width: '36px',
                              height: '36px',
                              borderRadius: 'var(--radius-sm)',
                              background: isSelected ? 'var(--primary-glow)' : 'var(--bg-surface)',
                              color: isSelected ? 'var(--primary)' : 'var(--text-secondary)',
                              display: 'flex',
                              alignItems: 'center',
                              justifyContent: 'center',
                            }}
                          >
                            <Shuffle size={18} />
                          </div>
                          <h3 style={{ fontSize: '1.05rem', fontWeight: 600, color: '#fff' }}>{strat.name}</h3>
                        </div>

                        {isSelected && (
                          <div style={{ color: 'var(--primary)' }}>
                            <CheckCircle2 size={20} />
                          </div>
                        )}
                      </div>

                      <div style={{ fontSize: '0.8rem', color: 'var(--info)', fontWeight: 500, marginBottom: '8px' }}>
                        {strat.tagline}
                      </div>

                      <p style={{ fontSize: '0.83rem', color: 'var(--text-secondary)', lineHeight: 1.5 }}>
                        {strat.description}
                      </p>
                    </div>

                    <div style={{ marginTop: '18px', paddingTop: '12px', borderTop: '1px solid var(--border-color)', fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                      Strategy code: <span style={{ fontFamily: 'monospace', color: 'var(--text-primary)' }}>{strat.id}</span>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          {/* Phase 2 Architecture Notice */}
          <div
            style={{
              padding: '16px 20px',
              borderRadius: 'var(--radius-md)',
              backgroundColor: 'rgba(99, 102, 241, 0.08)',
              border: '1px solid rgba(99, 102, 241, 0.2)',
              display: 'flex',
              gap: '14px',
              alignItems: 'flex-start',
            }}
          >
            <Info size={22} style={{ color: 'var(--primary)', flexShrink: 0, marginTop: '2px' }} />
            <div style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', lineHeight: 1.5 }}>
              <strong style={{ color: '#fff' }}>Configuration Plane Notice:</strong>
              <div style={{ marginTop: '4px' }}>
                Selecting a strategy persists this routing policy to PostgreSQL. The actual request forwarding algorithms
                (Round Robin iteration, connection counting, and weighted probability distribution) will be executed
                by the high-throughput SmartLB-AI data plane proxy in Phase 3.
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default RoutingPolicies;
