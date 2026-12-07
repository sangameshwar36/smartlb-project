import React from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import ProtectedRoute from './components/ProtectedRoute';
import Layout from './components/Layout';
import Login from './pages/Login';
import Register from './pages/Register';
import Dashboard from './pages/Dashboard';
import Tenants from './pages/Tenants';
import Websites from './pages/Websites';
import BackendServers from './pages/BackendServers';
import RoutingPolicies from './pages/RoutingPolicies';
import Monitoring from './pages/Monitoring';
import Anomalies from './pages/Anomalies';
import Analytics from './pages/Analytics';
import SlaManagement from './pages/SlaManagement';
import Alerts from './pages/Alerts';
import Reports from './pages/Reports';
import Regions from './pages/Regions';
import Billing from './pages/Billing';
import Governance from './pages/Governance';
import DeveloperPortal from './pages/DeveloperPortal';
import Observability from './pages/Observability';
import CapacityCost from './pages/CapacityCost';
import SecurityOperations from './pages/SecurityOperations';
import DisasterRecovery from './pages/DisasterRecovery';
import CanaryDeployments from './pages/CanaryDeployments';
import FinOpsDashboard from './pages/FinOpsDashboard';
import MlOpsDashboard from './pages/MlOpsDashboard';
import EdgeRulesStudio from './pages/EdgeRulesStudio';
import StreamingProtocols from './pages/StreamingProtocols';
import EnterpriseIam from './pages/EnterpriseIam';
import DeveloperSandbox from './pages/DeveloperSandbox';
import GlobalFederation from './pages/GlobalFederation';
import TraceAndLogStudio from './pages/TraceAndLogStudio';
import HybridMultiCloud from './pages/HybridMultiCloud';
import ComplianceCenter from './pages/ComplianceCenter';
import AiOpsCommandCenter from './pages/AiOpsCommandCenter';

function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          {/* Public Authentication Routes */}
          <Route path="/login" element={<Login />} />
          <Route path="/register" element={<Register />} />

          {/* Protected Management Routes */}
          <Route
            path="/"
            element={
              <ProtectedRoute>
                <Layout />
              </ProtectedRoute>
            }
          >
            <Route index element={<Dashboard />} />
            <Route path="analytics" element={<Analytics />} />
            <Route path="monitoring" element={<Monitoring />} />
            <Route path="sla" element={<SlaManagement />} />
            <Route path="alerts" element={<Alerts />} />
            <Route path="reports" element={<Reports />} />
            <Route path="anomalies" element={<Anomalies />} />
            <Route path="tenants" element={<Tenants />} />
            <Route path="websites" element={<Websites />} />
            <Route path="servers" element={<BackendServers />} />
            <Route path="policies" element={<RoutingPolicies />} />
            <Route path="regions" element={<Regions />} />
            <Route path="billing" element={<Billing />} />
            <Route path="governance" element={<Governance />} />
            <Route path="developer" element={<DeveloperPortal />} />
            <Route path="developer-sandbox" element={<DeveloperSandbox />} />
            <Route path="observability" element={<Observability />} />
            <Route path="capacity-cost" element={<CapacityCost />} />
            <Route path="security-operations" element={<SecurityOperations />} />
            <Route path="disaster-recovery" element={<DisasterRecovery />} />
            <Route path="canary" element={<CanaryDeployments />} />
            <Route path="finops" element={<FinOpsDashboard />} />
            <Route path="mlops" element={<MlOpsDashboard />} />
            <Route path="edge-rules" element={<EdgeRulesStudio />} />
            <Route path="protocols" element={<StreamingProtocols />} />
            <Route path="iam" element={<EnterpriseIam />} />
            <Route path="federation" element={<GlobalFederation />} />
            <Route path="telemetry-studio" element={<TraceAndLogStudio />} />
            <Route path="multi-cloud" element={<HybridMultiCloud />} />
            <Route path="compliance" element={<ComplianceCenter />} />
            <Route path="aiops" element={<AiOpsCommandCenter />} />
          </Route>

          {/* Fallback */}
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}

export default App;
