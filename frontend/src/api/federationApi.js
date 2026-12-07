import apiClient from './client';

export const federationApi = {
  getTopology: () => apiClient.get('/federation/topology'),
  evacuateCluster: (clusterId, data) => apiClient.post(`/federation/clusters/${clusterId}/evacuate`, data),
  rebalanceTraffic: (clusterId = 'global') => apiClient.post(`/federation/clusters/${clusterId}/rebalance`),
};

export default federationApi;
