import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import governanceApi from '../api/governanceApi';
import {
  ShieldCheck,
  ShieldAlert,
  FileText,
  Users,
  CheckSquare,
  Lock,
  Download,
  RefreshCw,
  AlertTriangle,
  CheckCircle2,
  XCircle,
  Plus,
  Clock,
  Eye,
  Sliders,
  Database,
  UserCheck,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const Governance = () => {
  const { user } = useAuth();
  const isAdmin = user?.role === 'ADMIN' || user?.roles?.includes('ROLE_ADMIN');

  const [activeTab, setActiveTab] = useState('audit'); // audit, events, incidents, access, compliance, approvals
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Overview metrics
  const [overview, setOverview] = useState(null);

  // Tab Data
  const [auditLogs, setAuditLogs] = useState([]);
  const [auditCategory, setAuditCategory] = useState('');
  const [securityEvents, setSecurityEvents] = useState([]);
  const [incidents, setIncidents] = useState([]);
  const [accessReviews, setAccessReviews] = useState([]);
  const [controls, setControls] = useState([]);
  const [evidenceList, setEvidenceList] = useState([]);
  const [approvals, setApprovals] = useState([]);
  const [policies, setPolicies] = useState([]);

  // Modals
  const [isIncidentModalOpen, setIsIncidentModalOpen] = useState(false);
  const [newIncident, setNewIncident] = useState({
    title: '',
    description: '',
    severity: 'HIGH',
    affectedResource: '',
    assignedInvestigator: '',
  });

  const [isEvidenceModalOpen, setIsEvidenceModalOpen] = useState(false);
  const [newEvidence, setNewEvidence] = useState({
    controlCode: 'AC-1',
    title: '',
    evidenceType: 'SYSTEM_AUDIT_LOG',
    storageReference: '',
    notes: '',
  });

  const [isApprovalModalOpen, setIsApprovalModalOpen] = useState(false);
  const [newApproval, setNewApproval] = useState({
    requestType: 'PRIVILEGED_ROLE_ASSIGNMENT',
    targetResource: '',
    reason: '',
    validityHours: 48,
  });

  const loadOverview = async () => {
    try {
      const res = await governanceApi.getOverview();
      setOverview(res.data);
    } catch (err) {
      console.error('Failed to load governance overview', err);
    }
  };

  const loadTabData = async () => {
    setLoading(true);
    setError('');
    try {
      if (activeTab === 'audit') {
        const params = {};
        if (auditCategory) params.category = auditCategory;
        const res = await governanceApi.getAuditLogs(params);
        setAuditLogs(res.data?.content || []);
      } else if (activeTab === 'events') {
        const res = await governanceApi.getSecurityEvents();
        setSecurityEvents(res.data?.content || []);
      } else if (activeTab === 'incidents') {
        const res = await governanceApi.getIncidents();
        setIncidents(res.data?.content || []);
      } else if (activeTab === 'access') {
        const res = await governanceApi.getAccessReviews({ pendingOnly: false });
        setAccessReviews(res.data?.content || []);
      } else if (activeTab === 'compliance') {
        const [cRes, eRes, pRes] = await Promise.all([
          governanceApi.getComplianceControls(),
          governanceApi.getComplianceEvidence(),
          governanceApi.getPolicies(),
        ]);
        setControls(cRes.data || []);
        setEvidenceList(eRes.data?.content || eRes.data || []);
        setPolicies(pRes.data || []);
      } else if (activeTab === 'approvals') {
        const res = await governanceApi.getApprovals({ pendingOnly: false });
        setApprovals(res.data?.content || []);
      }
    } catch (err) {
      console.error(`Failed to load ${activeTab} data`, err);
      setError(`Failed to load ${activeTab} data: ${err.response?.data?.message || err.message}`);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadOverview();
    loadTabData();
  }, [activeTab, auditCategory]);

  const handleExportCsv = async () => {
    try {
      const res = await governanceApi.exportAuditLogs('csv');
      const blob = new Blob([res.data], { type: 'text/csv' });
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `audit_logs_${new Date().toISOString().slice(0, 10)}.csv`;
      a.click();
      window.URL.revokeObjectURL(url);
      setSuccess('Audit logs exported successfully.');
    } catch (err) {
      setError('Failed to export audit logs');
    }
  };

  const handleResolveEvent = async (id) => {
    try {
      await governanceApi.resolveSecurityEvent(id);
      setSuccess('Security threat marked resolved.');
      loadTabData();
      loadOverview();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to resolve security event');
    }
  };

  const handleCreateIncident = async (e) => {
    e.preventDefault();
    try {
      await governanceApi.createIncident(newIncident);
      setSuccess('Security incident registered.');
      setIsIncidentModalOpen(false);
      setNewIncident({ title: '', description: '', severity: 'HIGH', affectedResource: '', assignedInvestigator: '' });
      loadTabData();
      loadOverview();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to create incident');
    }
  };

  const handleUpdateIncidentStatus = async (id, status) => {
    try {
      await governanceApi.updateIncidentStatus(id, status, 'Status updated via Governance Console', 'Resolved by SRE');
      setSuccess(`Incident updated to ${status}`);
      loadTabData();
      loadOverview();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to update incident');
    }
  };

  const handleGenerateReviews = async () => {
    try {
      const res = await governanceApi.generateAccessReviews();
      setSuccess(res.data?.message || 'Access reviews cycle initiated');
      loadTabData();
      loadOverview();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to generate access reviews');
    }
  };

  const handleDecideReview = async (id, decision) => {
    try {
      await governanceApi.decideAccessReview(id, { decision, justification: 'Decision verified in governance audit' });
      setSuccess(`Access review decision recorded: ${decision}`);
      loadTabData();
      loadOverview();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to record decision');
    }
  };

  const handleRegisterEvidence = async (e) => {
    e.preventDefault();
    try {
      await governanceApi.registerEvidence(newEvidence);
      setSuccess('Compliance evidence uploaded and linked.');
      setIsEvidenceModalOpen(false);
      setNewEvidence({ controlCode: 'AC-1', title: '', evidenceType: 'SYSTEM_AUDIT_LOG', storageReference: '', notes: '' });
      loadTabData();
      loadOverview();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to register compliance evidence');
    }
  };

  const handleCreateApproval = async (e) => {
    e.preventDefault();
    try {
      await governanceApi.createApproval(newApproval);
      setSuccess('Approval request submitted for independent peer review.');
      setIsApprovalModalOpen(false);
      setNewApproval({ requestType: 'PRIVILEGED_ROLE_ASSIGNMENT', targetResource: '', reason: '', validityHours: 48 });
      loadTabData();
      loadOverview();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to submit approval request');
    }
  };

  const handleDecideApproval = async (id, approved) => {
    try {
      await governanceApi.decideApproval(id, { approved, comments: approved ? 'Approved by independent admin' : 'Rejected' });
      setSuccess(`Approval request ${approved ? 'APPROVED' : 'REJECTED'}`);
      loadTabData();
      loadOverview();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to decide approval');
    }
  };

  return (
    <div className="container" style={{ padding: '32px 24px' }}>
      {/* Header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '28px' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <div
              style={{
                width: '38px',
                height: '38px',
                borderRadius: '8px',
                background: 'linear-gradient(135deg, #10b981 0%, #059669 100%)',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                color: '#fff',
              }}
            >
              <ShieldCheck size={22} />
            </div>
            <h1 style={{ fontSize: '24px', fontWeight: '700', margin: 0 }}>Enterprise Governance & Security</h1>
          </div>
          <p style={{ color: 'var(--text-secondary)', marginTop: '6px', fontSize: '14px' }}>
            Immutable audit logging, threat detection, access certification, compliance controls, and two-person approvals.
          </p>
        </div>

        <button
          className="btn btn-secondary"
          onClick={() => {
            loadOverview();
            loadTabData();
          }}
          disabled={loading}
          style={{ display: 'flex', alignItems: 'center', gap: '8px' }}
        >
          <RefreshCw size={16} className={loading ? 'animate-spin' : ''} />
          Refresh
        </button>
      </div>

      {error && <Alert type="danger" message={error} onClose={() => setError('')} />}
      {success && <Alert type="success" message={success} onClose={() => setSuccess('')} />}

      {/* Metrics Row */}
      {overview && (
        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
            gap: '16px',
            marginBottom: '28px',
          }}
        >
          <div className="card" style={{ padding: '18px' }}>
            <span style={{ fontSize: '12px', color: 'var(--text-secondary)', textTransform: 'uppercase' }}>Recent Audits</span>
            <div style={{ fontSize: '24px', fontWeight: '700', marginTop: '6px', color: '#6366f1' }}>
              {overview.totalAuditEvents}
            </div>
          </div>
          <div className="card" style={{ padding: '18px' }}>
            <span style={{ fontSize: '12px', color: 'var(--text-secondary)', textTransform: 'uppercase' }}>Active Threats</span>
            <div
              style={{
                fontSize: '24px',
                fontWeight: '700',
                marginTop: '6px',
                color: overview.unresolvedSecurityEvents > 0 ? '#ef4444' : '#10b981',
              }}
            >
              {overview.unresolvedSecurityEvents}
            </div>
          </div>
          <div className="card" style={{ padding: '18px' }}>
            <span style={{ fontSize: '12px', color: 'var(--text-secondary)', textTransform: 'uppercase' }}>Security Incidents</span>
            <div style={{ fontSize: '24px', fontWeight: '700', marginTop: '6px', color: '#f59e0b' }}>
              {overview.openIncidentsCount}
            </div>
          </div>
          <div className="card" style={{ padding: '18px' }}>
            <span style={{ fontSize: '12px', color: 'var(--text-secondary)', textTransform: 'uppercase' }}>Pending Reviews</span>
            <div style={{ fontSize: '24px', fontWeight: '700', marginTop: '6px', color: '#8b5cf6' }}>
              {overview.pendingAccessReviewsCount}
            </div>
          </div>
          <div className="card" style={{ padding: '18px' }}>
            <span style={{ fontSize: '12px', color: 'var(--text-secondary)', textTransform: 'uppercase' }}>Pending Approvals</span>
            <div style={{ fontSize: '24px', fontWeight: '700', marginTop: '6px', color: '#06b6d4' }}>
              {overview.pendingApprovalsCount}
            </div>
          </div>
          <div className="card" style={{ padding: '18px' }}>
            <span style={{ fontSize: '12px', color: 'var(--text-secondary)', textTransform: 'uppercase' }}>Compliance Evidence</span>
            <div style={{ fontSize: '24px', fontWeight: '700', marginTop: '6px', color: '#10b981' }}>
              {overview.validEvidenceCount} / {overview.totalComplianceControls}
            </div>
          </div>
        </div>
      )}

      {/* Tabs */}
      <div
        style={{
          display: 'flex',
          gap: '8px',
          borderBottom: '1px solid var(--border-color)',
          marginBottom: '24px',
          overflowX: 'auto',
        }}
      >
        {[
          { key: 'audit', label: 'Audit Logs & Export', icon: FileText },
          { key: 'events', label: 'Security Threats', icon: ShieldAlert },
          { key: 'incidents', label: 'Incident Response', icon: AlertTriangle },
          { key: 'access', label: 'Access Reviews', icon: Users },
          { key: 'compliance', label: 'Compliance & Controls', icon: CheckSquare },
          { key: 'approvals', label: 'Two-Person Approvals', icon: Lock },
        ].map((tab) => {
          const Icon = tab.icon;
          const isActive = activeTab === tab.key;
          return (
            <button
              key={tab.key}
              onClick={() => setActiveTab(tab.key)}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                padding: '12px 18px',
                background: 'none',
                border: 'none',
                borderBottom: isActive ? '2px solid #6366f1' : '2px solid transparent',
                color: isActive ? '#6366f1' : 'var(--text-secondary)',
                fontWeight: isActive ? '600' : '400',
                cursor: 'pointer',
                whiteSpace: 'nowrap',
              }}
            >
              <Icon size={16} />
              {tab.label}
            </button>
          );
        })}
      </div>

      {/* Tab 1: Audit Logs */}
      {activeTab === 'audit' && (
        <div className="card" style={{ padding: '24px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
            <div style={{ display: 'flex', gap: '12px', alignItems: 'center' }}>
              <select
                className="input"
                value={auditCategory}
                onChange={(e) => setAuditCategory(e.target.value)}
                style={{ width: '220px' }}
              >
                <option value="">All Audit Categories</option>
                <option value="AUTHENTICATION">Authentication</option>
                <option value="AUTHORIZATION">Authorization</option>
                <option value="TENANT_MANAGEMENT">Tenant Management</option>
                <option value="RESOURCE_MANAGEMENT">Resource Management</option>
                <option value="SECURITY">Security</option>
                <option value="BILLING">Billing</option>
                <option value="GOVERNANCE">Governance</option>
              </select>
            </div>
            <button
              className="btn btn-secondary"
              onClick={handleExportCsv}
              style={{ display: 'flex', alignItems: 'center', gap: '8px' }}
            >
              <Download size={16} />
              Export Audit CSV
            </button>
          </div>

          <div style={{ overflowX: 'auto' }}>
            <table className="table" style={{ width: '100%' }}>
              <thead>
                <tr>
                  <th>Event ID</th>
                  <th>Timestamp</th>
                  <th>Category</th>
                  <th>Action</th>
                  <th>Actor</th>
                  <th>Resource</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {auditLogs.length === 0 ? (
                  <tr>
                    <td colSpan="7" style={{ textAlign: 'center', padding: '32px', color: 'var(--text-secondary)' }}>
                      No audit events found.
                    </td>
                  </tr>
                ) : (
                  auditLogs.map((log) => (
                    <tr key={log.id || log.eventId}>
                      <td style={{ fontFamily: 'monospace', fontSize: '12px' }}>{log.eventId}</td>
                      <td style={{ fontSize: '13px' }}>{new Date(log.timestamp).toLocaleString()}</td>
                      <td>
                        <span className="badge badge-info">{log.category}</span>
                      </td>
                      <td style={{ fontWeight: '600' }}>{log.action}</td>
                      <td>
                        <div>{log.actorEmail}</div>
                        <span style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>{log.actorRole}</span>
                      </td>
                      <td>
                        {log.resourceType && (
                          <span style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                            {log.resourceType} {log.resourceId ? `#${log.resourceId}` : ''}
                          </span>
                        )}
                      </td>
                      <td>
                        <span
                          className={`badge ${log.status === 'SUCCESS' ? 'badge-success' : log.status === 'DENIED' ? 'badge-warning' : 'badge-danger'
                            }`}
                        >
                          {log.status}
                        </span>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Tab 2: Security Events */}
      {activeTab === 'events' && (
        <div className="card" style={{ padding: '24px' }}>
          <h3 style={{ fontSize: '18px', fontWeight: '600', marginBottom: '16px' }}>Real-time Threat & Anomaly Stream</h3>
          <div style={{ overflowX: 'auto' }}>
            <table className="table" style={{ width: '100%' }}>
              <thead>
                <tr>
                  <th>Timestamp</th>
                  <th>Event Type</th>
                  <th>Severity</th>
                  <th>Actor / IP</th>
                  <th>Details</th>
                  <th>Resolution</th>
                </tr>
              </thead>
              <tbody>
                {securityEvents.length === 0 ? (
                  <tr>
                    <td colSpan="6" style={{ textAlign: 'center', padding: '32px', color: 'var(--text-secondary)' }}>
                      No security threat events recorded.
                    </td>
                  </tr>
                ) : (
                  securityEvents.map((evt) => (
                    <tr key={evt.id}>
                      <td style={{ fontSize: '13px' }}>{new Date(evt.timestamp).toLocaleString()}</td>
                      <td style={{ fontWeight: '600' }}>{evt.eventType}</td>
                      <td>
                        <span
                          className={`badge ${evt.severity === 'CRITICAL'
                              ? 'badge-danger'
                              : evt.severity === 'HIGH'
                                ? 'badge-warning'
                                : 'badge-info'
                            }`}
                        >
                          {evt.severity}
                        </span>
                      </td>
                      <td>
                        <div>{evt.actorEmail || 'Unknown'}</div>
                        {evt.sourceIp && (
                          <span style={{ fontSize: '11px', fontFamily: 'monospace', color: 'var(--text-secondary)' }}>
                            {evt.sourceIp}
                          </span>
                        )}
                      </td>
                      <td style={{ maxWidth: '300px', fontSize: '13px' }}>{evt.details}</td>
                      <td>
                        {evt.resolved ? (
                          <span className="badge badge-success" style={{ display: 'inline-flex', alignItems: 'center', gap: '4px' }}>
                            <CheckCircle2 size={12} /> Resolved
                          </span>
                        ) : (
                          <button className="btn btn-sm btn-primary" onClick={() => handleResolveEvent(evt.id)}>
                            Resolve Threat
                          </button>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Tab 3: Security Incidents */}
      {activeTab === 'incidents' && (
        <div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: '16px' }}>
            <button className="btn btn-primary" onClick={() => setIsIncidentModalOpen(true)} style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <Plus size={16} /> Open Security Incident
            </button>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: '20px' }}>
            {incidents.length === 0 ? (
              <div className="card" style={{ padding: '32px', textAlign: 'center', color: 'var(--text-secondary)', gridColumn: '1 / -1' }}>
                No active security incidents.
              </div>
            ) : (
              incidents.map((inc) => (
                <div key={inc.id} className="card" style={{ padding: '20px', borderLeft: '4px solid #f59e0b' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '12px' }}>
                    <div>
                      <span style={{ fontSize: '12px', fontFamily: 'monospace', color: 'var(--text-secondary)' }}>{inc.incidentNumber}</span>
                      <h4 style={{ margin: '4px 0 0 0', fontSize: '16px', fontWeight: '600' }}>{inc.title}</h4>
                    </div>
                    <span className={`badge ${inc.severity === 'CRITICAL' ? 'badge-danger' : 'badge-warning'}`}>{inc.severity}</span>
                  </div>

                  <p style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '14px' }}>{inc.description}</p>

                  <div style={{ fontSize: '12px', color: 'var(--text-secondary)', marginBottom: '12px', display: 'flex', flexDirection: 'column', gap: '4px' }}>
                    <div>Status: <strong>{inc.status}</strong></div>
                    <div>Investigator: <strong>{inc.assignedInvestigator || 'Unassigned'}</strong></div>
                    <div>Created: {new Date(inc.createdAt).toLocaleString()}</div>
                  </div>

                  <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', borderTop: '1px solid var(--border-color)', paddingTop: '12px' }}>
                    {inc.status === 'OPEN' && (
                      <button className="btn btn-sm btn-secondary" onClick={() => handleUpdateIncidentStatus(inc.id, 'INVESTIGATING')}>
                        Investigate
                      </button>
                    )}
                    {inc.status === 'INVESTIGATING' && (
                      <button className="btn btn-sm btn-secondary" onClick={() => handleUpdateIncidentStatus(inc.id, 'CONTAINED')}>
                        Mark Contained
                      </button>
                    )}
                    {inc.status !== 'RESOLVED' && inc.status !== 'CLOSED' && (
                      <button className="btn btn-sm btn-primary" onClick={() => handleUpdateIncidentStatus(inc.id, 'RESOLVED')}>
                        Resolve Incident
                      </button>
                    )}
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      )}

      {/* Tab 4: Access Reviews */}
      {activeTab === 'access' && (
        <div className="card" style={{ padding: '24px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
            <div>
              <h3 style={{ fontSize: '18px', fontWeight: '600', margin: 0 }}>Periodic Access & Role Governance</h3>
              <p style={{ fontSize: '13px', color: 'var(--text-secondary)', margin: '4px 0 0 0' }}>
                Separation of duties: Reviewers are strictly forbidden from certifying their own permissions.
              </p>
            </div>
            <button className="btn btn-primary" onClick={handleGenerateReviews} style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <UserCheck size={16} /> Initiate Review Cycle
            </button>
          </div>

          <div style={{ overflowX: 'auto' }}>
            <table className="table" style={{ width: '100%' }}>
              <thead>
                <tr>
                  <th>User Email</th>
                  <th>Role Under Review</th>
                  <th>Due Date</th>
                  <th>Status</th>
                  <th>Reviewer</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {accessReviews.length === 0 ? (
                  <tr>
                    <td colSpan="6" style={{ textAlign: 'center', padding: '32px', color: 'var(--text-secondary)' }}>
                      No access reviews scheduled. Click "Initiate Review Cycle" to generate quarterly reviews.
                    </td>
                  </tr>
                ) : (
                  accessReviews.map((rev) => (
                    <tr key={rev.id}>
                      <td style={{ fontWeight: '500' }}>{rev.userEmail}</td>
                      <td>
                        <span className="badge badge-info">{rev.roleReviewed}</span>
                      </td>
                      <td style={{ fontSize: '13px' }}>{new Date(rev.reviewDueDate).toLocaleDateString()}</td>
                      <td>
                        <span
                          className={`badge ${rev.decision === 'APPROVED' ? 'badge-success' : rev.decision === 'PENDING' ? 'badge-warning' : 'badge-danger'
                            }`}
                        >
                          {rev.decision}
                        </span>
                      </td>
                      <td style={{ fontSize: '13px' }}>{rev.reviewerEmail || 'Pending'}</td>
                      <td>
                        {rev.decision === 'PENDING' && (
                          <div style={{ display: 'flex', gap: '6px' }}>
                            <button className="btn btn-sm btn-primary" onClick={() => handleDecideReview(rev.id, 'APPROVED')}>
                              Certify
                            </button>
                            <button className="btn btn-sm btn-danger" onClick={() => handleDecideReview(rev.id, 'REVOKED')}>
                              Revoke
                            </button>
                          </div>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Tab 5: Compliance Controls */}
      {activeTab === 'compliance' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
          <div className="card" style={{ padding: '24px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
              <div>
                <h3 style={{ fontSize: '18px', fontWeight: '600', margin: 0 }}>Standard Compliance Controls</h3>
                <p style={{ fontSize: '13px', color: 'var(--text-secondary)', margin: '4px 0 0 0' }}>
                  Technical controls aligned with SOC2, NIST SP 800-53, and ISO 27001 requirements.
                </p>
              </div>
              <button className="btn btn-primary" onClick={() => setIsEvidenceModalOpen(true)} style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <Plus size={16} /> Link Evidence
              </button>
            </div>

            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '16px' }}>
              {controls.map((c) => (
                <div key={c.id} style={{ padding: '16px', border: '1px solid var(--border-color)', borderRadius: '8px' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
                    <span style={{ fontWeight: '700', color: '#6366f1', fontSize: '14px' }}>{c.controlCode}</span>
                    <span className="badge badge-info" style={{ fontSize: '11px' }}>{c.category}</span>
                  </div>
                  <div style={{ fontWeight: '600', fontSize: '14px', marginBottom: '6px' }}>{c.title}</div>
                  <div style={{ fontSize: '12px', color: 'var(--text-secondary)', lineHeight: '1.4' }}>{c.description}</div>
                </div>
              ))}
            </div>
          </div>

          {/* Evidence List */}
          <div className="card" style={{ padding: '24px' }}>
            <h4 style={{ fontSize: '16px', fontWeight: '600', marginBottom: '16px' }}>Collected Compliance Evidence</h4>
            <div style={{ overflowX: 'auto' }}>
              <table className="table" style={{ width: '100%' }}>
                <thead>
                  <tr>
                    <th>Control</th>
                    <th>Evidence Title</th>
                    <th>Type</th>
                    <th>Collected By</th>
                    <th>Storage Reference</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {evidenceList.length === 0 ? (
                    <tr>
                      <td colSpan="6" style={{ textAlign: 'center', padding: '24px', color: 'var(--text-secondary)' }}>
                        No compliance evidence artifacts uploaded yet.
                      </td>
                    </tr>
                  ) : (
                    evidenceList.map((e) => (
                      <tr key={e.id}>
                        <td style={{ fontWeight: '600', color: '#6366f1' }}>{e.controlCode}</td>
                        <td style={{ fontWeight: '500' }}>{e.title}</td>
                        <td><span className="badge badge-info">{e.evidenceType}</span></td>
                        <td style={{ fontSize: '13px' }}>{e.collectedBy}</td>
                        <td style={{ fontFamily: 'monospace', fontSize: '12px' }}>{e.storageReference || 'N/A'}</td>
                        <td><span className="badge badge-success">{e.status}</span></td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* Tab 6: Two-Person Approvals */}
      {activeTab === 'approvals' && (
        <div className="card" style={{ padding: '24px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
            <div>
              <h3 style={{ fontSize: '18px', fontWeight: '600', margin: 0 }}>Two-Person Administrative Approvals</h3>
              <p style={{ fontSize: '13px', color: 'var(--text-secondary)', margin: '4px 0 0 0' }}>
                Privileged operations require explicit review and authorization by an independent administrator.
              </p>
            </div>
            <button className="btn btn-primary" onClick={() => setIsApprovalModalOpen(true)} style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <Plus size={16} /> Request Privileged Action
            </button>
          </div>

          <div style={{ overflowX: 'auto' }}>
            <table className="table" style={{ width: '100%' }}>
              <thead>
                <tr>
                  <th>Request Type</th>
                  <th>Target Resource</th>
                  <th>Requestor</th>
                  <th>Reason</th>
                  <th>Expires</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {approvals.length === 0 ? (
                  <tr>
                    <td colSpan="7" style={{ textAlign: 'center', padding: '32px', color: 'var(--text-secondary)' }}>
                      No approval requests submitted.
                    </td>
                  </tr>
                ) : (
                  approvals.map((app) => (
                    <tr key={app.id}>
                      <td style={{ fontWeight: '600' }}>{app.requestType}</td>
                      <td style={{ fontFamily: 'monospace', fontSize: '13px' }}>{app.targetResource}</td>
                      <td style={{ fontSize: '13px' }}>{app.requestorEmail}</td>
                      <td style={{ fontSize: '13px', maxWidth: '240px' }}>{app.reason}</td>
                      <td style={{ fontSize: '12px' }}>{new Date(app.expiresAt).toLocaleString()}</td>
                      <td>
                        <span
                          className={`badge ${app.status === 'APPROVED'
                              ? 'badge-success'
                              : app.status === 'PENDING'
                                ? 'badge-warning'
                                : 'badge-danger'
                            }`}
                        >
                          {app.status}
                        </span>
                      </td>
                      <td>
                        {app.status === 'PENDING' && (
                          <div style={{ display: 'flex', gap: '6px' }}>
                            <button className="btn btn-sm btn-primary" onClick={() => handleDecideApproval(app.id, true)}>
                              Approve
                            </button>
                            <button className="btn btn-sm btn-danger" onClick={() => handleDecideApproval(app.id, false)}>
                              Reject
                            </button>
                          </div>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Modal: New Incident */}
      <Modal isOpen={isIncidentModalOpen} onClose={() => setIsIncidentModalOpen(false)} title="Declare Security Incident">
        <form onSubmit={handleCreateIncident} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div>
            <label className="label">Title</label>
            <input
              className="input"
              required
              value={newIncident.title}
              onChange={(e) => setNewIncident({ ...newIncident, title: e.target.value })}
              placeholder="e.g. Brute force spike detected on login endpoint"
            />
          </div>
          <div>
            <label className="label">Description</label>
            <textarea
              className="input"
              rows={3}
              required
              value={newIncident.description}
              onChange={(e) => setNewIncident({ ...newIncident, description: e.target.value })}
              placeholder="Detailed threat observations and indicators of compromise"
            />
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
            <div>
              <label className="label">Severity</label>
              <select
                className="input"
                value={newIncident.severity}
                onChange={(e) => setNewIncident({ ...newIncident, severity: e.target.value })}
              >
                <option value="LOW">Low</option>
                <option value="MEDIUM">Medium</option>
                <option value="HIGH">High</option>
                <option value="CRITICAL">Critical</option>
              </select>
            </div>
            <div>
              <label className="label">Affected Resource</label>
              <input
                className="input"
                value={newIncident.affectedResource}
                onChange={(e) => setNewIncident({ ...newIncident, affectedResource: e.target.value })}
                placeholder="e.g. /api/v1/auth/login"
              />
            </div>
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '12px', marginTop: '12px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsIncidentModalOpen(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary">
              Declare Incident
            </button>
          </div>
        </form>
      </Modal>

      {/* Modal: New Evidence */}
      <Modal isOpen={isEvidenceModalOpen} onClose={() => setIsEvidenceModalOpen(false)} title="Link Compliance Evidence">
        <form onSubmit={handleRegisterEvidence} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div>
            <label className="label">Control Code</label>
            <select
              className="input"
              value={newEvidence.controlCode}
              onChange={(e) => setNewEvidence({ ...newEvidence, controlCode: e.target.value })}
            >
              {controls.map((c) => (
                <option key={c.controlCode} value={c.controlCode}>
                  {c.controlCode} - {c.title}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="label">Evidence Title</label>
            <input
              className="input"
              required
              value={newEvidence.title}
              onChange={(e) => setNewEvidence({ ...newEvidence, title: e.target.value })}
              placeholder="e.g. Automated CI/CD Penetration Test Report"
            />
          </div>
          <div>
            <label className="label">Storage Reference</label>
            <input
              className="input"
              value={newEvidence.storageReference}
              onChange={(e) => setNewEvidence({ ...newEvidence, storageReference: e.target.value })}
              placeholder="s3://smartlb-compliance/evidence-2026.pdf"
            />
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '12px', marginTop: '12px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsEvidenceModalOpen(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary">
              Register Evidence
            </button>
          </div>
        </form>
      </Modal>

      {/* Modal: New Approval */}
      <Modal isOpen={isApprovalModalOpen} onClose={() => setIsApprovalModalOpen(false)} title="Submit Privileged Approval Request">
        <form onSubmit={handleCreateApproval} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div>
            <label className="label">Request Type</label>
            <select
              className="input"
              value={newApproval.requestType}
              onChange={(e) => setNewApproval({ ...newApproval, requestType: e.target.value })}
            >
              <option value="PRIVILEGED_ROLE_ASSIGNMENT">Privileged Role Assignment</option>
              <option value="TENANT_SUSPENSION">Tenant Suspension</option>
              <option value="SECURITY_POLICY_UPDATE">Security Policy Update</option>
              <option value="MANUAL_QUOTA_OVERRIDE">Manual Quota Override</option>
            </select>
          </div>
          <div>
            <label className="label">Target Resource</label>
            <input
              className="input"
              required
              value={newApproval.targetResource}
              onChange={(e) => setNewApproval({ ...newApproval, targetResource: e.target.value })}
              placeholder="e.g. user:55 or tenant:12"
            />
          </div>
          <div>
            <label className="label">Justification / Reason</label>
            <textarea
              className="input"
              rows={3}
              required
              value={newApproval.reason}
              onChange={(e) => setNewApproval({ ...newApproval, reason: e.target.value })}
              placeholder="Explain why this privileged administrative action is necessary"
            />
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '12px', marginTop: '12px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsApprovalModalOpen(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary">
              Submit Request
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};

export default Governance;

