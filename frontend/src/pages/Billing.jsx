import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import billingApi from '../api/billingApi';
import {
  CreditCard,
  CheckCircle2,
  XCircle,
  AlertTriangle,
  TrendingUp,
  Download,
  RefreshCw,
  Zap,
  ShieldCheck,
  Layers,
  DollarSign,
  Activity,
  Plus,
  Clock,
  ArrowUpRight,
  FileText,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const Billing = () => {
  const { activeTenant, user } = useAuth();
  const isAdmin = user?.role === 'ADMIN' || user?.roles?.includes('ROLE_ADMIN');

  const [activeTab, setActiveTab] = useState('subscription'); // subscription, catalog, usage, invoices, admin
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Tenant Data
  const [subscription, setSubscription] = useState(null);
  const [quotaStatus, setQuotaStatus] = useState(null);
  const [usage, setUsage] = useState(null);
  const [invoices, setInvoices] = useState([]);
  const [plans, setPlans] = useState([]);

  // Admin Data
  const [adminOverview, setAdminOverview] = useState(null);
  const [adminSubscriptions, setAdminSubscriptions] = useState([]);

  // Payment Modal State
  const [isPayOpen, setIsPayOpen] = useState(false);
  const [payingInvoice, setPayingInvoice] = useState(null);
  const [paymentOrder, setPaymentOrder] = useState(null);
  const [paymentProcessing, setPaymentProcessing] = useState(false);

  // Upgrade Modal State
  const [isUpgradeOpen, setIsUpgradeOpen] = useState(false);
  const [selectedPlanToUpgrade, setSelectedPlanToUpgrade] = useState(null);

  const loadData = async () => {
    if (!activeTenant && !isAdmin) {
      setLoading(false);
      return;
    }

    setLoading(true);
    setError('');
    try {
      // Load public active plans
      const plansRes = await billingApi.getActivePlans();
      setPlans(plansRes.data || []);

      if (activeTenant) {
        const [subRes, quotaRes, usageRes, invRes] = await Promise.all([
          billingApi.getTenantSubscription(activeTenant.id),
          billingApi.getQuotaStatus(activeTenant.id),
          billingApi.getCurrentUsage(activeTenant.id),
          billingApi.getInvoices(activeTenant.id, { page: 0, size: 20 }),
        ]);

        setSubscription(subRes.data);
        setQuotaStatus(quotaRes.data);
        setUsage(usageRes.data);
        setInvoices(invRes.data?.content || []);
      }

      if (isAdmin) {
        const [overviewRes, allSubsRes] = await Promise.all([
          billingApi.adminGetBillingOverview(),
          billingApi.adminGetAllSubscriptions({ page: 0, size: 20 }),
        ]);
        setAdminOverview(overviewRes.data);
        setAdminSubscriptions(allSubsRes.data?.content || []);
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load billing information.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [activeTenant?.id, isAdmin]);

  const handleSelectPlan = async (planKey) => {
    if (!activeTenant) return;
    try {
      await billingApi.selectPlan(activeTenant.id, planKey);
      setSuccess(`Subscription successfully updated to ${planKey.toUpperCase()}!`);
      setIsUpgradeOpen(false);
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to update subscription.');
    }
  };

  const handleCancelSubscription = async () => {
    if (!activeTenant) return;
    if (!window.confirm('Are you sure you want to cancel your paid plan? It will revert to Free at the end of the billing period.')) {
      return;
    }
    try {
      await billingApi.cancelSubscription(activeTenant.id, 'User requested cancellation');
      setSuccess('Subscription marked for cancellation at period end.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to cancel subscription.');
    }
  };

  const handleGenerateInvoice = async () => {
    if (!activeTenant) return;
    try {
      await billingApi.generateInvoice(activeTenant.id);
      setSuccess('Billing invoice generated successfully.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to generate invoice.');
    }
  };

  const handleOpenPay = async (invoice) => {
    setPayingInvoice(invoice);
    setIsPayOpen(true);
    setPaymentProcessing(false);
    try {
      const orderRes = await billingApi.createPaymentOrder(activeTenant.id, invoice.id);
      setPaymentOrder(orderRes.data);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to initiate payment.');
      setIsPayOpen(false);
    }
  };

  const handleSimulatePayment = async () => {
    if (!paymentOrder || !activeTenant || !payingInvoice) return;
    setPaymentProcessing(true);
    try {
      const verifyRes = await billingApi.verifyPayment(activeTenant.id, {
        invoiceId: payingInvoice.id,
        orderId: paymentOrder.orderId,
        paymentId: 'pay_' + Math.random().toString(36).substring(2, 10),
        signature: 'simulated_sig',
      });

      if (verifyRes.data.verified) {
        setSuccess('Payment confirmed! Invoice is now PAID.');
        setIsPayOpen(false);
        loadData();
      } else {
        setError('Payment verification failed.');
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Payment execution error.');
    } finally {
      setPaymentProcessing(false);
    }
  };

  const handleDownloadInvoice = async (invoiceId, invoiceNumber) => {
    if (!activeTenant) return;
    try {
      const res = await billingApi.downloadInvoice(activeTenant.id, invoiceId);
      const url = window.URL.createObjectURL(new Blob([res.data], { type: 'text/html' }));
      const link = document.createElement('a');
      link.href = url;
      link.setAttribute('download', `${invoiceNumber}.html`);
      document.body.appendChild(link);
      link.click();
      link.remove();
    } catch (err) {
      setError('Failed to download invoice receipt.');
    }
  };

  const handleAdminSuspend = async (subId) => {
    try {
      await billingApi.adminSuspendSubscription(subId, 'Administrative manual suspension');
      setSuccess('Subscription suspended.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to suspend subscription.');
    }
  };

  const handleAdminReactivate = async (subId) => {
    try {
      await billingApi.adminReactivateSubscription(subId);
      setSuccess('Subscription reactivated.');
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to reactivate subscription.');
    }
  };

  const getStatusBadge = (status) => {
    switch (status) {
      case 'ACTIVE':
      case 'PAID':
        return <span className="badge badge-success">{status}</span>;
      case 'TRIAL':
      case 'ISSUED':
        return <span className="badge badge-primary">{status}</span>;
      case 'OVERDUE':
      case 'PAST_DUE':
        return <span className="badge badge-warning">{status}</span>;
      case 'SUSPENDED':
      case 'CANCELLED':
      case 'EXPIRED':
        return <span className="badge badge-danger">{status}</span>;
      default:
        return <span className="badge badge-secondary">{status}</span>;
    }
  };

  if (!activeTenant && !isAdmin) {
    return (
      <div className="card text-center" style={{ padding: '60px 20px' }}>
        <CreditCard size={48} style={{ color: 'var(--text-muted)', margin: '0 auto 16px' }} />
        <h2 style={{ fontSize: '1.25rem', fontWeight: 600, color: '#fff' }}>No Active Tenant Selected</h2>
        <p style={{ color: 'var(--text-secondary)', marginTop: '8px' }}>
          Select or register a tenant to view subscription plans, usage quotas, and billing invoices.
        </p>
      </div>
    );
  }

  return (
    <div className="animate-fade-in" style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      {/* Header */}
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>
            SaaS Subscription & Billing Center
          </h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Plan entitlements, real-time usage metering, deterministic billing & payment settlement
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
          {subscription && (
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', background: 'var(--bg-surface)', padding: '6px 14px', borderRadius: 'var(--radius-sm)', border: '1px solid var(--border-color)' }}>
              <span style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>Current Plan:</span>
              <span style={{ fontWeight: 700, color: '#fff' }}>{subscription.plan?.name}</span>
              {getStatusBadge(subscription.status)}
            </div>
          )}
          <button onClick={loadData} className="btn btn-secondary" title="Refresh">
            <RefreshCw size={16} className={loading ? 'animate-spin' : ''} />
          </button>
        </div>
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />
      <Alert type="success" message={success} onClose={() => setSuccess('')} />

      {/* Navigation Tabs */}
      <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--border-color)', paddingBottom: '8px', flexWrap: 'wrap' }}>
        {[
          { id: 'subscription', label: 'Subscription & Quotas', icon: ShieldCheck },
          { id: 'catalog', label: 'Plan Catalog', icon: Layers },
          { id: 'usage', label: 'Usage Metering', icon: Activity },
          { id: 'invoices', label: 'Invoices & Payments', icon: CreditCard },
          ...(isAdmin ? [{ id: 'admin', label: 'Platform SaaS Overview', icon: DollarSign }] : []),
        ].map((tab) => {
          const Icon = tab.icon;
          const isActive = activeTab === tab.id;
          return (
            <button
              key={tab.id}
              onClick={() => setActiveTab(tab.id)}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                padding: '8px 16px',
                borderRadius: 'var(--radius-sm)',
                border: 'none',
                background: isActive ? 'var(--primary)' : 'transparent',
                color: isActive ? '#fff' : 'var(--text-secondary)',
                fontWeight: isActive ? 600 : 500,
                fontSize: '0.85rem',
                cursor: 'pointer',
              }}
            >
              <Icon size={16} />
              <span>{tab.label}</span>
            </button>
          );
        })}
      </div>

      {/* TAB 1: SUBSCRIPTION & QUOTAS */}
      {activeTab === 'subscription' && quotaStatus && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '16px' }}>
            {/* Websites Quota */}
            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
                <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', fontWeight: 600 }}>Websites Registered</span>
                {quotaStatus.websiteLimitExceeded && <span className="badge badge-danger">LIMIT REACHED</span>}
              </div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, color: '#fff' }}>
                {quotaStatus.websiteUsage} <span style={{ fontSize: '1rem', color: 'var(--text-muted)' }}>/ {quotaStatus.websiteLimit === -1 ? 'Unlimited' : quotaStatus.websiteLimit}</span>
              </div>
              <div style={{ width: '100%', height: '8px', background: 'var(--bg-secondary)', borderRadius: '4px', marginTop: '14px', overflow: 'hidden' }}>
                <div
                  style={{
                    width: `${Math.min(100, quotaStatus.websiteUsagePercent)}%`,
                    height: '100%',
                    background: quotaStatus.websiteLimitExceeded ? '#ef4444' : quotaStatus.websiteUsagePercent > 80 ? '#f59e0b' : '#6366f1',
                    borderRadius: '4px',
                  }}
                />
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '8px' }}>
                {quotaStatus.websiteLimit === -1 ? 'No cap on websites' : `${quotaStatus.websiteUsagePercent.toFixed(1)}% of plan limit utilized`}
              </div>
            </div>

            {/* Backends Quota */}
            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
                <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', fontWeight: 600 }}>Backend Servers</span>
                {quotaStatus.backendLimitExceeded && <span className="badge badge-danger">LIMIT REACHED</span>}
              </div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, color: '#fff' }}>
                {quotaStatus.backendUsage} <span style={{ fontSize: '1rem', color: 'var(--text-muted)' }}>/ {quotaStatus.backendLimit === -1 ? 'Unlimited' : quotaStatus.backendLimit}</span>
              </div>
              <div style={{ width: '100%', height: '8px', background: 'var(--bg-secondary)', borderRadius: '4px', marginTop: '14px', overflow: 'hidden' }}>
                <div
                  style={{
                    width: `${Math.min(100, quotaStatus.backendUsagePercent)}%`,
                    height: '100%',
                    background: quotaStatus.backendLimitExceeded ? '#ef4444' : quotaStatus.backendUsagePercent > 80 ? '#f59e0b' : '#10b981',
                    borderRadius: '4px',
                  }}
                />
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '8px' }}>
                {quotaStatus.backendLimit === -1 ? 'No cap on backend servers' : `${quotaStatus.backendUsagePercent.toFixed(1)}% of plan limit utilized`}
              </div>
            </div>

            {/* Monthly Requests Quota */}
            <div className="card" style={{ padding: '20px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
                <span style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', fontWeight: 600 }}>Monthly Requests</span>
                {quotaStatus.requestQuotaExceeded && <span className="badge badge-warning">OVERAGE ACTIVE</span>}
              </div>
              <div style={{ fontSize: '1.8rem', fontWeight: 700, color: '#fff' }}>
                {quotaStatus.requestUsage.toLocaleString()} <span style={{ fontSize: '0.9rem', color: 'var(--text-muted)' }}>/ {quotaStatus.requestQuota.toLocaleString()}</span>
              </div>
              <div style={{ width: '100%', height: '8px', background: 'var(--bg-secondary)', borderRadius: '4px', marginTop: '14px', overflow: 'hidden' }}>
                <div
                  style={{
                    width: `${Math.min(100, quotaStatus.requestUsagePercent)}%`,
                    height: '100%',
                    background: quotaStatus.requestQuotaExceeded ? '#f59e0b' : '#3b82f6',
                    borderRadius: '4px',
                  }}
                />
              </div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '8px' }}>
                {quotaStatus.requestUsagePercent.toFixed(1)}% of included quota consumed
              </div>
            </div>
          </div>

          {/* Feature Entitlements */}
          <div className="card" style={{ padding: '24px' }}>
            <h3 style={{ fontSize: '1.1rem', fontWeight: 600, color: '#fff', marginBottom: '16px' }}>
              Plan Feature Entitlements
            </h3>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: '14px' }}>
              {[
                { name: 'Intelligent AI-Driven Routing', enabled: quotaStatus.allowIntelligentRouting, desc: 'Real-time telemetry and latency weighted routing' },
                { name: 'Predictive Workload Auto-Scaling', enabled: quotaStatus.allowPredictiveScaling, desc: 'LSTM / Scikit workload surge forecasting' },
                { name: 'Anomaly Detection & Mitigation', enabled: quotaStatus.allowAnomalyDetection, desc: 'Isolation forest traffic and latency outlier monitoring' },
                { name: 'Custom SLA Tier Management', enabled: quotaStatus.allowCustomSla, desc: 'Tenant-specific SLA targets and violation audit logs' },
                { name: 'Multi-Region High Availability', enabled: quotaStatus.allowMultiRegion, desc: 'Geographically distributed global traffic failover' },
              ].map((feat) => (
                <div
                  key={feat.name}
                  style={{
                    padding: '14px',
                    borderRadius: 'var(--radius-sm)',
                    background: 'var(--bg-secondary)',
                    border: '1px solid var(--border-color)',
                    display: 'flex',
                    alignItems: 'flex-start',
                    gap: '12px',
                  }}
                >
                  {feat.enabled ? (
                    <CheckCircle2 size={20} style={{ color: '#10b981', flexShrink: 0, marginTop: '2px' }} />
                  ) : (
                    <XCircle size={20} style={{ color: '#94a3b8', flexShrink: 0, marginTop: '2px' }} />
                  )}
                  <div>
                    <div style={{ fontWeight: 600, fontSize: '0.9rem', color: feat.enabled ? '#fff' : 'var(--text-muted)' }}>
                      {feat.name}
                    </div>
                    <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginTop: '2px' }}>
                      {feat.desc}
                    </div>
                  </div>
                </div>
              ))}
            </div>

            {subscription?.cancelAtPeriodEnd && (
              <div style={{ marginTop: '20px', padding: '12px 16px', background: 'rgba(239, 68, 68, 0.1)', border: '1px solid rgba(239, 68, 68, 0.3)', borderRadius: 'var(--radius-sm)', color: '#fca5a5', fontSize: '0.85rem' }}>
                <strong>Cancellation Notice:</strong> Your subscription is scheduled to end on {new Date(subscription.currentPeriodEnd).toLocaleDateString()}. It will automatically transition to the Free plan.
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 2: PLAN CATALOG */}
      {activeTab === 'catalog' && (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))', gap: '20px' }}>
          {plans.map((plan) => {
            const isCurrent = subscription?.plan?.planKey === plan.planKey;
            return (
              <div
                key={plan.id}
                className="card"
                style={{
                  padding: '24px',
                  display: 'flex',
                  flexDirection: 'column',
                  justifyContent: 'space-between',
                  border: isCurrent ? '2px solid var(--primary)' : '1px solid var(--border-color)',
                  position: 'relative',
                }}
              >
                {isCurrent && (
                  <div
                    style={{
                      position: 'absolute',
                      top: '12px',
                      right: '12px',
                      background: 'var(--primary)',
                      color: '#fff',
                      fontSize: '0.7rem',
                      fontWeight: 700,
                      padding: '2px 8px',
                      borderRadius: '12px',
                      textTransform: 'uppercase',
                    }}
                  >
                    Current Plan
                  </div>
                )}
                <div>
                  <h3 style={{ fontSize: '1.25rem', fontWeight: 700, color: '#fff' }}>{plan.name}</h3>
                  <p style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '4px', minHeight: '36px' }}>
                    {plan.description}
                  </p>
                  <div style={{ margin: '20px 0', display: 'flex', alignItems: 'baseline', gap: '4px' }}>
                    <span style={{ fontSize: '2.2rem', fontWeight: 800, color: '#fff' }}>${plan.priceMonthly}</span>
                    <span style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>/ month ({plan.currency})</span>
                  </div>

                  <div style={{ borderTop: '1px solid var(--border-color)', paddingTop: '16px', display: 'flex', flexDirection: 'column', gap: '10px', fontSize: '0.85rem' }}>
                    <div>Websites: <strong>{plan.maxWebsites === -1 ? 'Unlimited' : plan.maxWebsites}</strong></div>
                    <div>Backends / Website: <strong>{plan.maxBackendsPerWebsite === -1 ? 'Unlimited' : plan.maxBackendsPerWebsite}</strong></div>
                    <div>Included Requests: <strong>{(plan.monthlyRequestQuota / 1000).toLocaleString()}k / mo</strong></div>
                    <div>Overage: <strong>${plan.overagePricePerThousandRequests} / 1k reqs</strong></div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '6px', color: plan.allowIntelligentRouting ? '#fff' : 'var(--text-muted)' }}>
                      {plan.allowIntelligentRouting ? <CheckCircle2 size={16} color="#10b981" /> : <XCircle size={16} color="#64748b" />}
                      Intelligent Routing
                    </div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '6px', color: plan.allowMultiRegion ? '#fff' : 'var(--text-muted)' }}>
                      {plan.allowMultiRegion ? <CheckCircle2 size={16} color="#10b981" /> : <XCircle size={16} color="#64748b" />}
                      Multi-Region GTM
                    </div>
                  </div>
                </div>

                <div style={{ marginTop: '24px' }}>
                  {isCurrent ? (
                    subscription?.plan?.priceMonthly > 0 ? (
                      <button onClick={handleCancelSubscription} className="btn btn-secondary" style={{ width: '100%', color: '#ef4444' }}>
                        Cancel Plan
                      </button>
                    ) : (
                      <button disabled className="btn btn-secondary" style={{ width: '100%', opacity: 0.6 }}>
                        Current Active Plan
                      </button>
                    )
                  ) : (
                    <button onClick={() => handleSelectPlan(plan.planKey)} className="btn btn-primary" style={{ width: '100%' }}>
                      Switch to {plan.name}
                    </button>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* TAB 3: USAGE METERING */}
      {activeTab === 'usage' && usage && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '16px' }}>
            <div className="card" style={{ padding: '16px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>Total HTTP Requests</div>
              <div style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff', marginTop: '4px' }}>
                {usage.totalRequests.toLocaleString()}
              </div>
            </div>
            <div className="card" style={{ padding: '16px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>Successful Requests (2xx/3xx)</div>
              <div style={{ fontSize: '1.6rem', fontWeight: 700, color: '#10b981', marginTop: '4px' }}>
                {usage.successfulRequests.toLocaleString()}
              </div>
            </div>
            <div className="card" style={{ padding: '16px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>Failed Requests (4xx/5xx)</div>
              <div style={{ fontSize: '1.6rem', fontWeight: 700, color: '#ef4444', marginTop: '4px' }}>
                {usage.failedRequests.toLocaleString()}
              </div>
            </div>
            <div className="card" style={{ padding: '16px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>Estimated Transferred Data</div>
              <div style={{ fontSize: '1.6rem', fontWeight: 700, color: '#3b82f6', marginTop: '4px' }}>
                {(usage.totalBytesTransferred / (1024 * 1024)).toFixed(2)} MB
              </div>
            </div>
          </div>

          <div className="card" style={{ padding: '24px' }}>
            <h3 style={{ fontSize: '1.1rem', fontWeight: 600, color: '#fff', marginBottom: '16px' }}>
              Billable Advanced Feature Telemetry
            </h3>
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.9rem' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)', textAlign: 'left', color: 'var(--text-secondary)' }}>
                  <th style={{ padding: '10px' }}>Feature Dimension</th>
                  <th style={{ padding: '10px' }}>Current Cycle Executions</th>
                  <th style={{ padding: '10px' }}>Rate Type</th>
                </tr>
              </thead>
              <tbody>
                <tr style={{ borderBottom: '1px solid var(--border-color)' }}>
                  <td style={{ padding: '12px 10px', color: '#fff' }}>AI Workload Predictions</td>
                  <td style={{ padding: '12px 10px', fontWeight: 600 }}>{usage.aiPredictionRequests.toLocaleString()}</td>
                  <td style={{ padding: '12px 10px', color: 'var(--text-muted)' }}>Included in Plan</td>
                </tr>
                <tr style={{ borderBottom: '1px solid var(--border-color)' }}>
                  <td style={{ padding: '12px 10px', color: '#fff' }}>Anomaly Detection Scans</td>
                  <td style={{ padding: '12px 10px', fontWeight: 600 }}>{usage.anomalyDetections.toLocaleString()}</td>
                  <td style={{ padding: '12px 10px', color: 'var(--text-muted)' }}>Included in Plan</td>
                </tr>
                <tr style={{ borderBottom: '1px solid var(--border-color)' }}>
                  <td style={{ padding: '12px 10px', color: '#fff' }}>SLA Export Reports Generated</td>
                  <td style={{ padding: '12px 10px', fontWeight: 600 }}>{usage.reportGenerations.toLocaleString()}</td>
                  <td style={{ padding: '12px 10px', color: 'var(--text-muted)' }}>Included in Plan</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* TAB 4: INVOICES & PAYMENTS */}
      {activeTab === 'invoices' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button onClick={handleGenerateInvoice} className="btn btn-secondary">
              <FileText size={16} />
              <span>Generate Current Period Invoice</span>
            </button>
          </div>

          <div className="card" style={{ padding: '0', overflow: 'hidden' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.875rem' }}>
              <thead>
                <tr style={{ background: 'var(--bg-secondary)', borderBottom: '1px solid var(--border-color)', textAlign: 'left', color: 'var(--text-secondary)' }}>
                  <th style={{ padding: '12px 16px' }}>Invoice #</th>
                  <th style={{ padding: '12px 16px' }}>Billing Period</th>
                  <th style={{ padding: '12px 16px' }}>Total Amount</th>
                  <th style={{ padding: '12px 16px' }}>Due Date</th>
                  <th style={{ padding: '12px 16px' }}>Status</th>
                  <th style={{ padding: '12px 16px', textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {invoices.length === 0 ? (
                  <tr>
                    <td colSpan="6" style={{ padding: '32px', textAlign: 'center', color: 'var(--text-muted)' }}>
                      No invoices issued yet.
                    </td>
                  </tr>
                ) : (
                  invoices.map((inv) => (
                    <tr key={inv.id} style={{ borderBottom: '1px solid var(--border-color)' }}>
                      <td style={{ padding: '14px 16px', fontWeight: 600, color: '#fff' }}>{inv.invoiceNumber}</td>
                      <td style={{ padding: '14px 16px', color: 'var(--text-secondary)' }}>
                        {new Date(inv.billingPeriodStart).toLocaleDateString()} - {new Date(inv.billingPeriodEnd).toLocaleDateString()}
                      </td>
                      <td style={{ padding: '14px 16px', fontWeight: 700, color: '#fff' }}>
                        ${inv.totalAmount.toFixed(2)} {inv.currency}
                      </td>
                      <td style={{ padding: '14px 16px', color: 'var(--text-muted)' }}>
                        {new Date(inv.dueDate).toLocaleDateString()}
                      </td>
                      <td style={{ padding: '14px 16px' }}>{getStatusBadge(inv.status)}</td>
                      <td style={{ padding: '14px 16px', textAlign: 'right', display: 'flex', justifyContent: 'flex-end', gap: '8px' }}>
                        <button
                          onClick={() => handleDownloadInvoice(inv.id, inv.invoiceNumber)}
                          className="btn btn-secondary"
                          style={{ padding: '4px 8px', fontSize: '0.75rem' }}
                          title="Download Receipt"
                        >
                          <Download size={14} />
                        </button>
                        {inv.status !== 'PAID' && inv.totalAmount > 0 && (
                          <button
                            onClick={() => handleOpenPay(inv)}
                            className="btn btn-primary"
                            style={{ padding: '4px 12px', fontSize: '0.75rem' }}
                          >
                            Pay Now
                          </button>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* TAB 5: ADMIN SAAS OVERVIEW */}
      {activeTab === 'admin' && isAdmin && adminOverview && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '16px' }}>
            <div className="card" style={{ padding: '16px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>Monthly Recurring Revenue (MRR)</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 800, color: '#10b981', marginTop: '4px' }}>
                ${adminOverview.monthlyRecurringRevenue?.toFixed(2)}
              </div>
            </div>
            <div className="card" style={{ padding: '16px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>Total Revenue Collected</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 800, color: '#fff', marginTop: '4px' }}>
                ${adminOverview.totalCollectedRevenue?.toFixed(2)}
              </div>
            </div>
            <div className="card" style={{ padding: '16px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>Active Subscriptions</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 800, color: '#6366f1', marginTop: '4px' }}>
                {adminOverview.activeSubscriptions} <span style={{ fontSize: '0.9rem', color: 'var(--text-muted)' }}>/ {adminOverview.totalTenants} tenants</span>
              </div>
            </div>
            <div className="card" style={{ padding: '16px' }}>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>Outstanding / Unpaid Invoices</div>
              <div style={{ fontSize: '1.8rem', fontWeight: 800, color: '#ef4444', marginTop: '4px' }}>
                ${adminOverview.totalOutstandingAmount?.toFixed(2)}
              </div>
            </div>
          </div>

          <div className="card" style={{ padding: '24px' }}>
            <h3 style={{ fontSize: '1.1rem', fontWeight: 600, color: '#fff', marginBottom: '16px' }}>
              All Tenant Subscriptions Management
            </h3>
            <div style={{ overflowX: 'auto' }}>
              <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.875rem' }}>
                <thead>
                  <tr style={{ background: 'var(--bg-secondary)', borderBottom: '1px solid var(--border-color)', textAlign: 'left', color: 'var(--text-secondary)' }}>
                    <th style={{ padding: '10px 14px' }}>Tenant ID</th>
                    <th style={{ padding: '10px 14px' }}>Tenant Name</th>
                    <th style={{ padding: '10px 14px' }}>Assigned Plan</th>
                    <th style={{ padding: '10px 14px' }}>Status</th>
                    <th style={{ padding: '10px 14px' }}>Current Period End</th>
                    <th style={{ padding: '10px 14px', textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {adminSubscriptions.map((sub) => (
                    <tr key={sub.id} style={{ borderBottom: '1px solid var(--border-color)' }}>
                      <td style={{ padding: '12px 14px' }}>{sub.tenantId}</td>
                      <td style={{ padding: '12px 14px', fontWeight: 600, color: '#fff' }}>{sub.tenantName}</td>
                      <td style={{ padding: '12px 14px' }}>{sub.plan?.name}</td>
                      <td style={{ padding: '12px 14px' }}>{getStatusBadge(sub.status)}</td>
                      <td style={{ padding: '12px 14px', color: 'var(--text-muted)' }}>
                        {new Date(sub.currentPeriodEnd).toLocaleDateString()}
                      </td>
                      <td style={{ padding: '12px 14px', textAlign: 'right' }}>
                        {sub.status === 'SUSPENDED' ? (
                          <button
                            onClick={() => handleAdminReactivate(sub.id)}
                            className="btn btn-secondary"
                            style={{ padding: '4px 10px', fontSize: '0.75rem', color: '#10b981' }}
                          >
                            Reactivate
                          </button>
                        ) : (
                          <button
                            onClick={() => handleAdminSuspend(sub.id)}
                            className="btn btn-secondary"
                            style={{ padding: '4px 10px', fontSize: '0.75rem', color: '#ef4444' }}
                          >
                            Suspend
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* Payment Settlement Modal */}
      {isPayOpen && payingInvoice && (
        <Modal
          isOpen={isPayOpen}
          onClose={() => setIsPayOpen(false)}
          title={`Pay Invoice ${payingInvoice.invoiceNumber}`}
        >
          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div style={{ background: 'var(--bg-secondary)', padding: '16px', borderRadius: 'var(--radius-sm)' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: '8px' }}>
                <span style={{ color: 'var(--text-secondary)' }}>Amount Due:</span>
                <span style={{ fontWeight: 700, fontSize: '1.2rem', color: '#fff' }}>
                  ${payingInvoice.totalAmount.toFixed(2)} {payingInvoice.currency}
                </span>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.85rem' }}>
                <span style={{ color: 'var(--text-secondary)' }}>Gateway Provider:</span>
                <span style={{ fontWeight: 600, color: 'var(--primary)' }}>
                  {paymentOrder?.providerType || 'MOCK'} Simulation
                </span>
              </div>
            </div>

            <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)' }}>
              Clicking Confirm Payment simulates server-side gateway transaction verification and idempotency recording.
            </p>

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '12px' }}>
              <button onClick={() => setIsPayOpen(false)} className="btn btn-secondary">
                Cancel
              </button>
              <button
                onClick={handleSimulatePayment}
                disabled={paymentProcessing}
                className="btn btn-primary"
              >
                {paymentProcessing ? 'Processing Payment...' : 'Confirm Payment'}
              </button>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
};

export default Billing;

