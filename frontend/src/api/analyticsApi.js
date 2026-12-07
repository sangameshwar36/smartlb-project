import apiClient from './client';

export const analyticsApi = {
  getOverview: (tenantId, websiteId) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/analytics/overview` : '/analytics/overview', {
      params: websiteId ? { websiteId } : {},
    }),

  getTraffic: (tenantId, { websiteId, start, end } = {}) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/analytics/traffic` : '/analytics/traffic', {
      params: { ...(websiteId ? { websiteId } : {}), ...(start ? { start } : {}), ...(end ? { end } : {}) },
    }),

  getPerformance: (tenantId, { websiteId, start, end } = {}) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/analytics/performance` : '/analytics/performance', {
      params: { ...(websiteId ? { websiteId } : {}), ...(start ? { start } : {}), ...(end ? { end } : {}) },
    }),

  getBackends: (tenantId, { websiteId, start, end } = {}) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/analytics/backends` : '/analytics/backends', {
      params: { ...(websiteId ? { websiteId } : {}), ...(start ? { start } : {}), ...(end ? { end } : {}) },
    }),

  getInfrastructure: (tenantId, websiteId) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/analytics/infrastructure` : '/analytics/infrastructure', {
      params: websiteId ? { websiteId } : {},
    }),

  getTimeline: (tenantId, { websiteId, hours = 24, limit = 50 } = {}) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/operations/timeline` : '/operations/timeline', {
      params: { ...(websiteId ? { websiteId } : {}), hours, limit },
    }),

  getAdminOverview: () => apiClient.get('/admin/analytics/overview'),
  getAdminTenants: () => apiClient.get('/admin/analytics/tenants'),
};

export default analyticsApi;

