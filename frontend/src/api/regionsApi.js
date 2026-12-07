import apiClient from './client';

export const regionsApi = {
  // Tenant APIs
  getPermittedRegions: (tenantId) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/regions` : '/regions'),

  getRegionalAnalytics: (tenantId, websiteId) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/regions/analytics` : '/regions/analytics', {
      params: websiteId ? { websiteId } : {},
    }),

  // Admin APIs
  adminListRegions: () => apiClient.get('/admin/regions'),
  adminCreateRegion: (payload) => apiClient.post('/admin/regions', payload),
  adminUpdateRegion: (id, payload) => apiClient.put(`/admin/regions/${id}`, payload),
  adminDeleteRegion: (id) => apiClient.delete(`/admin/regions/${id}`),
  adminToggleMaintenance: (id, maintenance) =>
    apiClient.post(`/admin/regions/${id}/maintenance`, null, { params: { maintenance } }),
  adminGetCapacity: (id) => apiClient.get(`/admin/regions/${id}/capacity`),
  adminGetHealth: (id) => apiClient.get(`/admin/regions/${id}/health`),

  // GTM Routing & Decisions
  adminGetGlobalRoutingConfig: (websiteId) =>
    apiClient.get('/admin/global-routing/config', { params: websiteId ? { websiteId } : {} }),
  adminSaveGlobalRoutingConfig: (payload) =>
    apiClient.put('/admin/global-routing/config', payload),
  adminTestRoutingDecision: (websiteId) =>
    apiClient.post('/admin/global-routing/decide', null, { params: websiteId ? { websiteId } : {} }),

  // Failover
  adminGetFailoverHistory: ({ page = 0, size = 20 } = {}) =>
    apiClient.get('/admin/failover/history', { params: { page, size } }),
  adminReverseFailover: (id) => apiClient.post(`/admin/failover/${id}/reverse`),
};

export default regionsApi;

