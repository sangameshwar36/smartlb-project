import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import {
  Activity,
  ArrowDownUp,
  Clock,
  ShieldCheck,
  AlertTriangle,
  Server,
  Zap,
  RefreshCw,
  Cpu,
  CheckCircle2,
  XCircle,
  HelpCircle,
} from 'lucide-react';
import Alert from '../components/Alert';

const Monitoring = () => {
  const { activeTenant } = useAuth();
  const [minutesBack, setMinutesBack] = useState(60);
  const [overview, setOverview] = useState(null);
  const [timeseries, setTimeseries] = useState([]);
  const [healthEvents, setHealthEvents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState('');

  const fetchMonitoringData = async (isManualRefresh = false) => {
    if (!activeTenant) return;
    if (isManualRefresh) setRefreshing(true);
    else setLoading(true);
    setError('');

    try {
      const [overviewRes, timeseriesRes, healthEventsRes] = await Promise.all([
        apiClient.get(`/tenants/${activeTenant.id}/monitoring/overview?minutesBack=${minutesBack}`),
        apiClient.get(`/tenants/${activeTenant.id}/monitoring/timeseries?minutesBack=${minutesBack}`),
        apiClient.get(`/tenants/${activeTenant.id}/monitoring/health-events?limit=10`),
      ]);

      setOverview(overviewRes.data);
      setTimeseries(timeseriesRes.data || []);
      setHealthEvents(healthEventsRes.data || []);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to fetch monitoring telemetry data.');
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  };

  useEffect(() => {
    fetchMonitoringData();
    // Bounded polling every 15 seconds; cleanup on unmount
    const timer = setInterval(() => {
      fetchMonitoringData(true);
    }, 15000);

    return () => clearInterval(timer);
  }, [activeTenant?.id, minutesBack]);

  if (!activeTenant) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: '36px' }}>
        <p style={{ color: 'var(--text-secondary)' }}>Select an active tenant to view monitoring telemetry.</p>
      </div>
    );
  }

  return (
    <div className="animate-fade-in">
      {/* Header & Controls */}
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '24px', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff', display: 'flex', alignItems: 'center', gap: '10px' }}>
            <Activity style={{ color: 'var(--primary)' }} size={28} />
            Telemetry & Observability
          </h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Real-time proxy traffic measurements, latency percentiles, and backend health status
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
          {/* Time Range Selector */}
          <select
            value={minutesBack}
            onChange={(e) => setMinutesBack(Number(e.target.value))}
            className="input"
            style={{ width: '150px', padding: '8px 12px' }}
          >
            <option value={5}>Last 5 mins</option>
            <option value={15}>Last 15 mins</option>
            <option value={60}>Last 1 hour</option>
            <option value={360}>Last 6 hours</option>
            <option value={1440}>Last 24 hours</option>
          </select>

          <button
            onClick={() => fetchMonitoringData(true)}
            className="btn btn-secondary"
            disabled={refreshing || loading}
            style={{ padding: '8px 14px' }}
          >
            <RefreshCw size={16} className={refreshing ? 'animate-spin' : ''} />
            <span>{refreshing ? 'Refreshing...' : 'Refresh'}</span>
          </button>
        </div>
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />

      {/* Primary KPI Metrics Grid */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
          gap: '16px',
          marginBottom: '24px',
        }}
      >
        {/* Total Requests */}
        <div className="card" style={{ padding: '20px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
            <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase', fontWeight: 600 }}>Total Requests</span>
            <ArrowDownUp size={18} style={{ color: 'var(--primary)' }} />
          </div>
          <div style={{ fontSize: '1.8rem', fontWeight: 700, color: '#fff' }}>
            {overview ? overview.totalRequests.toLocaleString() : '-'}
          </div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Throughput: {overview ? `${overview.requestsPerSec} req/s` : '0 req/s'}
          </div>
        </div>

        {/* Success Rate */}
        <div className="card" style={{ padding: '20px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
            <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase', fontWeight: 600 }}>Success Rate</span>
            <ShieldCheck size={18} style={{ color: '#10b981' }} />
          </div>
          <div style={{ fontSize: '1.8rem', fontWeight: 700, color: '#10b981' }}>
            {overview ? `${overview.successPercentage}%` : '-'}
          </div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Failed: {overview ? (overview.error4xxCount + overview.error5xxCount) : 0} requests
          </div>
        </div>

        {/* Latency (Avg & P95) */}
        <div className="card" style={{ padding: '20px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
            <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase', fontWeight: 600 }}>Latency (Avg / P95)</span>
            <Clock size={18} style={{ color: '#f59e0b' }} />
          </div>
          <div style={{ fontSize: '1.8rem', fontWeight: 700, color: '#fff' }}>
            {overview ? `${overview.avgLatencyMs} ms` : '-'}
          </div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            P95: {overview ? `${overview.p95LatencyMs} ms` : '0 ms'} | P99: {overview ? `${overview.p99LatencyMs} ms` : '0 ms'}
          </div>
        </div>

        {/* Backend Server Health */}
        <div className="card" style={{ padding: '20px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
            <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase', fontWeight: 600 }}>Backend Health</span>
            <Server size={18} style={{ color: 'var(--primary)' }} />
          </div>
          <div style={{ fontSize: '1.8rem', fontWeight: 700, color: '#fff' }}>
            {overview ? `${overview.healthyServers} / ${overview.totalServers}` : '-'}
          </div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            <span style={{ color: '#10b981' }}>● {overview?.healthyServers || 0} Healthy</span>{' '}
            <span style={{ color: '#ef4444' }}>● {overview?.unhealthyServers || 0} Unhealthy</span>
          </div>
        </div>
      </div>

      {/* Traffic Timeseries Table / Trends */}
      <div className="card" style={{ marginBottom: '24px' }}>
        <div style={{ padding: '16px 20px', borderBottom: '1px solid var(--border-color)', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <h2 style={{ fontSize: '1.1rem', fontWeight: 600, color: '#fff' }}>
            Historical Request & Latency Windows
          </h2>
          <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>10-second aggregation windows</span>
        </div>

        {timeseries.length === 0 ? (
          <div style={{ padding: '36px', textAlign: 'center', color: 'var(--text-muted)' }}>
            <p>No traffic recorded in this time range.</p>
            <p style={{ fontSize: '0.8rem', marginTop: '4px' }}>Send requests through <code>/proxy/**</code> to generate real telemetry measurements.</p>
          </div>
        ) : (
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '0.85rem' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
                  <th style={{ padding: '12px 20px' }}>Window Timestamp</th>
                  <th style={{ padding: '12px 16px' }}>Total Requests</th>
                  <th style={{ padding: '12px 16px' }}>Throughput (req/s)</th>
                  <th style={{ padding: '12px 16px' }}>Avg Latency</th>
                  <th style={{ padding: '12px 16px' }}>P95 Latency</th>
                  <th style={{ padding: '12px 16px' }}>4xx Errors</th>
                  <th style={{ padding: '12px 20px' }}>5xx Errors</th>
                </tr>
              </thead>
              <tbody>
                {timeseries.slice(-10).reverse().map((point, idx) => (
                  <tr key={idx} style={{ borderBottom: '1px solid var(--border-color)' }}>
                    <td style={{ padding: '12px 20px', color: 'var(--text-secondary)' }}>
                      {new Date(point.timestamp).toLocaleTimeString()}
                    </td>
                    <td style={{ padding: '12px 16px', fontWeight: 600, color: '#fff' }}>
                      {point.totalRequests}
                    </td>
                    <td style={{ padding: '12px 16px', color: 'var(--text-secondary)' }}>
                      {point.requestsPerSec}
                    </td>
                    <td style={{ padding: '12px 16px', color: '#f59e0b' }}>
                      {point.avgLatencyMs} ms
                    </td>
                    <td style={{ padding: '12px 16px', color: '#f59e0b' }}>
                      {point.p95LatencyMs} ms
                    </td>
                    <td style={{ padding: '12px 16px', color: point.error4xxCount > 0 ? '#ef4444' : 'var(--text-secondary)' }}>
                      {point.error4xxCount}
                    </td>
                    <td style={{ padding: '12px 20px', color: point.error5xxCount > 0 ? '#ef4444' : 'var(--text-secondary)' }}>
                      {point.error5xxCount}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Health Transition Events Audit */}
      <div className="card">
        <div style={{ padding: '16px 20px', borderBottom: '1px solid var(--border-color)' }}>
          <h2 style={{ fontSize: '1.1rem', fontWeight: 600, color: '#fff' }}>
            Recent Backend Health State Transitions
          </h2>
        </div>

        {healthEvents.length === 0 ? (
          <div style={{ padding: '36px', textAlign: 'center', color: 'var(--text-muted)' }}>
            <p>No recent health transition events recorded.</p>
          </div>
        ) : (
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '0.85rem' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
                  <th style={{ padding: '12px 20px' }}>Timestamp</th>
                  <th style={{ padding: '12px 16px' }}>Backend Server</th>
                  <th style={{ padding: '12px 16px' }}>Previous State</th>
                  <th style={{ padding: '12px 16px' }}>New State</th>
                  <th style={{ padding: '12px 20px' }}>Reason</th>
                </tr>
              </thead>
              <tbody>
                {healthEvents.map((event) => (
                  <tr key={event.id} style={{ borderBottom: '1px solid var(--border-color)' }}>
                    <td style={{ padding: '12px 20px', color: 'var(--text-secondary)' }}>
                      {new Date(event.timestamp).toLocaleString()}
                    </td>
                    <td style={{ padding: '12px 16px', fontWeight: 600, color: '#fff' }}>
                      {event.backendName}
                    </td>
                    <td style={{ padding: '12px 16px', color: 'var(--text-muted)' }}>
                      {event.previousStatus}
                    </td>
                    <td style={{ padding: '12px 16px' }}>
                      <span
                        style={{
                          padding: '3px 8px',
                          borderRadius: '4px',
                          fontSize: '0.75rem',
                          fontWeight: 600,
                          backgroundColor: event.newStatus === 'HEALTHY' ? 'rgba(16, 185, 129, 0.15)' : 'rgba(239, 68, 68, 0.15)',
                          color: event.newStatus === 'HEALTHY' ? '#10b981' : '#ef4444',
                        }}
                      >
                        {event.newStatus}
                      </span>
                    </td>
                    <td style={{ padding: '12px 20px', color: 'var(--text-secondary)' }}>
                      {event.reason}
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

export default Monitoring;
