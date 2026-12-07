import client from './client';

export const multiCloudApi = {
  getFleetSummary: (tenantId) => client.get(`/tenants/${tenantId}/edge-agents`),
  registerAgent: (tenantId, data) => client.post(`/tenants/${tenantId}/edge-agents/register`, data),
  revokeAgent: (tenantId, agentIdentifier) => client.post(`/tenants/${tenantId}/edge-agents/${agentIdentifier}/revoke`),
};

export default multiCloudApi;
