import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import CapacityCost from '../pages/CapacityCost';
import * as AuthContext from '../context/AuthContext';
import capacityCostApi from '../api/capacityCostApi';

vi.mock('../api/capacityCostApi');

describe('CapacityCost Page Component', () => {
  const mockOverview = {
    totalRegisteredResources: 4,
    activeResources: 4,
    staleTelemetryResources: 0,
    allocatedCpuCores: 8.0,
    allocatedMemoryMb: 16384,
    allocatedStorageGb: 100,
    averageObservedCpuPercent: 28.5,
    averageObservedMemoryPercent: 42.0,
    resourcesByRegion: { 'us-east-1': 4 },
    resourcesByType: { CONTAINER: 4 },
    resourcesByProvider: { AWS: 4 },
    staleTelemetryWarnings: [],
  };

  const mockResources = [
    {
      id: 1,
      resourceUuid: 'res-c1',
      name: 'api-worker-1',
      instanceIdentifier: 'i-001',
      resourceType: 'CONTAINER',
      provider: 'AWS',
      region: 'us-east-1',
      allocatedCpuCores: 2.0,
      allocatedMemoryMb: 4096,
      observedCpuPercent: 25.0,
      observedMemoryPercent: 40.0,
      status: 'ACTIVE',
    },
  ];

  const mockForecast = {
    websiteId: 1,
    websiteDomain: 'api.smartlb.local',
    horizon: 'ONE_HOUR',
    expectedDemandRps: 65.0,
    peakDemandRps: 110.0,
    predictedRequests: 234000,
    currentHealthyInstances: 4,
    requiredInstances: 4,
    measuredAvailableCapacityRps: 600.0,
    capacityHeadroomPercent: 45.0,
    overloadRisk: 'LOW',
    confidence: 'HIGH',
    analysisNotes: ['All backend nodes operating below nominal 70% threshold.'],
  };

  const mockCostEstimate = {
    provider: 'AWS',
    region: 'us-east-1',
    estimatedHourlyCost: 0.35,
    estimatedDailyCost: 8.4,
    estimatedMonthlyCost: 252.0,
    estimatedCostPerMillionRequests: 1.45,
    currency: 'USD',
    pricingNote: 'Estimated on standard AWS on-demand rates.',
    costByCategory: { COMPUTE: 180.0, LOAD_BALANCING: 72.0 },
    items: [],
  };

  const mockAllocation = {
    tenantId: 1,
    tenantSlug: 'acme-corp',
    allocationMethod: 'MEASURED_UTILIZATION',
    billingPeriod: '2026-11',
    directInfrastructureCost: 180.0,
    sharedInfrastructureCost: 35.0,
    allocatedTotalCost: 215.0,
    estimatedCustomerCharge: 499.0,
    estimatedGrossMargin: 284.0,
    estimatedGrossMarginPercent: 56.9,
    currency: 'USD',
  };

  const mockSimulation = {
    scenarioType: 'TRAFFIC_GROWTH',
    scenarioDescription: 'What-If Simulation for Website: TRAFFIC_GROWTH',
    baselineInstances: 4,
    projectedInstances: 6,
    baselineCapacityRps: 600.0,
    projectedCapacityRps: 900.0,
    projectedDemandRps: 165.0,
    projectedHeadroomPercent: 42.0,
    overloadRisk: 'LOW',
    estimatedMonthlyCostBaseline: 252.0,
    estimatedMonthlyCostProjected: 378.0,
    costDifference: 126.0,
    currency: 'USD',
    expectedScalingActions: 'Auto-scaler would scale UP from 4 to 6 replicas',
  };

  const mockRecommendations = [
    {
      id: 1,
      recommendationUuid: 'rec-1',
      category: 'OVERPROVISIONED_COMPUTE',
      affectedResource: 'api-worker-idle',
      currentConfiguration: 'Allocated 4.0 vCPU',
      suggestedConfiguration: 'Downsize to 2.0 vCPU',
      reason: 'Average CPU utilization observed below 10%',
      estimatedMonthlySavings: 45.0,
      currency: 'USD',
      reliabilityRisk: 'LOW',
      requiredApprovalLevel: 'TENANT_ADMIN',
      status: 'OPEN',
    },
  ];

  const mockBudgets = [
    {
      budgetId: 1,
      name: 'Production Operations Budget',
      monthlyLimit: 500.0,
      currentSpend: 215.0,
      forecastedSpend: 252.0,
      consumptionPercent: 43.0,
      alertThresholdPercent: 80.0,
      status: 'HEALTHY',
    },
  ];

  beforeEach(() => {
    vi.clearAllMocks();

    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: {
        id: 1,
        email: 'admin@smartlb.io',
        role: 'ADMIN',
        activeTenantId: 1,
      },
    });

    capacityCostApi.getInventoryOverview.mockResolvedValue({ data: mockOverview });
    capacityCostApi.listResources.mockResolvedValue({ data: mockResources });
    capacityCostApi.getCapacityForecast.mockResolvedValue({ data: mockForecast });
    capacityCostApi.getCostEstimate.mockResolvedValue({ data: mockCostEstimate });
    capacityCostApi.getCostAllocation.mockResolvedValue({ data: mockAllocation });
    capacityCostApi.runSimulation.mockResolvedValue({ data: mockSimulation });
    capacityCostApi.getRecommendations.mockResolvedValue({ data: mockRecommendations });
    capacityCostApi.getBudgets.mockResolvedValue({ data: mockBudgets });
  });

  it('renders the header and inventory overview successfully', async () => {
    render(<CapacityCost />);

    expect(screen.getByText('Capacity Planning & Cost Optimization')).not.toBeNull();

    await waitFor(() => {
      expect(screen.getByText('Allocated CPU')).not.toBeNull();
      expect(screen.getByText('8 vCPU')).not.toBeNull();
      expect(screen.getByText('api-worker-1')).not.toBeNull();
    });
  });

  it('navigates to Capacity Forecast tab and loads forecast data', async () => {
    render(<CapacityCost />);

    const forecastTab = screen.getByRole('button', { name: /Capacity Forecast/i });
    fireEvent.click(forecastTab);

    await waitFor(() => {
      expect(screen.getByText('Demand RPS')).not.toBeNull();
      expect(screen.getByText('65.0 RPS')).not.toBeNull();
      expect(screen.getByText('45.0%')).not.toBeNull();
      expect(screen.getByText('LOW')).not.toBeNull();
    });
  });

  it('navigates to Cost & Allocation tab and displays estimates and margins', async () => {
    render(<CapacityCost />);

    const costTab = screen.getByRole('button', { name: /Cost & Allocation/i });
    fireEvent.click(costTab);

    await waitFor(() => {
      expect(screen.getByText('$252.00')).not.toBeNull();
      expect(screen.getByText('$8.40')).not.toBeNull();
      expect(screen.getByText('$1.45')).not.toBeNull();
      expect(screen.getByText('56.9% ($284.00)')).not.toBeNull();
    });
  });

  it('navigates to What-If Simulator and executes a simulation', async () => {
    render(<CapacityCost />);

    const simTab = screen.getByRole('button', { name: /What-If Simulator/i });
    fireEvent.click(simTab);

    expect(screen.getByText(/Memory-Only Capacity & Cost Scenario Modeling/i)).not.toBeNull();

    const simButton = screen.getByRole('button', { name: /Execute What-If Simulation/i });
    fireEvent.click(simButton);

    await waitFor(() => {
      expect(screen.getByText('165.0 RPS')).not.toBeNull();
      expect(screen.getByText('4 → 6')).not.toBeNull();
      expect(screen.getByText('$126.00')).not.toBeNull();
      expect(screen.getByText(/Auto-scaler would scale UP from 4 to 6 replicas/i)).not.toBeNull();
    });
  });

  it('navigates to Optimization Center and displays rightsizing recommendations', async () => {
    render(<CapacityCost />);

    const recTab = screen.getByRole('button', { name: /Optimization Center/i });
    fireEvent.click(recTab);

    await waitFor(() => {
      expect(screen.getByText('api-worker-idle')).not.toBeNull();
      expect(screen.getByText('+$45.00 / mo')).not.toBeNull();
      expect(screen.getByRole('button', { name: /Approve Rightsizing/i })).not.toBeNull();
    });
  });

  it('navigates to Budget Management and displays active spending budgets', async () => {
    render(<CapacityCost />);

    const budgetTab = screen.getByRole('button', { name: /Budget Management/i });
    fireEvent.click(budgetTab);

    await waitFor(() => {
      expect(screen.getByText('Production Operations Budget')).not.toBeNull();
      expect(screen.getByText(/215.00/)).not.toBeNull();
      expect(screen.getByText(/500.00/)).not.toBeNull();
    });
  });
});
