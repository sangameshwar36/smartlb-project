import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import {
  Globe,
  Server,
  Shuffle,
  Activity,
  ArrowRight,
  Plus,
  CheckCircle2,
  AlertTriangle,
} from 'lucide-react';
import Alert from '../components/Alert';

const Dashboard = () => {
  const { activeTenant } = useAuth();
  const [summary, setSummary] = useState(null);
  const [recentWebsites, setRecentWebsites] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadDashboardData = async () => {
    if (!activeTenant) return;
    setLoading(true);
    setError('');

    try {
      const [summaryRes, websitesRes] = await Promise.all([
        apiClient.get(`/tenants/${activeTenant.id}/dashboard/summary`),
        apiClient.get(`/tenants/${activeTenant.id}/websites?page=0&size=5`),
      ]);

      setSummary(summaryRes.data);
      setRecentWebsites(websitesRes.data.content || []);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load dashboard summary.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadDashboardData();
  }, [activeTenant?.id]);

  if (!activeTenant) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: '36px' }}>
        <p style={{ color: 'var(--text-secondary)' }}>Select an active tenant to view the dashboard.</p>
      </div>
    );
  }

  return (
    <div className="animate-fade-in">
      {/* Page Header */}
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '24px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>
            {activeTenant.name} Overview
          </h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Tenant management plane configuration and resource status
          </p>
        </div>

        <div style={{ display: 'flex', gap: '10px' }}>
          <Link to="/websites" className="btn btn-primary">
            <Plus size={16} />
            <span>Manage Websites</span>
          </Link>
        </div>
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />

      {/* Configuration Summary Cards */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))',
          gap: '18px',
          marginBottom: '28px',
        }}
      >
        {/* Card 1: Websites */}
        <div className="card">
          <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '12px' }}>
            <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', fontWeight: 500 }}>
              Total Websites
            </span>
            <div style={{ padding: '8px', borderRadius: '8px', background: 'rgba(99, 102, 241, 0.15)', color: 'var(--primary)' }}>
              <Globe size={20} />
            </div>
          </div>
          <div style={{ fontSize: '2rem', fontWeight: 700, color: '#fff' }}>
            {loading ? '...' : summary?.totalWebsites ?? 0}
          </div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '6px' }}>
            Applications configured
          </div>
        </div>

        {/* Card 2: Registered Backend Servers */}
        <div className="card">
          <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '12px' }}>
            <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', fontWeight: 500 }}>
              Backend Servers
            </span>
            <div style={{ padding: '8px', borderRadius: '8px', background: 'rgba(6, 182, 212, 0.15)', color: 'var(--info)' }}>
              <Server size={20} />
            </div>
          </div>
          <div style={{ fontSize: '2rem', fontWeight: 700, color: '#fff' }}>
            {loading ? '...' : summary?.totalServers ?? 0}
          </div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '6px' }}>
            Registered upstream targets
          </div>
        </div>

        {/* Card 3: Enabled Servers */}
        <div className="card">
          <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '12px' }}>
            <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', fontWeight: 500 }}>
              Enabled Servers
            </span>
            <div style={{ padding: '8px', borderRadius: '8px', background: 'rgba(16, 185, 129, 0.15)', color: 'var(--success)' }}>
              <CheckCircle2 size={20} />
            </div>
          </div>
          <div style={{ fontSize: '2rem', fontWeight: 700, color: '#fff' }}>
            {loading ? '...' : summary?.enabledServers ?? 0}
          </div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '6px' }}>
            Administratively active
          </div>
        </div>

        {/* Card 4: Routing Policies */}
        <div className="card">
          <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '12px' }}>
            <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', fontWeight: 500 }}>
              Routing Policies
            </span>
            <div style={{ padding: '8px', borderRadius: '8px', background: 'rgba(245, 158, 11, 0.15)', color: 'var(--warning)' }}>
              <Shuffle size={20} />
            </div>
          </div>
          <div style={{ fontSize: '2rem', fontWeight: 700, color: '#fff' }}>
            {loading ? '...' : summary?.totalPolicies ?? 0}
          </div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '6px' }}>
            Strategy rules defined
          </div>
        </div>
      </div>

      {/* Informational Disclaimer Notice */}
      <div
        style={{
          padding: '12px 18px',
          borderRadius: 'var(--radius-sm)',
          backgroundColor: 'rgba(99, 102, 241, 0.08)',
          border: '1px solid rgba(99, 102, 241, 0.2)',
          color: 'var(--text-secondary)',
          fontSize: '0.82rem',
          display: 'flex',
          alignItems: 'center',
          gap: '12px',
          marginBottom: '28px',
        }}
      >
        <Activity size={18} style={{ color: 'var(--primary)', flexShrink: 0 }} />
        <span>
          <strong>Configuration Plane Active:</strong> Metric cards reflect actual persisted resources in PostgreSQL.
          Live load-balancer request routing and real-time health checks activate in Phase 3.
        </span>
      </div>

      {/* Recent Websites Section */}
      <div className="card">
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '18px' }}>
          <div>
            <h2 style={{ fontSize: '1.15rem', fontWeight: 600, color: '#fff' }}>Managed Applications</h2>
            <p style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>Configured domains for {activeTenant.name}</p>
          </div>
          <Link to="/websites" className="btn btn-secondary" style={{ fontSize: '0.8rem', padding: '6px 12px' }}>
            <span>View All</span>
            <ArrowRight size={14} />
          </Link>
        </div>

        {recentWebsites.length === 0 ? (
          <div style={{ textAlign: 'center', padding: '36px 16px', color: 'var(--text-muted)' }}>
            <Globe size={36} style={{ margin: '0 auto 10px', opacity: 0.4 }} />
            <p style={{ fontSize: '0.9rem', marginBottom: '14px' }}>No websites registered yet for this tenant.</p>
            <Link to="/websites" className="btn btn-primary" style={{ fontSize: '0.82rem' }}>
              <Plus size={14} />
              <span>Register First Website</span>
            </Link>
          </div>
        ) : (
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '0.875rem' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
                  <th style={{ padding: '12px 14px', fontWeight: 500 }}>Name</th>
                  <th style={{ padding: '12px 14px', fontWeight: 500 }}>Domain</th>
                  <th style={{ padding: '12px 14px', fontWeight: 500 }}>Status</th>
                  <th style={{ padding: '12px 14px', fontWeight: 500 }}>Servers</th>
                  <th style={{ padding: '12px 14px', fontWeight: 500 }}>Strategy</th>
                  <th style={{ padding: '12px 14px', fontWeight: 500, textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {recentWebsites.map((web) => (
                  <tr
                    key={web.id}
                    style={{
                      borderBottom: '1px solid var(--border-color)',
                      transition: 'background-color 0.15s ease',
                    }}
                  >
                    <td style={{ padding: '14px', fontWeight: 600, color: '#fff' }}>{web.name}</td>
                    <td style={{ padding: '14px', color: 'var(--info)', fontFamily: 'monospace' }}>{web.domain}</td>
                    <td style={{ padding: '14px' }}>
                      <span className={`badge ${web.status === 'ACTIVE' ? 'badge-success' : 'badge-warning'}`}>
                        {web.status}
                      </span>
                    </td>
                    <td style={{ padding: '14px', color: 'var(--text-secondary)' }}>
                      {web.serverCount} node{web.serverCount !== 1 ? 's' : ''}
                    </td>
                    <td style={{ padding: '14px' }}>
                      <span className="badge badge-info">{web.routingStrategy}</span>
                    </td>
                    <td style={{ padding: '14px', textAlign: 'right' }}>
                      <Link to="/servers" state={{ websiteId: web.id }} className="btn btn-secondary" style={{ padding: '4px 10px', fontSize: '0.78rem' }}>
                        View Servers
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
};

export default Dashboard;
