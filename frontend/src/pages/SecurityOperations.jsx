import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import securityApi from '../api/securityApi';
import {
  ShieldAlert,
  ShieldCheck,
  Lock,
  KeyRound,
  AlertTriangle,
  RefreshCw,
  Plus,
  Trash2,
  CheckCircle2,
  XCircle,
  Eye,
  Activity,
  Layers,
  Globe,
  Smartphone,
  Radio,
  FileText,
  UserCheck,
  Ban,
  Clock,
  Terminal,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

export const SecurityOperations = () => {
  const { user } = useAuth();
  const [activeTab, setActiveTab] = useState('overview');

  // State
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [successMsg, setSuccessMsg] = useState(null);

  // Tab Data
  const [overview, setOverview] = useState(null);
  const [threats, setThreats] = useState([]);
  const [ipRules, setIpRules] = useState([]);
  const [wafStats, setWafStats] = useState({});
  const [sessions, setSessions] = useState([]);

  // Modals
  const [isThreatModalOpen, setIsThreatModalOpen] = useState(false);
  const [isIpRuleModalOpen, setIsIpRuleModalOpen] = useState(false);
  const [isMitigateModalOpen, setIsMitigateModalOpen] = useState(false);
  const [isMfaModalOpen, setIsMfaModalOpen] = useState(false);

  // Form states
  const [threatForm, setThreatForm] = useState({
    indicatorType: 'MALICIOUS_IP',
    indicatorValue: '',
    severity: 'HIGH',
    reputationScore: 85,
    description: '',
    source: 'ThreatFeed',
    sourceFeedName: 'Global Intelligence Network',
    ttlMinutes: 1440,
  });

  const [ipRuleForm, setIpRuleForm] = useState({
    cidrBlock: '',
    action: 'DENY',
    description: '',
    expiresInMinutes: 60,
  });

  const [mitigateForm, setMitigateForm] = useState({
    actionType: 'TEMPORARY_IP_BLOCK',
    targetIp: '',
    targetSessionUuid: '',
    durationMinutes: 15,
    reason: 'Manual mitigation executed by security analyst',
  });

  // MFA enrollment state
  const [mfaEnrollment, setMfaEnrollment] = useState(null);
  const [mfaCode, setMfaCode] = useState('');

  const fetchData = async () => {
    setLoading(true);
    setError(null);
    try {
      const [ovRes, thRes, ipRes, wafRes, sessRes] = await Promise.allSettled([
        securityApi.getSecurityOverview(),
        securityApi.getThreats(),
        securityApi.getIpRules(),
        securityApi.getWafStats(),
        securityApi.getMySessions(),
      ]);

      if (ovRes.status === 'fulfilled') setOverview(ovRes.value.data);
      if (thRes.status === 'fulfilled') setThreats(thRes.value.data || []);
      if (ipRes.status === 'fulfilled') setIpRules(ipRes.value.data || []);
      if (wafRes.status === 'fulfilled') setWafStats(wafRes.value.data || {});
      if (sessRes.status === 'fulfilled') setSessions(sessRes.value.data || []);
    } catch (err) {
      console.error('Failed to load security operations data:', err);
      setError('Failed to fetch security operations state.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchData();
  }, []);

  // Handlers
  const handleRegisterThreat = async (e) => {
    e.preventDefault();
    try {
      await securityApi.createThreat(threatForm);
      setSuccessMsg('Threat indicator registered successfully.');
      setIsThreatModalOpen(false);
      setThreatForm({
        indicatorType: 'MALICIOUS_IP',
        indicatorValue: '',
        severity: 'HIGH',
        reputationScore: 85,
        description: '',
        source: 'ThreatFeed',
        sourceFeedName: 'Global Intelligence Network',
        ttlMinutes: 1440,
      });
      fetchData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to register threat indicator.');
    }
  };

  const handleDeleteThreat = async (uuid) => {
    try {
      await securityApi.deleteThreat(uuid);
      setSuccessMsg('Threat indicator deactivated.');
      fetchData();
    } catch (err) {
      setError('Failed to deactivate threat indicator.');
    }
  };

  const handleCreateIpRule = async (e) => {
    e.preventDefault();
    try {
      await securityApi.createIpRule(ipRuleForm);
      setSuccessMsg('IP access rule added successfully.');
      setIsIpRuleModalOpen(false);
      setIpRuleForm({
        cidrBlock: '',
        action: 'DENY',
        description: '',
        expiresInMinutes: 60,
      });
      fetchData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to create IP rule.');
    }
  };

  const handleDeleteIpRule = async (uuid) => {
    try {
      await securityApi.deleteIpRule(uuid);
      setSuccessMsg('IP rule deactivated.');
      fetchData();
    } catch (err) {
      setError('Failed to delete IP access rule.');
    }
  };

  const handleExecuteMitigation = async (e) => {
    e.preventDefault();
    try {
      const res = await securityApi.executeMitigation(mitigateForm);
      setSuccessMsg(res.data?.message || 'Mitigation action executed.');
      setIsMitigateModalOpen(false);
      fetchData();
    } catch (err) {
      setError(err.response?.data?.message || 'Mitigation execution failed.');
    }
  };

  const handleRevokeSession = async (sessionUuid) => {
    try {
      await securityApi.revokeSession(sessionUuid);
      setSuccessMsg('Session terminated.');
      fetchData();
    } catch (err) {
      setError('Failed to terminate session.');
    }
  };

  const handleRevokeAllSessions = async () => {
    if (!window.confirm('Terminate all active sessions on other devices?')) return;
    try {
      await securityApi.revokeAllSessions();
      setSuccessMsg('All sessions terminated across devices.');
      fetchData();
    } catch (err) {
      setError('Failed to revoke sessions.');
    }
  };

  const handleEnrollMfa = async () => {
    try {
      const res = await securityApi.enrollMfa();
      setMfaEnrollment(res.data);
      setIsMfaModalOpen(true);
    } catch (err) {
      setError('Failed to initiate MFA enrollment.');
    }
  };

  const handleVerifyMfa = async (e) => {
    e.preventDefault();
    try {
      await securityApi.verifyMfa({ code: mfaCode });
      setSuccessMsg('MFA successfully enabled and verified.');
      setIsMfaModalOpen(false);
      setMfaEnrollment(null);
      setMfaCode('');
      fetchData();
    } catch (err) {
      setError('Invalid verification code. Please check your authenticator app.');
    }
  };

  const getSeverityBadge = (sev) => {
    const map = {
      CRITICAL: 'badge-danger',
      HIGH: 'badge-danger',
      MEDIUM: 'badge-warning',
      LOW: 'badge-primary',
      INFORMATIONAL: 'badge-secondary',
    };
    return (
      <span className={`badge ${map[sev] || 'badge-secondary'}`}>
        {sev}
      </span>
    );
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      {/* Top Header */}
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          flexWrap: 'wrap',
          gap: '16px',
        }}
      >
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <ShieldAlert size={28} className="text-primary-500" />
            <h1 style={{ fontSize: '24px', fontWeight: 'bold' }}>
              Security Operations & Zero-Trust
            </h1>
          </div>
          <p className="text-secondary" style={{ marginTop: '4px', fontSize: '14px' }}>
            Threat intelligence, continuous authorization, session security & automated incident response
          </p>
        </div>

        <div style={{ display: 'flex', gap: '12px' }}>
          <button
            onClick={() => setIsMitigateModalOpen(true)}
            className="btn btn-danger"
            style={{ display: 'flex', alignItems: 'center', gap: '6px' }}
          >
            <Ban size={16} />
            Mitigate Threat
          </button>
          <button
            onClick={fetchData}
            className="btn btn-secondary"
            style={{ display: 'flex', alignItems: 'center', gap: '6px' }}
            disabled={loading}
          >
            <RefreshCw size={16} className={loading ? 'animate-spin' : ''} />
            Refresh
          </button>
        </div>
      </div>

      {/* Notifications */}
      {error && <Alert type="danger" message={error} onClose={() => setError(null)} />}
      {successMsg && <Alert type="success" message={successMsg} onClose={() => setSuccessMsg(null)} />}

      {/* Navigation Tabs */}
      <div
        style={{
          display: 'flex',
          borderBottom: '1px solid var(--border-color)',
          gap: '8px',
          overflowX: 'auto',
        }}
      >
        {[
          { id: 'overview', label: 'Posture & Overview', icon: Activity },
          { id: 'threats', label: 'Threat Intelligence', icon: Radio },
          { id: 'sessions', label: 'Access & Sessions', icon: UserCheck },
          { id: 'waf', label: 'Traffic & WAF', icon: Layers },
          { id: 'policies', label: 'Security Policies', icon: ShieldCheck },
          { id: 'mitigations', label: 'Mitigations & Actions', icon: Ban },
        ].map((tab) => {
          const Icon = tab.icon;
          const active = activeTab === tab.id;
          return (
            <button
              key={tab.id}
              onClick={() => setActiveTab(tab.id)}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                padding: '12px 16px',
                borderTop: 'none',
                borderLeft: 'none',
                borderRight: 'none',
                borderBottom: active ? '2px solid var(--primary-color)' : '2px solid transparent',
                color: active ? 'var(--primary-color)' : 'var(--text-secondary)',
                fontWeight: active ? '600' : '400',
                background: 'none',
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

      {/* TAB 1: OVERVIEW & POSTURE */}
      {activeTab === 'overview' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
              gap: '16px',
            }}
          >
            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span className="text-secondary" style={{ fontSize: '13px' }}>Active Threat Indicators</span>
                <Radio size={20} className="text-danger" />
              </div>
              <h2 style={{ fontSize: '28px', fontWeight: 'bold', marginTop: '8px' }}>
                {overview?.totalActiveThreats ?? threats.length}
              </h2>
              <span className="text-secondary" style={{ fontSize: '12px' }}>Real-time IP reputation feeds</span>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span className="text-secondary" style={{ fontSize: '13px' }}>Blocked Requests</span>
                <Ban size={20} className="text-warning" />
              </div>
              <h2 style={{ fontSize: '28px', fontWeight: 'bold', marginTop: '8px' }}>
                {overview?.blockedRequestsCount ?? 0}
              </h2>
              <span className="text-secondary" style={{ fontSize: '12px' }}>Layered DDoS & dynamic IP denials</span>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span className="text-secondary" style={{ fontSize: '13px' }}>WAF Interceptions</span>
                <Layers size={20} className="text-primary-500" />
              </div>
              <h2 style={{ fontSize: '28px', fontWeight: 'bold', marginTop: '8px' }}>
                {overview?.wafInterceptionsCount ?? 0}
              </h2>
              <span className="text-secondary" style={{ fontSize: '12px' }}>OWASP Top 10 injection defenses</span>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span className="text-secondary" style={{ fontSize: '13px' }}>Active User Sessions</span>
                <UserCheck size={20} className="text-success" />
              </div>
              <h2 style={{ fontSize: '28px', fontWeight: 'bold', marginTop: '8px' }}>
                {overview?.activeSessionsCount ?? sessions.length}
              </h2>
              <span className="text-secondary" style={{ fontSize: '12px' }}>Short-lived JWT & rotated tokens</span>
            </div>

            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span className="text-secondary" style={{ fontSize: '13px' }}>MFA Adoption</span>
                <KeyRound size={20} className="text-primary-400" />
              </div>
              <h2 style={{ fontSize: '28px', fontWeight: 'bold', marginTop: '8px' }}>
                {overview?.mfaAdoptionRatePercent ?? 85.0}%
              </h2>
              <span className="text-secondary" style={{ fontSize: '12px' }}>TOTP RFC 6238 compliance</span>
            </div>
          </div>

          {/* Active Security Architecture Controls */}
          <div className="card" style={{ padding: '20px' }}>
            <h3 style={{ fontSize: '16px', fontWeight: '600', marginBottom: '14px', display: 'flex', alignItems: 'center', gap: '8px' }}>
              <ShieldCheck className="text-success" size={20} />
              Zero-Trust Architecture Baseline Controls
            </h3>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '12px' }}>
              {(overview?.activeSecurityNotices || [
                'Zero-Trust perimeter continuously evaluating every incoming payload and token',
                'HSTS (31536000s, includeSubDomains) and X-Frame-Options: DENY strictly enforced',
                'Server-Side Request Forgery (SSRF) boundary defending metadata endpoints and RFC 1918 subnets',
                'Cryptographic SHA-256 token hashing with rotation and replay attack detection',
                'Web Application Firewall (WAF) baseline blocking SQLi, XSS, and command execution',
              ]).map((notice, idx) => (
                <div
                  key={idx}
                  style={{
                    display: 'flex',
                    alignItems: 'flex-start',
                    gap: '10px',
                    padding: '12px',
                    backgroundColor: 'var(--bg-secondary)',
                    borderRadius: '8px',
                    border: '1px solid var(--border-color)',
                  }}
                >
                  <CheckCircle2 size={18} className="text-success" style={{ flexShrink: 0, marginTop: '2px' }} />
                  <span style={{ fontSize: '13px' }}>{notice}</span>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* TAB 2: THREAT INTELLIGENCE */}
      {activeTab === 'threats' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h3 style={{ fontSize: '18px', fontWeight: 'bold' }}>Active Threat Indicators Feed</h3>
            <button
              onClick={() => setIsThreatModalOpen(true)}
              className="btn btn-primary"
              style={{ display: 'flex', alignItems: 'center', gap: '6px' }}
            >
              <Plus size={16} />
              Register Indicator
            </button>
          </div>

          <div className="card" style={{ overflowX: 'auto' }}>
            <table className="table" style={{ width: '100%', textAlign: 'left' }}>
              <thead>
                <tr>
                  <th>Indicator / IP Value</th>
                  <th>Type</th>
                  <th>Severity</th>
                  <th>Reputation Score</th>
                  <th>Source Feed</th>
                  <th>Description</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {threats.length === 0 ? (
                  <tr>
                    <td colSpan={7} style={{ textAlign: 'center', padding: '24px' }} className="text-secondary">
                      No active threat indicators registered.
                    </td>
                  </tr>
                ) : (
                  threats.map((t) => (
                    <tr key={t.indicatorUuid}>
                      <td style={{ fontFamily: 'monospace', fontWeight: 'bold' }}>{t.indicatorValue}</td>
                      <td>
                        <span className="badge badge-secondary">{t.indicatorType}</span>
                      </td>
                      <td>{getSeverityBadge(t.severity)}</td>
                      <td>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                          <span style={{ fontWeight: 'bold' }}>{t.reputationScore}</span>
                          <div
                            style={{
                              width: '60px',
                              height: '6px',
                              backgroundColor: 'var(--border-color)',
                              borderRadius: '3px',
                              overflow: 'hidden',
                            }}
                          >
                            <div
                              style={{
                                width: `${t.reputationScore}%`,
                                height: '100%',
                                backgroundColor:
                                  t.reputationScore >= 80 ? 'var(--danger-color)' : 'var(--warning-color)',
                              }}
                            />
                          </div>
                        </div>
                      </td>
                      <td>{t.sourceFeedName || t.source || 'Threat Intel Feed'}</td>
                      <td style={{ maxWidth: '250px', fontSize: '13px' }} className="truncate">
                        {t.description || '-'}
                      </td>
                      <td>
                        <button
                          onClick={() => handleDeleteThreat(t.indicatorUuid)}
                          className="btn-icon text-danger"
                          title="Deactivate Indicator"
                        >
                          <Trash2 size={16} />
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

      {/* TAB 3: ACCESS & SESSIONS */}
      {activeTab === 'sessions' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
          {/* MFA Management Card */}
          <div className="card" style={{ padding: '20px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
              <div>
                <h3 style={{ fontSize: '16px', fontWeight: 'bold', display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <KeyRound className="text-primary-500" size={20} />
                  Two-Factor Authentication (RFC 6238 TOTP)
                </h3>
                <p className="text-secondary" style={{ fontSize: '13px', marginTop: '4px' }}>
                  Protect your account with Google Authenticator, Authy, or compatible TOTP hardware keys.
                </p>
              </div>
              <button
                onClick={handleEnrollMfa}
                className="btn btn-primary"
                style={{ display: 'flex', alignItems: 'center', gap: '6px' }}
              >
                <Plus size={16} />
                Enroll / Re-enroll MFA
              </button>
            </div>
          </div>

          {/* Active Sessions Card */}
          <div className="card" style={{ padding: '20px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
              <div>
                <h3 style={{ fontSize: '16px', fontWeight: 'bold' }}>Active Device Sessions</h3>
                <p className="text-secondary" style={{ fontSize: '13px' }}>
                  Review and terminate concurrent user sessions logged in to your account.
                </p>
              </div>
              <button
                onClick={handleRevokeAllSessions}
                className="btn btn-danger"
                style={{ display: 'flex', alignItems: 'center', gap: '6px' }}
              >
                <Ban size={16} />
                Revoke All Other Sessions
              </button>
            </div>

            <div style={{ overflowX: 'auto' }}>
              <table className="table" style={{ width: '100%', textAlign: 'left' }}>
                <thead>
                  <tr>
                    <th>Device</th>
                    <th>IP Address</th>
                    <th>Status</th>
                    <th>Created At</th>
                    <th>Last Active</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {sessions.length === 0 ? (
                    <tr>
                      <td colSpan={6} style={{ textAlign: 'center', padding: '24px' }} className="text-secondary">
                        No active sessions registered.
                      </td>
                    </tr>
                  ) : (
                    sessions.map((s) => (
                      <tr key={s.sessionUuid}>
                        <td>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                            <Smartphone size={16} className="text-secondary" />
                            <div>
                              <div style={{ fontWeight: '500' }}>{s.deviceInfo || 'Browser Client'}</div>
                              <div style={{ fontSize: '11px' }} className="text-secondary truncate">
                                {s.userAgent}
                              </div>
                            </div>
                          </div>
                        </td>
                        <td style={{ fontFamily: 'monospace' }}>{s.clientIp}</td>
                        <td>
                          <span
                            className={`badge ${s.status === 'ACTIVE' ? 'badge-success' : 'badge-secondary'}`}
                          >
                            {s.status}
                          </span>
                        </td>
                        <td style={{ fontSize: '13px' }}>{new Date(s.createdAt).toLocaleString()}</td>
                        <td style={{ fontSize: '13px' }}>{new Date(s.lastActivityAt).toLocaleTimeString()}</td>
                        <td>
                          <button
                            onClick={() => handleRevokeSession(s.sessionUuid)}
                            className="btn btn-secondary btn-sm"
                            style={{ display: 'flex', alignItems: 'center', gap: '4px' }}
                          >
                            <Trash2 size={14} />
                            Revoke
                          </button>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* TAB 4: TRAFFIC & WAF */}
      {activeTab === 'waf' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          {/* WAF Stats Cards */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '16px' }}>
            {['SQL_INJECTION', 'CROSS_SITE_SCRIPTING', 'PATH_TRAVERSAL', 'COMMAND_INJECTION'].map((type) => (
              <div key={type} className="card" style={{ padding: '16px' }}>
                <span className="text-secondary" style={{ fontSize: '12px' }}>{type.replace(/_/g, ' ')}</span>
                <h3 style={{ fontSize: '24px', fontWeight: 'bold', marginTop: '6px' }}>
                  {wafStats[type] ?? 0}
                </h3>
                <span className="text-success" style={{ fontSize: '11px', fontWeight: '500' }}>
                  Auto-Blocked by CRS Baseline
                </span>
              </div>
            ))}
          </div>

          {/* Dynamic IP Access Rules (Allow/Denylist) */}
          <div className="card" style={{ padding: '20px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
              <div>
                <h3 style={{ fontSize: '16px', fontWeight: 'bold' }}>IP Access Rules (Allowlist & Denylist)</h3>
                <p className="text-secondary" style={{ fontSize: '13px' }}>
                  Explicit CIDR blocks permitted or denied at the edge before proxying.
                </p>
              </div>
              <button
                onClick={() => setIsIpRuleModalOpen(true)}
                className="btn btn-primary"
                style={{ display: 'flex', alignItems: 'center', gap: '6px' }}
              >
                <Plus size={16} />
                Add Access Rule
              </button>
            </div>

            <div style={{ overflowX: 'auto' }}>
              <table className="table" style={{ width: '100%', textAlign: 'left' }}>
                <thead>
                  <tr>
                    <th>CIDR Block</th>
                    <th>Action</th>
                    <th>Description</th>
                    <th>Created By</th>
                    <th>Status</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {ipRules.length === 0 ? (
                    <tr>
                      <td colSpan={6} style={{ textAlign: 'center', padding: '24px' }} className="text-secondary">
                        No dynamic IP access rules configured.
                      </td>
                    </tr>
                  ) : (
                    ipRules.map((rule) => (
                      <tr key={rule.ruleUuid}>
                        <td style={{ fontFamily: 'monospace', fontWeight: 'bold' }}>{rule.cidrBlock}</td>
                        <td>
                          <span
                            className={`badge ${rule.action === 'ALLOW' ? 'badge-success' : 'badge-danger'}`}
                          >
                            {rule.action}
                          </span>
                        </td>
                        <td style={{ fontSize: '13px' }}>{rule.description || '-'}</td>
                        <td style={{ fontSize: '13px' }}>{rule.createdBy || 'SYSTEM'}</td>
                        <td>
                          <span className="badge badge-success">ACTIVE</span>
                        </td>
                        <td>
                          <button
                            onClick={() => handleDeleteIpRule(rule.ruleUuid)}
                            className="btn-icon text-danger"
                            title="Delete Rule"
                          >
                            <Trash2 size={16} />
                          </button>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* TAB 5: SECURITY POLICIES */}
      {activeTab === 'policies' && (
        <div className="card" style={{ padding: '24px' }}>
          <h3 style={{ fontSize: '18px', fontWeight: 'bold', marginBottom: '16px' }}>Zero-Trust Policy Specifications</h3>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: '16px' }}>
            <div style={{ padding: '16px', backgroundColor: 'var(--bg-secondary)', borderRadius: '8px', border: '1px solid var(--border-color)' }}>
              <div style={{ fontWeight: '600', marginBottom: '6px' }}>Authentication & Token Rotation</div>
              <ul style={{ fontSize: '13px', color: 'var(--text-secondary)', paddingLeft: '20px', lineHeight: '1.6' }}>
                <li>JWT Access Token Validity: 15 minutes</li>
                <li>Refresh Token Duration: 7 days</li>
                <li>Cryptographic Storage: SHA-256 Hashes Only</li>
                <li>Replay Protection: Immediate token family invalidation</li>
              </ul>
            </div>

            <div style={{ padding: '16px', backgroundColor: 'var(--bg-secondary)', borderRadius: '8px', border: '1px solid var(--border-color)' }}>
              <div style={{ fontWeight: '600', marginBottom: '6px' }}>DDoS Defense & Rate Bounds</div>
              <ul style={{ fontSize: '13px', color: 'var(--text-secondary)', paddingLeft: '20px', lineHeight: '1.6' }}>
                <li>Per-IP Burst Limit: 150 requests</li>
                <li>Per-IP Refill Rate: 100 req/sec</li>
                <li>Violation Threshold: 10 consecutive bursts</li>
                <li>Automated Temporary Ban: 15 minutes lockout</li>
              </ul>
            </div>

            <div style={{ padding: '16px', backgroundColor: 'var(--bg-secondary)', borderRadius: '8px', border: '1px solid var(--border-color)' }}>
              <div style={{ fontWeight: '600', marginBottom: '6px' }}>SSRF & Boundary Protection</div>
              <ul style={{ fontSize: '13px', color: 'var(--text-secondary)', paddingLeft: '20px', lineHeight: '1.6' }}>
                <li>Loopback Defense: Block 127.0.0.0/8, ::1</li>
                <li>Metadata Endpoints: Block 169.254.169.254, AWS/GCP</li>
                <li>Private Subnets: Block RFC 1918 by default</li>
                <li>Customer VPC Allowlist: Explicit CIDR matching</li>
              </ul>
            </div>
          </div>
        </div>
      )}

      {/* TAB 6: MITIGATIONS & ACTIONS */}
      {activeTab === 'mitigations' && (
        <div className="card" style={{ padding: '24px' }}>
          <h3 style={{ fontSize: '18px', fontWeight: 'bold', marginBottom: '12px' }}>Operational Security Mitigations</h3>
          <p className="text-secondary" style={{ fontSize: '14px', marginBottom: '20px' }}>
            Execute emergency response actions directly against malicious source IPs, compromised sessions, or hijacked credentials.
          </p>
          <button
            onClick={() => setIsMitigateModalOpen(true)}
            className="btn btn-danger"
            style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}
          >
            <Ban size={18} />
            Execute Security Action
          </button>
        </div>
      )}

      {/* MODAL: Register Threat Indicator */}
      <Modal
        isOpen={isThreatModalOpen}
        onClose={() => setIsThreatModalOpen(false)}
        title="Register Threat Indicator"
      >
        <form onSubmit={handleRegisterThreat} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div>
            <label className="label">Indicator Type</label>
            <select
              className="input"
              value={threatForm.indicatorType}
              onChange={(e) => setThreatForm({ ...threatForm, indicatorType: e.target.value })}
            >
              <option value="MALICIOUS_IP">Malicious IP</option>
              <option value="BOTNET_C2">Botnet Command & Control</option>
              <option value="PROXY_TOR">Anonymizing Proxy / Tor Exit</option>
              <option value="CREDENTIAL_STUFFER">Credential Stuffing Source</option>
              <option value="DDOS_SOURCE">DDoS Attack Source</option>
              <option value="VULNERABILITY_SCANNER">Vulnerability Scanner</option>
            </select>
          </div>

          <div>
            <label className="label">IP / Host Value</label>
            <input
              type="text"
              className="input"
              placeholder="e.g. 198.51.100.25"
              required
              value={threatForm.indicatorValue}
              onChange={(e) => setThreatForm({ ...threatForm, indicatorValue: e.target.value })}
            />
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
            <div>
              <label className="label">Severity</label>
              <select
                className="input"
                value={threatForm.severity}
                onChange={(e) => setThreatForm({ ...threatForm, severity: e.target.value })}
              >
                <option value="CRITICAL">Critical</option>
                <option value="HIGH">High</option>
                <option value="MEDIUM">Medium</option>
                <option value="LOW">Low</option>
              </select>
            </div>
            <div>
              <label className="label">Reputation Score (0-100)</label>
              <input
                type="number"
                min="0"
                max="100"
                className="input"
                value={threatForm.reputationScore}
                onChange={(e) => setThreatForm({ ...threatForm, reputationScore: parseInt(e.target.value) || 0 })}
              />
            </div>
          </div>

          <div>
            <label className="label">Description / Attack Signature</label>
            <input
              type="text"
              className="input"
              placeholder="e.g. Observed performing brute force attempts"
              value={threatForm.description}
              onChange={(e) => setThreatForm({ ...threatForm, description: e.target.value })}
            />
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '12px', marginTop: '12px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsThreatModalOpen(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary">
              Register Threat
            </button>
          </div>
        </form>
      </Modal>

      {/* MODAL: Add IP Rule */}
      <Modal
        isOpen={isIpRuleModalOpen}
        onClose={() => setIsIpRuleModalOpen(false)}
        title="Create IP Access Rule"
      >
        <form onSubmit={handleCreateIpRule} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div>
            <label className="label">CIDR Block (IPv4)</label>
            <input
              type="text"
              className="input"
              placeholder="e.g. 203.0.113.0/24 or 192.168.1.5"
              required
              value={ipRuleForm.cidrBlock}
              onChange={(e) => setIpRuleForm({ ...ipRuleForm, cidrBlock: e.target.value })}
            />
          </div>

          <div>
            <label className="label">Action</label>
            <select
              className="input"
              value={ipRuleForm.action}
              onChange={(e) => setIpRuleForm({ ...ipRuleForm, action: e.target.value })}
            >
              <option value="DENY">DENY (Block Traffic)</option>
              <option value="ALLOW">ALLOW (Bypass DDoS Limiter)</option>
            </select>
          </div>

          <div>
            <label className="label">Description</label>
            <input
              type="text"
              className="input"
              placeholder="e.g. Corporate VPN or Malicious scanner"
              value={ipRuleForm.description}
              onChange={(e) => setIpRuleForm({ ...ipRuleForm, description: e.target.value })}
            />
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '12px', marginTop: '12px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsIpRuleModalOpen(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary">
              Add Rule
            </button>
          </div>
        </form>
      </Modal>

      {/* MODAL: Execute Mitigation */}
      <Modal
        isOpen={isMitigateModalOpen}
        onClose={() => setIsMitigateModalOpen(false)}
        title="Execute Security Mitigation"
      >
        <form onSubmit={handleExecuteMitigation} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div>
            <label className="label">Action Type</label>
            <select
              className="input"
              value={mitigateForm.actionType}
              onChange={(e) => setMitigateForm({ ...mitigateForm, actionType: e.target.value })}
            >
              <option value="TEMPORARY_IP_BLOCK">Temporary IP Ban</option>
              <option value="REVOKE_SESSION">Revoke Specific Session</option>
              <option value="TRIGGER_SECURITY_INCIDENT">Trigger Security Incident</option>
            </select>
          </div>

          {mitigateForm.actionType === 'TEMPORARY_IP_BLOCK' && (
            <>
              <div>
                <label className="label">Target IP Address</label>
                <input
                  type="text"
                  className="input"
                  placeholder="e.g. 198.51.100.99"
                  required
                  value={mitigateForm.targetIp}
                  onChange={(e) => setMitigateForm({ ...mitigateForm, targetIp: e.target.value })}
                />
              </div>
              <div>
                <label className="label">Ban Duration (Minutes)</label>
                <input
                  type="number"
                  className="input"
                  min="1"
                  max="1440"
                  value={mitigateForm.durationMinutes}
                  onChange={(e) => setMitigateForm({ ...mitigateForm, durationMinutes: parseInt(e.target.value) || 15 })}
                />
              </div>
            </>
          )}

          {mitigateForm.actionType === 'REVOKE_SESSION' && (
            <div>
              <label className="label">Target Session UUID</label>
              <input
                type="text"
                className="input"
                placeholder="sess_..."
                required
                value={mitigateForm.targetSessionUuid}
                onChange={(e) => setMitigateForm({ ...mitigateForm, targetSessionUuid: e.target.value })}
              />
            </div>
          )}

          <div>
            <label className="label">Reason / Incident Context</label>
            <input
              type="text"
              className="input"
              required
              value={mitigateForm.reason}
              onChange={(e) => setMitigateForm({ ...mitigateForm, reason: e.target.value })}
            />
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '12px', marginTop: '12px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsMitigateModalOpen(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-danger">
              Execute Action
            </button>
          </div>
        </form>
      </Modal>

      {/* MODAL: MFA Enrollment & QR Code */}
      <Modal
        isOpen={isMfaModalOpen}
        onClose={() => setIsMfaModalOpen(false)}
        title="Multi-Factor Authentication Setup"
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <p style={{ fontSize: '13px' }} className="text-secondary">
            Scan this standard TOTP configuration URI in your authenticator application (Google Authenticator, Microsoft Authenticator, Authy):
          </p>

          <div style={{ padding: '12px', backgroundColor: 'var(--bg-secondary)', borderRadius: '6px', wordBreak: 'break-all', fontFamily: 'monospace', fontSize: '12px' }}>
            {mfaEnrollment?.qrCodeUri}
          </div>

          <div>
            <label className="label">Base32 Secret Key</label>
            <div style={{ padding: '8px 12px', backgroundColor: 'var(--bg-secondary)', borderRadius: '6px', fontFamily: 'monospace', fontWeight: 'bold' }}>
              {mfaEnrollment?.secretKeyBase32}
            </div>
          </div>

          <div>
            <label className="label">Emergency Recovery Backup Codes</label>
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '6px' }}>
              {mfaEnrollment?.recoveryBackupCodes?.map((code, idx) => (
                <div key={idx} style={{ padding: '4px 8px', backgroundColor: 'var(--bg-secondary)', borderRadius: '4px', fontFamily: 'monospace', fontSize: '12px' }}>
                  {code}
                </div>
              ))}
            </div>
          </div>

          <form onSubmit={handleVerifyMfa} style={{ marginTop: '8px' }}>
            <label className="label">Enter 6-Digit Verification Code</label>
            <input
              type="text"
              className="input"
              placeholder="e.g. 123456"
              maxLength={6}
              required
              value={mfaCode}
              onChange={(e) => setMfaCode(e.target.value)}
            />
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '12px', marginTop: '16px' }}>
              <button type="button" className="btn btn-secondary" onClick={() => setIsMfaModalOpen(false)}>
                Cancel
              </button>
              <button type="submit" className="btn btn-primary">
                Verify and Activate MFA
              </button>
            </div>
          </form>
        </div>
      </Modal>
    </div>
  );
};

export default SecurityOperations;
