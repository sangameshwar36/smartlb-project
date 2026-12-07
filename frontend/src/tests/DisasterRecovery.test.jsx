import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import DisasterRecovery from '../pages/DisasterRecovery';
import * as AuthContext from '../context/AuthContext';
import drApi from '../api/disasterRecoveryApi';

vi.mock('../api/disasterRecoveryApi');

describe('DisasterRecovery Component', () => {
  const mockPosture = {
    activeReplicasCount: 2,
    healthyRegionsCount: 3,
    totalDeploymentRegions: 3,
    primaryRegionId: 'us-east-1',
    verifiedBackupsCount: 1,
    averageMeasuredRtoSeconds: 24.0,
    averageMeasuredRpoSeconds: 5.0,
    clusterNodesStatus: {
      'smartlb-backend-replica-1': 'HEALTHY (Traffic Admitted)',
      'smartlb-backend-replica-2': 'HEALTHY (Traffic Admitted)',
      'smartlb-ml-service': 'HEALTHY (Inference Serving)',
      'postgresql-cluster': 'HEALTHY (Primary + Streaming Standby)',
      'redis-distributed-state': 'HEALTHY (Sentinel Monitored)',
    },
    activeResilienceNotices: [
      'Dual backend replicas active behind least-connections load balancer',
      'Kubernetes PodDisruptionBudget enforces minAvailable: 1',
    ],
  };

  const mockScenarios = [
    {
      scenarioCode: 'APP_CLUSTER_CRASH',
      title: 'Total Application Cluster Failure',
      scenarioType: 'APPLICATION_CLUSTER_CRASH',
      severity: 'CRITICAL',
      targetRtoSeconds: 60,
      targetRpoSeconds: 0,
      detectionMethod: 'Synthetic health checks & heartbeat timeouts',
      automatedRunbookSteps: '1. Detect failure\n2. Shift traffic\n3. Restart pods',
      active: true,
    },
    {
      scenarioCode: 'DB_PRIMARY_FAIL',
      title: 'Database Primary Instance Failure',
      scenarioType: 'DATABASE_PRIMARY_FAILURE',
      severity: 'CRITICAL',
      targetRtoSeconds: 120,
      targetRpoSeconds: 10,
      detectionMethod: 'PostgreSQL standby health probes',
      automatedRunbookSteps: '1. Promote standby\n2. Repoint connection pool',
      active: true,
    },
  ];

  const mockDrills = [
    {
      drillUuid: 'drill-uuid-001',
      scenarioType: 'APPLICATION_CLUSTER_CRASH',
      scenarioTitle: 'Total Application Cluster Failure',
      status: 'COMPLETED_SUCCESS',
      initiatedBy: 'admin@platform.com',
      startedAt: '2026-11-14T08:00:00Z',
      completedAt: '2026-11-14T08:00:45Z',
      measuredRtoSeconds: 45,
      measuredRpoSeconds: 0,
      targetRtoSeconds: 60,
      targetRpoSeconds: 0,
      rtoMet: true,
      rpoMet: true,
      executionLogs: 'Initiated simulated failover. Standby cluster took traffic in 45s.',
    },
  ];

  const mockBackups = [
    {
      backupUuid: 'backup-uuid-001',
      backupName: 'automated-full-db-snapshot',
      backupType: 'FULL_DATABASE',
      storageUri: 's3://smartlb-enterprise-vault/backups/backup-uuid-001.sql.enc',
      sizeBytes: 15482000,
      checksumSha256: 'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855',
      encryptionAlgorithm: 'AES-256-GCM',
      status: 'VERIFIED',
      retentionDays: 30,
      createdAt: '2026-11-14T04:00:00Z',
      verifiedAt: '2026-11-14T04:15:00Z',
    },
  ];

  const mockRestoreDrills = [
    {
      restoreDrillUuid: 'restore-uuid-001',
      backupUuid: 'backup-uuid-001',
      targetSandboxEnv: 'dr-sandbox-recovery-01',
      status: 'COMPLETED',
      durationMs: 3200,
      verifiedTablesCount: 28,
      checksumMatched: true,
      executionLogs: 'Successfully restored and verified all 28 relational schemas in isolated sandbox.',
      completedAt: '2026-11-14T04:25:00Z',
    },
  ];

  const mockFailovers = [
    {
      id: 1,
      sourceRegionId: 'us-east-1',
      destinationRegionId: 'eu-central-1',
      trigger: 'MANUAL_OVERRIDE',
      status: 'COMPLETED',
      reason: 'Scheduled multi-region load migration test',
      initiatedBy: 'admin@platform.com',
      detectedAt: '2026-11-14T07:00:00Z',
      completedAt: '2026-11-14T07:01:30Z',
      trafficShiftDurationMs: 90000,
    },
  ];

  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: { id: 1, email: 'admin@platform.com', role: 'ADMIN' },
    });

    drApi.getPosture.mockResolvedValue({ data: mockPosture });
    drApi.getScenarios.mockResolvedValue({ data: mockScenarios });
    drApi.getDrillHistory.mockResolvedValue({ data: mockDrills });
    if (drApi.getDrills) drApi.getDrills.mockResolvedValue({ data: mockDrills });
    drApi.getBackups.mockResolvedValue({ data: mockBackups });
    drApi.getRestoreDrills.mockResolvedValue({ data: mockRestoreDrills });
    drApi.getFailoverHistory.mockResolvedValue({ data: mockFailovers });
  });

  it('renders header, posture statistics, and cluster health table', async () => {
    render(<DisasterRecovery />);

    await waitFor(() => {
      expect(screen.getByText('Disaster Recovery & High Availability')).not.toBeNull();
      expect(screen.getByText('Backend Replicas')).not.toBeNull();
      expect(screen.getByText('Deployment Regions')).not.toBeNull();
      expect(screen.getByText('Verified Backups')).not.toBeNull();
      expect(screen.getByText('Average Measured RTO')).not.toBeNull();
      expect(screen.getByText('Average Measured RPO')).not.toBeNull();
    });

    expect(screen.getByText('smartlb-backend-replica-1')).not.toBeNull();
  });

  it('navigates to Scenarios & Runbooks tab and renders scenario cards', async () => {
    render(<DisasterRecovery />);

    await waitFor(() => {
      expect(screen.getByText('Disaster Scenarios & Runbooks')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Disaster Scenarios & Runbooks'));

    await waitFor(() => {
      expect(screen.getByText('Configured Disaster Scenarios & Runbooks')).not.toBeNull();
      expect(screen.getByText('Total Application Cluster Failure')).not.toBeNull();
      expect(screen.getByText('Database Primary Instance Failure')).not.toBeNull();
    });
  });

  it('navigates to DR Drill History tab and verifies executed drills table', async () => {
    render(<DisasterRecovery />);

    await waitFor(() => {
      expect(screen.getByText('DR Drill History')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('DR Drill History'));

    await waitFor(() => {
      expect(screen.getByText('DR Simulation Drill Executions')).not.toBeNull();
      expect(screen.getByText('drill-uuid-001')).not.toBeNull();
      expect(screen.getByText('COMPLETED_SUCCESS')).not.toBeNull();
    });
  });

  it('navigates to Backup & Restore Center tab and renders backups and restore drills', async () => {
    render(<DisasterRecovery />);

    await waitFor(() => {
      expect(screen.getByText('Backup & Restore Center')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Backup & Restore Center'));

    await waitFor(() => {
      expect(screen.getByText('Encrypted Database Backups')).not.toBeNull();
      expect(screen.getByText('automated-full-db-snapshot')).not.toBeNull();
      expect(screen.getByText('Sandbox Restoration Drill Evidence')).not.toBeNull();
      expect(screen.getByText('dr-sandbox-recovery-01')).not.toBeNull();
      expect(screen.getByText('28 Tables')).not.toBeNull();
    });
  });

  it('navigates to Regional Failover Orchestrator tab and displays failover history', async () => {
    render(<DisasterRecovery />);

    await waitFor(() => {
      expect(screen.getByText('Regional Failover Orchestrator')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Regional Failover Orchestrator'));

    await waitFor(() => {
      expect(screen.getByText('Global Traffic Failover Orchestration')).not.toBeNull();
      expect(screen.getByText('us-east-1')).not.toBeNull();
      expect(screen.getByText('eu-central-1')).not.toBeNull();
      expect(screen.getByText('Scheduled multi-region load migration test')).not.toBeNull();
    });
  });

  it('triggers a simulated drill modal from the scenario list', async () => {
    drApi.triggerDrill.mockResolvedValue({
      data: {
        drillUuid: 'drill-uuid-002',
        scenarioType: 'APPLICATION_CLUSTER_CRASH',
        status: 'COMPLETED_SUCCESS',
        measuredRtoSeconds: 38,
        measuredRpoSeconds: 0,
        rtoMet: true,
        rpoMet: true,
      },
    });

    render(<DisasterRecovery />);

    await waitFor(() => {
      expect(screen.getByText('Disaster Scenarios & Runbooks')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Disaster Scenarios & Runbooks'));

    await waitFor(() => {
      const runButtons = screen.getAllByText('Run Drill');
      expect(runButtons.length).toBeGreaterThan(0);
      fireEvent.click(runButtons[0]);
    });

    await waitFor(() => {
      expect(screen.getByText('Execute Disaster Recovery Simulation Drill')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Run Simulation Drill'));

    await waitFor(() => {
      expect(drApi.triggerDrill).toHaveBeenCalledWith(
        expect.objectContaining({ scenarioType: 'APPLICATION_CLUSTER_CRASH' })
      );
    });
  });
});
