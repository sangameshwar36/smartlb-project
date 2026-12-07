import apiClient from './client';

export const reportsApi = {
  listReports: (tenantId, { page = 0, size = 10 } = {}) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/reports` : '/reports', {
      params: { page, size },
    }),

  createReport: (tenantId, payload) =>
    apiClient.post(tenantId ? `/tenants/${tenantId}/reports` : '/reports', payload),

  getReport: (tenantId, reportId) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/reports/${reportId}` : `/reports/${reportId}`),

  downloadReport: (tenantId, reportId) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/reports/${reportId}/download` : `/reports/${reportId}/download`, {
      responseType: 'blob',
    }),
};

export default reportsApi;

