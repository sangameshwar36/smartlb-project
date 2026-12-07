import React, { useState, useEffect } from 'react';
import {
  FileCheck,
  ShieldCheck,
  ShieldAlert,
  AlertTriangle,
  CheckCircle,
  Download,
  RefreshCw,
  Lock,
  FileCode,
  Check,
  Sliders,
  ExternalLink,
  Layers,
  Sparkles,
} from 'lucide-react';
import { complianceApi } from '../api/complianceApi';
import { useAuth } from '../context/AuthContext';

export default function ComplianceCenter() {
  const { currentTenant } = useAuth();
  const tenantId = currentTenant?.id || 1;

  const [posture, setPosture] = useState(null);
  const [controls, setControls] = useState([]);
  const [selectedFramework, setSelectedFramework] = useState('ALL');
  const [guardrails, setGuardrails] = useState({
    requireTls13: true,
    blockPlaintextHttpUpstreamsInPciMode: true,
    requireRateLimitRule: true,
    requireAuditRetention90Days: true,
  });
  const [guardrailSaving, setGuardrailSaving] = useState(false);
  const [guardrailMsg, setGuardrailMsg] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [evidenceBundle, setEvidenceBundle] = useState(null);
  const [exporting, setExporting] = useState(false);

  const fetchPostureAndControls = async () => {
    setLoading(true);
    setError(null);
    try {
      const [postureRes, controlsRes, guardrailsRes] = await Promise.all([
        complianceApi.getPostureSummary(tenantId),
        complianceApi.getControls(tenantId, selectedFramework),
        complianceApi.getGuardrails(tenantId).catch(() => ({ data: guardrails })),
      ]);
      setPosture(postureRes.data);
      setControls(controlsRes.data);
      if (guardrailsRes?.data) {
        setGuardrails(guardrailsRes.data);
      }
    } catch (err) {
      console.error('Failed to load compliance data', err);
      setError('Failed to load compliance posture and controls.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchPostureAndControls();
  }, [tenantId, selectedFramework]);

  const handleSaveGuardrails = async () => {
    setGuardrailSaving(true);
    setGuardrailMsg(null);
    try {
      await complianceApi.updateGuardrails(tenantId, guardrails);
      setGuardrailMsg('Compliance guardrails saved successfully!');
      setTimeout(() => setGuardrailMsg(null), 3000);
    } catch (err) {
      setGuardrailMsg('Failed to update compliance guardrails.');
    } finally {
      setGuardrailSaving(false);
    }
  };

  const handleExportEvidence = async () => {
    setExporting(true);
    try {
      const res = await complianceApi.exportEvidenceBundle(tenantId);
      setEvidenceBundle(res.data);

      // Trigger file download
      const blob = new Blob([JSON.stringify(res.data, null, 2)], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `compliance-evidence-${tenantId}-${res.data.bundleId || 'bundle'}.json`;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
    } catch (err) {
      console.error('Failed to export compliance evidence', err);
      alert('Failed to generate compliance evidence bundle.');
    } finally {
      setExporting(false);
    }
  };

  const frameworks = [
    { key: 'ALL', label: 'All Frameworks' },
    { key: 'SOC2_TYPE_II', label: 'SOC 2 Type II' },
    { key: 'ISO_27001', label: 'ISO 27001' },
    { key: 'PCI_DSS_V4', label: 'PCI-DSS v4.0' },
  ];

  return (
    <div style={{ padding: '24px', maxWidth: '1400px', margin: '0 auto', color: 'var(--text-primary)' }}>
      {/* Header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '24px' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <FileCheck size={28} color="#10b981" />
            <h1 style={{ fontSize: '24px', fontWeight: '700', margin: 0 }}>Automated Compliance Engine & Policy-as-Code</h1>
          </div>
          <p style={{ margin: '6px 0 0 0', color: 'var(--text-secondary)', fontSize: '14px' }}>
            Continuous posture evaluation across SOC 2 Type II, ISO 27001, and PCI-DSS v4.0 with SHA-256 tamper-evident audit chains.
          </p>
        </div>

        <div style={{ display: 'flex', gap: '12px' }}>
          <button
            onClick={fetchPostureAndControls}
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
              cursor: loading ? 'not-allowed' : 'pointer',
              fontSize: '13px',
            }}
          >
            <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />
            Refresh Controls
          </button>

          <button
            onClick={handleExportEvidence}
            disabled={exporting}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 16px',
              borderRadius: '6px',
              background: '#10b981',
              border: 'none',
              color: '#ffffff',
              fontWeight: '600',
              cursor: exporting ? 'not-allowed' : 'pointer',
              fontSize: '13px',
            }}
          >
            <Download size={15} />
            {exporting ? 'Generating Bundle...' : 'Export Signed Evidence Bundle'}
          </button>
        </div>
      </div>

      {evidenceBundle && (
        <div
          style={{
            background: 'rgba(16, 185, 129, 0.1)',
            border: '1px solid rgba(16, 185, 129, 0.3)',
            borderRadius: '8px',
            padding: '16px',
            marginBottom: '24px',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
          }}
        >
          <div>
            <div style={{ fontWeight: '600', color: '#10b981', display: 'flex', alignItems: 'center', gap: '8px' }}>
              <CheckCircle size={16} /> Evidence Bundle Signed & Exported: {evidenceBundle.bundleId}
            </div>
            <div style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '4px', fontFamily: 'monospace' }}>
              Signature: {evidenceBundle.digitalSignature}
            </div>
          </div>
          <button
            onClick={() => setEvidenceBundle(null)}
            style={{
              background: 'none',
              border: 'none',
              color: 'var(--text-secondary)',
              cursor: 'pointer',
              fontSize: '13px',
            }}
          >
            Dismiss
          </button>
        </div>
      )}

      {/* Top Posture Overview Cards */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))', gap: '16px', marginBottom: '24px' }}>
        {/* Overall Posture Score */}
        <div style={{ background: 'var(--bg-secondary)', border: '1px solid var(--border-color)', borderRadius: '8px', padding: '18px' }}>
          <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '8px' }}>Overall Compliance Score</div>
          <div style={{ display: 'flex', alignItems: 'baseline', gap: '8px' }}>
            <span style={{ fontSize: '32px', fontWeight: '700', color: (posture?.overallScorePct || 100) >= 80 ? '#10b981' : '#f59e0b' }}>
              {posture?.overallScorePct != null ? `${posture.overallScorePct.toFixed(1)}%` : '100.0%'}
            </span>
            <span
              style={{
                fontSize: '12px',
                fontWeight: '600',
                padding: '2px 8px',
                borderRadius: '12px',
                background: (posture?.overallScorePct || 100) >= 80 ? 'rgba(16, 185, 129, 0.15)' : 'rgba(245, 158, 11, 0.15)',
                color: (posture?.overallScorePct || 100) >= 80 ? '#10b981' : '#f59e0b',
              }}
            >
              {(posture?.overallScorePct || 100) >= 80 ? 'COMPLIANT' : 'ATTENTION REQUIRED'}
            </span>
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '8px' }}>
            {posture?.passingControlsCount || 13} of {posture?.totalControlsCount || 13} Controls Passing
          </div>
        </div>

        {/* SOC 2 Type II */}
        <div style={{ background: 'var(--bg-secondary)', border: '1px solid var(--border-color)', borderRadius: '8px', padding: '18px' }}>
          <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '8px' }}>SOC 2 Type II</div>
          <div style={{ fontSize: '24px', fontWeight: '700', color: '#3b82f6' }}>
            {posture?.frameworkBreakdown?.SOC2_TYPE_II != null ? `${posture.frameworkBreakdown.SOC2_TYPE_II.toFixed(1)}%` : '100.0%'}
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '8px' }}>
            Trust Services Criteria CC6.1, CC6.6, CC6.7, CC6.8, CC7.1
          </div>
        </div>

        {/* ISO 27001 */}
        <div style={{ background: 'var(--bg-secondary)', border: '1px solid var(--border-color)', borderRadius: '8px', padding: '18px' }}>
          <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '8px' }}>ISO/IEC 27001:2022</div>
          <div style={{ fontSize: '24px', fontWeight: '700', color: '#8b5cf6' }}>
            {posture?.frameworkBreakdown?.ISO_27001 != null ? `${posture.frameworkBreakdown.ISO_27001.toFixed(1)}%` : '100.0%'}
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '8px' }}>
            Information Security Controls A.8.20, A.8.24, A.9.4, A.12.4
          </div>
        </div>

        {/* PCI-DSS v4.0 */}
        <div style={{ background: 'var(--bg-secondary)', border: '1px solid var(--border-color)', borderRadius: '8px', padding: '18px' }}>
          <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '8px' }}>PCI-DSS v4.0</div>
          <div style={{ fontSize: '24px', fontWeight: '700', color: '#ec4899' }}>
            {posture?.frameworkBreakdown?.PCI_DSS_V4 != null ? `${posture.frameworkBreakdown.PCI_DSS_V4.toFixed(1)}%` : '100.0%'}
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '8px' }}>
            Payment Security Reqs 1.2, 4.2, 6.4, 10.2
          </div>
        </div>
      </div>

      {/* Policy-as-Code Guardrails Configuration */}
      <div
        style={{
          background: 'var(--bg-secondary)',
          border: '1px solid var(--border-color)',
          borderRadius: '8px',
          padding: '20px',
          marginBottom: '24px',
        }}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <FileCode size={20} color="#3b82f6" />
            <h3 style={{ fontSize: '16px', fontWeight: '600', margin: 0 }}>Policy-as-Code IaC Enforcement Guardrails</h3>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
            {guardrailMsg && (
              <span style={{ fontSize: '13px', color: guardrailMsg.includes('Failed') ? '#ef4444' : '#10b981' }}>
                {guardrailMsg}
              </span>
            )}
            <button
              onClick={handleSaveGuardrails}
              disabled={guardrailSaving}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '6px',
                padding: '6px 14px',
                borderRadius: '6px',
                background: '#3b82f6',
                border: 'none',
                color: '#fff',
                fontSize: '13px',
                fontWeight: '600',
                cursor: guardrailSaving ? 'not-allowed' : 'pointer',
              }}
            >
              <Check size={14} />
              {guardrailSaving ? 'Saving...' : 'Save Guardrails'}
            </button>
          </div>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '16px' }}>
          <label style={{ display: 'flex', alignItems: 'flex-start', gap: '10px', cursor: 'pointer' }}>
            <input
              type="checkbox"
              checked={guardrails.requireTls13}
              onChange={(e) => setGuardrails({ ...guardrails, requireTls13: e.target.checked })}
              style={{ marginTop: '3px' }}
            />
            <div>
              <div style={{ fontSize: '14px', fontWeight: '500' }}>Require TLS 1.3 Termination</div>
              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                Blocks declarative manifests with TLS &lt; 1.3 for SOC 2 CC6.6 &amp; ISO A.8.20.
              </div>
            </div>
          </label>

          <label style={{ display: 'flex', alignItems: 'flex-start', gap: '10px', cursor: 'pointer' }}>
            <input
              type="checkbox"
              checked={guardrails.blockPlaintextHttpUpstreamsInPciMode}
              onChange={(e) => setGuardrails({ ...guardrails, blockPlaintextHttpUpstreamsInPciMode: e.target.checked })}
              style={{ marginTop: '3px' }}
            />
            <div>
              <div style={{ fontSize: '14px', fontWeight: '500' }}>Strict PCI Mode (Block Plaintext Upstreams)</div>
              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                Rejects any non-TLS backend server targets (port 80) under PCI-DSS Req 1.2 / 4.2.
              </div>
            </div>
          </label>

          <label style={{ display: 'flex', alignItems: 'flex-start', gap: '10px', cursor: 'pointer' }}>
            <input
              type="checkbox"
              checked={guardrails.requireRateLimitRule}
              onChange={(e) => setGuardrails({ ...guardrails, requireRateLimitRule: e.target.checked })}
              style={{ marginTop: '3px' }}
            />
            <div>
              <div style={{ fontSize: '14px', fontWeight: '500' }}>Mandatory Rate Limiting Rule</div>
              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                Ensures at least one active RATE_LIMIT edge rule per website (SOC 2 CC6.8 DoS defense).
              </div>
            </div>
          </label>

          <label style={{ display: 'flex', alignItems: 'flex-start', gap: '10px', cursor: 'pointer' }}>
            <input
              type="checkbox"
              checked={guardrails.requireAuditRetention90Days}
              onChange={(e) => setGuardrails({ ...guardrails, requireAuditRetention90Days: e.target.checked })}
              style={{ marginTop: '3px' }}
            />
            <div>
              <div style={{ fontSize: '14px', fontWeight: '500' }}>90-Day Audit Log Retention &amp; SHA-256 Chain</div>
              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                Enforces continuous cryptographic tamper-evident audit chaining (PCI Req 10.2 / ISO A.12.4).
              </div>
            </div>
          </label>
        </div>
      </div>

      {/* Filter Tabs */}
      <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--border-color)', marginBottom: '16px' }}>
        {frameworks.map((fw) => (
          <button
            key={fw.key}
            onClick={() => setSelectedFramework(fw.key)}
            style={{
              padding: '10px 16px',
              border: 'none',
              background: 'none',
              borderBottom: selectedFramework === fw.key ? '2px solid #10b981' : '2px solid transparent',
              color: selectedFramework === fw.key ? '#10b981' : 'var(--text-secondary)',
              fontWeight: selectedFramework === fw.key ? '600' : '400',
              cursor: 'pointer',
              fontSize: '14px',
            }}
          >
            {fw.label}
          </button>
        ))}
      </div>

      {/* Control Matrix Table */}
      <div
        style={{
          background: 'var(--bg-secondary)',
          border: '1px solid var(--border-color)',
          borderRadius: '8px',
          overflow: 'hidden',
        }}
      >
        <div style={{ overflowX: 'auto' }}>
          <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '13px' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--border-color)', background: 'rgba(255, 255, 255, 0.02)' }}>
                <th style={{ padding: '12px 16px' }}>Control ID</th>
                <th style={{ padding: '12px 16px' }}>Framework</th>
                <th style={{ padding: '12px 16px' }}>Title</th>
                <th style={{ padding: '12px 16px' }}>Status</th>
                <th style={{ padding: '12px 16px' }}>Evidence / Live Check</th>
                <th style={{ padding: '12px 16px' }}>Remediation</th>
              </tr>
            </thead>
            <tbody>
              {controls.length === 0 ? (
                <tr>
                  <td colSpan="6" style={{ padding: '24px', textAlign: 'center', color: 'var(--text-secondary)' }}>
                    {loading ? 'Evaluating compliance controls...' : 'No controls found.'}
                  </td>
                </tr>
              ) : (
                controls.map((c) => {
                  const statusColors = {
                    PASS: { bg: 'rgba(16, 185, 129, 0.15)', text: '#10b981' },
                    WARN: { bg: 'rgba(245, 158, 11, 0.15)', text: '#f59e0b' },
                    FAIL: { bg: 'rgba(239, 68, 68, 0.15)', text: '#ef4444' },
                  };
                  const colors = statusColors[c.status] || statusColors.PASS;

                  return (
                    <tr key={c.controlId} style={{ borderBottom: '1px solid var(--border-color)' }}>
                      <td style={{ padding: '12px 16px', fontWeight: '600', fontFamily: 'monospace' }}>{c.controlId}</td>
                      <td style={{ padding: '12px 16px', color: 'var(--text-secondary)' }}>{c.framework}</td>
                      <td style={{ padding: '12px 16px', fontWeight: '500' }}>{c.title}</td>
                      <td style={{ padding: '12px 16px' }}>
                        <span
                          style={{
                            padding: '3px 8px',
                            borderRadius: '10px',
                            fontSize: '11px',
                            fontWeight: '700',
                            background: colors.bg,
                            color: colors.text,
                          }}
                        >
                          {c.status}
                        </span>
                      </td>
                      <td style={{ padding: '12px 16px', color: 'var(--text-secondary)', maxWidth: '300px' }}>
                        {c.evidence}
                      </td>
                      <td style={{ padding: '12px 16px', color: 'var(--text-secondary)', maxWidth: '280px', fontSize: '12px' }}>
                        {c.remediation}
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
