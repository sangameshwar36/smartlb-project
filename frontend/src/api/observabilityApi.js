import apiClient from './client';

export const observabilityApi = {
  // Global Operational & System Overview
  getOverview: (tenantId) => apiClient.get('/observability/overview', { params: { tenantId } }),

  // Distributed Traces
  getTraces: (params) => apiClient.get('/observability/traces', { params }),
  getTraceById: (traceId) => apiClient.get(`/observability/traces/${traceId}`),

  // Structured Logs
  getLogs: (params) => apiClient.get('/observability/logs', { params }),

  // Reliability & SLOs
  getSlos: (tenantId, windowHours = 24) => apiClient.get('/observability/slos', { params: { tenantId, windowHours } }),

  // Correlated Incidents & Root Causes
  getIncidents: (tenantId) => apiClient.get('/observability/incidents', { params: { tenantId } }),

  // SRE Diagnostic Recommendations
  getDiagnostics: () => apiClient.get('/observability/diagnostics'),
  getStructuredDiagnostics: () => apiClient.get('/observability/structured-diagnostics'),

  // Production Service Catalog
  getServiceCatalog: () => apiClient.get('/observability/service-catalog'),

  // SRE Game Day Simulations
  getGameDayScenarios: () => apiClient.get('/observability/game-day/scenarios'),
  executeGameDayScenario: (scenarioId) => apiClient.post('/observability/game-day/execute', null, { params: { scenarioId } }),
};

export default observabilityApi;

