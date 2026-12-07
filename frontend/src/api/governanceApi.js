import apiClient from './client';

export const governanceApi = {
  // Overview
  getOverview: () => apiClient.get('/admin/governance/overview'),

  // Audit Logs & Export
  getAuditLogs: (params) => apiClient.get('/admin/governance/audit-logs', { params }),
  exportAuditLogs: (format = 'csv') =>
    apiClient.get('/admin/governance/audit-logs/export', {
      params: { format },
      responseType: 'text',
    }),

  // Security Events
  getSecurityEvents: (params) => apiClient.get('/admin/governance/security-events', { params }),
  resolveSecurityEvent: (id) => apiClient.put(`/admin/governance/security-events/${id}/resolve`),

  // Security Incidents
  getIncidents: (params) => apiClient.get('/admin/governance/incidents', { params }),
  getIncidentById: (id) => apiClient.get(`/admin/governance/incidents/${id}`),
  createIncident: (data) => apiClient.post('/admin/governance/incidents', data),
  updateIncidentStatus: (id, status, actionsTaken, resolutionNotes) =>
    apiClient.put(`/admin/governance/incidents/${id}/status`, null, {
      params: { status, actionsTaken, resolutionNotes },
    }),
  assignInvestigator: (id, investigatorEmail) =>
    apiClient.put(`/admin/governance/incidents/${id}/assign`, null, {
      params: { investigatorEmail },
    }),

  // Access Reviews
  getAccessReviews: (params) => apiClient.get('/admin/governance/access-reviews', { params }),
  generateAccessReviews: () => apiClient.post('/admin/governance/access-reviews/generate'),
  decideAccessReview: (id, data) => apiClient.put(`/admin/governance/access-reviews/${id}/decide`, data),

  // Policies
  getPolicies: () => apiClient.get('/admin/governance/policies'),
  savePolicy: (data) => apiClient.post('/admin/governance/policies', data),

  // Compliance Controls & Evidence
  getComplianceControls: () => apiClient.get('/admin/governance/compliance/controls'),
  getComplianceEvidence: (params) => apiClient.get('/admin/governance/compliance/evidence', { params }),
  registerEvidence: (data) => apiClient.post('/admin/governance/compliance/evidence', data),

  // Administrative Approvals (Two-person rule)
  getApprovals: (params) => apiClient.get('/admin/governance/approvals', { params }),
  createApproval: (data) => apiClient.post('/admin/governance/approvals', data),
  decideApproval: (id, data) => apiClient.put(`/admin/governance/approvals/${id}/decide`, data),

  // Data Retention
  getRetentionPolicies: () => apiClient.get('/admin/governance/retention/policies'),
  setLegalHold: (category, hold) =>
    apiClient.put(`/admin/governance/retention/policies/${category}/legal-hold`, null, {
      params: { hold },
    }),
  executePruning: () => apiClient.post('/admin/governance/retention/prune'),
};

export default governanceApi;

