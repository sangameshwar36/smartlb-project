import apiClient from './client';

export const billingApi = {
  // Public Plan Catalog
  getActivePlans: () => apiClient.get('/plans'),
  getPlanById: (id) => apiClient.get(`/plans/${id}`),

  // Tenant Subscription
  getTenantSubscription: (tenantId) => apiClient.get(`/tenants/${tenantId}/subscription`),
  selectPlan: (tenantId, planKey) => apiClient.post(`/tenants/${tenantId}/subscription/select`, { planKey }),
  cancelSubscription: (tenantId, reason) => apiClient.post(`/tenants/${tenantId}/subscription/cancel`, null, { params: { reason } }),

  // Tenant Billing & Usage
  getCurrentUsage: (tenantId) => apiClient.get(`/tenants/${tenantId}/billing/usage`),
  getQuotaStatus: (tenantId) => apiClient.get(`/tenants/${tenantId}/billing/quotas`),
  getInvoices: (tenantId, params) => apiClient.get(`/tenants/${tenantId}/billing/invoices`, { params }),
  getInvoiceById: (tenantId, invoiceId) => apiClient.get(`/tenants/${tenantId}/billing/invoices/${invoiceId}`),
  downloadInvoice: (tenantId, invoiceId) => apiClient.get(`/tenants/${tenantId}/billing/invoices/${invoiceId}/download`, { responseType: 'blob' }),
  generateInvoice: (tenantId) => apiClient.post(`/tenants/${tenantId}/billing/generate-invoice`),

  // Payments
  createPaymentOrder: (tenantId, invoiceId) => apiClient.post(`/tenants/${tenantId}/billing/pay`, { invoiceId }),
  verifyPayment: (tenantId, data) => apiClient.post(`/tenants/${tenantId}/billing/verify`, data),

  // Admin Endpoints
  adminGetAllPlans: () => apiClient.get('/admin/plans'),
  adminCreatePlan: (data) => apiClient.post('/admin/plans', data),
  adminUpdatePlan: (id, data) => apiClient.put(`/admin/plans/${id}`, data),
  adminGetAllSubscriptions: (params) => apiClient.get('/admin/subscriptions', { params }),
  adminSuspendSubscription: (id, reason) => apiClient.post(`/admin/subscriptions/${id}/suspend`, null, { params: { reason } }),
  adminReactivateSubscription: (id) => apiClient.post(`/admin/subscriptions/${id}/reactivate`),
  adminGetBillingOverview: () => apiClient.get('/admin/billing/overview'),
};

export default billingApi;

