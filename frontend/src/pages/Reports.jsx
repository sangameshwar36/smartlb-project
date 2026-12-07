import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import reportsApi from '../api/reportsApi';
import {
  FileText,
  Download,
  Plus,
  RefreshCw,
  CheckCircle2,
  Clock,
  XCircle,
  FileSpreadsheet,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const Reports = () => {
  const { activeTenant } = useAuth();
  const [reports, setReports] = useState([]);
  const [websites, setWebsites] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Generate Report Modal
  const [isGenerateOpen, setIsGenerateOpen] = useState(false);
  const [formData, setFormData] = useState({
    title: '',
    reportType: 'DAILY_PERFORMANCE',
    format: 'CSV',
    websiteId: '',
    daysBack: 1,
  });

  const loadData = async () => {
    if (!activeTenant) return;
    setLoading(true);
    setError('');
    try {
      const [repRes, webRes] = await Promise.all([
        reportsApi.listReports(activeTenant.id, { page: 0, size: 50 }),
        apiClient.get(`/tenants/${activeTenant.id}/websites?size=100`),
      ]);
      setReports(repRes.data.content || []);
      setWebsites(webRes.data.content || []);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load report jobs.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [activeTenant?.id]);

  const handleGenerate = async (e) => {
    e.preventDefault();
    try {
      const now = new Date();
      const periodStart = new Date(now.getTime() - formData.daysBack * 24 * 3600 * 1000).toISOString();
      const periodEnd = now.toISOString();

      const payload = {
        title: formData.title || `${formData.reportType.replace('_', ' ')} Report`,
        reportType: formData.reportType,
        format: formData.format,
        websiteId: formData.websiteId ? Number(formData.websiteId) : null,
        periodStart,
        periodEnd,
      };

      await reportsApi.createReport(activeTenant.id, payload);
      setSuccess('Report generated successfully.');
      setIsGenerateOpen(false);
      setFormData({
        title: '',
        reportType: 'DAILY_PERFORMANCE',
        format: 'CSV',
        websiteId: '',
        daysBack: 1,
      });
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to generate report.');
    }
  };

  const handleDownload = async (report) => {
    try {
      const res = await reportsApi.downloadReport(activeTenant.id, report.id);
      const mimeType = report.format === 'PDF' ? 'application/pdf' : 'text/csv';
      const blob = new Blob([res.data], { type: mimeType });
      const url = window.URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.setAttribute('download', report.fileName || `report-${report.id}.${report.format.toLowerCase()}`);
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      setError('Failed to download report file.');
    }
  };

  if (!activeTenant) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: '36px' }}>
        <p style={{ color: 'var(--text-secondary)' }}>Select an active tenant to manage reports.</p>
      </div>
    );
  }

  return (
    <div className="animate-fade-in" style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      {/* Header */}
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>
            Operational & Compliance Audit Reports
          </h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Generate RFC-4180 CSV and native PDF performance, availability & SLA audit trails
          </p>
        </div>

        <div style={{ display: 'flex', gap: '10px' }}>
          <button onClick={() => setIsGenerateOpen(true)} className="btn btn-primary">
            <Plus size={16} />
            <span>Generate Report</span>
          </button>
          <button onClick={loadData} className="btn btn-secondary" title="Refresh">
            <RefreshCw size={16} className={loading ? 'animate-spin' : ''} />
          </button>
        </div>
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />
      <Alert type="success" message={success} onClose={() => setSuccess('')} />

      {/* Reports Table */}
      <div className="card" style={{ padding: '20px' }}>
        <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.875rem' }}>
          <thead>
            <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
              <th style={{ padding: '12px 10px' }}>Report Title</th>
              <th style={{ padding: '12px 10px' }}>Type</th>
              <th style={{ padding: '12px 10px' }}>Format</th>
              <th style={{ padding: '12px 10px' }}>Completeness</th>
              <th style={{ padding: '12px 10px' }}>Created At</th>
              <th style={{ padding: '12px 10px' }}>Status</th>
              <th style={{ padding: '12px 10px', textAlign: 'right' }}>Download</th>
            </tr>
          </thead>
          <tbody>
            {reports.map((r) => (
              <tr key={r.id} style={{ borderBottom: '1px solid rgba(255,255,255,0.04)' }}>
                <td style={{ padding: '12px 10px', fontWeight: 600, color: '#fff' }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    {r.format === 'PDF' ? <FileText size={16} color="var(--danger)" /> : <FileSpreadsheet size={16} color="var(--success)" />}
                    <span>{r.title}</span>
                  </div>
                </td>
                <td style={{ padding: '12px 10px', color: 'var(--text-secondary)' }}>{r.reportType}</td>
                <td style={{ padding: '12px 10px' }}>
                  <span style={{ padding: '2px 6px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 600, backgroundColor: 'var(--bg-secondary)', border: '1px solid var(--border-color)' }}>
                    {r.format}
                  </span>
                </td>
                <td style={{ padding: '12px 10px' }}>{r.dataCompletenessPct?.toFixed(0)}%</td>
                <td style={{ padding: '12px 10px', color: 'var(--text-muted)', fontSize: '0.8rem' }}>
                  {new Date(r.createdAt).toLocaleString()}
                </td>
                <td style={{ padding: '12px 10px' }}>
                  <span
                    style={{
                      padding: '4px 8px',
                      borderRadius: '4px',
                      fontSize: '0.75rem',
                      fontWeight: 600,
                      backgroundColor: r.status === 'COMPLETED' ? 'var(--success-bg)' : 'var(--warning-bg)',
                      color: r.status === 'COMPLETED' ? 'var(--success)' : 'var(--warning)',
                    }}
                  >
                    {r.status}
                  </span>
                </td>
                <td style={{ padding: '12px 10px', textAlign: 'right' }}>
                  <button
                    onClick={() => handleDownload(r)}
                    disabled={r.status !== 'COMPLETED'}
                    className="btn btn-secondary"
                    style={{ padding: '6px 12px', fontSize: '0.8rem', display: 'inline-flex', alignItems: 'center', gap: '6px' }}
                  >
                    <Download size={14} />
                    <span>Download</span>
                  </button>
                </td>
              </tr>
            ))}
            {reports.length === 0 && !loading && (
              <tr>
                <td colSpan="7" style={{ textAlign: 'center', padding: '36px', color: 'var(--text-muted)' }}>
                  No audit reports generated yet. Click "Generate Report" to create your first compliance export.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      {/* Generate Report Modal */}
      <Modal isOpen={isGenerateOpen} onClose={() => setIsGenerateOpen(false)} title="Generate Audit Report">
        <form onSubmit={handleGenerate} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
              Report Title
            </label>
            <input
              type="text"
              placeholder="e.g. Q4 Executive SLA Audit"
              value={formData.title}
              onChange={(e) => setFormData({ ...formData, title: e.target.value })}
              style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
            />
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Report Type *
              </label>
              <select
                value={formData.reportType}
                onChange={(e) => setFormData({ ...formData, reportType: e.target.value })}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              >
                <option value="DAILY_PERFORMANCE">Daily Performance</option>
                <option value="WEEKLY_SLA_AUDIT">Weekly SLA Audit</option>
                <option value="MONTHLY_EXECUTIVE_SUMMARY">Monthly Executive Summary</option>
                <option value="SLA_COMPLIANCE">SLA Compliance Audit</option>
                <option value="INCIDENT_POSTMORTEM">Incident Post-Mortem</option>
                <option value="CAPACITY_PLANNING">Capacity Planning</option>
              </select>
            </div>

            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Format *
              </label>
              <select
                value={formData.format}
                onChange={(e) => setFormData({ ...formData, format: e.target.value })}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              >
                <option value="CSV">CSV (RFC-4180)</option>
                <option value="PDF">PDF (Vector Document)</option>
              </select>
            </div>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Scope Website (Optional)
              </label>
              <select
                value={formData.websiteId}
                onChange={(e) => setFormData({ ...formData, websiteId: e.target.value })}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              >
                <option value="">Tenant-Wide Scope</option>
                {websites.map((w) => (
                  <option key={w.id} value={w.id}>
                    {w.name} ({w.domain})
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Historical Period *
              </label>
              <select
                value={formData.daysBack}
                onChange={(e) => setFormData({ ...formData, daysBack: Number(e.target.value) })}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              >
                <option value={1}>Last 24 Hours</option>
                <option value={7}>Last 7 Days</option>
                <option value={30}>Last 30 Days</option>
                <option value={90}>Last 90 Days</option>
              </select>
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '10px' }}>
            <button type="button" onClick={() => setIsGenerateOpen(false)} className="btn btn-secondary">
              Cancel
            </button>
            <button type="submit" className="btn btn-primary">
              Generate & Persist
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};

export default Reports;

