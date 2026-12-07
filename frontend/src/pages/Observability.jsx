import React, { useState, useEffect, useMemo } from 'react';
import { useAuth } from '../context/AuthContext';
import observabilityApi from '../api/observabilityApi';
import {
  Activity,
  Cpu,
  Layers,
  AlertTriangle,
  CheckCircle2,
  XCircle,
  Clock,
  Search,
  RefreshCw,
  Terminal,
  Database,
  ShieldAlert,
  Server,
  ArrowRight,
  ExternalLink,
  Zap,
  Flame,
  FileText,
  Filter,
  BookOpen,
  Play,
  HardDrive,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const Observability = () => {
  const { user } = useAuth();
  const tenantId = user?.activeTenantId || user?.tenantId || null;

  const [activeTab, setActiveTab] = useState('overview'); // overview, traces, logs, slos, incidents, infrastructure, metrics
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [autoRefresh, setAutoRefresh] = useState(false);

  // Overview Data
  const [overview, setOverview] = useState(null);
  const [diagnostics, setDiagnostics] = useState([]);

  // Distributed Traces State
  const [traces, setTraces] = useState([]);
  const [traceSearchId, setTraceSearchId] = useState('');
  const [traceErrorsOnly, setTraceErrorsOnly] = useState(false);
  const [selectedTrace, setSelectedTrace] = useState(null);
  const [showTraceModal, setShowTraceModal] = useState(false);

  // Structured Logs State
  const [logs, setLogs] = useState([]);
  const [logLevel, setLogLevel] = useState('');
  const [logSearch, setLogSearch] = useState('');
  const [logTraceId, setLogTraceId] = useState('');

  // SLO State
  const [slos, setSlos] = useState([]);
  const [sloWindowHours, setSloWindowHours] = useState(24);

  // Correlated Incidents State
  const [incidents, setIncidents] = useState([]);

  // Service Catalog & Diagnostics State
  const [serviceCatalog, setServiceCatalog] = useState([]);
  const [catalogFilter, setCatalogFilter] = useState('ALL'); // ALL, PLATFORM, CUSTOMER_FLEET
  const [structuredDiagnostics, setStructuredDiagnostics] = useState([]);

  // Game Day & Runbooks State
  const [gameDayScenarios, setGameDayScenarios] = useState([]);
  const [lastGameDayResult, setLastGameDayResult] = useState(null);
  const [simulatingScenario, setSimulatingScenario] = useState('');

  const loadData = async () => {
    setLoading(true);
    setError('');
    try {
      if (activeTab === 'overview') {
        const [overviewRes, diagRes, structDiagRes] = await Promise.all([
          observabilityApi.getOverview(tenantId),
          observabilityApi.getDiagnostics(),
          typeof observabilityApi.getStructuredDiagnostics === 'function'
            ? observabilityApi.getStructuredDiagnostics().catch(() => ({ data: [] }))
            : Promise.resolve({ data: [] }),
        ]);
        setOverview(overviewRes.data);
        setDiagnostics(diagRes.data || []);
        setStructuredDiagnostics(structDiagRes?.data || []);
      } else if (activeTab === 'catalog') {
        const res = await observabilityApi.getServiceCatalog();
        setServiceCatalog(res.data || []);
      } else if (activeTab === 'gameday') {
        const res = await observabilityApi.getGameDayScenarios();
        setGameDayScenarios(res.data || []);
      } else if (activeTab === 'traces') {
        const res = await observabilityApi.getTraces({
          tenantId: tenantId || undefined,
          errorsOnly: traceErrorsOnly,
          limit: 50,
        });
        setTraces(res.data || []);
      } else if (activeTab === 'logs') {
        const res = await observabilityApi.getLogs({
          tenantId: tenantId || undefined,
          level: logLevel || undefined,
          search: logSearch || undefined,
          traceId: logTraceId || undefined,
          limit: 100,
        });
        setLogs(res.data || []);
      } else if (activeTab === 'slos') {
        const res = await observabilityApi.getSlos(tenantId || undefined, sloWindowHours);
        setSlos(res.data || []);
      } else if (activeTab === 'incidents') {
        const res = await observabilityApi.getIncidents(tenantId || undefined);
        setIncidents(res.data || []);
      } else if (activeTab === 'infrastructure') {
        const overviewRes = await observabilityApi.getOverview(tenantId);
        setOverview(overviewRes.data);
      }
    } catch (err) {
      console.error('Failed to load observability data:', err);
      setError(err?.response?.data?.message || 'Failed to load observability telemetry data.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [activeTab, tenantId, traceErrorsOnly, sloWindowHours]);

  useEffect(() => {
    if (!autoRefresh) return;
    const interval = setInterval(() => {
      loadData();
    }, 10000);
    return () => clearInterval(interval);
  }, [autoRefresh, activeTab, tenantId, traceErrorsOnly, sloWindowHours]);

  // Handle Trace ID Search
  const handleTraceLookup = async (e) => {
    e?.preventDefault();
    if (!traceSearchId.trim()) {
      loadData();
      return;
    }
    setLoading(true);
    setError('');
    try {
      const res = await observabilityApi.getTraceById(traceSearchId.trim());
      setSelectedTrace(res.data);
      setShowTraceModal(true);
    } catch (err) {
      setError(`Trace with ID "${traceSearchId}" was not found or is no longer retained in memory.`);
    } finally {
      setLoading(false);
    }
  };

  // Inspect trace details
  const openTraceWaterfall = async (trace) => {
    setSelectedTrace(trace);
    setShowTraceModal(true);
  };

  const formatBytes = (bytes) => {
    if (!bytes || bytes === 0) return '0 B';
    const k = 1024;
    const sizes = ['B', 'KB', 'MB', 'GB', 'TB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));
    return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i];
  };

  const formatDuration = (ms) => {
    if (ms < 1) return '< 1 ms';
    if (ms < 1000) return `${ms} ms`;
    return `${(ms / 1000).toFixed(2)} s`;
  };

  const handleExecuteGameDay = async (scenarioId) => {
    setSimulatingScenario(scenarioId);
    setError('');
    try {
      const res = await observabilityApi.executeGameDayScenario(scenarioId);
      setLastGameDayResult(res.data);
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to execute Game Day simulation.');
    } finally {
      setSimulatingScenario('');
    }
  };

  const tabs = [
    { id: 'overview', label: 'Global Overview', icon: Activity },
    { id: 'catalog', label: 'Service Catalog', icon: HardDrive },
    { id: 'traces', label: 'Distributed Tracing', icon: Layers },
    { id: 'logs', label: 'Structured Logs', icon: Terminal },
    { id: 'slos', label: 'SLOs & Error Budgets', icon: ShieldAlert },
    { id: 'incidents', label: 'Incident Correlation', icon: Flame },
    { id: 'gameday', label: 'SRE Game Days & Runbooks', icon: BookOpen },
    { id: 'infrastructure', label: 'JVM & Infrastructure', icon: Cpu },
    { id: 'metrics', label: 'Prometheus Metrics', icon: Database },
  ];

  return (
    <div style={{ padding: '24px', maxWidth: '1440px', margin: '0 auto' }}>
      {/* Page Header */}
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
            <Activity size={28} color="var(--primary)" />
            <h1 style={{ fontSize: '1.875rem', fontWeight: 700, letterSpacing: '-0.02em', color: '#fff' }}>
              Advanced Observability & SRE
            </h1>
          </div>
          <p style={{ color: 'var(--text-secondary)', marginTop: '4px', fontSize: '0.9rem' }}>
            Unified real-time telemetry, distributed W3C tracing, structured log correlation, SLO error budgets, and SRE intelligence.
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
          <button
            onClick={() => setAutoRefresh(!autoRefresh)}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 14px',
              borderRadius: 'var(--radius-sm)',
              fontSize: '0.85rem',
              fontWeight: 500,
              cursor: 'pointer',
              border: '1px solid var(--border-color)',
              backgroundColor: autoRefresh ? 'var(--primary-glow)' : 'var(--bg-surface)',
              color: autoRefresh ? '#fff' : 'var(--text-secondary)',
              transition: 'var(--transition)',
            }}
          >
            <Clock size={16} />
            <span>{autoRefresh ? 'Live (10s)' : 'Auto-refresh: Off'}</span>
          </button>

          <button
            onClick={loadData}
            disabled={loading}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 14px',
              borderRadius: 'var(--radius-sm)',
              fontSize: '0.85rem',
              fontWeight: 500,
              cursor: 'pointer',
              border: '1px solid var(--border-color)',
              backgroundColor: 'var(--bg-surface)',
              color: '#fff',
              transition: 'var(--transition)',
            }}
          >
            <RefreshCw size={16} className={loading ? 'spin' : ''} />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      {error && (
        <div style={{ marginBottom: '20px' }}>
          <Alert type="error" message={error} onClose={() => setError('')} />
        </div>
      )}

      {/* Tabs Navigation */}
      <div
        style={{
          display: 'flex',
          gap: '8px',
          borderBottom: '1px solid var(--border-color)',
          marginBottom: '24px',
          overflowX: 'auto',
          paddingBottom: '4px',
        }}
      >
        {tabs.map((tab) => {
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
                padding: '10px 16px',
                borderRadius: 'var(--radius-sm) var(--radius-sm) 0 0',
                border: 'none',
                background: isActive ? 'var(--bg-surface)' : 'transparent',
                color: isActive ? '#fff' : 'var(--text-secondary)',
                fontWeight: isActive ? 600 : 500,
                fontSize: '0.875rem',
                cursor: 'pointer',
                borderBottom: isActive ? '2px solid var(--primary)' : '2px solid transparent',
                transition: 'var(--transition)',
                whiteSpace: 'nowrap',
              }}
            >
              <Icon size={16} />
              <span>{tab.label}</span>
            </button>
          );
        })}
      </div>

      {/* TAB 1: GLOBAL OVERVIEW */}
      {activeTab === 'overview' && (
        <div>
          {/* Diagnostic Recommendations Banner */}
          {diagnostics && diagnostics.length > 0 && (
            <div
              style={{
                backgroundColor: 'rgba(99, 102, 241, 0.08)',
                border: '1px solid rgba(99, 102, 241, 0.25)',
                borderRadius: 'var(--radius-md)',
                padding: '16px 20px',
                marginBottom: '24px',
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '8px' }}>
                <Zap size={18} color="var(--primary)" />
                <h3 style={{ fontSize: '0.95rem', fontWeight: 600, color: '#fff' }}>
                  Operational SRE Diagnostic Recommendations
                </h3>
              </div>
              <ul style={{ paddingLeft: '20px', margin: 0, color: 'var(--text-secondary)', fontSize: '0.875rem' }}>
                {diagnostics.map((diag, idx) => (
                  <li key={idx} style={{ marginBottom: '4px' }}>
                    {diag}
                  </li>
                ))}
              </ul>
            </div>
          )}

          {/* KPI Stat Cards */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
              gap: '16px',
              marginBottom: '24px',
            }}
          >
            <div
              style={{
                backgroundColor: 'var(--bg-secondary)',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-md)',
                padding: '18px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>
                  Backend Health
                </span>
                <Server size={18} color="var(--success)" />
              </div>
              <div style={{ fontSize: '1.75rem', fontWeight: 700, color: '#fff', marginTop: '8px' }}>
                {overview?.healthyBackends ?? 0}
                <span style={{ fontSize: '1rem', color: 'var(--text-secondary)', fontWeight: 400 }}>
                  {' '}
                  / {(overview?.healthyBackends ?? 0) + (overview?.unhealthyBackends ?? 0)}
                </span>
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--success)', marginTop: '4px' }}>
                Operational & Serving Traffic
              </div>
            </div>

            <div
              style={{
                backgroundColor: 'var(--bg-secondary)',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-md)',
                padding: '18px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>
                  Circuit Breakers
                </span>
                <ShieldAlert size={18} color={overview?.openCircuitBreakers > 0 ? 'var(--danger)' : 'var(--success)'} />
              </div>
              <div
                style={{
                  fontSize: '1.75rem',
                  fontWeight: 700,
                  color: overview?.openCircuitBreakers > 0 ? 'var(--danger)' : '#fff',
                  marginTop: '8px',
                }}
              >
                {overview?.openCircuitBreakers ?? 0}
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                {overview?.openCircuitBreakers > 0 ? 'Trip isolation active' : 'All circuits closed'}
              </div>
            </div>

            <div
              style={{
                backgroundColor: 'var(--bg-secondary)',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-md)',
                padding: '18px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>
                  Active Alerts
                </span>
                <AlertTriangle size={18} color={overview?.activeAlerts > 0 ? 'var(--warning)' : 'var(--text-muted)'} />
              </div>
              <div
                style={{
                  fontSize: '1.75rem',
                  fontWeight: 700,
                  color: overview?.activeAlerts > 0 ? 'var(--warning)' : '#fff',
                  marginTop: '8px',
                }}
              >
                {overview?.activeAlerts ?? 0}
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                Open operational alerts
              </div>
            </div>

            <div
              style={{
                backgroundColor: 'var(--bg-secondary)',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-md)',
                padding: '18px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>
                  Correlated Incidents
                </span>
                <Flame size={18} color={overview?.correlatedIncidents?.length > 0 ? 'var(--danger)' : 'var(--success)'} />
              </div>
              <div
                style={{
                  fontSize: '1.75rem',
                  fontWeight: 700,
                  color: overview?.correlatedIncidents?.length > 0 ? 'var(--danger)' : '#fff',
                  marginTop: '8px',
                }}
              >
                {overview?.correlatedIncidents?.length ?? 0}
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
                Multi-signal anomalies
              </div>
            </div>
          </div>

          {/* Quick Metrics: JVM & HikariCP */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(400px, 1fr))', gap: '20px' }}>
            {/* JVM Heap Utilization */}
            <div
              style={{
                backgroundColor: 'var(--bg-secondary)',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-md)',
                padding: '20px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <Cpu size={18} color="var(--primary)" />
                  <h3 style={{ fontSize: '1rem', fontWeight: 600, color: '#fff' }}>JVM Heap Memory</h3>
                </div>
                <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)' }}>
                  {formatBytes(overview?.jvm?.heapUsedBytes)} / {formatBytes(overview?.jvm?.heapMaxBytes)}
                </span>
              </div>

              {/* Progress Bar */}
              <div
                style={{
                  width: '100%',
                  height: '10px',
                  backgroundColor: 'var(--bg-surface)',
                  borderRadius: '5px',
                  overflow: 'hidden',
                  marginBottom: '12px',
                }}
              >
                <div
                  style={{
                    width: `${Math.min(100, overview?.jvm?.heapUtilizationPercent || 0)}%`,
                    height: '100%',
                    backgroundColor:
                      (overview?.jvm?.heapUtilizationPercent || 0) > 85
                        ? 'var(--danger)'
                        : (overview?.jvm?.heapUtilizationPercent || 0) > 70
                        ? 'var(--warning)'
                        : 'var(--success)',
                    transition: 'width 0.4s ease',
                  }}
                />
              </div>

              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                <span>Utilization: {(overview?.jvm?.heapUtilizationPercent || 0).toFixed(1)}%</span>
                <span>Threads: {overview?.jvm?.threadCount || 0}</span>
                <span>GC Runs: {overview?.jvm?.gcCount || 0}</span>
              </div>
            </div>

            {/* Database Connection Pool */}
            <div
              style={{
                backgroundColor: 'var(--bg-secondary)',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-md)',
                padding: '20px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <Database size={18} color="var(--info)" />
                  <h3 style={{ fontSize: '1rem', fontWeight: 600, color: '#fff' }}>HikariCP Connection Pool</h3>
                </div>
                <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)' }}>
                  Active: {overview?.databasePool?.activeConnections ?? 0} / Total: {overview?.databasePool?.totalConnections ?? 0}
                </span>
              </div>

              {/* Progress Bar */}
              <div
                style={{
                  width: '100%',
                  height: '10px',
                  backgroundColor: 'var(--bg-surface)',
                  borderRadius: '5px',
                  overflow: 'hidden',
                  marginBottom: '12px',
                }}
              >
                <div
                  style={{
                    width: `${
                      overview?.databasePool?.totalConnections > 0
                        ? ((overview.databasePool.activeConnections || 0) / overview.databasePool.totalConnections) * 100
                        : 0
                    }%`,
                    height: '100%',
                    backgroundColor: 'var(--info)',
                    transition: 'width 0.4s ease',
                  }}
                />
              </div>

              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                <span>Idle: {overview?.databasePool?.idleConnections ?? 0}</span>
                <span>Awaiting Threads: {overview?.databasePool?.threadsAwaitingConnection ?? 0}</span>
                <span style={{ color: 'var(--success)' }}>Optimal</span>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* TAB 2: DISTRIBUTED TRACING */}
      {activeTab === 'traces' && (
        <div>
          {/* Search & Filter Header */}
          <div
            style={{
              display: 'flex',
              gap: '12px',
              alignItems: 'center',
              marginBottom: '20px',
              flexWrap: 'wrap',
              backgroundColor: 'var(--bg-secondary)',
              padding: '14px 18px',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--border-color)',
            }}
          >
            <form onSubmit={handleTraceLookup} style={{ display: 'flex', gap: '8px', flex: 1, minWidth: '280px' }}>
              <div style={{ position: 'relative', flex: 1 }}>
                <Search
                  size={16}
                  style={{ position: 'absolute', left: '12px', top: '50%', transform: 'translateY(-50%)', color: 'var(--text-muted)' }}
                />
                <input
                  type="text"
                  placeholder="Lookup Trace ID (e.g., 4bf92f3577b34da6a3ce929d0e0e4736)..."
                  value={traceSearchId}
                  onChange={(e) => setTraceSearchId(e.target.value)}
                  style={{
                    width: '100%',
                    padding: '8px 12px 8px 36px',
                    backgroundColor: 'var(--bg-surface)',
                    border: '1px solid var(--border-color)',
                    borderRadius: 'var(--radius-sm)',
                    color: '#fff',
                    fontSize: '0.875rem',
                  }}
                />
              </div>
              <button
                type="submit"
                style={{
                  padding: '8px 16px',
                  backgroundColor: 'var(--primary)',
                  color: '#fff',
                  border: 'none',
                  borderRadius: 'var(--radius-sm)',
                  fontSize: '0.875rem',
                  fontWeight: 500,
                  cursor: 'pointer',
                }}
              >
                Lookup
              </button>
            </form>

            <label style={{ display: 'flex', alignItems: 'center', gap: '6px', fontSize: '0.875rem', color: 'var(--text-secondary)', cursor: 'pointer' }}>
              <input
                type="checkbox"
                checked={traceErrorsOnly}
                onChange={(e) => setTraceErrorsOnly(e.target.checked)}
              />
              <span>Errors only</span>
            </label>
          </div>

          {/* Traces Table */}
          <div
            style={{
              backgroundColor: 'var(--bg-secondary)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-md)',
              overflow: 'hidden',
            }}
          >
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '0.875rem' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)', backgroundColor: 'var(--bg-surface)' }}>
                  <th style={{ padding: '12px 16px' }}>Trace ID</th>
                  <th style={{ padding: '12px 16px' }}>Operation / Domain</th>
                  <th style={{ padding: '12px 16px' }}>Status</th>
                  <th style={{ padding: '12px 16px' }}>Total Latency</th>
                  <th style={{ padding: '12px 16px' }}>Spans</th>
                  <th style={{ padding: '12px 16px' }}>Timestamp</th>
                  <th style={{ padding: '12px 16px', textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {traces.length === 0 ? (
                  <tr>
                    <td colSpan={7} style={{ padding: '32px', textAlign: 'center', color: 'var(--text-muted)' }}>
                      No distributed traces recorded in ring buffer matching criteria.
                    </td>
                  </tr>
                ) : (
                  traces.map((trace) => (
                    <tr
                      key={trace.traceId}
                      style={{
                        borderBottom: '1px solid var(--border-color)',
                        transition: 'var(--transition)',
                      }}
                    >
                      <td style={{ padding: '12px 16px', fontFamily: 'monospace', color: 'var(--primary)' }}>
                        {trace.traceId.slice(0, 16)}...
                      </td>
                      <td style={{ padding: '12px 16px' }}>
                        <div style={{ fontWeight: 500, color: '#fff' }}>{trace.rootOperation}</div>
                        <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>{trace.domain || 'N/A'}</div>
                      </td>
                      <td style={{ padding: '12px 16px' }}>
                        <span
                          style={{
                            padding: '3px 8px',
                            borderRadius: '12px',
                            fontSize: '0.75rem',
                            fontWeight: 600,
                            backgroundColor: trace.statusCode >= 500 ? 'var(--danger-bg)' : trace.statusCode >= 400 ? 'var(--warning-bg)' : 'var(--success-bg)',
                            color: trace.statusCode >= 500 ? 'var(--danger)' : trace.statusCode >= 400 ? 'var(--warning)' : 'var(--success)',
                          }}
                        >
                          {trace.statusCode}
                        </span>
                      </td>
                      <td style={{ padding: '12px 16px', fontWeight: 500 }}>
                        {formatDuration(trace.totalDurationMs)}
                      </td>
                      <td style={{ padding: '12px 16px' }}>
                        <span style={{ backgroundColor: 'var(--bg-surface)', padding: '2px 8px', borderRadius: '4px', fontSize: '0.8rem' }}>
                          {trace.spans?.length || 0} spans
                        </span>
                      </td>
                      <td style={{ padding: '12px 16px', color: 'var(--text-secondary)', fontSize: '0.8rem' }}>
                        {trace.timestamp ? new Date(trace.timestamp).toLocaleTimeString() : 'N/A'}
                      </td>
                      <td style={{ padding: '12px 16px', textAlign: 'right' }}>
                        <button
                          onClick={() => openTraceWaterfall(trace)}
                          style={{
                            padding: '6px 12px',
                            backgroundColor: 'var(--bg-surface)',
                            border: '1px solid var(--border-color)',
                            borderRadius: 'var(--radius-sm)',
                            color: '#fff',
                            fontSize: '0.8rem',
                            cursor: 'pointer',
                          }}
                        >
                          Waterfall View
                        </button>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* TAB 3: STRUCTURED LOGS */}
      {activeTab === 'logs' && (
        <div>
          {/* Log Filters */}
          <div
            style={{
              display: 'flex',
              gap: '12px',
              alignItems: 'center',
              marginBottom: '20px',
              flexWrap: 'wrap',
              backgroundColor: 'var(--bg-secondary)',
              padding: '14px 18px',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--border-color)',
            }}
          >
            <div style={{ flex: 1, minWidth: '220px', position: 'relative' }}>
              <Search
                size={16}
                style={{ position: 'absolute', left: '12px', top: '50%', transform: 'translateY(-50%)', color: 'var(--text-muted)' }}
              />
              <input
                type="text"
                placeholder="Search log message..."
                value={logSearch}
                onChange={(e) => setLogSearch(e.target.value)}
                onKeyDown={(e) => e.key === 'Enter' && loadData()}
                style={{
                  width: '100%',
                  padding: '8px 12px 8px 36px',
                  backgroundColor: 'var(--bg-surface)',
                  border: '1px solid var(--border-color)',
                  borderRadius: 'var(--radius-sm)',
                  color: '#fff',
                  fontSize: '0.875rem',
                }}
              />
            </div>

            <div style={{ minWidth: '140px' }}>
              <select
                value={logLevel}
                onChange={(e) => setLogLevel(e.target.value)}
                style={{
                  width: '100%',
                  padding: '8px 12px',
                  backgroundColor: 'var(--bg-surface)',
                  border: '1px solid var(--border-color)',
                  borderRadius: 'var(--radius-sm)',
                  color: '#fff',
                  fontSize: '0.875rem',
                }}
              >
                <option value="">All Log Levels</option>
                <option value="INFO">INFO</option>
                <option value="WARN">WARN</option>
                <option value="ERROR">ERROR</option>
                <option value="DEBUG">DEBUG</option>
              </select>
            </div>

            <div style={{ flex: 1, minWidth: '200px' }}>
              <input
                type="text"
                placeholder="Filter by Trace ID..."
                value={logTraceId}
                onChange={(e) => setLogTraceId(e.target.value)}
                onKeyDown={(e) => e.key === 'Enter' && loadData()}
                style={{
                  width: '100%',
                  padding: '8px 12px',
                  backgroundColor: 'var(--bg-surface)',
                  border: '1px solid var(--border-color)',
                  borderRadius: 'var(--radius-sm)',
                  color: '#fff',
                  fontSize: '0.875rem',
                }}
              />
            </div>

            <button
              onClick={loadData}
              style={{
                padding: '8px 16px',
                backgroundColor: 'var(--primary)',
                color: '#fff',
                border: 'none',
                borderRadius: 'var(--radius-sm)',
                fontSize: '0.875rem',
                fontWeight: 500,
                cursor: 'pointer',
              }}
            >
              Apply Filter
            </button>
          </div>

          {/* Sensitive Data Notice */}
          <div
            style={{
              padding: '10px 16px',
              backgroundColor: 'rgba(16, 185, 129, 0.08)',
              border: '1px solid rgba(16, 185, 129, 0.25)',
              borderRadius: 'var(--radius-sm)',
              marginBottom: '16px',
              fontSize: '0.8rem',
              color: 'var(--text-secondary)',
              display: 'flex',
              alignItems: 'center',
              gap: '8px',
            }}
          >
            <CheckCircle2 size={16} color="var(--success)" />
            <span>
              Zero-Trust Redaction Engine Active: All API keys, tokens, webhook secrets, and authorization credentials are sanitized before log persistence.
            </span>
          </div>

          {/* Structured Logs Viewer */}
          <div
            style={{
              backgroundColor: 'var(--bg-secondary)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-md)',
              overflow: 'hidden',
              fontFamily: 'monospace',
              fontSize: '0.85rem',
            }}
          >
            {logs.length === 0 ? (
              <div style={{ padding: '32px', textAlign: 'center', color: 'var(--text-muted)' }}>
                No structured logs found matching criteria.
              </div>
            ) : (
              logs.map((entry) => (
                <div
                  key={entry.id}
                  style={{
                    padding: '12px 16px',
                    borderBottom: '1px solid var(--border-color)',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: '6px',
                  }}
                >
                  <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                    <span style={{ color: 'var(--text-muted)', fontSize: '0.78rem' }}>
                      {entry.timestamp ? new Date(entry.timestamp).toISOString() : 'N/A'}
                    </span>
                    <span
                      style={{
                        padding: '2px 6px',
                        borderRadius: '4px',
                        fontSize: '0.75rem',
                        fontWeight: 700,
                        backgroundColor:
                          entry.level === 'ERROR'
                            ? 'var(--danger-bg)'
                            : entry.level === 'WARN'
                            ? 'var(--warning-bg)'
                            : 'rgba(99, 102, 241, 0.15)',
                        color:
                          entry.level === 'ERROR'
                            ? 'var(--danger)'
                            : entry.level === 'WARN'
                            ? 'var(--warning)'
                            : 'var(--primary)',
                      }}
                    >
                      {entry.level}
                    </span>
                    <span style={{ color: 'var(--text-secondary)', fontSize: '0.8rem' }}>
                      [{entry.serviceName}]
                    </span>
                    {entry.traceId && (
                      <span style={{ color: 'var(--info)', fontSize: '0.8rem' }}>
                        trace: {entry.traceId.slice(0, 16)}...
                      </span>
                    )}
                    {entry.eventType && (
                      <span style={{ color: 'var(--text-muted)', fontSize: '0.8rem' }}>
                        event: {entry.eventType}
                      </span>
                    )}
                  </div>
                  <div style={{ color: '#fff', wordBreak: 'break-all' }}>
                    {entry.message}
                  </div>
                  {entry.metadata && Object.keys(entry.metadata).length > 0 && (
                    <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '2px' }}>
                      {JSON.stringify(entry.metadata)}
                    </div>
                  )}
                </div>
              ))
            )}
          </div>
        </div>
      )}

      {/* TAB 4: SLOs & ERROR BUDGETS */}
      {activeTab === 'slos' && (
        <div>
          {/* Time Window Selector */}
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              marginBottom: '20px',
              backgroundColor: 'var(--bg-secondary)',
              padding: '14px 18px',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--border-color)',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <ShieldAlert size={20} color="var(--primary)" />
              <span style={{ fontWeight: 600, color: '#fff' }}>Service Level Objectives & Error Budget Depletion</span>
            </div>

            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)' }}>Window:</span>
              <select
                value={sloWindowHours}
                onChange={(e) => setSloWindowHours(Number(e.target.value))}
                style={{
                  padding: '6px 12px',
                  backgroundColor: 'var(--bg-surface)',
                  border: '1px solid var(--border-color)',
                  borderRadius: 'var(--radius-sm)',
                  color: '#fff',
                  fontSize: '0.85rem',
                }}
              >
                <option value={1}>Last 1 Hour</option>
                <option value={6}>Last 6 Hours</option>
                <option value={24}>Last 24 Hours</option>
                <option value={168}>Last 7 Days (168h)</option>
              </select>
            </div>
          </div>

          {/* SLO Status Cards Grid */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(340px, 1fr))', gap: '20px' }}>
            {slos.length === 0 ? (
              <div
                style={{
                  gridColumn: '1 / -1',
                  padding: '40px',
                  backgroundColor: 'var(--bg-secondary)',
                  borderRadius: 'var(--radius-md)',
                  textAlign: 'center',
                  color: 'var(--text-muted)',
                }}
              >
                No active Service Level Objectives configured for this tenant.
              </div>
            ) : (
              slos.map((slo) => (
                <div
                  key={slo.sloId}
                  style={{
                    backgroundColor: 'var(--bg-secondary)',
                    border: '1px solid var(--border-color)',
                    borderRadius: 'var(--radius-md)',
                    padding: '20px',
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '14px' }}>
                    <div>
                      <h3 style={{ fontSize: '1.05rem', fontWeight: 600, color: '#fff' }}>{slo.name}</h3>
                      <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginTop: '2px' }}>
                        Type: {slo.sliType}
                      </div>
                    </div>
                    <span
                      style={{
                        padding: '4px 10px',
                        borderRadius: '12px',
                        fontSize: '0.75rem',
                        fontWeight: 700,
                        backgroundColor:
                          slo.status === 'HEALTHY'
                            ? 'var(--success-bg)'
                            : slo.status === 'AT_RISK'
                            ? 'var(--warning-bg)'
                            : 'var(--danger-bg)',
                        color:
                          slo.status === 'HEALTHY'
                            ? 'var(--success)'
                            : slo.status === 'AT_RISK'
                            ? 'var(--warning)'
                            : 'var(--danger)',
                      }}
                    >
                      {slo.status}
                    </span>
                  </div>

                  {/* SLI Measurement */}
                  <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: '16px' }}>
                    <div>
                      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>Target</div>
                      <div style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff' }}>
                        {slo.targetValue}%
                      </div>
                    </div>
                    <div style={{ textAlign: 'right' }}>
                      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', textTransform: 'uppercase' }}>Actual (SLI)</div>
                      <div
                        style={{
                          fontSize: '1.25rem',
                          fontWeight: 600,
                          color: slo.compliant ? 'var(--success)' : 'var(--danger)',
                        }}
                      >
                        {slo.currentValue.toFixed(3)}%
                      </div>
                    </div>
                  </div>

                  {/* Error Budget Remaining Gauge */}
                  <div style={{ marginBottom: '14px' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem', marginBottom: '6px' }}>
                      <span style={{ color: 'var(--text-secondary)' }}>Remaining Error Budget</span>
                      <span
                        style={{
                          fontWeight: 600,
                          color:
                            slo.remainingErrorBudgetPct > 50
                              ? 'var(--success)'
                              : slo.remainingErrorBudgetPct > 20
                              ? 'var(--warning)'
                              : 'var(--danger)',
                        }}
                      >
                        {slo.remainingErrorBudgetPct.toFixed(1)}%
                      </span>
                    </div>
                    <div
                      style={{
                        width: '100%',
                        height: '8px',
                        backgroundColor: 'var(--bg-surface)',
                        borderRadius: '4px',
                        overflow: 'hidden',
                      }}
                    >
                      <div
                        style={{
                          width: `${Math.max(0, Math.min(100, slo.remainingErrorBudgetPct))}%`,
                          height: '100%',
                          backgroundColor:
                            slo.remainingErrorBudgetPct > 50
                              ? 'var(--success)'
                              : slo.remainingErrorBudgetPct > 20
                              ? 'var(--warning)'
                              : 'var(--danger)',
                          transition: 'width 0.4s ease',
                        }}
                      />
                    </div>
                  </div>

                  {/* Burn Rate */}
                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      fontSize: '0.8rem',
                      padding: '8px 12px',
                      backgroundColor: 'var(--bg-surface)',
                      borderRadius: 'var(--radius-sm)',
                    }}
                  >
                    <span style={{ color: 'var(--text-secondary)' }}>Current Burn Rate</span>
                    <span
                      style={{
                        fontWeight: 600,
                        color: slo.burnRate > 1.0 ? 'var(--danger)' : 'var(--success)',
                      }}
                    >
                      {slo.burnRate.toFixed(2)}x {slo.burnRate > 1.0 ? '(Fast Burn)' : '(Normal)'}
                    </span>
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      )}

      {/* TAB 5: INCIDENT CORRELATION */}
      {activeTab === 'incidents' && (
        <div>
          <div
            style={{
              padding: '16px 20px',
              backgroundColor: 'var(--bg-secondary)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-md)',
              marginBottom: '24px',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <Flame size={20} color="var(--danger)" />
              <h3 style={{ fontSize: '1rem', fontWeight: 600, color: '#fff' }}>
                Multi-Signal Automated Incident Correlation
              </h3>
            </div>
            <p style={{ color: 'var(--text-secondary)', fontSize: '0.85rem', marginTop: '4px' }}>
              Synthesizes raw alerts, circuit breaker transitions, and backend health status into actionable root cause hypotheses.
            </p>
          </div>

          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            {incidents.length === 0 ? (
              <div
                style={{
                  padding: '40px',
                  backgroundColor: 'var(--bg-secondary)',
                  borderRadius: 'var(--radius-md)',
                  textAlign: 'center',
                  color: 'var(--text-muted)',
                }}
              >
                No active correlated operational incidents. All systems functioning normally.
              </div>
            ) : (
              incidents.map((inc) => (
                <div
                  key={inc.correlationId}
                  style={{
                    backgroundColor: 'var(--bg-secondary)',
                    border: '1px solid var(--border-color)',
                    borderRadius: 'var(--radius-md)',
                    padding: '20px',
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '12px' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                      <span
                        style={{
                          padding: '4px 10px',
                          borderRadius: '12px',
                          fontSize: '0.75rem',
                          fontWeight: 700,
                          backgroundColor:
                            inc.severity === 'CRITICAL'
                              ? 'var(--danger-bg)'
                              : inc.severity === 'HIGH'
                              ? 'var(--warning-bg)'
                              : 'rgba(99, 102, 241, 0.15)',
                          color:
                            inc.severity === 'CRITICAL'
                              ? 'var(--danger)'
                              : inc.severity === 'HIGH'
                              ? 'var(--warning)'
                              : 'var(--primary)',
                        }}
                      >
                        {inc.severity}
                      </span>
                      <h3 style={{ fontSize: '1.1rem', fontWeight: 600, color: '#fff' }}>{inc.title}</h3>
                    </div>

                    <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                      Observed: {inc.lastObserved ? new Date(inc.lastObserved).toLocaleTimeString() : 'N/A'}
                    </span>
                  </div>

                  {/* Root Cause Hypothesis */}
                  <div
                    style={{
                      padding: '12px 16px',
                      backgroundColor: 'rgba(239, 68, 68, 0.08)',
                      border: '1px solid rgba(239, 68, 68, 0.2)',
                      borderRadius: 'var(--radius-sm)',
                      marginBottom: '14px',
                    }}
                  >
                    <div style={{ fontSize: '0.8rem', fontWeight: 600, color: 'var(--danger)', marginBottom: '4px' }}>
                      ROOT CAUSE HYPOTHESIS:
                    </div>
                    <div style={{ fontSize: '0.9rem', color: '#fff' }}>{inc.rootCauseHypothesis}</div>
                  </div>

                  {/* Contributing Factors & Affected Components */}
                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px', marginBottom: '14px' }}>
                    <div>
                      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', textTransform: 'uppercase', marginBottom: '6px' }}>
                        Contributing Factors
                      </div>
                      <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px' }}>
                        {inc.contributingFactors?.map((f, i) => (
                          <span
                            key={i}
                            style={{
                              padding: '2px 8px',
                              borderRadius: '4px',
                              backgroundColor: 'var(--bg-surface)',
                              fontSize: '0.75rem',
                              color: 'var(--text-secondary)',
                            }}
                          >
                            {f}
                          </span>
                        ))}
                      </div>
                    </div>

                    <div>
                      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', textTransform: 'uppercase', marginBottom: '6px' }}>
                        Affected Components
                      </div>
                      <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px' }}>
                        {inc.affectedComponents?.map((c, i) => (
                          <span
                            key={i}
                            style={{
                              padding: '2px 8px',
                              borderRadius: '4px',
                              backgroundColor: 'var(--bg-surface)',
                              fontSize: '0.75rem',
                              color: 'var(--info)',
                            }}
                          >
                            {c}
                          </span>
                        ))}
                      </div>
                    </div>
                  </div>

                  {/* Recommended Actions */}
                  <div>
                    <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', textTransform: 'uppercase', marginBottom: '6px' }}>
                      Recommended SRE Mitigation Actions
                    </div>
                    <ul style={{ paddingLeft: '18px', margin: 0, color: 'var(--text-secondary)', fontSize: '0.85rem' }}>
                      {inc.recommendedActions?.map((act, i) => (
                        <li key={i}>{act}</li>
                      ))}
                    </ul>
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      )}

      {/* TAB 6: INFRASTRUCTURE & JVM */}
      {activeTab === 'infrastructure' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
          {/* JVM Details */}
          <div
            style={{
              backgroundColor: 'var(--bg-secondary)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-md)',
              padding: '20px',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '16px' }}>
              <Cpu size={20} color="var(--primary)" />
              <h3 style={{ fontSize: '1.05rem', fontWeight: 600, color: '#fff' }}>Java Virtual Machine (JVM) Internals</h3>
            </div>

            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '16px' }}>
              <div style={{ backgroundColor: 'var(--bg-surface)', padding: '14px', borderRadius: 'var(--radius-sm)' }}>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Heap Memory Used</div>
                <div style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff', marginTop: '4px' }}>
                  {formatBytes(overview?.jvm?.heapUsedBytes)}
                </div>
              </div>

              <div style={{ backgroundColor: 'var(--bg-surface)', padding: '14px', borderRadius: 'var(--radius-sm)' }}>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Heap Maximum Limit</div>
                <div style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff', marginTop: '4px' }}>
                  {formatBytes(overview?.jvm?.heapMaxBytes)}
                </div>
              </div>

              <div style={{ backgroundColor: 'var(--bg-surface)', padding: '14px', borderRadius: 'var(--radius-sm)' }}>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Non-Heap Memory Used</div>
                <div style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff', marginTop: '4px' }}>
                  {formatBytes(overview?.jvm?.nonHeapUsedBytes)}
                </div>
              </div>

              <div style={{ backgroundColor: 'var(--bg-surface)', padding: '14px', borderRadius: 'var(--radius-sm)' }}>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Live Threads</div>
                <div style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff', marginTop: '4px' }}>
                  {overview?.jvm?.threadCount ?? 0}
                  <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)' }}>
                    {' '}(Peak: {overview?.jvm?.peakThreadCount ?? 0})
                  </span>
                </div>
              </div>

              <div style={{ backgroundColor: 'var(--bg-surface)', padding: '14px', borderRadius: 'var(--radius-sm)' }}>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Garbage Collection</div>
                <div style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff', marginTop: '4px' }}>
                  {overview?.jvm?.gcCount ?? 0} runs
                </div>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                  Total Pause: {overview?.jvm?.gcTimeMs ?? 0} ms
                </div>
              </div>

              <div style={{ backgroundColor: 'var(--bg-surface)', padding: '14px', borderRadius: 'var(--radius-sm)' }}>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>JVM Uptime</div>
                <div style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff', marginTop: '4px' }}>
                  {overview?.jvm?.uptimeMs ? `${(overview.jvm.uptimeMs / 3600000).toFixed(1)} hrs` : 'N/A'}
                </div>
              </div>
            </div>
          </div>

          {/* Database Pool Details */}
          <div
            style={{
              backgroundColor: 'var(--bg-secondary)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-md)',
              padding: '20px',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '16px' }}>
              <Database size={20} color="var(--info)" />
              <h3 style={{ fontSize: '1.05rem', fontWeight: 600, color: '#fff' }}>HikariCP Connection Pool Status</h3>
            </div>

            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '16px' }}>
              <div style={{ backgroundColor: 'var(--bg-surface)', padding: '14px', borderRadius: 'var(--radius-sm)' }}>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Active Connections</div>
                <div style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff', marginTop: '4px' }}>
                  {overview?.databasePool?.activeConnections ?? 0}
                </div>
              </div>

              <div style={{ backgroundColor: 'var(--bg-surface)', padding: '14px', borderRadius: 'var(--radius-sm)' }}>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Idle Connections</div>
                <div style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff', marginTop: '4px' }}>
                  {overview?.databasePool?.idleConnections ?? 0}
                </div>
              </div>

              <div style={{ backgroundColor: 'var(--bg-surface)', padding: '14px', borderRadius: 'var(--radius-sm)' }}>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Total Pool Size</div>
                <div style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff', marginTop: '4px' }}>
                  {overview?.databasePool?.totalConnections ?? 0}
                </div>
              </div>

              <div style={{ backgroundColor: 'var(--bg-surface)', padding: '14px', borderRadius: 'var(--radius-sm)' }}>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Awaiting Threads</div>
                <div
                  style={{
                    fontSize: '1.25rem',
                    fontWeight: 600,
                    color: (overview?.databasePool?.threadsAwaitingConnection ?? 0) > 0 ? 'var(--danger)' : '#fff',
                    marginTop: '4px',
                  }}
                >
                  {overview?.databasePool?.threadsAwaitingConnection ?? 0}
                </div>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* TAB 7: PROMETHEUS METRICS */}
      {activeTab === 'metrics' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          <div
            style={{
              padding: '20px',
              backgroundColor: 'var(--bg-secondary)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-md)',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '8px' }}>
              <Database size={20} color="var(--primary)" />
              <h3 style={{ fontSize: '1.1rem', fontWeight: 600, color: '#fff' }}>
                Prometheus Metrics & Micrometer Instrumentation
              </h3>
            </div>
            <p style={{ color: 'var(--text-secondary)', fontSize: '0.9rem', marginBottom: '16px' }}>
              SmartLB-AI exports real-time metrics with strictly bounded cardinality tags (method, domain, status_class) to prevent Prometheus time-series explosion.
            </p>

            <div
              style={{
                backgroundColor: 'var(--bg-surface)',
                padding: '14px',
                borderRadius: 'var(--radius-sm)',
                fontFamily: 'monospace',
                fontSize: '0.85rem',
                color: 'var(--info)',
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
              }}
            >
              <span>Endpoint: /actuator/prometheus</span>
              <a
                href="/actuator/prometheus"
                target="_blank"
                rel="noreferrer"
                style={{ color: 'var(--primary)', display: 'flex', alignItems: 'center', gap: '4px', textDecoration: 'underline' }}
              >
                <span>View Raw Output</span>
                <ExternalLink size={14} />
              </a>
            </div>
          </div>

          <div
            style={{
              backgroundColor: 'var(--bg-secondary)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-md)',
              padding: '20px',
            }}
          >
            <h4 style={{ fontSize: '0.95rem', fontWeight: 600, color: '#fff', marginBottom: '14px' }}>
              Core Metric Names & Instrumentation
            </h4>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '12px', fontSize: '0.85rem' }}>
              <div style={{ padding: '12px', backgroundColor: 'var(--bg-surface)', borderRadius: 'var(--radius-sm)' }}>
                <span style={{ fontWeight: 600, color: 'var(--primary)', fontFamily: 'monospace' }}>
                  smartlb.requests.total
                </span>
                <div style={{ color: 'var(--text-secondary)', marginTop: '4px' }}>
                  Counter of all load-balanced requests. Tags: <code>method</code>, <code>domain</code>, <code>status_class</code>.
                </div>
              </div>

              <div style={{ padding: '12px', backgroundColor: 'var(--bg-surface)', borderRadius: 'var(--radius-sm)' }}>
                <span style={{ fontWeight: 600, color: 'var(--primary)', fontFamily: 'monospace' }}>
                  smartlb.request.duration.seconds
                </span>
                <div style={{ color: 'var(--text-secondary)', marginTop: '4px' }}>
                  Timer recording end-to-end request latencies with percentiles (P50, P95, P99).
                </div>
              </div>

              <div style={{ padding: '12px', backgroundColor: 'var(--bg-surface)', borderRadius: 'var(--radius-sm)' }}>
                <span style={{ fontWeight: 600, color: 'var(--primary)', fontFamily: 'monospace' }}>
                  smartlb.requests.active
                </span>
                <div style={{ color: 'var(--text-secondary)', marginTop: '4px' }}>
                  Gauge tracking currently in-flight proxy requests across all worker threads.
                </div>
              </div>

              <div style={{ padding: '12px', backgroundColor: 'var(--bg-surface)', borderRadius: 'var(--radius-sm)' }}>
                <span style={{ fontWeight: 600, color: 'var(--primary)', fontFamily: 'monospace' }}>
                  smartlb.backend.errors.total
                </span>
                <div style={{ color: 'var(--text-secondary)', marginTop: '4px' }}>
                  Counter of failed upstream proxy connections, connection resets, and 5xx upstream responses.
                </div>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* TAB 8: PRODUCTION SERVICE CATALOG */}
      {activeTab === 'catalog' && (
        <div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px', flexWrap: 'wrap', gap: '12px' }}>
            <div>
              <h3 style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff' }}>Production Service Catalog</h3>
              <p style={{ color: 'var(--text-secondary)', fontSize: '0.875rem', marginTop: '4px' }}>
                Inventory of SmartLB-AI core microservices, managed cloud infrastructure, and customer target fleets.
              </p>
            </div>
            <div style={{ display: 'flex', gap: '8px' }}>
              {['ALL', 'PLATFORM', 'CUSTOMER_FLEET'].map((f) => (
                <button
                  key={f}
                  onClick={() => setCatalogFilter(f)}
                  style={{
                    padding: '6px 12px',
                    borderRadius: 'var(--radius-sm)',
                    fontSize: '0.8rem',
                    fontWeight: 600,
                    cursor: 'pointer',
                    border: '1px solid var(--border-color)',
                    backgroundColor: catalogFilter === f ? 'var(--primary)' : 'var(--bg-surface)',
                    color: '#fff',
                    transition: 'var(--transition)',
                  }}
                >
                  {f.replace('_', ' ')}
                </button>
              ))}
            </div>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(360px, 1fr))', gap: '16px' }}>
            {serviceCatalog
              .filter((svc) => catalogFilter === 'ALL' || svc.infrastructureType === catalogFilter)
              .map((svc) => {
                const isHealthy = svc.healthStatus === 'HEALTHY';
                return (
                  <div
                    key={svc.serviceId}
                    style={{
                      backgroundColor: 'var(--bg-surface)',
                      border: '1px solid var(--border-color)',
                      borderRadius: 'var(--radius-md)',
                      padding: '20px',
                      display: 'flex',
                      flexDirection: 'column',
                      justifyContent: 'space-between',
                    }}
                  >
                    <div>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '10px' }}>
                        <div>
                          <h4 style={{ fontSize: '1rem', fontWeight: 600, color: '#fff' }}>{svc.name}</h4>
                          <span style={{ fontSize: '0.75rem', fontFamily: 'monospace', color: 'var(--primary)' }}>
                            {svc.serviceId}
                          </span>
                        </div>
                        <span
                          style={{
                            padding: '4px 8px',
                            borderRadius: '12px',
                            fontSize: '0.75rem',
                            fontWeight: 600,
                            backgroundColor: isHealthy ? 'rgba(16, 185, 129, 0.15)' : 'rgba(239, 68, 68, 0.15)',
                            color: isHealthy ? '#10b981' : '#ef4444',
                            border: `1px solid ${isHealthy ? 'rgba(16, 185, 129, 0.3)' : 'rgba(239, 68, 68, 0.3)'}`,
                          }}
                        >
                          {svc.healthStatus}
                        </span>
                      </div>
                      <p style={{ color: 'var(--text-secondary)', fontSize: '0.85rem', marginBottom: '14px', lineHeight: 1.4 }}>
                        {svc.description}
                      </p>
                      <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginBottom: '14px', fontSize: '0.75rem' }}>
                        <span style={{ padding: '2px 8px', borderRadius: '4px', backgroundColor: 'var(--bg-secondary)', color: 'var(--text-primary)' }}>
                          Tier: {svc.criticality}
                        </span>
                        <span style={{ padding: '2px 8px', borderRadius: '4px', backgroundColor: 'var(--bg-secondary)', color: 'var(--text-primary)' }}>
                          Owner: {svc.ownership}
                        </span>
                        <span style={{ padding: '2px 8px', borderRadius: '4px', backgroundColor: 'var(--bg-secondary)', color: 'var(--text-primary)' }}>
                          Env: {svc.environment} ({svc.version})
                        </span>
                      </div>
                      {svc.dependencies && svc.dependencies.length > 0 && (
                        <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginBottom: '12px' }}>
                          <strong>Dependencies:</strong> {svc.dependencies.join(', ')}
                        </div>
                      )}
                    </div>
                    {svc.runbookRef && (
                      <div style={{ paddingTop: '10px', borderTop: '1px solid var(--border-color)', display: 'flex', justifyContent: 'flex-end' }}>
                        <a
                          href={`#${svc.runbookRef}`}
                          style={{
                            display: 'flex',
                            alignItems: 'center',
                            gap: '4px',
                            fontSize: '0.8rem',
                            color: 'var(--primary)',
                            textDecoration: 'none',
                            fontWeight: 500,
                          }}
                        >
                          <span>Runbook Manual</span>
                          <ExternalLink size={14} />
                        </a>
                      </div>
                    )}
                  </div>
                );
              })}
          </div>
        </div>
      )}

      {/* TAB 9: SRE GAME DAYS & RUNBOOKS */}
      {activeTab === 'gameday' && (
        <div>
          <div style={{ marginBottom: '24px' }}>
            <h3 style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff' }}>SRE Reliability Game Days & Incident Simulation</h3>
            <p style={{ color: 'var(--text-secondary)', fontSize: '0.875rem', marginTop: '4px' }}>
              Controlled, non-destructive failure simulations in isolated staging environments to measure detection, mitigation, and recovery timelines.
            </p>
          </div>

          {/* Last Simulation Result Banner */}
          {lastGameDayResult && (
            <div
              style={{
                backgroundColor: lastGameDayResult.status === 'BLOCKED_IN_PROD' ? 'rgba(239, 68, 68, 0.1)' : 'rgba(16, 185, 129, 0.1)',
                border: `1px solid ${lastGameDayResult.status === 'BLOCKED_IN_PROD' ? 'rgba(239, 68, 68, 0.3)' : 'rgba(16, 185, 129, 0.3)'}`,
                borderRadius: 'var(--radius-md)',
                padding: '20px',
                marginBottom: '24px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  {lastGameDayResult.status === 'BLOCKED_IN_PROD' ? <XCircle size={20} color="#ef4444" /> : <CheckCircle2 size={20} color="#10b981" />}
                  <h4 style={{ fontSize: '1.05rem', fontWeight: 600, color: '#fff' }}>
                    Game Day Drill: {lastGameDayResult.scenarioId} ({lastGameDayResult.status})
                  </h4>
                </div>
                <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                  Execution ID: {lastGameDayResult.executionId}
                </span>
              </div>
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: '12px', marginBottom: '12px', fontSize: '0.85rem' }}>
                <div><span style={{ color: 'var(--text-muted)' }}>Detection Time:</span> <strong style={{ color: '#fff' }}>{lastGameDayResult.detectionTimeMs} ms</strong></div>
                <div><span style={{ color: 'var(--text-muted)' }}>Alert Delivery:</span> <strong style={{ color: '#fff' }}>{lastGameDayResult.alertDeliveryTimeMs} ms</strong></div>
                <div><span style={{ color: 'var(--text-muted)' }}>Mitigation Time:</span> <strong style={{ color: '#fff' }}>{lastGameDayResult.mitigationTimeMs} ms</strong></div>
                <div><span style={{ color: 'var(--text-muted)' }}>Recovery Time:</span> <strong style={{ color: '#fff' }}>{lastGameDayResult.recoveryTimeMs} ms</strong></div>
                <div><span style={{ color: 'var(--text-muted)' }}>Data Loss:</span> <strong style={{ color: '#10b981' }}>{lastGameDayResult.dataLossPercentage}%</strong></div>
              </div>
              <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)' }}>
                <strong>Post-Mortem:</strong> {lastGameDayResult.postMortemNotes || lastGameDayResult.customerImpactAssessment}
              </p>
            </div>
          )}

          {/* Available Scenarios */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(360px, 1fr))', gap: '16px', marginBottom: '32px' }}>
            {gameDayScenarios.map((sc) => (
              <div
                key={sc.scenarioId}
                style={{
                  backgroundColor: 'var(--bg-surface)',
                  border: '1px solid var(--border-color)',
                  borderRadius: 'var(--radius-md)',
                  padding: '20px',
                  display: 'flex',
                  flexDirection: 'column',
                  justifyContent: 'space-between',
                }}
              >
                <div>
                  <h4 style={{ fontSize: '1rem', fontWeight: 600, color: '#fff', marginBottom: '6px' }}>{sc.title}</h4>
                  <p style={{ color: 'var(--text-secondary)', fontSize: '0.85rem', marginBottom: '12px', lineHeight: 1.4 }}>
                    {sc.description}
                  </p>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginBottom: '8px' }}>
                    <strong>Simulated Fault:</strong> {sc.simulatedFault}
                  </div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginBottom: '14px' }}>
                    <strong>Safety Guard:</strong> {sc.safetyGuards}
                  </div>
                </div>
                <button
                  onClick={() => handleExecuteGameDay(sc.scenarioId)}
                  disabled={simulatingScenario === sc.scenarioId}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    gap: '6px',
                    padding: '8px 16px',
                    borderRadius: 'var(--radius-sm)',
                    fontSize: '0.85rem',
                    fontWeight: 600,
                    cursor: 'pointer',
                    border: 'none',
                    backgroundColor: 'var(--primary)',
                    color: '#fff',
                    transition: 'var(--transition)',
                  }}
                >
                  <Play size={16} />
                  <span>{simulatingScenario === sc.scenarioId ? 'Simulating...' : 'Execute Staging Drill'}</span>
                </button>
              </div>
            ))}
          </div>

          {/* SRE Operational Runbooks Index */}
          <div
            style={{
              backgroundColor: 'var(--bg-surface)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-md)',
              padding: '24px',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: '10px', marginBottom: '16px' }}>
              <BookOpen size={22} color="var(--primary)" />
              <h3 style={{ fontSize: '1.15rem', fontWeight: 600, color: '#fff' }}>SRE Operational Runbooks Quick Reference</h3>
            </div>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '12px' }}>
              {[
                { title: 'Backend Service Outage', ref: 'runbook-backend-outage', level: 'P1' },
                { title: 'PostgreSQL Primary Outage', ref: 'runbook-postgresql-outage', level: 'P1' },
                { title: 'Redis Cache Fleet Outage', ref: 'runbook-redis-outage', level: 'P2' },
                { title: 'ML Prediction Service Outage', ref: 'runbook-ml-service-outage', level: 'P2' },
                { title: 'High API Latency & P95 Degradation', ref: 'runbook-high-latency', level: 'P2' },
                { title: 'Elevated Error Rate (5xx Surge)', ref: 'runbook-high-error-rate', level: 'P1' },
                { title: 'Routing & Proxy Fleet Failure', ref: 'runbook-routing-failure', level: 'P1' },
                { title: 'Container Pod Crash Loop', ref: 'runbook-container-crash-loop', level: 'P2' },
                { title: 'Scaling Controller Saturation', ref: 'runbook-scaling-controller-failure', level: 'P3' },
                { title: 'Certificate Expiration Warning', ref: 'runbook-certificate-expiry', level: 'P2' },
                { title: 'Cloud Ingress & ALB Failure', ref: 'runbook-dns-ingress-failure', level: 'P1' },
                { title: 'High Traffic Resource Saturation', ref: 'runbook-high-resource-saturation', level: 'P2' },
                { title: 'Cross-Region Failover Drill', ref: 'runbook-regional-failure', level: 'P1' },
                { title: 'Backup & Restore Failure', ref: 'runbook-backup-restore-failure', level: 'P2' },
              ].map((rb) => (
                <div
                  key={rb.ref}
                  style={{
                    padding: '12px 16px',
                    backgroundColor: 'var(--bg-secondary)',
                    borderRadius: 'var(--radius-sm)',
                    border: '1px solid var(--border-color)',
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                  }}
                >
                  <div>
                    <div style={{ fontWeight: 600, color: '#fff', fontSize: '0.85rem' }}>{rb.title}</div>
                    <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Priority: {rb.level}</span>
                  </div>
                  <a
                    href={`/docs/PRODUCTION_MONITORING_SRE_AND_INCIDENT_RESPONSE.md#${rb.ref}`}
                    target="_blank"
                    rel="noreferrer"
                    style={{ color: 'var(--primary)', textDecoration: 'none' }}
                  >
                    <ExternalLink size={16} />
                  </a>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* MODAL: WATERFALL TRACE VIEWER */}
      {showTraceModal && selectedTrace && (
        <Modal
          isOpen={showTraceModal}
          onClose={() => setShowTraceModal(false)}
          title={`Trace Waterfall: ${selectedTrace.traceId}`}
          maxWidth="900px"
        >
          <div>
            {/* Trace Meta Summary */}
            <div
              style={{
                display: 'grid',
                gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
                gap: '12px',
                padding: '14px',
                backgroundColor: 'var(--bg-surface)',
                borderRadius: 'var(--radius-sm)',
                marginBottom: '20px',
                fontSize: '0.85rem',
              }}
            >
              <div>
                <span style={{ color: 'var(--text-muted)' }}>Root Operation:</span>
                <div style={{ fontWeight: 600, color: '#fff' }}>{selectedTrace.rootOperation}</div>
              </div>
              <div>
                <span style={{ color: 'var(--text-muted)' }}>Status Code:</span>
                <div
                  style={{
                    fontWeight: 600,
                    color: selectedTrace.statusCode >= 400 ? 'var(--danger)' : 'var(--success)',
                  }}
                >
                  {selectedTrace.statusCode} ({selectedTrace.success ? 'Success' : 'Failed'})
                </div>
              </div>
              <div>
                <span style={{ color: 'var(--text-muted)' }}>Total Duration:</span>
                <div style={{ fontWeight: 600, color: '#fff' }}>{formatDuration(selectedTrace.totalDurationMs)}</div>
              </div>
              <div>
                <span style={{ color: 'var(--text-muted)' }}>Domain:</span>
                <div style={{ fontWeight: 600, color: '#fff' }}>{selectedTrace.domain || 'N/A'}</div>
              </div>
            </div>

            {/* Waterfall Timeline */}
            <div style={{ marginBottom: '16px' }}>
              <h4 style={{ fontSize: '0.9rem', fontWeight: 600, color: '#fff', marginBottom: '12px' }}>
                Span Execution Hierarchy
              </h4>

              <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                {selectedTrace.spans?.map((span, idx) => {
                  const maxDuration = Math.max(1, selectedTrace.totalDurationMs);
                  const widthPct = Math.min(100, Math.max(4, (span.durationMs / maxDuration) * 100));

                  return (
                    <div
                      key={span.spanId || idx}
                      style={{
                        padding: '10px 14px',
                        backgroundColor: 'var(--bg-secondary)',
                        border: '1px solid var(--border-color)',
                        borderRadius: 'var(--radius-sm)',
                      }}
                    >
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '6px' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                          <span style={{ fontWeight: 600, color: '#fff', fontSize: '0.85rem' }}>
                            {span.operationName}
                          </span>
                          <span
                            style={{
                              padding: '2px 6px',
                              borderRadius: '4px',
                              fontSize: '0.7rem',
                              fontWeight: 600,
                              backgroundColor: span.status === 'ERROR' ? 'var(--danger-bg)' : 'var(--success-bg)',
                              color: span.status === 'ERROR' ? 'var(--danger)' : 'var(--success)',
                            }}
                          >
                            {span.status}
                          </span>
                        </div>
                        <span style={{ fontSize: '0.8rem', fontWeight: 600, color: 'var(--text-primary)' }}>
                          {formatDuration(span.durationMs)}
                        </span>
                      </div>

                      {/* Visual Bar */}
                      <div
                        style={{
                          width: '100%',
                          height: '6px',
                          backgroundColor: 'var(--bg-surface)',
                          borderRadius: '3px',
                          overflow: 'hidden',
                          marginBottom: '8px',
                        }}
                      >
                        <div
                          style={{
                            width: `${widthPct}%`,
                            height: '100%',
                            backgroundColor: span.status === 'ERROR' ? 'var(--danger)' : 'var(--primary)',
                            borderRadius: '3px',
                          }}
                        />
                      </div>

                      {/* Tags */}
                      {span.tags && Object.keys(span.tags).length > 0 && (
                        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', fontSize: '0.75rem' }}>
                          {Object.entries(span.tags).map(([k, v]) => (
                            <span
                              key={k}
                              style={{
                                padding: '2px 6px',
                                backgroundColor: 'var(--bg-surface)',
                                borderRadius: '3px',
                                color: 'var(--text-secondary)',
                              }}
                            >
                              <strong style={{ color: 'var(--text-muted)' }}>{k}:</strong> {v}
                            </span>
                          ))}
                        </div>
                      )}

                      {span.errorMessage && (
                        <div style={{ color: 'var(--danger)', fontSize: '0.75rem', marginTop: '6px' }}>
                          Error: {span.errorMessage}
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
};

export default Observability;

