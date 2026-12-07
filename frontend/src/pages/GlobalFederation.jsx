import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import federationApi from '../api/federationApi';
import {
  Globe2,
  Share2,
  Activity,
  ShieldCheck,
  ShieldAlert,
  AlertTriangle,
  RotateCcw,
  CheckCircle2,
  Clock,
  Layers,
  Zap,
  ArrowRight,
  RefreshCw,
  Server,
  Lock,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const GlobalFederation = () => {
  const { user } = useAuth();
  const isAdmin = user?.role === 'ADMIN' || user?.roles?.includes('ROLE_ADMIN');

  const [topology, setTopology] = useState(null);
  const [loading, setLoading] = useState(true);
  const [actionLoading, setActionLoading] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Evacuation Modal State
  const [selectedClusterForEvac, setSelectedClusterForEvac] = useState(null);
  const [evacReason, setEvacReason] = useState('Scheduled regional datacenter maintenance');
  const [drainSeconds, setDrainSeconds] = useState(30);

  useEffect(() => {
    fetchTopology();
  }, []);

  const fetchTopology = async () => {
    setLoading(true);
    try {
      const res = await federationApi.getTopology();
      setTopology(res.data);
    } catch (err) {
      setError(err.response?.data?.message || err.message || 'Failed to fetch global mesh topology');
    } finally {
      setLoading(false);
    }
  };

  const handleEvacuateCluster = async (e) => {
    e?.preventDefault();
    if (!selectedClusterForEvac) return;
    setActionLoading(true);
    setError('');
    setSuccess('');
    try {
      const payload = {
        reason: evacReason,
        drainSeconds: Number(drainSeconds) || 30,
      };
      await federationApi.evacuateCluster(selectedClusterForEvac, payload);
      setSuccess(`Traffic successfully drained and evacuated from ${selectedClusterForEvac}`);
      setSelectedClusterForEvac(null);
      fetchTopology();
    } catch (err) {
      setError(err.response?.data?.message || err.message || 'Cluster evacuation failed');
    } finally {
      setActionLoading(false);
    }
  };

  const handleRebalanceTraffic = async () => {
    setActionLoading(true);
    setError('');
    setSuccess('');
    try {
      await federationApi.rebalanceTraffic(topology?.localClusterId || 'global');
      setSuccess('Global active-active mesh traffic rebalanced equally across healthy clusters');
      fetchTopology();
    } catch (err) {
      setError(err.response?.data?.message || err.message || 'Traffic rebalance failed');
    } finally {
      setActionLoading(false);
    }
  };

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
        <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
          <div
            style={{
              width: '42px',
              height: '42px',
              borderRadius: 'var(--radius-sm)',
              background: 'linear-gradient(135deg, #0ea5e9 0%, #0284c7 100%)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              color: '#fff',
            }}
          >
            <Share2 size={24} />
          </div>
          <div>
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <h1 style={{ fontSize: '24px', fontWeight: 700, margin: 0, color: 'var(--text-primary)' }}>
                Active-Active Multi-Cluster Federation & Global Mesh
              </h1>
              {topology && (
                <span
                  style={{
                    background: 'rgba(14, 165, 233, 0.15)',
                    color: '#0284c7',
                    padding: '2px 8px',
                    borderRadius: '12px',
                    fontSize: '11px',
                    fontWeight: 700,
                  }}
                >
                  Local: {topology.localClusterId}
                </span>
              )}
            </div>
            <p style={{ margin: '4px 0 0', color: 'var(--text-secondary)', fontSize: '14px' }}>
              Deterministic CRDT state synchronization (PN-Counters, LWW-Element-Sets), HMAC-SHA256 gossip heartbeats, and zero-downtime regional traffic evacuation.
            </p>
          </div>
        </div>

        {/* Global Actions */}
        <div style={{ display: 'flex', gap: '10px' }}>
          <button
            onClick={fetchTopology}
            disabled={loading}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 14px',
              borderRadius: '6px',
              background: 'var(--bg-secondary)',
              border: '1px solid var(--border-color)',
              color: 'var(--text-primary)',
              cursor: 'pointer',
              fontSize: '13px',
              fontWeight: 600,
            }}
          >
            <RefreshCw size={14} className={loading ? 'spin' : ''} /> Refresh Mesh
          </button>

          {isAdmin && (
            <button
              onClick={handleRebalanceTraffic}
              disabled={actionLoading}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '6px',
                padding: '8px 16px',
                borderRadius: '6px',
                background: 'linear-gradient(135deg, #10b981 0%, #059669 100%)',
                border: 'none',
                color: '#fff',
                cursor: actionLoading ? 'not-allowed' : 'pointer',
                fontSize: '13px',
                fontWeight: 600,
              }}
            >
              <RotateCcw size={14} /> Rebalance Global Mesh
            </button>
          )}
        </div>
      </div>

      {success && <Alert type="success" message={success} onClose={() => setSuccess('')} />}
      {error && <Alert type="error" message={error} onClose={() => setError('')} />}

      {/* SECTION 1: GLOBAL CLUSTER TOPOLOGY CARDS */}
      <h3 style={{ fontSize: '16px', fontWeight: 600, color: 'var(--text-primary)', marginBottom: '14px', display: 'flex', alignItems: 'center', gap: '8px' }}>
        <Globe2 size={18} color="var(--primary-color)" /> Federated Active-Active Regional Control Planes
      </h3>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: '16px', marginBottom: '24px' }}>
        {topology?.peers?.map((peer) => {
          const isEvacuated = peer.status === 'EVACUATED';
          const isLocal = peer.clusterId === topology.localClusterId;

          return (
            <div
              key={peer.clusterId}
              style={{
                background: 'var(--bg-secondary)',
                borderRadius: 'var(--radius-md)',
                border: isLocal ? '2px solid var(--primary-color)' : '1px solid var(--border-color)',
                padding: '18px',
                display: 'flex',
                flexDirection: 'column',
                justifyContent: 'space-between',
                position: 'relative',
              }}
            >
              {/* Card Header */}
              <div>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '10px' }}>
                  <div>
                    <div style={{ fontSize: '16px', fontWeight: 700, color: 'var(--text-primary)' }}>
                      {peer.regionName}
                    </div>
                    <div style={{ fontSize: '12px', fontFamily: 'monospace', color: 'var(--text-secondary)' }}>
                      cluster-id: {peer.clusterId} {isLocal && '(Local Node)'}
                    </div>
                  </div>
                  <span
                    style={{
                      padding: '3px 8px',
                      borderRadius: '12px',
                      fontSize: '11px',
                      fontWeight: 700,
                      background:
                        peer.status === 'HEALTHY'
                          ? 'rgba(16, 185, 129, 0.15)'
                          : isEvacuated
                          ? 'rgba(239, 68, 68, 0.15)'
                          : 'rgba(245, 158, 11, 0.15)',
                      color:
                        peer.status === 'HEALTHY'
                          ? '#10b981'
                          : isEvacuated
                          ? '#ef4444'
                          : '#f59e0b',
                    }}
                  >
                    {peer.status}
                  </span>
                </div>

                {/* Traffic Share Meter */}
                <div style={{ marginBottom: '14px' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '12px', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                    <span>Active Ingress Traffic Share</span>
                    <strong style={{ color: isEvacuated ? '#ef4444' : 'var(--text-primary)' }}>
                      {peer.activeTrafficSharePercent}%
                    </strong>
                  </div>
                  <div style={{ height: '6px', background: 'var(--bg-primary)', borderRadius: '3px', overflow: 'hidden' }}>
                    <div
                      style={{
                        width: `${peer.activeTrafficSharePercent}%`,
                        height: '100%',
                        background: isEvacuated ? '#ef4444' : 'linear-gradient(90deg, #0ea5e9, #10b981)',
                        transition: 'width 0.3s ease',
                      }}
                    />
                  </div>
                </div>

                {/* Telemetry Row */}
                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '8px', fontSize: '12px', marginBottom: '16px' }}>
                  <div style={{ background: 'var(--bg-primary)', padding: '8px', borderRadius: '4px', border: '1px solid var(--border-color)' }}>
                    <div style={{ color: 'var(--text-secondary)', fontSize: '10px' }}>REPLICATION LAG</div>
                    <div style={{ fontWeight: 600, color: peer.replicationLagMs > 100 ? '#f59e0b' : '#10b981' }}>
                      {peer.replicationLagMs} ms
                    </div>
                  </div>
                  <div style={{ background: 'var(--bg-primary)', padding: '8px', borderRadius: '4px', border: '1px solid var(--border-color)' }}>
                    <div style={{ color: 'var(--text-secondary)', fontSize: '10px' }}>VECTOR CLOCK</div>
                    <div style={{ fontWeight: 600, color: 'var(--text-primary)' }}>
                      v{peer.vectorClock ? Object.values(peer.vectorClock)[0] || 1 : 1}
                    </div>
                  </div>
                </div>
              </div>

              {/* Action Button */}
              {isAdmin && (
                <div style={{ borderTop: '1px solid var(--border-color)', paddingTop: '12px' }}>
                  <button
                    onClick={() => setSelectedClusterForEvac(peer.clusterId)}
                    disabled={isEvacuated || actionLoading}
                    style={{
                      width: '100%',
                      padding: '8px',
                      borderRadius: '6px',
                      border: '1px solid #ef4444',
                      background: isEvacuated ? 'rgba(239, 68, 68, 0.05)' : 'transparent',
                      color: isEvacuated ? '#94a3b8' : '#ef4444',
                      cursor: isEvacuated ? 'not-allowed' : 'pointer',
                      fontSize: '12px',
                      fontWeight: 600,
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      gap: '6px',
                    }}
                  >
                    <AlertTriangle size={14} /> {isEvacuated ? 'Cluster Evacuated (Drained)' : 'Evacuate Regional Traffic'}
                  </button>
                </div>
              )}
            </div>
          );
        })}
      </div>

      {/* SECTION 2: CRDT STATE CONVERGENCE & SPLIT-BRAIN TELEMETRY */}
      <div
        style={{
          background: 'var(--bg-secondary)',
          borderRadius: 'var(--radius-md)',
          border: '1px solid var(--border-color)',
          padding: '20px',
          marginBottom: '24px',
        }}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Layers size={18} color="var(--primary-color)" />
            <h3 style={{ margin: 0, fontSize: '16px', color: 'var(--text-primary)' }}>
              CRDT Distributed State Replicator & Split-Brain Protection
            </h3>
          </div>
          <span
            style={{
              padding: '4px 10px',
              borderRadius: '12px',
              fontSize: '12px',
              fontWeight: 600,
              background: 'rgba(16, 185, 129, 0.15)',
              color: '#10b981',
            }}
          >
            CRDT Convergence Active (0 Split-Brain Risk)
          </span>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: '12px', marginBottom: '16px' }}>
          <div style={{ background: 'var(--bg-primary)', padding: '12px', borderRadius: '6px', border: '1px solid var(--border-color)' }}>
            <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>RATE-LIMIT COUNTERS (PN-COUNTER)</div>
            <div style={{ fontSize: '20px', fontWeight: 700, color: 'var(--text-primary)' }}>
              {topology?.crdtMetrics?.activeRateLimitTrackers ?? 0}
            </div>
            <div style={{ fontSize: '11px', color: '#10b981', marginTop: '2px' }}>Commutative Merging</div>
          </div>

          <div style={{ background: 'var(--bg-primary)', padding: '12px', borderRadius: '6px', border: '1px solid var(--border-color)' }}>
            <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>TRIPPED CIRCUIT BREAKERS (LWW-SET)</div>
            <div style={{ fontSize: '20px', fontWeight: 700, color: '#f59e0b' }}>
              {topology?.crdtMetrics?.trippedCircuitBreakersCount ?? 0}
            </div>
            <div style={{ fontSize: '11px', color: 'var(--text-secondary)', marginTop: '2px' }}>Last-Write-Wins Resolution</div>
          </div>

          <div style={{ background: 'var(--bg-primary)', padding: '12px', borderRadius: '6px', border: '1px solid var(--border-color)' }}>
            <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>BANNED IPS & MALICIOUS BOTS</div>
            <div style={{ fontSize: '20px', fontWeight: 700, color: '#ef4444' }}>
              {topology?.crdtMetrics?.bannedIpsCount ?? 0}
            </div>
            <div style={{ fontSize: '11px', color: 'var(--text-secondary)', marginTop: '2px' }}>Convergent Set Sync</div>
          </div>

          <div style={{ background: 'var(--bg-primary)', padding: '12px', borderRadius: '6px', border: '1px solid var(--border-color)' }}>
            <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>LOCAL VECTOR CLOCK SEQ</div>
            <div style={{ fontSize: '20px', fontWeight: 700, color: '#0ea5e9' }}>
              #{topology?.crdtMetrics?.localVectorClockSequence ?? 1}
            </div>
            <div style={{ fontSize: '11px', color: 'var(--text-secondary)', marginTop: '2px' }}>Monotonic Order</div>
          </div>
        </div>

        <div style={{ fontSize: '13px', color: 'var(--text-secondary)', lineHeight: '1.6' }}>
          <strong>Conflict-Free Replication:</strong> Even under full WAN trans-Atlantic or trans-Pacific network partitions, each regional cluster mutates local states concurrently. Once cross-region gossip resumes, states converge deterministically without manual conflict resolution or central coordinator bottlenecks.
        </div>
      </div>

      {/* Evacuation Confirmation Modal */}
      {selectedClusterForEvac && (
        <Modal
          isOpen={!!selectedClusterForEvac}
          onClose={() => setSelectedClusterForEvac(null)}
          title={`Evacuate Regional Cluster: ${selectedClusterForEvac}`}
        >
          <form onSubmit={handleEvacuateCluster}>
            <p style={{ fontSize: '13px', color: 'var(--text-secondary)', lineHeight: '1.5', marginBottom: '14px' }}>
              This will immediately drain active traffic from <strong>{selectedClusterForEvac}</strong> and redistribute ingress weights across healthy peer regions with zero dropped requests.
            </p>

            <div style={{ marginBottom: '14px' }}>
              <label style={{ display: 'block', fontSize: '12px', marginBottom: '4px', color: 'var(--text-secondary)' }}>
                Evacuation Reason
              </label>
              <input
                type="text"
                value={evacReason}
                onChange={(e) => setEvacReason(e.target.value)}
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

            <div style={{ marginBottom: '18px' }}>
              <label style={{ display: 'block', fontSize: '12px', marginBottom: '4px', color: 'var(--text-secondary)' }}>
                Connection Drain Period (Seconds)
              </label>
              <input
                type="number"
                value={drainSeconds}
                onChange={(e) => setDrainSeconds(e.target.value)}
                min={0}
                max={3600}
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

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
              <button
                type="button"
                onClick={() => setSelectedClusterForEvac(null)}
                style={{
                  padding: '8px 14px',
                  borderRadius: '6px',
                  border: '1px solid var(--border-color)',
                  background: 'transparent',
                  color: 'var(--text-secondary)',
                  cursor: 'pointer',
                }}
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={actionLoading}
                style={{
                  padding: '8px 16px',
                  borderRadius: '6px',
                  border: 'none',
                  background: '#ef4444',
                  color: '#fff',
                  cursor: actionLoading ? 'not-allowed' : 'pointer',
                  fontWeight: 600,
                }}
              >
                Confirm Evacuation
              </button>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
};

export default GlobalFederation;
