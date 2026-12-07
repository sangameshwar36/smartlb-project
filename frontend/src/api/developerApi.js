import apiClient from './client';

export const developerApi = {
  // API Keys
  getApiKeys: (tenantId, params) => apiClient.get(`/tenants/${tenantId}/api-keys`, { params }),
  createApiKey: (tenantId, data) => apiClient.post(`/tenants/${tenantId}/api-keys`, data),
  revokeApiKey: (tenantId, id) => apiClient.delete(`/tenants/${tenantId}/api-keys/${id}`),
  rotateApiKey: (tenantId, id) => apiClient.post(`/tenants/${tenantId}/api-keys/${id}/rotate`),

  // Webhooks
  getWebhooks: (tenantId, params) => apiClient.get(`/tenants/${tenantId}/webhooks`, { params }),
  createWebhook: (tenantId, data) => apiClient.post(`/tenants/${tenantId}/webhooks`, data),
  updateWebhook: (tenantId, id, data) => apiClient.put(`/tenants/${tenantId}/webhooks/${id}`, data),
  deleteWebhook: (tenantId, id) => apiClient.delete(`/tenants/${tenantId}/webhooks/${id}`),
  sendTestPing: (tenantId, id) => apiClient.post(`/tenants/${tenantId}/webhooks/${id}/test`),
  getDeliveries: (tenantId, params) => apiClient.get(`/tenants/${tenantId}/webhooks/deliveries`, { params }),
  retryDelivery: (tenantId, deliveryId) => apiClient.post(`/tenants/${tenantId}/webhooks/deliveries/${deliveryId}/retry`),

  // Developer Analytics & OpenAPI Documentation
  getAnalytics: (tenantId, days = 7) => apiClient.get(`/tenants/${tenantId}/developer/analytics`, { params: { days } }),
  getUsageLogs: (tenantId, params) => apiClient.get(`/tenants/${tenantId}/developer/usage-logs`, { params }),
  getOpenApiSpec: (tenantId) => apiClient.get(`/tenants/${tenantId}/developer/openapi.json`),

  // Declarative Infrastructure-as-Code (IaC)
  planIac: (tenantId, manifest) => apiClient.post(`/tenants/${tenantId}/iac/plan`, manifest),
  applyIac: (tenantId, manifest) => apiClient.post(`/tenants/${tenantId}/iac/apply`, manifest),
  exportIac: (tenantId) => apiClient.get(`/tenants/${tenantId}/iac/export`),
};

export default developerApi;

