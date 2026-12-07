import React, { useState, useEffect } from 'react';
import {
  Zap,
  Activity,
  ShieldCheck,
  AlertTriangle,
  Play,
  RotateCcw,
  CheckCircle,
  RefreshCw,
  Sliders,
  Check,
  Server,
  Radio,
  Clock,
  Layers,
  Sparkles,
} from 'lucide-react';
import { aiOpsApi } from '../api/aiOpsApi';
import { useAuth } from '../context/AuthContext';

export default function AiOpsCommandCenter() {
  const { currentTenant, user } = useAuth();
  const tenantId = currentTenant?.id || 1;
  const isAdmin = user?.role === 'ADMIN';

  const [incidents, setIncidents] = useState([]);
  const [policy, setPolicy] = useState(null);
  const [loading, setLoading] = useState(true);
  const [diagnosing, setDiagnosing] = useState(false);
  const [selectedPlaybook, setSelectedPlaybook] = useState('UPSTREAM_POOL_DEGRADATION');
  const [simulating, setSimulating] = useState(false);
  const [executingId, setExecutingId] = useState(null);
  const [actionMsg, setActionMsg] = useState(null);

  const fetchIncidentsAndPolicy = async () => {
    setLoading(true);
    try {
      const [incRes, polRes] = await Promise.all([
        aiOpsApi.getIncidents(tenantId),
        aiOpsApi.getAutonomyPolicy(tenantId).catch(() => ({
          data: {
            tenantId,
            mode: 'APPROVAL_REQUIRED',
            cooldownSeconds: 300,
            maxBlastRadiusPct: 25,
            autoRollbackOnFailure: true,
          },
        })),
      ]);
      setIncidents(incRes.data);
      setPolicy(polRes.data);
    } catch (err) {
      console.error('Failed to load AIOps state', err);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchIncidentsAndPolicy();
  }, [tenantId]);

  const handleModeChange = async (newMode) => {
    if (!isAdmin || !policy) return;
    const updated = { ...policy, mode: newMode };
    try {
      await aiOpsApi.updateAutonomyPolicy(tenantId, updated);
      setPolicy(updated);
      setActionMsg(`Autonomy Mode updated to ${newMode}`);
      setTimeout(() => setActionMsg(null), 3000);
    } catch (err) {
      setActionMsg('Failed to update autonomy mode');
    }
  };

  const handleDiagnose = async () => {
    setDiagnosing(true);
    try {
      const res = await aiOpsApi.diagnose(tenantId);
      setIncidents(res.data);
      setActionMsg(`Scan complete: ${res.data.length} incident(s) diagnosed`);
      setTimeout(() => setActionMsg(null), 3000);
    } catch (err) {
      setActionMsg('Diagnosis scan failed');
    } finally {
      setDiagnosing(false);
    }
  };

  const handleSimulate = async () => {
    if (!isAdmin) return;
    setSimulating(true);
    try {
      const res = await aiOpsApi.simulate(tenantId, { playbook: selectedPlaybook });
      setIncidents((prev) => [res.data, ...prev.filter((i) => i.incidentId !== res.data.incidentId)]);
      setActionMsg(`Simulated incident generated: ${res.data.incidentId}`);
      setTimeout(() => setActionMsg(null), 3000);
    } catch (err) {
      setActionMsg('Simulation failed');
    } finally {
      setSimulating(false);
    }
  };

  const handleRemediate = async (incidentId, force = false) => {
    if (!isAdmin) return;
    setExecutingId(incidentId);
    try {
      const res = await aiOpsApi.remediate(tenantId, {
        incidentId,
        approvedBy: user?.email || 'admin',
        forceExecute: force,
      });
      setActionMsg(`Playbook result: ${res.data.status} - ${res.data.message}`);
      await fetchIncidentsAndPolicy();
      setTimeout(() => setActionMsg(null), 4000);
    } catch (err) {
      const msg = err.response?.data?.message || err.message || 'Execution error';
      setActionMsg(`Execution failed: ${msg}`);
      setTimeout(() => setActionMsg(null), 4000);
    } finally {
      setExecutingId(null);
    }
  };

  return (
    <div style={{ padding: '24px', maxWidth: '1400px', margin: '0 auto', color: 'var(--text-primary)' }}>
      {/* Header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '24px' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <Zap size={28} color="#f59e0b" />
            <h1 style={{ fontSize: '24px', fontWeight: '700', margin: 0 }}>AIOps Autonomous Self-Healing Command Center</h1>
          </div>
          <p style={{ margin: '6px 0 0 0', color: 'var(--text-secondary)', fontSize: '14px' }}>
            Multi-signal root cause correlation across Backend Health, ML Drift, Distributed Tracing, and FinOps with closed-loop rollback safety.
          </p>
        </div>

        <div style={{ display: 'flex', gap: '12px' }}>
          <button
            onClick={handleDiagnose}
            disabled={diagnosing}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 14px',
              borderRadius: '6px',
              background: 'var(--bg-secondary)',
              border: '1px solid var(--border-color)',
              color: 'var(--text-primary)',
              cursor: diagnosing ? 'not-allowed' : 'pointer',
              fontSize: '13px',
            }}
          >
            <RefreshCw size={14} className={diagnosing ? 'animate-spin' : ''} />
            {diagnosing ? 'Scanning Telemetry...' : 'Trigger Diagnosis'}
          </button>
        </div>
      </div>

      {actionMsg && (
        <div
          style={{
            background: 'rgba(59, 130, 246, 0.1)',
            border: '1px solid rgba(59, 130, 246, 0.3)',
            borderRadius: '8px',
            padding: '12px 16px',
            marginBottom: '20px',
            fontSize: '13px',
            color: '#3b82f6',
            display: 'flex',
            alignItems: 'center',
            gap: '8px',
          }}
        >
          <Sparkles size={16} /> {actionMsg}
        </div>
      )}

      {/* Control Plane Autonomy Mode & Chaos Simulation Panel */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))',
          gap: '16px',
          marginBottom: '24px',
        }}
      >
        {/* Autonomy Mode Selector */}
        <div style={{ background: 'var(--bg-secondary)', border: '1px solid var(--border-color)', borderRadius: '8px', padding: '18px' }}>
          <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '8px' }}>Control Plane Autonomy Mode</div>
          <div style={{ display: 'flex', gap: '8px', marginBottom: '12px' }}>
            {['OBSERVE_ONLY', 'APPROVAL_REQUIRED', 'AUTONOMOUS_BOUNDED'].map((m) => (
              <button
                key={m}
                onClick={() => handleModeChange(m)}
                disabled={!isAdmin}
                style={{
                  padding: '6px 12px',
                  borderRadius: '6px',
                  border: policy?.mode === m ? '1px solid #10b981' : '1px solid var(--border-color)',
                  background: policy?.mode === m ? 'rgba(16, 185, 129, 0.15)' : 'none',
                  color: policy?.mode === m ? '#10b981' : 'var(--text-secondary)',
                  fontWeight: policy?.mode === m ? '600' : '400',
                  fontSize: '12px',
                  cursor: isAdmin ? 'pointer' : 'not-allowed',
                }}
              >
                {m.replace('_', ' ')}
              </button>
            ))}
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
            Safety Guardrails: Cooldown: {policy?.cooldownSeconds || 300}s | Blast Radius Cap: {policy?.maxBlastRadiusPct || 25}% | Auto-Rollback: ON
          </div>
        </div>

        {/* Chaos Incident Simulator */}
        <div style={{ background: 'var(--bg-secondary)', border: '1px solid var(--border-color)', borderRadius: '8px', padding: '18px' }}>
          <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '8px' }}>Operator Chaos Drill Simulation</div>
          <div style={{ display: 'flex', gap: '10px', alignItems: 'center' }}>
            <select
              value={selectedPlaybook}
              onChange={(e) => setSelectedPlaybook(e.target.value)}
              disabled={!isAdmin}
              style={{
                flex: 1,
                padding: '6px 10px',
                borderRadius: '6px',
                background: 'var(--bg-primary)',
                border: '1px solid var(--border-color)',
                color: 'var(--text-primary)',
                fontSize: '12px',
              }}
            >
              <option value="UPSTREAM_POOL_DEGRADATION">Upstream Pool Degradation</option>
              <option value="ML_MODEL_DRIFT_SURGE">ML Model Drift Surge</option>
              <option value="CANARY_ERROR_SPIKE">Canary Release 5xx Spike</option>
              <option value="DDOS_BOT_FLOOD">Layer 7 Bot Flood Attack</option>
              <option value="REGIONAL_CLUSTER_DEGRADATION">Regional Cluster Connectivity Loss</option>
            </select>
            <button
              onClick={handleSimulate}
              disabled={simulating || !isAdmin}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '6px',
                padding: '6px 14px',
                borderRadius: '6px',
                background: '#f59e0b',
                border: 'none',
                color: '#fff',
                fontSize: '12px',
                fontWeight: '600',
                cursor: isAdmin && !simulating ? 'pointer' : 'not-allowed',
              }}
            >
              <Play size={13} />
              {simulating ? 'Injecting...' : 'Inject Incident'}
            </button>
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '8px' }}>
            Tests closed-loop autonomous remediation and rollback verification without live downtime.
          </div>
        </div>
      </div>

      {/* Correlated Incidents Feed */}
      <h2 style={{ fontSize: '18px', fontWeight: '600', marginBottom: '14px' }}>Correlated Operational Incidents</h2>

      {incidents.length === 0 ? (
        <div
          style={{
            background: 'var(--bg-secondary)',
            border: '1px solid var(--border-color)',
            borderRadius: '8px',
            padding: '40px',
            textAlign: 'center',
            color: 'var(--text-secondary)',
          }}
        >
          <ShieldCheck size={40} color="#10b981" style={{ margin: '0 auto 12px auto' }} />
          <div style={{ fontSize: '15px', fontWeight: '600', color: 'var(--text-primary)' }}>System Fully Operational</div>
          <div style={{ fontSize: '13px', marginTop: '4px' }}>
            No correlated anomalies detected across Backend Health, ML Drift, Traces, or FinOps spend.
          </div>
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {incidents.map((inc) => {
            const isResolved = inc.status === 'RESOLVED';
            const isRolledBack = inc.status === 'ROLLED_BACK';
            const isExecuting = executingId === inc.incidentId;

            return (
              <div
                key={inc.incidentId}
                style={{
                  background: 'var(--bg-secondary)',
                  border: isResolved ? '1px solid rgba(16, 185, 129, 0.4)' : isRolledBack ? '1px solid rgba(239, 68, 68, 0.4)' : '1px solid var(--border-color)',
                  borderRadius: '8px',
                  padding: '20px',
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '12px' }}>
                  <div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                      <span style={{ fontSize: '12px', fontFamily: 'monospace', color: 'var(--text-secondary)' }}>{inc.incidentId}</span>
                      <h3 style={{ fontSize: '16px', fontWeight: '600', margin: 0 }}>{inc.title}</h3>
                      <span
                        style={{
                          fontSize: '11px',
                          fontWeight: '700',
                          padding: '2px 8px',
                          borderRadius: '10px',
                          background: isResolved ? 'rgba(16, 185, 129, 0.15)' : isRolledBack ? 'rgba(239, 68, 68, 0.15)' : 'rgba(245, 158, 11, 0.15)',
                          color: isResolved ? '#10b981' : isRolledBack ? '#ef4444' : '#f59e0b',
                        }}
                      >
                        {inc.status}
                      </span>
                    </div>
                    <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px' }}>
                      {inc.hypothesis?.summary}
                    </div>
                  </div>

                  {/* Actions */}
                  {inc.status === 'PENDING_APPROVAL' && isAdmin && (
                    <div style={{ display: 'flex', gap: '8px' }}>
                      <button
                        onClick={() => handleRemediate(inc.incidentId, true)}
                        disabled={isExecuting}
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: '6px',
                          padding: '8px 16px',
                          borderRadius: '6px',
                          background: '#10b981',
                          border: 'none',
                          color: '#fff',
                          fontWeight: '600',
                          fontSize: '13px',
                          cursor: isExecuting ? 'not-allowed' : 'pointer',
                        }}
                      >
                        <Check size={14} />
                        {isExecuting ? 'Remediating...' : 'Approve & Execute Playbook'}
                      </button>
                    </div>
                  )}
                </div>

                {/* Hypothesis & Signals */}
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))', gap: '12px', background: 'rgba(0,0,0,0.1)', padding: '12px', borderRadius: '6px', marginBottom: '14px' }}>
                  <div>
                    <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>Diagnostic Certainty & Confidence</div>
                    <div style={{ fontWeight: '600', color: '#10b981', marginTop: '2px' }}>
                      {inc.hypothesis?.certaintyLevel} ({((inc.hypothesis?.confidenceScore || 0.9) * 100).toFixed(0)}%)
                    </div>
                  </div>
                  <div>
                    <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>Recommended Playbook</div>
                    <div style={{ fontWeight: '600', marginTop: '2px' }}>{inc.hypothesis?.recommendedPlaybook}</div>
                  </div>
                  <div>
                    <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>Blast Radius Cap</div>
                    <div style={{ fontWeight: '500', marginTop: '2px' }}>{inc.hypothesis?.blastRadius}</div>
                  </div>
                </div>

                {/* Correlated Domains */}
                <div style={{ display: 'flex', gap: '6px', marginBottom: '14px' }}>
                  {inc.hypothesis?.correlatedDomains?.map((d) => (
                    <span
                      key={d}
                      style={{
                        padding: '2px 8px',
                        borderRadius: '4px',
                        background: 'rgba(59, 130, 246, 0.15)',
                        color: '#3b82f6',
                        fontSize: '11px',
                        fontWeight: '600',
                      }}
                    >
                      {d}
                    </span>
                  ))}
                </div>

                {/* Execution Timeline */}
                {inc.executionTimeline && inc.executionTimeline.length > 0 && (
                  <div style={{ borderTop: '1px solid var(--border-color)', paddingTop: '10px' }}>
                    <div style={{ fontSize: '12px', fontWeight: '600', color: 'var(--text-secondary)', marginBottom: '6px' }}>
                      Closed-Loop Remediation Timeline
                    </div>
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                      {inc.executionTimeline.map((step, idx) => (
                        <div key={idx} style={{ fontSize: '12px', display: 'flex', alignItems: 'center', gap: '8px' }}>
                          <span style={{ color: '#10b981', fontWeight: '700' }}>•</span>
                          <span style={{ fontWeight: '600', color: 'var(--text-primary)' }}>[{step.stage}]</span>
                          <span style={{ color: 'var(--text-secondary)' }}>{step.message}</span>
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
