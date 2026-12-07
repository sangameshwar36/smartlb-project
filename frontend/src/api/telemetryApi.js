import apiClient from './client';

export const telemetryApi = {
  getRecentTraces: (tenantId, limit = 10) =>
    apiClient.get('/observability/traces', { params: { tenantId, limit } }),

  getTraceWaterfall: (tenantId, traceId) =>
    apiClient.get(`/tenants/${tenantId}/observability/traces/${traceId}/waterfall`),

  replayTrace: (tenantId, traceId, data = {}) =>
    apiClient.post(`/tenants/${tenantId}/observability/traces/${traceId}/replay`, data),

  getStreamUrl: (tenantId, level, search, traceId) => {
    const params = new URLSearchParams();
    if (level) params.append('level', level);
    if (search) params.append('service', search);
    if (traceId) params.append('traceId', traceId);
    params.append('replayLastN', '20');
    return `/api/v1/tenants/${tenantId}/observability/logs/stream?${params.toString()}`;
  },
};

export default telemetryApi;
