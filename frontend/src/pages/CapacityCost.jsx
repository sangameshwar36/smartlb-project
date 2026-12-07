import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import capacityCostApi from '../api/capacityCostApi';
import {
  TrendingDown,
  TrendingUp,
  Cpu,
  Server,
  DollarSign,
  PieChart,
  Sliders,
  Sparkles,
  AlertTriangle,
  CheckCircle2,
  XCircle,
  RefreshCw,
  Layers,
  Globe,
  Clock,
  ArrowRight,
  ShieldCheck,
  Zap,
  Target,
  Plus,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const HORIZONS = [
  { value: 'FIVE_MINUTES', label: '5 Minutes' },
  { value: 'FIFTEEN_MINUTES', label: '15 Minutes' },
  { value: 'ONE_HOUR', label: '1 Hour' },
  { value: 'SIX_HOURS', label: '6 Hours' },
  { value: 'TWENTY_FOUR_HOURS', label: '24 Hours' },
];

const PROVIDERS = ['AWS', 'AZURE', 'GCP', 'SELF_HOSTED'];

const SCENARIOS = [
  { value: 'TRAFFIC_GROWTH', label: 'Traffic Surge (Scale Demand)' },
  { value: 'BACKEND_FAILURE', label: 'Replica Failure (Simulate Node Outage)' },
  { value: 'REGIONAL_FAILOVER', label: 'Regional Failover (Cross-Region Evacuation)' },
  { value: 'MIN_REPLICA_CHANGE', label: 'Tune Minimum Replicas' },
  { value: 'PROVIDER_MIGRATION', label: 'Multi-Cloud Migration' },
  { value: 'MEMORY_PRESSURE_SPIKE', label: 'Memory Pressure / Leak Spike' },
];

export const CapacityCost = () => {
  const { user } = useAuth();
  const tenantId = user?.activeTenantId || user?.tenantId || null;

  const [activeTab, setActiveTab] = useState('overview'); // overview, forecast, cost, simulation, recommendations, budgets
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  // 1. Inventory State
  const [overview, setOverview] = useState(null);
  const [resources, setResources] = useState([]);
  const [resRegionFilter, setResRegionFilter] = useState('');

  // 2. Forecast State
  const [selectedWebsiteId, setSelectedWebsiteId] = useState(1);
  const [selectedHorizon, setSelectedHorizon] = useState('ONE_HOUR');
  const [forecast, setForecast] = useState(null);

  // 3. Cost & Allocation State
  const [selectedProvider, setSelectedProvider] = useState('AWS');
  const [costRegion, setCostRegion] = useState('us-east-1');
  const [costEstimate, setCostEstimate] = useState(null);
  const [allocationMethod, setAllocationMethod] = useState('MEASURED_UTILIZATION');
  const [allocation, setAllocation] = useState(null);

  // 4. Simulation State
  const [simScenario, setSimScenario] = useState('TRAFFIC_GROWTH');
  const [simTrafficMultiplier, setSimTrafficMultiplier] = useState(1.5);
  const [simFailedCount, setSimFailedCount] = useState(1);
  const [simMinReplicas, setSimMinReplicas] = useState(3);
  const [simTargetProvider, setSimTargetProvider] = useState('AWS');
  const [simResult, setSimResult] = useState(null);
  const [simulating, setSimulating] = useState(false);

  // 5. Optimization Recommendations State
  const [recommendations, setRecommendations] = useState([]);
  const [scanning, setScanning] = useState(false);

  // 6. Budgets State
  const [budgets, setBudgets] = useState([]);
  const [showAddBudgetModal, setShowAddBudgetModal] = useState(false);
  const [newBudgetName, setNewBudgetName] = useState('');
  const [newBudgetLimit, setNewBudgetLimit] = useState('');
  const [newBudgetThreshold, setNewBudgetThreshold] = useState('80');
  const [newBudgetChannel, setNewBudgetChannel] = useState('EMAIL');

  const fetchOverviewAndInventory = async () => {
    try {
      setLoading(true);
      setError('');
      const [ovRes, resList] = await Promise.all([
        capacityCostApi.getInventoryOverview(tenantId),
        capacityCostApi.listResources({ tenantId, region: resRegionFilter || undefined }),
      ]);
      setOverview(ovRes.data);
      setResources(resList.data || []);
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to load infrastructure inventory');
    } finally {
      setLoading(false);
    }
  };

  const handleSyncInventory = async () => {
    try {
      setLoading(true);
      await capacityCostApi.syncInventory(tenantId);
      setSuccessMsg('Inventory successfully reconciled with live infrastructure!');
      fetchOverviewAndInventory();
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to reconcile inventory');
    } finally {
      setLoading(false);
    }
  };

  const fetchForecast = async () => {
    if (!selectedWebsiteId) return;
    try {
      setLoading(true);
      setError('');
      const res = await capacityCostApi.getCapacityForecast(selectedWebsiteId, selectedHorizon);
      setForecast(res.data);
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to load capacity forecast');
    } finally {
      setLoading(false);
    }
  };

  const fetchCostData = async () => {
    try {
      setLoading(true);
      setError('');
      const [estRes, allocRes] = await Promise.all([
        capacityCostApi.getCostEstimate({ tenantId, provider: selectedProvider, region: costRegion }),
        tenantId ? capacityCostApi.getCostAllocation({ tenantId, provider: selectedProvider, method: allocationMethod }) : Promise.resolve({ data: null }),
      ]);
      setCostEstimate(estRes.data);
      setAllocation(allocRes.data);
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to load cloud cost estimation');
    } finally {
      setLoading(false);
    }
  };

  const handleRunSimulation = async () => {
    try {
      setSimulating(true);
      setError('');
      const req = {
        websiteId: selectedWebsiteId,
        tenantId,
        scenarioType: simScenario,
        trafficMultiplier: simScenario === 'TRAFFIC_GROWTH' ? parseFloat(simTrafficMultiplier) : undefined,
        simulatedFailedBackendsCount: simScenario === 'BACKEND_FAILURE' ? parseInt(simFailedCount) : undefined,
        simulatedMinReplicas: simScenario === 'MIN_REPLICA_CHANGE' ? parseInt(simMinReplicas) : undefined,
        targetCloudProvider: simTargetProvider,
      };
      const res = await capacityCostApi.runSimulation(req);
      setSimResult(res.data);
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to execute capacity simulation');
    } finally {
      setSimulating(false);
    }
  };

  const fetchRecommendations = async () => {
    try {
      setLoading(true);
      setError('');
      const res = await capacityCostApi.getRecommendations({ tenantId });
      setRecommendations(res.data || []);
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to load cost recommendations');
    } finally {
      setLoading(false);
    }
  };

  const handleScanRecommendations = async () => {
    try {
      setScanning(true);
      setError('');
      const res = await capacityCostApi.scanRecommendations(tenantId);
      setRecommendations(res.data || []);
      setSuccessMsg('Cost optimization scan completed successfully!');
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to scan for cost optimizations');
    } finally {
      setScanning(false);
    }
  };

  const handleUpdateRecStatus = async (uuid, status) => {
    try {
      await capacityCostApi.updateRecommendationStatus(uuid, status);
      setSuccessMsg(`Recommendation marked as ${status}`);
      fetchRecommendations();
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to update recommendation');
    }
  };

  const fetchBudgets = async () => {
    try {
      setLoading(true);
      setError('');
      const res = await capacityCostApi.getBudgets(tenantId);
      setBudgets(res.data || []);
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to load budgets');
    } finally {
      setLoading(false);
    }
  };

  const handleCreateBudget = async (e) => {
    e.preventDefault();
    try {
      setLoading(true);
      await capacityCostApi.createBudget({
        tenantId,
        name: newBudgetName,
        monthlyLimit: parseFloat(newBudgetLimit),
        alertThresholdPercent: parseFloat(newBudgetThreshold),
        notificationChannel: newBudgetChannel,
      });
      setShowAddBudgetModal(false);
      setNewBudgetName('');
      setNewBudgetLimit('');
      setSuccessMsg('Budget limit configured successfully!');
      fetchBudgets();
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to create budget');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (activeTab === 'overview') fetchOverviewAndInventory();
    if (activeTab === 'forecast') fetchForecast();
    if (activeTab === 'cost') fetchCostData();
    if (activeTab === 'recommendations') fetchRecommendations();
    if (activeTab === 'budgets') fetchBudgets();
  }, [activeTab, tenantId]);

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-gray-900 flex items-center gap-2">
            <TrendingDown className="h-7 w-7 text-indigo-600" />
            Capacity Planning & Cost Optimization
          </h1>
          <p className="text-sm text-gray-500 mt-1">
            Predictive infrastructure capacity planning, multi-cloud FinOps cost intelligence, and What-If simulation modeling.
          </p>
        </div>
      </div>

      {error && <Alert type="error" message={error} onClose={() => setError('')} />}
      {successMsg && <Alert type="success" message={successMsg} onClose={() => setSuccessMsg('')} />}

      {/* Tabs */}
      <div className="border-b border-gray-200">
        <nav className="flex space-x-6 overflow-x-auto" aria-label="Tabs">
          {[
            { id: 'overview', name: 'Infrastructure Inventory', icon: Server },
            { id: 'forecast', name: 'Capacity Forecast', icon: TrendingUp },
            { id: 'cost', name: 'Cost & Allocation', icon: DollarSign },
            { id: 'simulation', name: 'What-If Simulator', icon: Sliders },
            { id: 'recommendations', name: 'Optimization Center', icon: Sparkles },
            { id: 'budgets', name: 'Budget Management', icon: PieChart },
          ].map((tab) => {
            const Icon = tab.icon;
            const isActive = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                onClick={() => setActiveTab(tab.id)}
                className={`py-3 px-1 border-b-2 font-medium text-sm flex items-center gap-2 whitespace-nowrap transition-colors ${
                  isActive
                    ? 'border-indigo-600 text-indigo-600'
                    : 'border-transparent text-gray-500 hover:text-gray-700 hover:border-gray-300'
                }`}
              >
                <Icon className={`h-4 w-4 ${isActive ? 'text-indigo-600' : 'text-gray-400'}`} />
                {tab.name}
              </button>
            );
          })}
        </nav>
      </div>

      {/* TAB 1: OVERVIEW & INVENTORY */}
      {activeTab === 'overview' && (
        <div className="space-y-6">
          <div className="flex justify-end">
            <button
              onClick={handleSyncInventory}
              disabled={loading}
              className="inline-flex items-center gap-2 px-4 py-2 border border-gray-300 shadow-sm text-sm font-medium rounded-md text-gray-700 bg-white hover:bg-gray-50"
            >
              <RefreshCw className={`h-4 w-4 text-gray-500 ${loading ? 'animate-spin' : ''}`} />
              Reconcile Live Inventory
            </button>
          </div>

          {overview && (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Total Resources</span>
                <div className="mt-2 flex items-baseline justify-between">
                  <span className="text-3xl font-bold text-gray-900">{overview.totalRegisteredResources}</span>
                  <span className="text-xs text-green-600 bg-green-50 px-2 py-0.5 rounded font-medium">
                    {overview.activeResources} Active
                  </span>
                </div>
                {overview.staleTelemetryResources > 0 && (
                  <p className="mt-2 text-xs text-amber-600 flex items-center gap-1">
                    <AlertTriangle className="h-3 w-3" /> {overview.staleTelemetryResources} stale telemetry warnings
                  </p>
                )}
              </div>

              <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Allocated CPU</span>
                <div className="mt-2 flex items-baseline justify-between">
                  <span className="text-3xl font-bold text-gray-900">{overview.allocatedCpuCores} vCPU</span>
                  <span className="text-xs text-gray-500 font-medium">
                    Avg {overview.averageObservedCpuPercent}% util
                  </span>
                </div>
                <div className="w-full bg-gray-100 rounded-full h-1.5 mt-3 overflow-hidden">
                  <div
                    className={`h-1.5 rounded-full ${overview.averageObservedCpuPercent > 80 ? 'bg-red-500' : 'bg-indigo-600'}`}
                    style={{ width: `${Math.min(100, overview.averageObservedCpuPercent)}%` }}
                  />
                </div>
              </div>

              <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Allocated Memory</span>
                <div className="mt-2 flex items-baseline justify-between">
                  <span className="text-3xl font-bold text-gray-900">
                    {(overview.allocatedMemoryMb / 1024).toFixed(1)} GB
                  </span>
                  <span className="text-xs text-gray-500 font-medium">
                    Avg {overview.averageObservedMemoryPercent}% util
                  </span>
                </div>
                <div className="w-full bg-gray-100 rounded-full h-1.5 mt-3 overflow-hidden">
                  <div
                    className={`h-1.5 rounded-full ${overview.averageObservedMemoryPercent > 80 ? 'bg-red-500' : 'bg-blue-600'}`}
                    style={{ width: `${Math.min(100, overview.averageObservedMemoryPercent)}%` }}
                  />
                </div>
              </div>

              <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Allocated Storage</span>
                <div className="mt-2 flex items-baseline justify-between">
                  <span className="text-3xl font-bold text-gray-900">{overview.allocatedStorageGb} GB</span>
                  <span className="text-xs text-gray-400 font-medium">Block & Object</span>
                </div>
              </div>
            </div>
          )}

          {/* Resources Table */}
          <div className="bg-white border border-gray-200 rounded-lg shadow-sm overflow-hidden">
            <div className="px-6 py-4 border-b border-gray-200 flex items-center justify-between">
              <h3 className="text-base font-semibold text-gray-900">Tracked Physical & Virtual Resources</h3>
              <span className="text-xs text-gray-500">{resources.length} resources discovered</span>
            </div>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-gray-200 text-sm">
                <thead className="bg-gray-50 text-gray-500 text-xs uppercase tracking-wider">
                  <tr>
                    <th className="px-6 py-3 text-left">Resource Name</th>
                    <th className="px-6 py-3 text-left">Type & Provider</th>
                    <th className="px-6 py-3 text-left">Region</th>
                    <th className="px-6 py-3 text-left">Allocated Specs</th>
                    <th className="px-6 py-3 text-left">Observed CPU</th>
                    <th className="px-6 py-3 text-left">Observed Memory</th>
                    <th className="px-6 py-3 text-left">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-200">
                  {resources.length === 0 ? (
                    <tr>
                      <td colSpan="7" className="px-6 py-8 text-center text-gray-400">
                        No infrastructure resources discovered. Click "Reconcile Live Inventory" to synchronize.
                      </td>
                    </tr>
                  ) : (
                    resources.map((res) => (
                      <tr key={res.id || res.resourceUuid} className="hover:bg-gray-50">
                        <td className="px-6 py-4 font-medium text-gray-900">
                          {res.name}
                          <div className="text-xs text-gray-400">{res.instanceIdentifier || res.resourceUuid}</div>
                        </td>
                        <td className="px-6 py-4 text-gray-600">
                          <span className="font-medium">{res.resourceType}</span>
                          <span className="text-xs text-gray-400 block">{res.provider}</span>
                        </td>
                        <td className="px-6 py-4 text-gray-600">{res.region}</td>
                        <td className="px-6 py-4 text-gray-600">
                          {res.allocatedCpuCores} vCPU / {res.allocatedMemoryMb} MB
                        </td>
                        <td className="px-6 py-4 text-gray-600">
                          {res.observedCpuPercent != null ? `${res.observedCpuPercent}%` : 'N/A'}
                        </td>
                        <td className="px-6 py-4 text-gray-600">
                          {res.observedMemoryPercent != null ? `${res.observedMemoryPercent}%` : 'N/A'}
                        </td>
                        <td className="px-6 py-4">
                          <span
                            className={`inline-flex items-center px-2 py-0.5 rounded text-xs font-medium ${
                              res.status === 'ACTIVE'
                                ? 'bg-green-100 text-green-800'
                                : res.status === 'STALE_TELEMETRY'
                                ? 'bg-amber-100 text-amber-800'
                                : 'bg-gray-100 text-gray-800'
                            }`}
                          >
                            {res.status}
                          </span>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* TAB 2: CAPACITY FORECAST */}
      {activeTab === 'forecast' && (
        <div className="space-y-6">
          <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm flex flex-wrap items-center justify-between gap-4">
            <div className="flex items-center gap-4">
              <div>
                <label className="text-xs font-medium text-gray-500 uppercase">Website ID</label>
                <input
                  type="number"
                  value={selectedWebsiteId}
                  onChange={(e) => setSelectedWebsiteId(e.target.value)}
                  className="mt-1 block w-28 px-3 py-1.5 border border-gray-300 rounded-md text-sm"
                />
              </div>

              <div>
                <label className="text-xs font-medium text-gray-500 uppercase">Forecast Horizon</label>
                <select
                  value={selectedHorizon}
                  onChange={(e) => setSelectedHorizon(e.target.value)}
                  className="mt-1 block px-3 py-1.5 border border-gray-300 rounded-md text-sm"
                >
                  {HORIZONS.map((h) => (
                    <option key={h.value} value={h.value}>
                      {h.label}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <button
              onClick={fetchForecast}
              disabled={loading}
              className="inline-flex items-center gap-2 px-4 py-2 bg-indigo-600 text-white rounded-md text-sm font-medium hover:bg-indigo-700 shadow-sm"
            >
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
              Generate Forecast
            </button>
          </div>

          {forecast && (
            <div className="space-y-6">
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                  <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Demand RPS</span>
                  <div className="mt-2 text-2xl font-bold text-gray-900">
                    {forecast.expectedDemandRps.toFixed(1)} RPS
                  </div>
                  <span className="text-xs text-gray-500">Peak: {forecast.peakDemandRps.toFixed(1)} RPS</span>
                </div>

                <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                  <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Capacity Headroom</span>
                  <div className="mt-2 text-2xl font-bold text-gray-900">
                    {forecast.capacityHeadroomPercent != null ? `${forecast.capacityHeadroomPercent.toFixed(1)}%` : 'N/A'}
                  </div>
                  <span className="text-xs text-gray-500">
                    Avail: {forecast.measuredAvailableCapacityRps != null ? `${forecast.measuredAvailableCapacityRps} RPS` : 'N/A'}
                  </span>
                </div>

                <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                  <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Required Replicas</span>
                  <div className="mt-2 text-2xl font-bold text-gray-900">
                    {forecast.requiredInstances} Replicas
                  </div>
                  <span className="text-xs text-gray-500">Current: {forecast.currentHealthyInstances} Active</span>
                </div>

                <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                  <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Overload Risk</span>
                  <div className="mt-2">
                    <span
                      className={`inline-flex items-center px-2.5 py-1 rounded text-sm font-semibold ${
                        forecast.overloadRisk === 'LOW'
                          ? 'bg-green-100 text-green-800'
                          : forecast.overloadRisk === 'MODERATE'
                          ? 'bg-yellow-100 text-yellow-800'
                          : forecast.overloadRisk === 'HIGH'
                          ? 'bg-orange-100 text-orange-800'
                          : 'bg-red-100 text-red-800'
                      }`}
                    >
                      {forecast.overloadRisk}
                    </span>
                  </div>
                  <span className="text-xs text-gray-400 mt-1 block">Confidence: {forecast.confidence}</span>
                </div>
              </div>

              {/* Forecast Notes */}
              {forecast.analysisNotes && forecast.analysisNotes.length > 0 && (
                <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                  <h4 className="text-sm font-semibold text-gray-900 mb-3 flex items-center gap-2">
                    <Clock className="h-4 w-4 text-indigo-600" /> Multi-Horizon Capacity Assessment Notes
                  </h4>
                  <ul className="space-y-1.5 text-xs text-gray-600 list-disc list-inside">
                    {forecast.analysisNotes.map((note, idx) => (
                      <li key={idx}>{note}</li>
                    ))}
                  </ul>
                </div>
              )}
            </div>
          )}
        </div>
      )}

      {/* TAB 3: COST & ALLOCATION */}
      {activeTab === 'cost' && (
        <div className="space-y-6">
          <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm flex flex-wrap items-center justify-between gap-4">
            <div className="flex items-center gap-4">
              <div>
                <label className="text-xs font-medium text-gray-500 uppercase">Cloud Provider</label>
                <select
                  value={selectedProvider}
                  onChange={(e) => setSelectedProvider(e.target.value)}
                  className="mt-1 block px-3 py-1.5 border border-gray-300 rounded-md text-sm"
                >
                  {PROVIDERS.map((p) => (
                    <option key={p} value={p}>
                      {p}
                    </option>
                  ))}
                </select>
              </div>

              <div>
                <label className="text-xs font-medium text-gray-500 uppercase">Region</label>
                <input
                  type="text"
                  value={costRegion}
                  onChange={(e) => setCostRegion(e.target.value)}
                  className="mt-1 block w-32 px-3 py-1.5 border border-gray-300 rounded-md text-sm"
                />
              </div>

              <div>
                <label className="text-xs font-medium text-gray-500 uppercase">Allocation Model</label>
                <select
                  value={allocationMethod}
                  onChange={(e) => setAllocationMethod(e.target.value)}
                  className="mt-1 block px-3 py-1.5 border border-gray-300 rounded-md text-sm"
                >
                  <option value="MEASURED_UTILIZATION">Measured Utilization</option>
                  <option value="REQUEST_VOLUME_PROPORTIONAL">Request Volume Proportional</option>
                  <option value="DIRECT_OWNERSHIP">Direct Ownership</option>
                </select>
              </div>
            </div>

            <button
              onClick={fetchCostData}
              disabled={loading}
              className="inline-flex items-center gap-2 px-4 py-2 bg-indigo-600 text-white rounded-md text-sm font-medium hover:bg-indigo-700 shadow-sm"
            >
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
              Recalculate Cost
            </button>
          </div>

          {costEstimate && (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Monthly Projection</span>
                <div className="mt-2 text-3xl font-bold text-gray-900">
                  ${costEstimate.estimatedMonthlyCost.toFixed(2)}
                </div>
                <span className="text-xs text-gray-400">{costEstimate.currency} / month</span>
              </div>

              <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Daily Run-Rate</span>
                <div className="mt-2 text-3xl font-bold text-gray-900">
                  ${costEstimate.estimatedDailyCost.toFixed(2)}
                </div>
                <span className="text-xs text-gray-400">${costEstimate.estimatedHourlyCost.toFixed(2)} / hour</span>
              </div>

              <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Cost per 1M Requests</span>
                <div className="mt-2 text-3xl font-bold text-gray-900">
                  ${costEstimate.estimatedCostPerMillionRequests.toFixed(2)}
                </div>
                <span className="text-xs text-gray-400">Unit FinOps economics</span>
              </div>

              <div className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm">
                <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">Pricing Engine</span>
                <div className="mt-2 text-sm font-semibold text-gray-700">
                  {costEstimate.provider} ({costEstimate.region})
                </div>
                <span className="text-xs text-gray-400 mt-1 block">{costEstimate.pricingNote}</span>
              </div>
            </div>
          )}

          {/* Tenant Cost Allocation & Gross Margin */}
          {allocation && (
            <div className="bg-white p-6 rounded-lg border border-gray-200 shadow-sm space-y-4">
              <h3 className="text-base font-semibold text-gray-900 flex items-center gap-2">
                <PieChart className="h-5 w-5 text-indigo-600" />
                Tenant Cost Allocation & Margin Intelligence ({allocation.billingPeriod})
              </h3>
              <div className="grid grid-cols-1 md:grid-cols-3 gap-4 pt-2">
                <div className="p-4 bg-gray-50 rounded-lg">
                  <span className="text-xs text-gray-500 uppercase font-medium">Direct Infrastructure</span>
                  <div className="text-xl font-bold text-gray-900 mt-1">
                    ${allocation.directInfrastructureCost.toFixed(2)}
                  </div>
                </div>
                <div className="p-4 bg-gray-50 rounded-lg">
                  <span className="text-xs text-gray-500 uppercase font-medium">Shared Platform Allocation</span>
                  <div className="text-xl font-bold text-gray-900 mt-1">
                    ${allocation.sharedInfrastructureCost.toFixed(2)}
                  </div>
                </div>
                <div className="p-4 bg-indigo-50 rounded-lg">
                  <span className="text-xs text-indigo-700 uppercase font-medium">Estimated Gross Margin</span>
                  <div className="text-xl font-bold text-indigo-900 mt-1">
                    {allocation.estimatedGrossMarginPercent.toFixed(1)}% (${allocation.estimatedGrossMargin.toFixed(2)})
                  </div>
                </div>
              </div>
            </div>
          )}
        </div>
      )}

      {/* TAB 4: WHAT-IF SIMULATOR */}
      {activeTab === 'simulation' && (
        <div className="space-y-6">
          <div className="bg-white p-6 rounded-lg border border-gray-200 shadow-sm space-y-6">
            <h3 className="text-base font-semibold text-gray-900 flex items-center gap-2">
              <Sliders className="h-5 w-5 text-indigo-600" />
              Memory-Only Capacity & Cost Scenario Modeling
            </h3>
            <p className="text-xs text-gray-500">
              Model traffic spikes, replica failures, and regional failovers in isolated memory without touching production configurations.
            </p>

            <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
              <div>
                <label className="text-xs font-semibold text-gray-700 uppercase">Scenario Type</label>
                <select
                  value={simScenario}
                  onChange={(e) => setSimScenario(e.target.value)}
                  className="mt-1 block w-full px-3 py-2 border border-gray-300 rounded-md text-sm"
                >
                  {SCENARIOS.map((s) => (
                    <option key={s.value} value={s.value}>
                      {s.label}
                    </option>
                  ))}
                </select>
              </div>

              {simScenario === 'TRAFFIC_GROWTH' && (
                <div>
                  <label className="text-xs font-semibold text-gray-700 uppercase">
                    Traffic Multiplier: {simTrafficMultiplier}x
                  </label>
                  <input
                    type="range"
                    min="1.0"
                    max="5.0"
                    step="0.1"
                    value={simTrafficMultiplier}
                    onChange={(e) => setSimTrafficMultiplier(e.target.value)}
                    className="mt-2 w-full"
                  />
                </div>
              )}

              {simScenario === 'BACKEND_FAILURE' && (
                <div>
                  <label className="text-xs font-semibold text-gray-700 uppercase">Failed Replicas Count</label>
                  <input
                    type="number"
                    min="1"
                    max="10"
                    value={simFailedCount}
                    onChange={(e) => setSimFailedCount(e.target.value)}
                    className="mt-1 block w-full px-3 py-2 border border-gray-300 rounded-md text-sm"
                  />
                </div>
              )}

              {simScenario === 'MIN_REPLICA_CHANGE' && (
                <div>
                  <label className="text-xs font-semibold text-gray-700 uppercase">Target Minimum Replicas</label>
                  <input
                    type="number"
                    min="1"
                    max="20"
                    value={simMinReplicas}
                    onChange={(e) => setSimMinReplicas(e.target.value)}
                    className="mt-1 block w-full px-3 py-2 border border-gray-300 rounded-md text-sm"
                  />
                </div>
              )}

              <div>
                <label className="text-xs font-semibold text-gray-700 uppercase">Target Cloud Provider</label>
                <select
                  value={simTargetProvider}
                  onChange={(e) => setSimTargetProvider(e.target.value)}
                  className="mt-1 block w-full px-3 py-2 border border-gray-300 rounded-md text-sm"
                >
                  {PROVIDERS.map((p) => (
                    <option key={p} value={p}>
                      {p}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className="pt-2 flex justify-end">
              <button
                onClick={handleRunSimulation}
                disabled={simulating}
                className="inline-flex items-center gap-2 px-5 py-2.5 bg-indigo-600 text-white rounded-md text-sm font-medium hover:bg-indigo-700 shadow-sm"
              >
                <Zap className={`h-4 w-4 ${simulating ? 'animate-spin' : ''}`} />
                {simulating ? 'Simulating Scenario...' : 'Execute What-If Simulation'}
              </button>
            </div>
          </div>

          {/* Simulation Results */}
          {simResult && (
            <div className="bg-white p-6 rounded-lg border border-gray-200 shadow-sm space-y-6">
              <div className="flex items-center justify-between">
                <div>
                  <span className="text-xs font-semibold text-indigo-600 uppercase tracking-wider">Simulation Result</span>
                  <h4 className="text-lg font-bold text-gray-900">{simResult.scenarioDescription}</h4>
                </div>
                <span
                  className={`px-3 py-1 rounded text-xs font-semibold ${
                    simResult.overloadRisk === 'LOW'
                      ? 'bg-green-100 text-green-800'
                      : simResult.overloadRisk === 'MODERATE'
                      ? 'bg-yellow-100 text-yellow-800'
                      : 'bg-red-100 text-red-800'
                  }`}
                >
                  Risk: {simResult.overloadRisk}
                </span>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                <div className="p-4 bg-gray-50 rounded-lg">
                  <span className="text-xs text-gray-500 uppercase">Projected Demand</span>
                  <div className="text-xl font-bold text-gray-900 mt-1">
                    {simResult.projectedDemandRps.toFixed(1)} RPS
                  </div>
                  <span className="text-xs text-gray-400">Capacity: {simResult.projectedCapacityRps.toFixed(1)} RPS</span>
                </div>

                <div className="p-4 bg-gray-50 rounded-lg">
                  <span className="text-xs text-gray-500 uppercase">Projected Headroom</span>
                  <div className="text-xl font-bold text-gray-900 mt-1">
                    {simResult.projectedHeadroomPercent.toFixed(1)}%
                  </div>
                </div>

                <div className="p-4 bg-gray-50 rounded-lg">
                  <span className="text-xs text-gray-500 uppercase">Replicas Delta</span>
                  <div className="text-xl font-bold text-gray-900 mt-1">
                    {simResult.baselineInstances} → {simResult.projectedInstances}
                  </div>
                </div>

                <div className="p-4 bg-gray-50 rounded-lg">
                  <span className="text-xs text-gray-500 uppercase">Monthly Cost Delta</span>
                  <div className="text-xl font-bold text-gray-900 mt-1">
                    ${simResult.costDifference.toFixed(2)}
                  </div>
                  <span className="text-xs text-gray-400">Total: ${simResult.estimatedMonthlyCostProjected.toFixed(2)}</span>
                </div>
              </div>

              {simResult.expectedScalingActions && (
                <div className="p-4 bg-indigo-50 border border-indigo-100 rounded-lg text-xs text-indigo-900">
                  <span className="font-semibold block mb-1">Expected Auto-Scaling Reaction:</span>
                  {simResult.expectedScalingActions}
                </div>
              )}
            </div>
          )}
        </div>
      )}

      {/* TAB 5: OPTIMIZATION CENTER */}
      {activeTab === 'recommendations' && (
        <div className="space-y-6">
          <div className="flex justify-between items-center">
            <div>
              <h3 className="text-base font-semibold text-gray-900">Explainable Rightsizing & Cost Optimization</h3>
              <p className="text-xs text-gray-500">
                Opportunities identified by telemetry patterns guarded by SLO error budgets.
              </p>
            </div>
            <button
              onClick={handleScanRecommendations}
              disabled={scanning}
              className="inline-flex items-center gap-2 px-4 py-2 bg-indigo-600 text-white rounded-md text-sm font-medium hover:bg-indigo-700 shadow-sm"
            >
              <Sparkles className={`h-4 w-4 ${scanning ? 'animate-spin' : ''}`} />
              {scanning ? 'Scanning...' : 'Scan Fleet Opportunities'}
            </button>
          </div>

          <div className="grid grid-cols-1 gap-4">
            {recommendations.length === 0 ? (
              <div className="bg-white p-8 rounded-lg border border-gray-200 text-center text-gray-500">
                <CheckCircle2 className="h-8 w-8 text-green-500 mx-auto mb-2" />
                Infrastructure is currently rightsized. No active optimization opportunities detected.
              </div>
            ) : (
              recommendations.map((rec) => (
                <div
                  key={rec.id || rec.recommendationUuid}
                  className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm space-y-3"
                >
                  <div className="flex items-start justify-between">
                    <div>
                      <span className="text-xs font-semibold text-indigo-600 uppercase tracking-wider">
                        {rec.category}
                      </span>
                      <h4 className="text-base font-bold text-gray-900 mt-0.5">{rec.affectedResource}</h4>
                    </div>
                    <div className="text-right">
                      <span className="text-lg font-bold text-green-600">
                        +${rec.estimatedMonthlySavings.toFixed(2)} / mo
                      </span>
                      <span className="text-xs text-gray-400 block">Est. Monthly Savings</span>
                    </div>
                  </div>

                  <p className="text-xs text-gray-600">{rec.reason}</p>

                  <div className="grid grid-cols-1 md:grid-cols-2 gap-3 text-xs bg-gray-50 p-3 rounded border border-gray-100">
                    <div>
                      <span className="text-gray-400 block">Current Configuration:</span>
                      <span className="font-medium text-gray-700">{rec.currentConfiguration}</span>
                    </div>
                    <div>
                      <span className="text-gray-400 block">Suggested Rightsizing:</span>
                      <span className="font-medium text-indigo-600">{rec.suggestedConfiguration}</span>
                    </div>
                  </div>

                  <div className="flex items-center justify-between pt-2">
                    <span className="text-xs text-gray-400">
                      Reliability Risk: <strong className="text-gray-700">{rec.reliabilityRisk}</strong> | Approval:{' '}
                      <strong className="text-gray-700">{rec.requiredApprovalLevel}</strong>
                    </span>

                    {rec.status === 'OPEN' && (
                      <div className="flex gap-2">
                        <button
                          onClick={() => handleUpdateRecStatus(rec.recommendationUuid, 'DISMISSED')}
                          className="px-3 py-1 border border-gray-300 text-gray-700 rounded text-xs hover:bg-gray-50"
                        >
                          Dismiss
                        </button>
                        <button
                          onClick={() => handleUpdateRecStatus(rec.recommendationUuid, 'APPROVED')}
                          className="px-3 py-1 bg-indigo-600 text-white rounded text-xs hover:bg-indigo-700"
                        >
                          Approve Rightsizing
                        </button>
                      </div>
                    )}
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      )}

      {/* TAB 6: BUDGET MANAGEMENT */}
      {activeTab === 'budgets' && (
        <div className="space-y-6">
          <div className="flex justify-between items-center">
            <div>
              <h3 className="text-base font-semibold text-gray-900">Infrastructure Cost Budgets</h3>
              <p className="text-xs text-gray-500">
                Track monthly spending limits with proactive automated threshold alerts.
              </p>
            </div>
            <button
              onClick={() => setShowAddBudgetModal(true)}
              className="inline-flex items-center gap-2 px-4 py-2 bg-indigo-600 text-white rounded-md text-sm font-medium hover:bg-indigo-700 shadow-sm"
            >
              <Plus className="h-4 w-4" />
              Configure Budget
            </button>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {budgets.length === 0 ? (
              <div className="col-span-2 bg-white p-8 rounded-lg border border-gray-200 text-center text-gray-400">
                No active budgets configured. Click "Configure Budget" to establish spending thresholds.
              </div>
            ) : (
              budgets.map((b) => (
                <div key={b.budgetId} className="bg-white p-5 rounded-lg border border-gray-200 shadow-sm space-y-3">
                  <div className="flex items-center justify-between">
                    <h4 className="text-sm font-bold text-gray-900">{b.name}</h4>
                    <span
                      className={`px-2 py-0.5 rounded text-xs font-semibold ${
                        b.status === 'HEALTHY'
                          ? 'bg-green-100 text-green-800'
                          : b.status === 'AT_RISK'
                          ? 'bg-yellow-100 text-yellow-800'
                          : 'bg-red-100 text-red-800'
                      }`}
                    >
                      {b.status}
                    </span>
                  </div>

                  <div className="flex items-baseline justify-between text-xs text-gray-500">
                    <span>
                      Spend: <strong>${b.currentSpend.toFixed(2)}</strong>
                    </span>
                    <span>
                      Limit: <strong>${b.monthlyLimit.toFixed(2)}</strong>
                    </span>
                  </div>

                  <div className="w-full bg-gray-100 rounded-full h-2 overflow-hidden">
                    <div
                      className={`h-2 rounded-full ${
                        b.consumptionPercent > 100
                          ? 'bg-red-500'
                          : b.consumptionPercent > 80
                          ? 'bg-amber-500'
                          : 'bg-indigo-600'
                      }`}
                      style={{ width: `${Math.min(100, b.consumptionPercent)}%` }}
                    />
                  </div>

                  <div className="flex items-center justify-between text-xs text-gray-400">
                    <span>Forecast: ${b.forecastedSpend.toFixed(2)}</span>
                    <span>Alert at {b.alertThresholdPercent}%</span>
                  </div>
                </div>
              ))
            )}
          </div>

          {/* Add Budget Modal */}
          {showAddBudgetModal && (
            <Modal isOpen={showAddBudgetModal} onClose={() => setShowAddBudgetModal(false)} title="Configure Cost Budget">
              <form onSubmit={handleCreateBudget} className="space-y-4">
                <div>
                  <label className="text-xs font-semibold text-gray-700 uppercase">Budget Name</label>
                  <input
                    type="text"
                    required
                    value={newBudgetName}
                    onChange={(e) => setNewBudgetName(e.target.value)}
                    placeholder="e.g. Production Operations Budget"
                    className="mt-1 block w-full px-3 py-2 border border-gray-300 rounded-md text-sm"
                  />
                </div>

                <div>
                  <label className="text-xs font-semibold text-gray-700 uppercase">Monthly Limit ($)</label>
                  <input
                    type="number"
                    step="0.01"
                    required
                    value={newBudgetLimit}
                    onChange={(e) => setNewBudgetLimit(e.target.value)}
                    placeholder="500.00"
                    className="mt-1 block w-full px-3 py-2 border border-gray-300 rounded-md text-sm"
                  />
                </div>

                <div>
                  <label className="text-xs font-semibold text-gray-700 uppercase">Alert Threshold (%)</label>
                  <input
                    type="number"
                    min="1"
                    max="100"
                    value={newBudgetThreshold}
                    onChange={(e) => setNewBudgetThreshold(e.target.value)}
                    className="mt-1 block w-full px-3 py-2 border border-gray-300 rounded-md text-sm"
                  />
                </div>

                <div className="flex justify-end gap-2 pt-4">
                  <button
                    type="button"
                    onClick={() => setShowAddBudgetModal(false)}
                    className="px-4 py-2 border border-gray-300 rounded-md text-sm font-medium text-gray-700 hover:bg-gray-50"
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    disabled={loading}
                    className="px-4 py-2 bg-indigo-600 text-white rounded-md text-sm font-medium hover:bg-indigo-700 shadow-sm"
                  >
                    Create Budget
                  </button>
                </div>
              </form>
            </Modal>
          )}
        </div>
      )}
    </div>
  );
};

export default CapacityCost;

