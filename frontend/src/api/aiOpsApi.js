import client from './client';

export const aiOpsApi = {
  getIncidents: (tenantId) => client.get('/aiops/incidents', { params: { tenantId } }),
  diagnose: (tenantId) => client.post('/aiops/diagnose', null, { params: { tenantId } }),
  remediate: (tenantId, data) => client.post('/aiops/remediate', data, { params: { tenantId } }),
  getAutonomyPolicy: (tenantId) => client.get('/aiops/autonomy-policy', { params: { tenantId } }),
  updateAutonomyPolicy: (tenantId, policy) => client.put('/aiops/autonomy-policy', policy, { params: { tenantId } }),
  simulate: (tenantId, data) => client.post('/aiops/simulate', data, { params: { tenantId } }),
};

export default aiOpsApi;
