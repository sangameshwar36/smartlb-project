import apiClient from './client';

export const alertsApi = {
  listAlerts: (tenantId, { status, severity, page = 0, size = 20 } = {}) =>
    apiClient.get(tenantId ? `/tenants/${tenantId}/alerts` : '/alerts', {
      params: {
        ...(status ? { status } : {}),
        ...(severity ? { severity } : {}),
        page,
        size,
      },
    }),

  acknowledgeAlert: (tenantId, alertId, acknowledgedBy) =>
    apiClient.post(
      tenantId ? `/tenants/${tenantId}/alerts/${alertId}/acknowledge` : `/alerts/${alertId}/acknowledge`,
      { acknowledgedBy }
    ),

  resolveAlert: (tenantId, alertId, resolutionNotes, resolvedBy) =>
    apiClient.post(
      tenantId ? `/tenants/${tenantId}/alerts/${alertId}/resolve` : `/alerts/${alertId}/resolve`,
      { resolutionNotes, resolvedBy }
    ),
};

export default alertsApi;

