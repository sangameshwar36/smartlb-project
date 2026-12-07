import apiClient from './client';

export const securityApi = {
  // Security Posture & SOC Overview
  getSecurityOverview: () => apiClient.get('/security/overview'),

  // Threat Intelligence Feed
  getThreats: () => apiClient.get('/security/threats'),
  createThreat: (data) => apiClient.post('/security/threats', data),
  deleteThreat: (uuid) => apiClient.delete(`/security/threats/${uuid}`),

  // Layered DDoS & IP Access Rules
  getIpRules: (params) => apiClient.get('/security/rules/ip', { params }),
  createIpRule: (data) => apiClient.post('/security/rules/ip', data),
  deleteIpRule: (uuid) => apiClient.delete(`/security/rules/ip/${uuid}`),

  // Automated & Operator Mitigations
  executeMitigation: (data) => apiClient.post('/security/mitigate', data),

  // WAF Statistics
  getWafStats: () => apiClient.get('/security/waf/stats'),

  // TOTP Multi-Factor Authentication
  enrollMfa: () => apiClient.post('/auth/mfa/enroll'),
  verifyMfa: (data) => apiClient.post('/auth/mfa/verify', data),
  disableMfa: () => apiClient.post('/auth/mfa/disable'),

  // Session Security & Remote Device Invalidation
  getMySessions: () => apiClient.get('/auth/sessions/me'),
  revokeSession: (sessionUuid) => apiClient.delete(`/auth/sessions/${sessionUuid}`),
  revokeAllSessions: () => apiClient.delete('/auth/sessions/all'),
};

export default securityApi;

