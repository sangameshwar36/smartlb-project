import apiClient from './client';

export const availabilityApi = {
  getSummary: (tenantId, { websiteId, serviceType = 'WEBSITE' } = {}) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/availability/summary` : '/availability/summary', {
      params: { ...(websiteId ? { websiteId } : {}), serviceType },
    }),

  getHistory: (tenantId, { websiteId, periodType = 'DAILY', start, end } = {}) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/availability/history` : '/availability/history', {
      params: {
        ...(websiteId ? { websiteId } : {}),
        periodType,
        ...(start ? { start } : {}),
        ...(end ? { end } : {}),
      },
    }),
};

export default availabilityApi;

