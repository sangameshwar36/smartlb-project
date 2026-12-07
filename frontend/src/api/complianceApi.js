import client from './client';

export const complianceApi = {
  getPostureSummary: (tenantId) => client.get(`/tenants/${tenantId}/compliance/posture`),
  getControls: (tenantId, framework) => {
    const params = framework && framework !== 'ALL' ? { framework } : {};
    return client.get(`/tenants/${tenantId}/compliance/controls`, { params });
  },
  exportEvidenceBundle: (tenantId) => client.get(`/tenants/${tenantId}/compliance/evidence-bundle`),
  evaluatePolicy: (tenantId, data) => client.post(`/tenants/${tenantId}/compliance/policy-evaluate`, data),
  getGuardrails: (tenantId) => client.get(`/tenants/${tenantId}/compliance/guardrails`),
  updateGuardrails: (tenantId, guardrails) => client.put(`/tenants/${tenantId}/compliance/guardrails`, guardrails),
};

export default complianceApi;
