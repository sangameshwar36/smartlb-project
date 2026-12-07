import apiClient from './client';

export const disasterRecoveryApi = {
  // Posture & Resiliency Overview
  getPosture: () => apiClient.get('/dr/posture'),

  // Disaster Scenarios & Runbooks
  getScenarios: () => apiClient.get('/dr/scenarios'),
  updateScenario: (id, data) => apiClient.put(`/dr/scenarios/${id}`, data),

  // DR Drill Simulations
  triggerDrill: (data) => apiClient.post('/dr/drills', data),
  getDrillHistory: () => apiClient.get('/dr/drills'),
  getDrills: () => apiClient.get('/dr/drills'),

  // Encrypted Backups
  getBackups: () => apiClient.get('/dr/backups'),
  createBackup: (data) => apiClient.post('/dr/backups', data),
  verifyBackup: (uuid) => apiClient.post(`/dr/backups/${uuid}/verify`),

  // Sandbox Test Restore Drills
  triggerRestoreDrill: (data) => apiClient.post('/dr/backups/restore-drill', data),
  getRestoreDrills: () => apiClient.get('/dr/restore-drills'),

  // Regional Failover & GTM Traffic Shifting
  executeFailover: (data) => apiClient.post('/dr/failover', data),
  getFailoverHistory: () => apiClient.get('/dr/failover/history'),
};

export default disasterRecoveryApi;
