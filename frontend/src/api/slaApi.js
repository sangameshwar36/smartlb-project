import apiClient from './client';

export const slaApi = {
  listSlas: (tenantId) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/sla` : '/sla'),

  createSla: (tenantId, payload) =>
    apiClient.post(tenantId ? `/tenants/${tenantId}/sla` : '/sla', payload),

  getSla: (tenantId, slaId) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/sla/${slaId}` : `/sla/${slaId}`),

  updateSla: (tenantId, slaId, payload) =>
    apiClient.put(tenantId ? `/tenants/${tenantId}/sla/${slaId}` : `/sla/${slaId}`, payload),

  deleteSla: (tenantId, slaId) =>
    apiClient.delete(tenantId ? `/tenants/${tenantId}/sla/${slaId}` : `/sla/${slaId}`),

  getCompliance: (tenantId, slaId, { start, end } = {}) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/sla/${slaId}/compliance` : `/sla/${slaId}/compliance`, {
      params: { ...(start ? { start } : {}), ...(end ? { end } : {}) },
    }),

  evaluateSla: (tenantId, slaId) =>
    apiClient.post(tenantId ? `/tenants/${tenantId}/sla/${slaId}/evaluate` : `/sla/${slaId}/evaluate`),
};

export default slaApi;

