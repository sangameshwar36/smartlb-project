import apiClient from './client';

export const capacityCostApi = {
  // Inventory
  getInventoryOverview: (tenantId) => apiClient.get('/capacity/inventory/overview', { params: { tenantId } }),
  listResources: (params) => apiClient.get('/capacity/inventory/resources', { params }),
  syncInventory: (tenantId) => apiClient.post('/capacity/inventory/sync', null, { params: { tenantId } }),

  // Capacity Planning & Simulation
  getCapacityForecast: (websiteId, horizon) => apiClient.get('/capacity/forecast', { params: { websiteId, horizon } }),
  runSimulation: (data) => apiClient.post('/capacity/simulate', data),

  // Cloud Cost & Allocation
  getCostEstimate: (params) => apiClient.get('/cost/estimate', { params }),
  getCostAllocation: (params) => apiClient.get('/cost/allocation', { params }),

  // Recommendations
  getRecommendations: (params) => apiClient.get('/cost/recommendations', { params }),
  scanRecommendations: (tenantId) => apiClient.post('/cost/recommendations/scan', null, { params: { tenantId } }),
  updateRecommendationStatus: (uuid, status) => apiClient.patch(`/cost/recommendations/${uuid}/status`, null, { params: { status } }),

  // Budgets
  getBudgets: (tenantId) => apiClient.get('/cost/budgets', { params: { tenantId } }),
  createBudget: (data) => apiClient.post('/cost/budgets', data),
};

export default capacityCostApi;

