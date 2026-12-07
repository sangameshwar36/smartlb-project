import React, { useState, useEffect } from 'react';
import {
  Cloud,
  Server,
  ShieldCheck,
  Plus,
  RefreshCw,
  AlertTriangle,
  CheckCircle,
  Copy,
  Check,
  Terminal,
  Activity,
  Layers,
  Radio,
  Lock
} from 'lucide-react';
import { multiCloudApi } from '../api/multiCloudApi';
import { useAuth } from '../context/AuthContext';

export default function HybridMultiCloud() {
  const { currentTenant } = useAuth();
  const tenantId = currentTenant?.id || 1;

  const [fleet, setFleet] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  // Registration modal state
  const [showRegisterModal, setShowRegisterModal] = useState(false);
  const [regName, setRegName] = useState('');
  const [regSite, setRegSite] = useState('');
  const [registeredAgent, setRegisteredAgent] = useState(null);
  const [copiedToken, setCopiedToken] = useState(false);
  const [copiedCmd, setCopiedCmd] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  // Revoke state
  const [revokingId, setRevokingId] = useState(null);

  const fetchFleet = async () => {
    try {
      setLoading(true);
      setError(null);
      const res = await multiCloudApi.getFleetSummary(tenantId);
      setFleet(res.data);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load multi-cloud fleet summary');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchFleet();
  }, [tenantId]);

  const handleRegister = async (e) => {
    e.preventDefault();
    if (!regName.trim() || !regSite.trim()) return;

    try {
      setSubmitting(true);
      setError(null);
      const res = await multiCloudApi.registerAgent(tenantId, {
        name: regName.trim(),
        siteLabel: regSite.trim(),
      });
      setRegisteredAgent(res.data);
      fetchFleet();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to register edge agent');
    } finally {
      setSubmitting(false);
    }
  };

  const handleRevoke = async (agentIdentifier) => {
    if (!window.confirm(`Revoke edge agent ${agentIdentifier}? This will immediately terminate its outbound tunnel.`)) {
      return;
    }
    try {
      setRevokingId(agentIdentifier);
      await multiCloudApi.revokeAgent(tenantId, agentIdentifier);
      await fetchFleet();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to revoke edge agent');
    } finally {
      setRevokingId(null);
    }
  };

  const closeRegisterModal = () => {
    setShowRegisterModal(false);
    setRegisteredAgent(null);
    setRegName('');
    setRegSite('');
    setCopiedToken(false);
    setCopiedCmd(false);
  };

  const copyToClipboard = (text, setCopied) => {
    navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const cloudDist = fleet?.cloudDistribution || {
    AWS: { status: 'HEALTHY', latencyMs: 24.5, costSharePct: 42.0 },
    GCP: { status: 'HEALTHY', latencyMs: 28.2, costSharePct: 31.0 },
    AZURE: { status: 'HEALTHY', latencyMs: 26.0, costSharePct: 19.0 },
    ON_PREMISES: { status: 'HEALTHY', latencyMs: 12.1, costSharePct: 8.0 },
  };

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-gray-900 dark:text-white flex items-center gap-2">
            <Cloud className="w-7 h-7 text-indigo-500" />
            Hybrid Multi-Cloud Fleet & On-Premises Edge
          </h1>
          <p className="text-sm text-gray-500 dark:text-gray-400 mt-1">
            Cloud-agnostic telemetry across AWS, GCP, Azure, and outbound-tunneled private on-premises edge agents.
          </p>
        </div>
        <div className="flex items-center gap-3">
          <button
            onClick={fetchFleet}
            disabled={loading}
            className="flex items-center gap-1.5 px-3 py-2 text-sm font-medium text-gray-700 bg-white border border-gray-300 rounded-lg hover:bg-gray-50 dark:bg-gray-800 dark:text-gray-200 dark:border-gray-700"
          >
            <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </button>
          <button
            onClick={() => setShowRegisterModal(true)}
            className="flex items-center gap-1.5 px-4 py-2 text-sm font-medium text-white bg-indigo-600 rounded-lg hover:bg-indigo-700 shadow-sm"
          >
            <Plus className="w-4 h-4" />
            Register Edge Agent
          </button>
        </div>
      </div>

      {error && (
        <div className="p-4 bg-red-50 border border-red-200 rounded-lg text-sm text-red-700 flex items-center gap-2 dark:bg-red-900/20 dark:border-red-800 dark:text-red-400">
          <AlertTriangle className="w-4 h-4 flex-shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Security Banner */}
      <div className="bg-indigo-50 dark:bg-indigo-950/30 border border-indigo-200 dark:border-indigo-800 rounded-lg p-4 flex items-center justify-between">
        <div className="flex items-center gap-3">
          <ShieldCheck className="w-6 h-6 text-indigo-600 dark:text-indigo-400 flex-shrink-0" />
          <div>
            <h3 className="text-sm font-semibold text-indigo-900 dark:text-indigo-300">
              Zero Inbound Attack Surface & Outbound-Only Telemetry
            </h3>
            <p className="text-xs text-indigo-700 dark:text-indigo-400 mt-0.5">
              Hybrid Edge Agents connect strictly outbound over HTTPS using scoped HMAC-SHA256 tokens (<code className="font-mono">slb_agent_...</code>). No inbound firewall ports or DMZ holes are required.
            </p>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <span className="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium bg-emerald-100 text-emerald-800 dark:bg-emerald-900/50 dark:text-emerald-300">
            IMDS SSRF Hardened
          </span>
          <span className="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium bg-indigo-100 text-indigo-800 dark:bg-indigo-900/50 dark:text-indigo-300">
            Azure / GCP / AWS
          </span>
        </div>
      </div>

      {/* Active Cloud Provider Cards */}
      <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
        {[
          { key: 'AWS', label: 'AWS EKS & Aurora', icon: Cloud, color: 'text-amber-500' },
          { key: 'GCP', label: 'Google Cloud (GKE)', icon: Layers, color: 'text-blue-500' },
          { key: 'AZURE', label: 'Microsoft Azure (AKS)', icon: Radio, color: 'text-cyan-500' },
          { key: 'ON_PREMISES', label: 'Hybrid On-Premises', icon: Server, color: 'text-emerald-500' },
        ].map(({ key, label, icon: Icon, color }) => {
          const data = cloudDist[key] || { status: 'UNKNOWN', latencyMs: 0, costSharePct: 0 };
          return (
            <div
              key={key}
              className="bg-white dark:bg-gray-800 border border-gray-200 dark:border-gray-700 rounded-xl p-4 shadow-sm"
            >
              <div className="flex items-center justify-between mb-3">
                <div className="flex items-center gap-2">
                  <Icon className={`w-5 h-5 ${color}`} />
                  <span className="text-sm font-semibold text-gray-900 dark:text-white">{label}</span>
                </div>
                <span className="inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium bg-emerald-100 text-emerald-800 dark:bg-emerald-900/30 dark:text-emerald-400">
                  {data.status || 'ONLINE'}
                </span>
              </div>
              <div className="space-y-1.5 text-xs text-gray-500 dark:text-gray-400">
                <div className="flex justify-between">
                  <span>Latency:</span>
                  <span className="font-semibold text-gray-800 dark:text-gray-200">{data.latencyMs} ms</span>
                </div>
                <div className="flex justify-between">
                  <span>Cost Allocation:</span>
                  <span className="font-semibold text-gray-800 dark:text-gray-200">{data.costSharePct}%</span>
                </div>
              </div>
            </div>
          );
        })}
      </div>

      {/* Fleet Overview Stats */}
      <div className="grid grid-cols-3 gap-4">
        <div className="bg-white dark:bg-gray-800 p-4 rounded-xl border border-gray-200 dark:border-gray-700 shadow-sm flex items-center justify-between">
          <div>
            <span className="text-xs text-gray-500 dark:text-gray-400 uppercase font-semibold">Agents Online</span>
            <p className="text-2xl font-bold text-emerald-600 dark:text-emerald-400">{fleet?.totalAgentsOnline || 0}</p>
          </div>
          <CheckCircle className="w-8 h-8 text-emerald-500/30" />
        </div>
        <div className="bg-white dark:bg-gray-800 p-4 rounded-xl border border-gray-200 dark:border-gray-700 shadow-sm flex items-center justify-between">
          <div>
            <span className="text-xs text-gray-500 dark:text-gray-400 uppercase font-semibold">Agents Stale (&gt;120s)</span>
            <p className="text-2xl font-bold text-amber-500 dark:text-amber-400">{fleet?.totalAgentsStale || 0}</p>
          </div>
          <AlertTriangle className="w-8 h-8 text-amber-500/30" />
        </div>
        <div className="bg-white dark:bg-gray-800 p-4 rounded-xl border border-gray-200 dark:border-gray-700 shadow-sm flex items-center justify-between">
          <div>
            <span className="text-xs text-gray-500 dark:text-gray-400 uppercase font-semibold">Agents Revoked</span>
            <p className="text-2xl font-bold text-red-500 dark:text-red-400">{fleet?.totalAgentsRevoked || 0}</p>
          </div>
          <Lock className="w-8 h-8 text-red-500/30" />
        </div>
      </div>

      {/* Edge Agent Fleet Table */}
      <div className="bg-white dark:bg-gray-800 border border-gray-200 dark:border-gray-700 rounded-xl shadow-sm overflow-hidden">
        <div className="px-5 py-4 border-b border-gray-200 dark:border-gray-700 flex items-center justify-between">
          <h2 className="text-base font-semibold text-gray-900 dark:text-white flex items-center gap-2">
            <Server className="w-5 h-5 text-indigo-500" />
            Hybrid Edge Agent Fleet
          </h2>
          <span className="text-xs text-gray-500 dark:text-gray-400">
            {fleet?.edgeAgents?.length || 0} agents enrolled
          </span>
        </div>

        <div className="overflow-x-auto">
          <table className="min-w-full divide-y divide-gray-200 dark:divide-gray-700 text-sm">
            <thead className="bg-gray-50 dark:bg-gray-900/50 text-gray-500 dark:text-gray-400 text-xs uppercase tracking-wider text-left">
              <tr>
                <th className="px-5 py-3">Agent Identifier</th>
                <th className="px-5 py-3">Site / Datacenter</th>
                <th className="px-5 py-3">Tunnel Status</th>
                <th className="px-5 py-3">Backends</th>
                <th className="px-5 py-3">CPU / Memory</th>
                <th className="px-5 py-3">Last Heartbeat</th>
                <th className="px-5 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200 dark:divide-gray-700 text-gray-800 dark:text-gray-200">
              {(!fleet?.edgeAgents || fleet.edgeAgents.length === 0) ? (
                <tr>
                  <td colSpan="7" className="px-5 py-8 text-center text-gray-500 dark:text-gray-400">
                    No hybrid edge agents registered. Click "Register Edge Agent" to enroll your first on-premises or private VPC site.
                  </td>
                </tr>
              ) : (
                fleet.edgeAgents.map((ag) => (
                  <tr key={ag.agentIdentifier} className="hover:bg-gray-50 dark:hover:bg-gray-700/50">
                    <td className="px-5 py-3.5 font-mono text-xs font-semibold text-indigo-600 dark:text-indigo-400">
                      <div>{ag.agentIdentifier}</div>
                      <div className="text-xs font-normal text-gray-500 dark:text-gray-400 font-sans">{ag.name}</div>
                    </td>
                    <td className="px-5 py-3.5">
                      <span className="inline-flex items-center gap-1.5 px-2 py-0.5 rounded text-xs bg-gray-100 dark:bg-gray-700 font-mono">
                        {ag.siteLabel}
                      </span>
                    </td>
                    <td className="px-5 py-3.5">
                      <span
                        className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-semibold ${
                          ag.status === 'ONLINE'
                            ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-900/40 dark:text-emerald-300'
                            : ag.status === 'STALE'
                            ? 'bg-amber-100 text-amber-800 dark:bg-amber-900/40 dark:text-amber-300'
                            : 'bg-red-100 text-red-800 dark:bg-red-900/40 dark:text-red-300'
                        }`}
                      >
                        {ag.status}
                      </span>
                    </td>
                    <td className="px-5 py-3.5 font-medium">
                      {ag.localBackendsCount || 0} nodes
                    </td>
                    <td className="px-5 py-3.5 text-xs text-gray-500 dark:text-gray-400">
                      <div>CPU: {ag.cpuUtilizationPct ? `${ag.cpuUtilizationPct}%` : 'N/A'}</div>
                      <div>Mem: {ag.memoryUtilizationPct ? `${ag.memoryUtilizationPct}%` : 'N/A'}</div>
                    </td>
                    <td className="px-5 py-3.5 text-xs text-gray-500 dark:text-gray-400">
                      {ag.lastHeartbeatAt ? new Date(ag.lastHeartbeatAt).toLocaleTimeString() : 'Never'}
                    </td>
                    <td className="px-5 py-3.5 text-right">
                      {ag.status !== 'REVOKED' ? (
                        <button
                          onClick={() => handleRevoke(ag.agentIdentifier)}
                          disabled={revokingId === ag.agentIdentifier}
                          className="px-2.5 py-1 text-xs font-medium text-red-600 bg-red-50 hover:bg-red-100 rounded border border-red-200 dark:bg-red-900/20 dark:border-red-800 dark:text-red-400"
                        >
                          {revokingId === ag.agentIdentifier ? 'Revoking...' : 'Revoke'}
                        </button>
                      ) : (
                        <span className="text-xs text-gray-400 italic">Revoked</span>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Register Modal */}
      {showRegisterModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="bg-white dark:bg-gray-800 border border-gray-200 dark:border-gray-700 rounded-xl shadow-xl max-w-xl w-full p-6 space-y-4">
            {!registeredAgent ? (
              <>
                <div className="flex items-center justify-between border-b pb-3 dark:border-gray-700">
                  <h3 className="text-lg font-bold text-gray-900 dark:text-white flex items-center gap-2">
                    <Plus className="w-5 h-5 text-indigo-500" />
                    Register New Hybrid Edge Agent
                  </h3>
                  <button
                    onClick={closeRegisterModal}
                    className="text-gray-400 hover:text-gray-600 text-lg font-bold"
                  >
                    &times;
                  </button>
                </div>
                <form onSubmit={handleRegister} className="space-y-4">
                  <div>
                    <label className="block text-xs font-semibold text-gray-700 dark:text-gray-300 uppercase mb-1">
                      Agent Name
                    </label>
                    <input
                      type="text"
                      required
                      placeholder="e.g. dc-us-west-primary"
                      value={regName}
                      onChange={(e) => setRegName(e.target.value)}
                      className="w-full px-3 py-2 text-sm border rounded-lg dark:bg-gray-700 dark:border-gray-600 dark:text-white"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-gray-700 dark:text-gray-300 uppercase mb-1">
                      Site / Datacenter Label
                    </label>
                    <input
                      type="text"
                      required
                      placeholder="e.g. equinix-sv5-rack4"
                      value={regSite}
                      onChange={(e) => setRegSite(e.target.value)}
                      className="w-full px-3 py-2 text-sm border rounded-lg dark:bg-gray-700 dark:border-gray-600 dark:text-white"
                    />
                  </div>
                  <div className="flex justify-end gap-3 pt-3">
                    <button
                      type="button"
                      onClick={closeRegisterModal}
                      className="px-4 py-2 text-sm text-gray-600 bg-gray-100 rounded-lg hover:bg-gray-200 dark:bg-gray-700 dark:text-gray-300"
                    >
                      Cancel
                    </button>
                    <button
                      type="submit"
                      disabled={submitting}
                      className="px-4 py-2 text-sm font-semibold text-white bg-indigo-600 rounded-lg hover:bg-indigo-700"
                    >
                      {submitting ? 'Generating Token...' : 'Enroll Agent'}
                    </button>
                  </div>
                </form>
              </>
            ) : (
              <div className="space-y-4">
                <div className="flex items-center gap-2 text-emerald-600 dark:text-emerald-400 font-bold text-lg">
                  <CheckCircle className="w-6 h-6" />
                  Edge Agent Successfully Enrolled!
                </div>
                <p className="text-xs text-amber-700 dark:text-amber-400 bg-amber-50 dark:bg-amber-950/40 p-3 rounded border border-amber-200 dark:border-amber-800">
                  <strong>Save this secret token now.</strong> For zero-trust security, the raw token is only shown once and is stored as a SHA-256 hash in the database.
                </p>

                <div>
                  <label className="block text-xs font-semibold uppercase text-gray-600 dark:text-gray-400 mb-1">
                    Secret Agent Token
                  </label>
                  <div className="flex items-center gap-2">
                    <input
                      type="text"
                      readOnly
                      value={registeredAgent.rawToken}
                      className="w-full px-3 py-2 font-mono text-xs bg-gray-50 border rounded dark:bg-gray-900 dark:border-gray-700 dark:text-white"
                    />
                    <button
                      onClick={() => copyToClipboard(registeredAgent.rawToken, setCopiedToken)}
                      className="px-3 py-2 text-xs bg-indigo-50 text-indigo-700 rounded hover:bg-indigo-100 border border-indigo-200 flex items-center gap-1 dark:bg-indigo-900/30 dark:text-indigo-300 dark:border-indigo-800"
                    >
                      {copiedToken ? <Check className="w-4 h-4 text-emerald-600" /> : <Copy className="w-4 h-4" />}
                      {copiedToken ? 'Copied' : 'Copy'}
                    </button>
                  </div>
                </div>

                <div>
                  <label className="block text-xs font-semibold uppercase text-gray-600 dark:text-gray-400 mb-1 flex items-center gap-1">
                    <Terminal className="w-3.5 h-3.5" /> Ready-to-Run CLI Launch Command
                  </label>
                  <div className="relative">
                    <pre className="p-3 bg-gray-900 text-gray-100 rounded text-xs overflow-x-auto font-mono">
                      {registeredAgent.launchCommand}
                    </pre>
                    <button
                      onClick={() => copyToClipboard(registeredAgent.launchCommand, setCopiedCmd)}
                      className="absolute top-2 right-2 px-2 py-1 text-xs bg-gray-800 text-gray-300 rounded hover:bg-gray-700 flex items-center gap-1"
                    >
                      {copiedCmd ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
                      {copiedCmd ? 'Copied' : 'Copy'}
                    </button>
                  </div>
                </div>

                <div className="flex justify-end pt-3">
                  <button
                    onClick={closeRegisterModal}
                    className="px-4 py-2 text-sm font-semibold text-white bg-indigo-600 rounded-lg hover:bg-indigo-700"
                  >
                    Done
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
