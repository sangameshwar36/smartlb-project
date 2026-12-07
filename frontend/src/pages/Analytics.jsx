import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import analyticsApi from '../api/analyticsApi';
import {
  Activity,
  TrendingUp,
  Server,
  Cpu,
  Clock,
  AlertTriangle,
  CheckCircle2,
  XCircle,
  RefreshCw,
  Zap,
  Shield,
  Layers,
} from 'lucide-react';
import Alert from '../components/Alert';

const Analytics = () => {
  const { activeTenant } = useAuth();
  const [websites, setWebsites] = useState([]);
  const [selectedWebsiteId, setSelectedWebsiteId] = useState('');
  const [activeTab, setActiveTab] = useState('overview'); // overview, traffic, performance, backends, infrastructure, timeline
  const [timeRangeHours, setTimeRangeHours] = useState(24);

  const [overview, setOverview] = useState(null);
  const [traffic, setTraffic] = useState(null);
  const [performance, setPerformance] = useState(null);
  const [backends, setBackends] = useState([]);
  const [infrastructure, setInfrastructure] = useState(null);
  const [timeline, setTimeline] = useState([]);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Load tenant websites
  useEffect(() => {
    if (!activeTenant) return;
    const fetchWebsites = async () => {
      try {
        const res = await apiClient.get(`/tenants/${activeTenant.id}/websites?size=100`);
        setWebsites(res.data.content || []);
      } catch (e) {
        console.error('Failed to load websites:', e);
      }
    };
    fetchWebsites();
  }, [activeTenant?.id]);

  const loadData = async () => {
    if (!activeTenant) return;
    setLoading(true);
    setError('');

    const now = new Date();
    const start = new Date(now.getTime() - timeRangeHours * 3600 * 1000).toISOString();
    const end = now.toISOString();
    const websiteIdParam = selectedWebsiteId ? Number(selectedWebsiteId) : undefined;

    try {
      if (activeTab === 'overview') {
        const res = await analyticsApi.getOverview(activeTenant.id, websiteIdParam);
        setOverview(res.data);
      } else if (activeTab === 'traffic') {
        const res = await analyticsApi.getTraffic(activeTenant.id, { websiteId: websiteIdParam, start, end });
        setTraffic(res.data);
      } else if (activeTab === 'performance') {
        const res = await analyticsApi.getPerformance(activeTenant.id, { websiteId: websiteIdParam, start, end });
        setPerformance(res.data);
      } else if (activeTab === 'backends') {
        const res = await analyticsApi.getBackends(activeTenant.id, { websiteId: websiteIdParam, start, end });
        setBackends(res.data || []);
      } else if (activeTab === 'infrastructure') {
        const res = await analyticsApi.getInfrastructure(activeTenant.id, websiteIdParam);
        setInfrastructure(res.data);
      } else if (activeTab === 'timeline') {
        const res = await analyticsApi.getTimeline(activeTenant.id, { websiteId: websiteIdParam, hours: timeRangeHours, limit: 50 });
        setTimeline(res.data.events || []);
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load analytics data.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [activeTenant?.id, selectedWebsiteId, activeTab, timeRangeHours]);

  if (!activeTenant) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: '36px' }}>
        <p style={{ color: 'var(--text-secondary)' }}>Select an active tenant to view analytics.</p>
      </div>
    );
  }

  return (
    <div className="animate-fade-in" style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      {/* Header & Controls */}
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>
            Distributed Observability & Analytics
          </h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Multi-tenant real-time telemetry, percentile latencies, capacity & operational insights
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
          {/* Website filter */}
          <select
            value={selectedWebsiteId}
            onChange={(e) => setSelectedWebsiteId(e.target.value)}
            style={{
              padding: '8px 12px',
              backgroundColor: 'var(--bg-surface)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-sm)',
              color: 'var(--text-primary)',
              fontSize: '0.85rem',
            }}
          >
            <option value="">All Websites</option>
            {websites.map((w) => (
              <option key={w.id} value={w.id}>
                {w.name} ({w.domain})
              </option>
            ))}
          </select>

          {/* Time range */}
          <select
            value={timeRangeHours}
            onChange={(e) => setTimeRangeHours(Number(e.target.value))}
            style={{
              padding: '8px 12px',
              backgroundColor: 'var(--bg-surface)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-sm)',
              color: 'var(--text-primary)',
              fontSize: '0.85rem',
            }}
          >
            <option value={1}>Last 1 Hour</option>
            <option value={24}>Last 24 Hours</option>
            <option value={168}>Last 7 Days</option>
            <option value={720}>Last 30 Days</option>
          </select>

          <button
            onClick={loadData}
            className="btn btn-secondary"
            title="Refresh"
            style={{ padding: '8px 12px' }}
          >
            <RefreshCw size={16} className={loading ? 'animate-spin' : ''} />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />

      {/* Tabs */}
      <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--border-color)', paddingBottom: '8px' }}>
        {[
          { id: 'overview', label: 'Overview', icon: Activity },
          { id: 'traffic', label: 'Traffic Analytics', icon: TrendingUp },
          { id: 'performance', label: 'Performance & Percentiles', icon: Zap },
          { id: 'backends', label: 'Backend Distribution', icon: Server },
          { id: 'infrastructure', label: 'Capacity & Infrastructure', icon: Cpu },
          { id: 'timeline', label: 'Incident Timeline', icon: Clock },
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

      {/* TAB CONTENT */}

      {/* 1. OVERVIEW */}
      {activeTab === 'overview' && overview && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          {/* Key Metrics Cards Grid */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '16px' }}>
            <div className="card" style={{ padding: '20px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>Total Requests</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, marginTop: '8px', color: '#fff' }}>
                {overview.totalRequests?.toLocaleString() || 0}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                Window RPS: {overview.requestsPerSec?.toFixed(2) || '0.00'} req/s
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>Availability</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, marginTop: '8px', color: 'var(--success)' }}>
                {overview.availabilityPct != null ? `${overview.availabilityPct.toFixed(3)}%` : 'N/A'}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                Error Budget: {overview.errorBudgetRemainingPct != null ? `${overview.errorBudgetRemainingPct.toFixed(1)}% rem.` : 'Unlimited'}
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>Avg Latency</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, marginTop: '8px', color: '#fff' }}>
                {overview.avgLatencyMs != null ? `${overview.avgLatencyMs.toFixed(1)} ms` : 'N/A'}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                P95 Latency: {overview.p95LatencyMs != null ? `${overview.p95LatencyMs.toFixed(1)} ms` : 'N/A'}
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>Error Rate</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, marginTop: '8px', color: overview.errorRatePct > 1 ? 'var(--danger)' : 'var(--text-primary)' }}>
                {overview.errorRatePct != null ? `${overview.errorRatePct.toFixed(2)}%` : '0.00%'}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                Failed: {overview.failedRequests?.toLocaleString() || 0} reqs
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>Active Backends</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, marginTop: '8px', color: '#fff' }}>
                {overview.healthyBackends} / {overview.totalBackends}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                Active Incidents: {overview.activeIncidents || 0} | Alerts: {overview.openAlerts || 0}
              </div>
            </div>
          </div>

          {/* Quick status summary */}
          <div className="card" style={{ padding: '20px' }}>
            <h3 style={{ fontSize: '1.1rem', fontWeight: 600, marginBottom: '14px' }}>Observability Health Snapshot</h3>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '16px' }}>
              <div style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)', border: '1px solid var(--border-color)' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <Shield size={18} color="var(--primary)" />
                  <span style={{ fontWeight: 600, fontSize: '0.9rem' }}>SLA Enforcement</span>
                </div>
                <p style={{ fontSize: '0.82rem', color: 'var(--text-secondary)', marginTop: '6px' }}>
                  Target availability is continuously tracked using interval-merged downtime math.
                </p>
              </div>

              <div style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)', border: '1px solid var(--border-color)' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <Zap size={18} color="var(--warning)" />
                  <span style={{ fontWeight: 600, fontSize: '0.9rem' }}>Predictive Capacity</span>
                </div>
                <p style={{ fontSize: '0.82rem', color: 'var(--text-secondary)', marginTop: '6px' }}>
                  Traffic trends are fed into autoscaling policies to prevent queue starvation and latency spikes.
                </p>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* 2. TRAFFIC ANALYTICS */}
      {activeTab === 'traffic' && traffic && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          {/* Status code distribution */}
          <div className="card" style={{ padding: '20px' }}>
            <h3 style={{ fontSize: '1.1rem', fontWeight: 600, marginBottom: '16px' }}>HTTP Status Code Distribution</h3>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: '12px' }}>
              {[
                { code: '2xx Success', count: traffic.statusCodeCounts?.['2xx'] || traffic.successfulRequests || 0, color: 'var(--success)' },
                { code: '3xx Redirection', count: traffic.statusCodeCounts?.['3xx'] || 0, color: 'var(--info)' },
                { code: '4xx Client Error', count: traffic.statusCodeCounts?.['4xx'] || 0, color: 'var(--warning)' },
                { code: '5xx Server Error', count: traffic.statusCodeCounts?.['5xx'] || traffic.failedRequests || 0, color: 'var(--danger)' },
              ].map((s) => (
                <div key={s.code} style={{ padding: '16px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)', border: '1px solid var(--border-color)' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>{s.code}</div>
                  <div style={{ fontSize: '1.5rem', fontWeight: 700, color: s.color, marginTop: '6px' }}>
                    {s.count.toLocaleString()}
                  </div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                    {traffic.totalRequests > 0 ? ((s.count / traffic.totalRequests) * 100).toFixed(1) : 0}% of traffic
                  </div>
                </div>
              ))}
            </div>
          </div>

          {/* Traffic breakdown tables */}
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
            <div className="card" style={{ padding: '20px' }}>
              <h3 style={{ fontSize: '1rem', fontWeight: 600, marginBottom: '12px' }}>Traffic by Website</h3>
              <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem' }}>
                <thead>
                  <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
                    <th style={{ padding: '8px 0' }}>Website</th>
                    <th style={{ padding: '8px 0', textAlign: 'right' }}>Requests</th>
                  </tr>
                </thead>
                <tbody>
                  {Object.entries(traffic.requestsByWebsite || {}).map(([web, count]) => (
                    <tr key={web} style={{ borderBottom: '1px solid rgba(255,255,255,0.04)' }}>
                      <td style={{ padding: '8px 0', color: 'var(--text-primary)' }}>{web}</td>
                      <td style={{ padding: '8px 0', textAlign: 'right', fontWeight: 600 }}>{count.toLocaleString()}</td>
                    </tr>
                  ))}
                  {Object.keys(traffic.requestsByWebsite || {}).length === 0 && (
                    <tr>
                      <td colSpan="2" style={{ padding: '16px 0', textAlign: 'center', color: 'var(--text-muted)' }}>No website traffic recorded in window</td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <h3 style={{ fontSize: '1rem', fontWeight: 600, marginBottom: '12px' }}>Traffic by Backend</h3>
              <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem' }}>
                <thead>
                  <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
                    <th style={{ padding: '8px 0' }}>Backend</th>
                    <th style={{ padding: '8px 0', textAlign: 'right' }}>Requests</th>
                  </tr>
                </thead>
                <tbody>
                  {Object.entries(traffic.requestsByBackend || {}).map(([backend, count]) => (
                    <tr key={backend} style={{ borderBottom: '1px solid rgba(255,255,255,0.04)' }}>
                      <td style={{ padding: '8px 0', color: 'var(--text-primary)' }}>{backend}</td>
                      <td style={{ padding: '8px 0', textAlign: 'right', fontWeight: 600 }}>{count.toLocaleString()}</td>
                    </tr>
                  ))}
                  {Object.keys(traffic.requestsByBackend || {}).length === 0 && (
                    <tr>
                      <td colSpan="2" style={{ padding: '16px 0', textAlign: 'center', color: 'var(--text-muted)' }}>No backend traffic recorded in window</td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* 3. PERFORMANCE & PERCENTILES */}
      {activeTab === 'performance' && performance && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          {/* Latency Percentiles Cards */}
          <div className="card" style={{ padding: '20px' }}>
            <h3 style={{ fontSize: '1.1rem', fontWeight: 600, marginBottom: '16px' }}>End-to-End Latency Percentiles</h3>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: '12px' }}>
              {[
                { label: 'P50 (Median)', value: performance.p50LatencyMs, color: 'var(--info)' },
                { label: 'P90 Latency', value: performance.p90LatencyMs, color: 'var(--primary)' },
                { label: 'P95 Latency', value: performance.p95LatencyMs, color: 'var(--warning)' },
                { label: 'P99 Tail Latency', value: performance.p99LatencyMs, color: 'var(--danger)' },
                { label: 'Max Observed', value: performance.maxLatencyMs, color: 'var(--danger)' },
              ].map((p) => (
                <div key={p.label} style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)', border: '1px solid var(--border-color)' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>{p.label}</div>
                  <div style={{ fontSize: '1.4rem', fontWeight: 700, color: p.color, marginTop: '6px' }}>
                    {p.value != null ? `${p.value.toFixed(1)} ms` : 'N/A'}
                  </div>
                </div>
              ))}
            </div>
          </div>

          {/* Period comparison */}
          {performance.comparisonToPrevious && (
            <div className="card" style={{ padding: '20px' }}>
              <h3 style={{ fontSize: '1.1rem', fontWeight: 600, marginBottom: '12px' }}>Period-over-Period Performance Comparison</h3>
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: '16px' }}>
                <div style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Traffic Delta</div>
                  <div style={{ fontSize: '1.2rem', fontWeight: 600, marginTop: '4px' }}>
                    {performance.comparisonToPrevious.trafficChangePct != null ? `${performance.comparisonToPrevious.trafficChangePct > 0 ? '+' : ''}${performance.comparisonToPrevious.trafficChangePct.toFixed(1)}%` : '0.0%'}
                  </div>
                </div>
                <div style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Latency Delta</div>
                  <div style={{ fontSize: '1.2rem', fontWeight: 600, marginTop: '4px' }}>
                    {performance.comparisonToPrevious.latencyChangePct != null ? `${performance.comparisonToPrevious.latencyChangePct > 0 ? '+' : ''}${performance.comparisonToPrevious.latencyChangePct.toFixed(1)}%` : '0.0%'}
                  </div>
                </div>
                <div style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Error Rate Delta</div>
                  <div style={{ fontSize: '1.2rem', fontWeight: 600, marginTop: '4px' }}>
                    {performance.comparisonToPrevious.errorRateChangePct != null ? `${performance.comparisonToPrevious.errorRateChangePct > 0 ? '+' : ''}${performance.comparisonToPrevious.errorRateChangePct.toFixed(2)}%` : '0.0%'}
                  </div>
                </div>
              </div>
            </div>
          )}

          {/* Slow Backends Table */}
          {performance.slowBackends && performance.slowBackends.length > 0 && (
            <div className="card" style={{ padding: '20px' }}>
              <h3 style={{ fontSize: '1.1rem', fontWeight: 600, marginBottom: '12px' }}>Degraded / Slow Backends Identified</h3>
              <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem' }}>
                <thead>
                  <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
                    <th style={{ padding: '8px' }}>Backend</th>
                    <th style={{ padding: '8px' }}>Avg Latency</th>
                    <th style={{ padding: '8px' }}>P95 Latency</th>
                    <th style={{ padding: '8px' }}>Error Rate</th>
                    <th style={{ padding: '8px' }}>Request Volume</th>
                  </tr>
                </thead>
                <tbody>
                  {performance.slowBackends.map((b) => (
                    <tr key={b.backendId} style={{ borderBottom: '1px solid rgba(255,255,255,0.04)' }}>
                      <td style={{ padding: '8px', fontWeight: 600 }}>{b.name || `Backend #${b.backendId}`}</td>
                      <td style={{ padding: '8px', color: 'var(--warning)' }}>{b.avgLatencyMs?.toFixed(1)} ms</td>
                      <td style={{ padding: '8px', color: 'var(--danger)' }}>{b.p95LatencyMs?.toFixed(1)} ms</td>
                      <td style={{ padding: '8px' }}>{b.errorRatePct?.toFixed(2)}%</td>
                      <td style={{ padding: '8px' }}>{b.totalRequests?.toLocaleString()}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {/* 4. BACKEND DISTRIBUTION */}
      {activeTab === 'backends' && (
        <div className="card" style={{ padding: '20px' }}>
          <h3 style={{ fontSize: '1.1rem', fontWeight: 600, marginBottom: '14px' }}>Backend Health & Traffic Distribution</h3>
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem' }}>
            <thead>
              <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
                <th style={{ padding: '10px' }}>Backend Target</th>
                <th style={{ padding: '10px' }}>Health State</th>
                <th style={{ padding: '10px' }}>Active Connections</th>
                <th style={{ padding: '10px' }}>Avg Latency</th>
                <th style={{ padding: '10px' }}>Error Rate</th>
                <th style={{ padding: '10px' }}>Traffic Share</th>
              </tr>
            </thead>
            <tbody>
              {backends.map((b) => (
                <tr key={b.backendId} style={{ borderBottom: '1px solid rgba(255,255,255,0.04)' }}>
                  <td style={{ padding: '10px', fontWeight: 600 }}>
                    {b.name} ({b.host}:{b.port})
                  </td>
                  <td style={{ padding: '10px' }}>
                    <span
                      style={{
                        padding: '4px 8px',
                        borderRadius: '4px',
                        fontSize: '0.75rem',
                        fontWeight: 600,
                        backgroundColor: b.healthy ? 'var(--success-bg)' : 'var(--danger-bg)',
                        color: b.healthy ? 'var(--success)' : 'var(--danger)',
                      }}
                    >
                      {b.healthy ? 'HEALTHY' : 'UNHEALTHY'}
                    </span>
                  </td>
                  <td style={{ padding: '10px' }}>{b.activeConnections ?? 0}</td>
                  <td style={{ padding: '10px' }}>{b.avgLatencyMs != null ? `${b.avgLatencyMs.toFixed(1)} ms` : 'N/A'}</td>
                  <td style={{ padding: '10px' }}>{b.errorRatePct != null ? `${b.errorRatePct.toFixed(2)}%` : '0.00%'}</td>
                  <td style={{ padding: '10px' }}>{b.trafficSharePct != null ? `${b.trafficSharePct.toFixed(1)}%` : 'N/A'}</td>
                </tr>
              ))}
              {backends.length === 0 && (
                <tr>
                  <td colSpan="6" style={{ padding: '24px', textAlign: 'center', color: 'var(--text-muted)' }}>
                    No backend telemetry recorded for this scope.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      )}

      {/* 5. INFRASTRUCTURE & CAPACITY */}
      {activeTab === 'infrastructure' && infrastructure && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '16px' }}>
            <div className="card" style={{ padding: '20px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Active Replicas</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, color: '#fff', marginTop: '6px' }}>
                {infrastructure.currentReplicas || 0}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                Bounds: [{infrastructure.minReplicas || 1} min, {infrastructure.maxReplicas || 5} max]
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Scaling Success Rate</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, color: 'var(--success)', marginTop: '6px' }}>
                {infrastructure.scalingSuccessRatePct != null ? `${infrastructure.scalingSuccessRatePct.toFixed(1)}%` : '100%'}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                Total Operations: {infrastructure.totalScalingEvents || 0}
              </div>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Host CPU / Memory</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, color: '#fff', marginTop: '6px' }}>
                {infrastructure.cpuUtilizationPct != null ? `${infrastructure.cpuUtilizationPct.toFixed(1)}%` : 'Available'}
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                Memory: {infrastructure.memoryUtilizationPct != null ? `${infrastructure.memoryUtilizationPct.toFixed(1)}%` : 'Normal'}
              </div>
            </div>
          </div>

          {/* Scaling events table */}
          {infrastructure.recentScalingEvents && infrastructure.recentScalingEvents.length > 0 && (
            <div className="card" style={{ padding: '20px' }}>
              <h3 style={{ fontSize: '1.1rem', fontWeight: 600, marginBottom: '12px' }}>Autoscaling Operations Log</h3>
              <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem' }}>
                <thead>
                  <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
                    <th style={{ padding: '8px' }}>Timestamp</th>
                    <th style={{ padding: '8px' }}>Action</th>
                    <th style={{ padding: '8px' }}>Replicas</th>
                    <th style={{ padding: '8px' }}>Reason</th>
                    <th style={{ padding: '8px' }}>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {infrastructure.recentScalingEvents.map((e, idx) => (
                    <tr key={idx} style={{ borderBottom: '1px solid rgba(255,255,255,0.04)' }}>
                      <td style={{ padding: '8px', color: 'var(--text-secondary)' }}>{new Date(e.timestamp || e.createdAt).toLocaleTimeString()}</td>
                      <td style={{ padding: '8px', fontWeight: 600 }}>{e.action || e.operationType}</td>
                      <td style={{ padding: '8px' }}>{e.fromReplicas} → {e.toReplicas}</td>
                      <td style={{ padding: '8px', color: 'var(--text-secondary)' }}>{e.reason}</td>
                      <td style={{ padding: '8px' }}>
                        <span style={{ color: e.status === 'SUCCEEDED' ? 'var(--success)' : 'var(--warning)', fontWeight: 600 }}>
                          {e.status}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {/* 6. OPERATIONAL TIMELINE */}
      {activeTab === 'timeline' && (
        <div className="card" style={{ padding: '24px' }}>
          <h3 style={{ fontSize: '1.1rem', fontWeight: 600, marginBottom: '16px' }}>Correlated Incident & Event Timeline</h3>
          {timeline.length === 0 ? (
            <div style={{ textAlign: 'center', padding: '32px', color: 'var(--text-muted)' }}>
              No operational events recorded within this time window.
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '16px', position: 'relative', paddingLeft: '24px' }}>
              <div
                style={{
                  position: 'absolute',
                  top: '8px',
                  bottom: '8px',
                  left: '7px',
                  width: '2px',
                  backgroundColor: 'var(--border-color)',
                }}
              />
              {timeline.map((evt) => (
                <div key={evt.id} style={{ position: 'relative', display: 'flex', flexDirection: 'column', gap: '4px' }}>
                  <div
                    style={{
                      position: 'absolute',
                      left: '-24px',
                      top: '4px',
                      width: '16px',
                      height: '16px',
                      borderRadius: '50%',
                      backgroundColor:
                        evt.severity === 'CRITICAL' ? 'var(--danger)' : evt.severity === 'WARNING' ? 'var(--warning)' : 'var(--primary)',
                      border: '3px solid var(--bg-surface)',
                    }}
                  />
                  <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                    <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)', fontFamily: 'monospace' }}>
                      {new Date(evt.timestamp).toLocaleTimeString()}
                    </span>
                    <span
                      style={{
                        padding: '2px 8px',
                        borderRadius: '4px',
                        fontSize: '0.72rem',
                        fontWeight: 600,
                        backgroundColor: 'var(--bg-secondary)',
                        border: '1px solid var(--border-color)',
                      }}
                    >
                      {evt.category}
                    </span>
                    <span style={{ fontWeight: 600, fontSize: '0.9rem', color: '#fff' }}>{evt.title}</span>
                  </div>
                  <div style={{ fontSize: '0.82rem', color: 'var(--text-secondary)', marginLeft: '0px' }}>
                    {evt.description}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
};

export default Analytics;

