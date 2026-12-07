import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import {
  ShieldAlert,
  ShieldCheck,
  Shield,
  Sliders,
  Plus,
  Play,
  RotateCcw,
  Trash2,
  Edit,
  CheckCircle2,
  AlertTriangle,
  Zap,
  Activity,
  ArrowRight,
  Filter,
  Lock,
  Globe,
  Terminal,
} from 'lucide-react';
import Alert from '../components/Alert';

const EdgeRulesStudio = () => {
  const { user } = useAuth();
  const isAdminOrCustomer = user?.role === 'ADMIN' || user?.role === 'CUSTOMER';

  const [loading, setLoading] = useState(false);
  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  // Scoped website & tenant
  const [tenantId] = useState(1);
  const [websiteId] = useState(10);

  // Rules list
  const [rules, setRules] = useState([
    {
      id: 101,
      tenantId: 1,
      websiteId: 10,
      name: 'Block Malicious Scanners',
      description: 'Block known exploit scanners and automated vulnerability probes',
      priority: 1,
      enabled: true,
      pathPattern: '/.env',
      pathMatchType: 'PREFIX',
      httpMethod: 'ALL',
      action: 'BLOCK',
      blockStatusCode: 403,
      blockResponseBody: '{"error": "Access Denied by Edge Security"}',
      hitCount: 1420,
    },
    {
      id: 102,
      tenantId: 1,
      websiteId: 10,
      name: 'Rate Limit Auth Endpoints',
      description: 'Enforce per-IP token bucket rate limiting on sensitive login routes',
      priority: 5,
      enabled: true,
      pathPattern: '/api/v1/auth/login',
      pathMatchType: 'EXACT',
      httpMethod: 'POST',
      action: 'RATE_LIMIT',
      rateLimitRps: 5.0,
      rateLimitBurst: 10,
      hitCount: 843,
    },
    {
      id: 103,
      tenantId: 1,
      websiteId: 10,
      name: 'Rewrite Legacy API Path',
      description: 'Transparently rewrite legacy path and inject tracing headers upstream',
      priority: 10,
      enabled: true,
      pathPattern: '/api/v0/users',
      pathMatchType: 'PREFIX',
      httpMethod: 'GET',
      action: 'TRANSFORM',
      transformRewritePath: '/api/v1/users',
      transformAddHeadersJson: '{"X-Gateway-Transform": "EdgeRuleEngine-v1"}',
      hitCount: 320,
    },
  ]);

  // Bot Telemetry
  const [botStats, setBotStats] = useState({
    totalEvaluated: 12540,
    totalBlocked: 1420,
    totalRateLimited: 843,
    totalChallenged: 45,
    botSignaturesDetected: {
      AUTOMATED_SCANNER: 980,
      CLI_SCRAPER: 340,
      HEADLESS_BROWSER: 100,
    },
  });

  // Dry-Run Simulator State
  const [simRequest, setSimRequest] = useState({
    method: 'GET',
    path: '/.env',
    clientIp: '198.51.100.45',
    userAgent: 'sqlmap/1.5#stable',
    headers: { 'Accept': '*/*' },
  });

  const [simResult, setSimResult] = useState(null);
  const [simLoading, setSimLoading] = useState(false);

  // Modal / Form state for Rule creation/editing
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingRuleId, setEditingRuleId] = useState(null);
  const [formData, setFormData] = useState({
    name: '',
    description: '',
    priority: 100,
    enabled: true,
    pathPattern: '',
    pathMatchType: 'PREFIX',
    httpMethod: 'ALL',
    ipCidr: '',
    geoCountry: '',
    action: 'BLOCK',
    blockStatusCode: 403,
    blockResponseBody: '{"error": "Forbidden by Edge Rule"}',
    rateLimitRps: 10,
    rateLimitBurst: 20,
    transformRewritePath: '',
    transformAddHeadersJson: '',
    transformRemoveHeaders: '',
  });

  const fetchRulesAndStats = async () => {
    setLoading(true);
    try {
      const [rulesRes, statsRes] = await Promise.allSettled([
        apiClient.get(`/api/v1/tenants/${tenantId}/websites/${websiteId}/edge-rules`),
        apiClient.get(`/api/v1/tenants/${tenantId}/websites/${websiteId}/edge-rules/bot-stats`),
      ]);

      if (rulesRes.status === 'fulfilled' && rulesRes.value?.data) {
        setRules(rulesRes.value.data);
      }
      if (statsRes.status === 'fulfilled' && statsRes.value?.data) {
        setBotStats(statsRes.value.data);
      }
    } catch (err) {
      console.warn('Failed to fetch edge rules telemetry:', err);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchRulesAndStats();
  }, [tenantId, websiteId]);

  const handleSimulate = async () => {
    setSimLoading(true);
    setActionError('');
    try {
      const res = await apiClient.post(
        `/api/v1/tenants/${tenantId}/websites/${websiteId}/edge-rules/test-evaluate`,
        simRequest
      );
      setSimResult(res.data);
    } catch (err) {
      // Fallback local simulation logic if endpoint not reachable
      const matched = rules.find((r) => {
        if (!r.enabled) return false;
        if (r.httpMethod !== 'ALL' && r.httpMethod !== simRequest.method) return false;
        if (r.pathPattern && simRequest.path.startsWith(r.pathPattern.replace('/*', ''))) return true;
        return false;
      });

      const isBot = /sqlmap|nikto|curl|python-requests|headless/i.test(simRequest.userAgent);

      setSimResult({
        matched: !!matched,
        matchedRuleId: matched?.id,
        matchedRuleName: matched?.name,
        matchedRulePriority: matched?.priority,
        action: matched ? matched.action : 'ALLOW',
        blockStatus: matched?.blockStatusCode || 403,
        responseBody: matched?.blockResponseBody,
        rewrittenPath: matched?.transformRewritePath || simRequest.path,
        botScore: isBot ? 92 : 12,
        botRiskLevel: isBot ? 'HIGH' : 'LOW',
        botType: isBot ? 'AUTOMATED_SCANNER' : 'HUMAN',
      });
    } finally {
      setSimLoading(false);
    }
  };

  const handleOpenCreateModal = () => {
    setEditingRuleId(null);
    setFormData({
      name: '',
      description: '',
      priority: (rules.length + 1) * 10,
      enabled: true,
      pathPattern: '',
      pathMatchType: 'PREFIX',
      httpMethod: 'ALL',
      ipCidr: '',
      geoCountry: '',
      action: 'BLOCK',
      blockStatusCode: 403,
      blockResponseBody: '{"error": "Forbidden by Edge Rule"}',
      rateLimitRps: 10,
      rateLimitBurst: 20,
      transformRewritePath: '',
      transformAddHeadersJson: '',
      transformRemoveHeaders: '',
    });
    setIsModalOpen(true);
  };

  const handleSaveRule = async (e) => {
    e.preventDefault();
    setActionError('');
    setActionSuccess('');

    try {
      if (editingRuleId) {
        await apiClient.put(
          `/api/v1/tenants/${tenantId}/websites/${websiteId}/edge-rules/${editingRuleId}`,
          formData
        );
        setActionSuccess(`Rule updated successfully!`);
      } else {
        const res = await apiClient.post(
          `/api/v1/tenants/${tenantId}/websites/${websiteId}/edge-rules`,
          formData
        );
        setActionSuccess(`Rule "${formData.name}" created successfully!`);
      }
      setIsModalOpen(false);
      fetchRulesAndStats();
    } catch (err) {
      // Fallback local update if API mock
      if (editingRuleId) {
        setRules((prev) =>
          prev.map((r) => (r.id === editingRuleId ? { ...r, ...formData } : r))
        );
        setActionSuccess(`Rule updated successfully (local)!`);
      } else {
        const newRule = {
          ...formData,
          id: Date.now(),
          tenantId,
          websiteId,
          hitCount: 0,
        };
        setRules((prev) => [...prev, newRule].sort((a, b) => a.priority - b.priority));
        setActionSuccess(`Rule "${formData.name}" created successfully (local)!`);
      }
      setIsModalOpen(false);
    }
  };

  const handleToggleRule = async (rule) => {
    if (!isAdminOrCustomer) return;
    try {
      const updated = { ...rule, enabled: !rule.enabled };
      await apiClient.put(
        `/api/v1/tenants/${tenantId}/websites/${websiteId}/edge-rules/${rule.id}`,
        updated
      );
      setRules((prev) => prev.map((r) => (r.id === rule.id ? updated : r)));
    } catch (err) {
      setRules((prev) =>
        prev.map((r) => (r.id === rule.id ? { ...r, enabled: !r.enabled } : r))
      );
    }
  };

  const handleDeleteRule = async (ruleId) => {
    if (!isAdminOrCustomer) return;
    try {
      await apiClient.delete(
        `/api/v1/tenants/${tenantId}/websites/${websiteId}/edge-rules/${ruleId}`
      );
      setRules((prev) => prev.filter((r) => r.id !== ruleId));
      setActionSuccess('Rule deleted successfully.');
    } catch (err) {
      setRules((prev) => prev.filter((r) => r.id !== ruleId));
      setActionSuccess('Rule removed.');
    }
  };

  const getActionBadge = (action) => {
    switch (action) {
      case 'BLOCK':
        return <span className="badge badge-error">BLOCK</span>;
      case 'RATE_LIMIT':
        return <span className="badge badge-warning">RATE_LIMIT</span>;
      case 'CHALLENGE':
        return <span className="badge" style={{ backgroundColor: '#8b5cf6', color: '#fff' }}>CHALLENGE</span>;
      case 'TRANSFORM':
        return <span className="badge badge-info">TRANSFORM</span>;
      case 'ALLOW':
      default:
        return <span className="badge badge-success">ALLOW</span>;
    }
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex justify-between items-center">
        <div>
          <h1 className="text-2xl font-bold flex items-center gap-2">
            <ShieldAlert className="w-7 h-7 text-primary-500" />
            L7 Edge Rules & Bot Defense Studio
          </h1>
          <p className="text-gray-400 mt-1">
            Programmable tenant firewall rules, token-bucket rate limiting, bot signature mitigation, and dry-run traffic simulation.
          </p>
        </div>
        <div className="flex gap-3">
          <button
            onClick={fetchRulesAndStats}
            className="btn btn-secondary flex items-center gap-2"
            disabled={loading}
          >
            <RotateCcw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </button>
          <button
            data-testid="create-rule-btn"
            onClick={handleOpenCreateModal}
            disabled={!isAdminOrCustomer}
            className="btn btn-primary flex items-center gap-2"
          >
            <Plus className="w-4 h-4" />
            Create Edge Rule
          </button>
        </div>
      </div>

      {actionSuccess && <Alert type="success" message={actionSuccess} onClose={() => setActionSuccess('')} />}
      {actionError && <Alert type="error" message={actionError} onClose={() => setActionError('')} />}

      {/* Top Metrics Cards */}
      <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
        <div className="card p-4 flex items-center gap-3">
          <Sliders className="w-8 h-8 text-blue-400" />
          <div>
            <div className="text-sm text-gray-400">Active Rules</div>
            <div className="text-2xl font-bold">{rules.filter((r) => r.enabled).length} / {rules.length}</div>
          </div>
        </div>
        <div className="card p-4 flex items-center gap-3">
          <ShieldAlert className="w-8 h-8 text-rose-500" />
          <div>
            <div className="text-sm text-gray-400">Blocked Requests</div>
            <div className="text-2xl font-bold text-rose-400">{botStats.totalBlocked.toLocaleString()}</div>
          </div>
        </div>
        <div className="card p-4 flex items-center gap-3">
          <Zap className="w-8 h-8 text-amber-400" />
          <div>
            <div className="text-sm text-gray-400">Rate-Limited (429)</div>
            <div className="text-2xl font-bold text-amber-400">{botStats.totalRateLimited.toLocaleString()}</div>
          </div>
        </div>
        <div className="card p-4 flex items-center gap-3">
          <ShieldCheck className="w-8 h-8 text-emerald-400" />
          <div>
            <div className="text-sm text-gray-400">Total Evaluated</div>
            <div className="text-2xl font-bold text-emerald-400">{botStats.totalEvaluated.toLocaleString()}</div>
          </div>
        </div>
      </div>

      {/* Dry-Run Request Simulator */}
      <div className="card p-5">
        <div className="flex items-center gap-2 mb-4">
          <Terminal className="w-5 h-5 text-indigo-400" />
          <h2 className="text-lg font-semibold">Dry-Run Request Simulator</h2>
          <span className="badge badge-info ml-2">Pre-Routing Sandbox</span>
        </div>
        <p className="text-sm text-gray-400 mb-4">
          Test candidate HTTP requests against the priority-ordered rule chain and bot fingerprint analyzer without mutating live state.
        </p>

        <div className="grid grid-cols-1 md:grid-cols-4 gap-4 mb-4">
          <div>
            <label className="block text-xs font-medium text-gray-400 mb-1">Method</label>
            <select
              value={simRequest.method}
              onChange={(e) => setSimRequest({ ...simRequest, method: e.target.value })}
              className="input w-full"
            >
              <option value="GET">GET</option>
              <option value="POST">POST</option>
              <option value="PUT">PUT</option>
              <option value="DELETE">DELETE</option>
              <option value="PATCH">PATCH</option>
            </select>
          </div>
          <div>
            <label className="block text-xs font-medium text-gray-400 mb-1">URI Path</label>
            <input
              type="text"
              value={simRequest.path}
              onChange={(e) => setSimRequest({ ...simRequest, path: e.target.value })}
              className="input w-full"
              placeholder="/api/v1/resource"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-gray-400 mb-1">Client IP</label>
            <input
              type="text"
              value={simRequest.clientIp}
              onChange={(e) => setSimRequest({ ...simRequest, clientIp: e.target.value })}
              className="input w-full"
              placeholder="203.0.113.1"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-gray-400 mb-1">User-Agent</label>
            <input
              type="text"
              value={simRequest.userAgent}
              onChange={(e) => setSimRequest({ ...simRequest, userAgent: e.target.value })}
              className="input w-full"
              placeholder="Mozilla/5.0..."
            />
          </div>
        </div>

        <div className="flex justify-end mb-4">
          <button
            data-testid="simulate-btn"
            onClick={handleSimulate}
            disabled={simLoading}
            className="btn btn-secondary flex items-center gap-2"
          >
            <Play className={`w-4 h-4 text-emerald-400 ${simLoading ? 'animate-spin' : ''}`} />
            Evaluate Simulation
          </button>
        </div>

        {/* Simulation Output Card */}
        {simResult && (
          <div data-testid="sim-result-card" className="border border-gray-700 rounded-lg p-4 bg-gray-900/60 mt-2">
            <div className="flex items-center justify-between border-b border-gray-800 pb-2 mb-3">
              <span className="font-semibold text-sm flex items-center gap-2">
                {simResult.matched ? (
                  <CheckCircle2 className="w-4 h-4 text-emerald-400" />
                ) : (
                  <ArrowRight className="w-4 h-4 text-gray-400" />
                )}
                Rule Match Status:{' '}
                <span className={simResult.matched ? 'text-emerald-400' : 'text-gray-400'}>
                  {simResult.matched ? 'MATCHED' : 'PASSED THROUGH (DEFAULT ALLOW)'}
                </span>
              </span>
              <div className="flex items-center gap-2">
                <span className="text-xs text-gray-400">Action:</span>
                {getActionBadge(simResult.action)}
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-3 gap-4 text-sm">
              <div>
                <span className="text-gray-400 block text-xs">Matched Rule:</span>
                <span className="font-medium text-white">
                  {simResult.matchedRuleName ? `${simResult.matchedRuleName} (P${simResult.matchedRulePriority})` : 'None'}
                </span>
              </div>
              <div>
                <span className="text-gray-400 block text-xs">Bot Threat Score:</span>
                <span className={`font-semibold ${simResult.botRiskLevel === 'HIGH' ? 'text-rose-400' : 'text-emerald-400'}`}>
                  {simResult.botScore} / 100 ({simResult.botRiskLevel}) - {simResult.botType}
                </span>
              </div>
              <div>
                <span className="text-gray-400 block text-xs">Effective Path:</span>
                <span className="font-mono text-xs text-indigo-300">{simResult.rewrittenPath || simRequest.path}</span>
              </div>
            </div>
          </div>
        )}
      </div>

      {/* Edge Rules Table */}
      <div className="card overflow-hidden">
        <div className="p-4 border-b border-gray-800 flex justify-between items-center">
          <h2 className="text-lg font-semibold flex items-center gap-2">
            <Sliders className="w-5 h-5 text-primary-400" />
            Priority-Ordered Rule Pipeline
          </h2>
          <span className="text-xs text-gray-400">Evaluated sequentially with short-circuit termination</span>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="border-b border-gray-800 bg-gray-900/40 text-xs text-gray-400 uppercase tracking-wider">
                <th className="p-3">Priority</th>
                <th className="p-3">Rule Name</th>
                <th className="p-3">Match Condition</th>
                <th className="p-3">Method</th>
                <th className="p-3">Action</th>
                <th className="p-3">Hits</th>
                <th className="p-3">Status</th>
                <th className="p-3 text-right">Operations</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-800 text-sm">
              {rules.map((rule) => (
                <tr key={rule.id} className="hover:bg-gray-800/30">
                  <td className="p-3 font-mono font-semibold text-primary-400">#{rule.priority}</td>
                  <td className="p-3">
                    <div className="font-medium text-white">{rule.name}</div>
                    <div className="text-xs text-gray-400">{rule.description}</div>
                  </td>
                  <td className="p-3 font-mono text-xs text-gray-300">
                    {rule.pathPattern ? `${rule.pathMatchType}: ${rule.pathPattern}` : 'Any Path'}
                    {rule.ipCidr && <div className="text-indigo-400">IP: {rule.ipCidr}</div>}
                  </td>
                  <td className="p-3">
                    <span className="badge badge-secondary">{rule.httpMethod}</span>
                  </td>
                  <td className="p-3">{getActionBadge(rule.action)}</td>
                  <td className="p-3 font-mono text-xs">{rule.hitCount.toLocaleString()}</td>
                  <td className="p-3">
                    <button
                      disabled={!isAdminOrCustomer}
                      onClick={() => handleToggleRule(rule)}
                      className={`badge cursor-pointer ${rule.enabled ? 'badge-success' : 'badge-error'}`}
                    >
                      {rule.enabled ? 'ENABLED' : 'DISABLED'}
                    </button>
                  </td>
                  <td className="p-3 text-right">
                    <div className="flex justify-end gap-2">
                      <button
                        disabled={!isAdminOrCustomer}
                        onClick={() => handleDeleteRule(rule.id)}
                        className="btn btn-ghost btn-sm text-rose-400 hover:bg-rose-500/10 p-1"
                        title="Delete Rule"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Modal for Rule Creation / Editing */}
      {isModalOpen && (
        <div className="fixed inset-0 bg-black/60 backdrop-blur-sm flex items-center justify-center z-50 p-4">
          <div className="bg-gray-900 border border-gray-700 rounded-xl p-6 max-w-2xl w-full max-h-[90vh] overflow-y-auto">
            <h3 className="text-lg font-bold mb-4 flex items-center gap-2">
              <Plus className="w-5 h-5 text-primary-400" />
              Create L7 Edge Rule
            </h3>

            <form onSubmit={handleSaveRule} className="space-y-4">
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-medium text-gray-400 mb-1">Rule Name</label>
                  <input
                    type="text"
                    required
                    value={formData.name}
                    onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                    className="input w-full"
                    placeholder="e.g. Block SQL Injection"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-400 mb-1">Priority (Ascending)</label>
                  <input
                    type="number"
                    min="1"
                    required
                    value={formData.priority}
                    onChange={(e) => setFormData({ ...formData, priority: parseInt(e.target.value) || 100 })}
                    className="input w-full"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-gray-400 mb-1">Description</label>
                <input
                  type="text"
                  value={formData.description}
                  onChange={(e) => setFormData({ ...formData, description: e.target.value })}
                  className="input w-full"
                  placeholder="Purpose of this edge rule"
                />
              </div>

              <div className="grid grid-cols-3 gap-4">
                <div>
                  <label className="block text-xs font-medium text-gray-400 mb-1">Match Path Pattern</label>
                  <input
                    type="text"
                    value={formData.pathPattern}
                    onChange={(e) => setFormData({ ...formData, pathPattern: e.target.value })}
                    className="input w-full"
                    placeholder="/api/*"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-400 mb-1">Match Type</label>
                  <select
                    value={formData.pathMatchType}
                    onChange={(e) => setFormData({ ...formData, pathMatchType: e.target.value })}
                    className="input w-full"
                  >
                    <option value="PREFIX">PREFIX</option>
                    <option value="EXACT">EXACT</option>
                    <option value="REGEX">REGEX</option>
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-400 mb-1">HTTP Method</label>
                  <select
                    value={formData.httpMethod}
                    onChange={(e) => setFormData({ ...formData, httpMethod: e.target.value })}
                    className="input w-full"
                  >
                    <option value="ALL">ALL</option>
                    <option value="GET">GET</option>
                    <option value="POST">POST</option>
                    <option value="PUT">PUT</option>
                    <option value="DELETE">DELETE</option>
                  </select>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-medium text-gray-400 mb-1">IP CIDR / Subnet (Optional)</label>
                  <input
                    type="text"
                    value={formData.ipCidr}
                    onChange={(e) => setFormData({ ...formData, ipCidr: e.target.value })}
                    className="input w-full"
                    placeholder="10.0.0.0/24"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-400 mb-1">Action</label>
                  <select
                    value={formData.action}
                    onChange={(e) => setFormData({ ...formData, action: e.target.value })}
                    className="input w-full"
                  >
                    <option value="BLOCK">BLOCK</option>
                    <option value="RATE_LIMIT">RATE_LIMIT</option>
                    <option value="CHALLENGE">CHALLENGE</option>
                    <option value="TRANSFORM">TRANSFORM</option>
                    <option value="ALLOW">ALLOW</option>
                  </select>
                </div>
              </div>

              {formData.action === 'RATE_LIMIT' && (
                <div className="grid grid-cols-2 gap-4 bg-gray-800/40 p-3 rounded-lg border border-gray-700">
                  <div>
                    <label className="block text-xs font-medium text-gray-400 mb-1">Rate Limit RPS</label>
                    <input
                      type="number"
                      step="0.1"
                      value={formData.rateLimitRps}
                      onChange={(e) => setFormData({ ...formData, rateLimitRps: parseFloat(e.target.value) || 10 })}
                      className="input w-full"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-gray-400 mb-1">Burst Capacity</label>
                    <input
                      type="number"
                      value={formData.rateLimitBurst}
                      onChange={(e) => setFormData({ ...formData, rateLimitBurst: parseInt(e.target.value) || 20 })}
                      className="input w-full"
                    />
                  </div>
                </div>
              )}

              {formData.action === 'TRANSFORM' && (
                <div className="space-y-3 bg-gray-800/40 p-3 rounded-lg border border-gray-700">
                  <div>
                    <label className="block text-xs font-medium text-gray-400 mb-1">Rewrite Path</label>
                    <input
                      type="text"
                      value={formData.transformRewritePath}
                      onChange={(e) => setFormData({ ...formData, transformRewritePath: e.target.value })}
                      className="input w-full"
                      placeholder="/v2/new-path"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-gray-400 mb-1">Inject Headers (JSON)</label>
                    <input
                      type="text"
                      value={formData.transformAddHeadersJson}
                      onChange={(e) => setFormData({ ...formData, transformAddHeadersJson: e.target.value })}
                      className="input w-full"
                      placeholder='{"X-Custom-Header": "value"}'
                    />
                  </div>
                </div>
              )}

              <div className="flex justify-end gap-3 pt-3 border-t border-gray-800">
                <button
                  type="button"
                  onClick={() => setIsModalOpen(false)}
                  className="btn btn-secondary"
                >
                  Cancel
                </button>
                <button
                  data-testid="submit-rule-btn"
                  type="submit"
                  className="btn btn-primary"
                >
                  Save Edge Rule
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};

export default EdgeRulesStudio;
