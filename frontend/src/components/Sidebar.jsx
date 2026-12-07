import React from 'react';
import { NavLink } from 'react-router-dom';
import {
  LayoutDashboard,
  Building2,
  Globe,
  Server,
  Shuffle,
  Activity,
  LogOut,
  ShieldCheck,
  ShieldAlert,
  TrendingUp,
  Bell,
  FileText,
  Compass,
  CreditCard,
  Terminal,
  Cpu,
  TrendingDown,
  Lock,
  RotateCcw,
  GitPullRequest,
  DollarSign,
  Brain,
  Radio,
  KeyRound,
  Code2,
  Share2,
  Cloud,
  FileCheck,
  Zap,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';

const Sidebar = () => {
  const { logout, user } = useAuth();

  const navItems = [
    { name: 'Dashboard', path: '/', icon: LayoutDashboard },
    { name: 'Analytics', path: '/analytics', icon: TrendingUp },
    { name: 'Monitoring', path: '/monitoring', icon: Activity },
    { name: 'SLA Engine', path: '/sla', icon: ShieldCheck },
    { name: 'Alerts', path: '/alerts', icon: Bell },
    { name: 'Reports', path: '/reports', icon: FileText },
    { name: 'AI & Self-Healing', path: '/anomalies', icon: ShieldAlert },
    { name: 'Tenants', path: '/tenants', icon: Building2 },
    { name: 'Websites', path: '/websites', icon: Globe },
    { name: 'Backend Servers', path: '/servers', icon: Server },
    { name: 'Routing Policies', path: '/policies', icon: Shuffle },
    { name: 'Global Regions', path: '/regions', icon: Compass },
    { name: 'Billing & Plans', path: '/billing', icon: CreditCard },
    { name: 'Governance & Security', path: '/governance', icon: ShieldCheck },
    { name: 'Developer Portal', path: '/developer', icon: Terminal },
    { name: 'CLI & IaC Sandbox', path: '/developer-sandbox', icon: Code2 },
    { name: 'Observability & SRE', path: '/observability', icon: Cpu },
    { name: 'Capacity & Cost', path: '/capacity-cost', icon: TrendingDown },
    { name: 'Zero-Trust Security', path: '/security-operations', icon: Lock },
    { name: 'Disaster Recovery & HA', path: '/disaster-recovery', icon: RotateCcw },
    { name: 'Canary & DNS Cutover', path: '/canary', icon: GitPullRequest },
    { name: 'FinOps & Unit Economics', path: '/finops', icon: DollarSign },
    { name: 'MLOps & Shadow Routing', path: '/mlops', icon: Brain },
    { name: 'L7 Edge Rules & Bot Defense', path: '/edge-rules', icon: ShieldAlert },
    { name: 'WebSockets & Streaming', path: '/protocols', icon: Radio },
    { name: 'Enterprise IAM & SSO', path: '/iam', icon: KeyRound },
    { name: 'Global Mesh & Federation', path: '/federation', icon: Share2 },
    { name: 'Trace & Log Studio', path: '/telemetry-studio', icon: Activity },
    { name: 'Multi-Cloud & Edge', path: '/multi-cloud', icon: Cloud },
    { name: 'Compliance & Audit', path: '/compliance', icon: FileCheck },
    { name: 'AIOps Self-Healing', path: '/aiops', icon: Zap },
  ];

  return (
    <aside
      style={{
        width: '260px',
        backgroundColor: 'var(--bg-secondary)',
        borderRight: '1px solid var(--border-color)',
        display: 'flex',
        flexDirection: 'column',
        height: '100vh',
        position: 'sticky',
        top: 0,
        zIndex: 50,
      }}
    >
      {/* Brand */}
      <div
        style={{
          padding: '24px 20px',
          borderBottom: '1px solid var(--border-color)',
          display: 'flex',
          alignItems: 'center',
          gap: '12px',
        }}
      >
        <div
          style={{
            width: '36px',
            height: '36px',
            borderRadius: 'var(--radius-sm)',
            background: 'linear-gradient(135deg, #6366f1 0%, #4f46e5 100%)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            color: '#fff',
            boxShadow: '0 4px 12px var(--primary-glow)',
          }}
        >
          <ShieldCheck size={22} />
        </div>
        <div>
          <div style={{ fontWeight: 700, fontSize: '1.05rem', letterSpacing: '-0.02em', color: '#fff' }}>
            SmartLB<span style={{ color: 'var(--primary)' }}>-AI</span>
          </div>
          <div style={{ fontSize: '0.72rem', color: 'var(--text-muted)', textTransform: 'uppercase', letterSpacing: '0.06em' }}>
            Management Plane
          </div>
        </div>
      </div>

      {/* Navigation Links */}
      <nav style={{ flex: 1, padding: '20px 12px', display: 'flex', flexDirection: 'column', gap: '6px' }}>
        {navItems.map((item) => {
          const Icon = item.icon;
          return (
            <NavLink
              key={item.path}
              to={item.path}
              style={({ isActive }) => ({
                display: 'flex',
                alignItems: 'center',
                gap: '12px',
                padding: '10px 14px',
                borderRadius: 'var(--radius-sm)',
                fontSize: '0.875rem',
                fontWeight: 500,
                color: isActive ? '#fff' : 'var(--text-secondary)',
                backgroundColor: isActive ? 'var(--bg-surface)' : 'transparent',
                borderLeft: isActive ? '3px solid var(--primary)' : '3px solid transparent',
                transition: 'var(--transition)',
              })}
            >
              <Icon size={18} />
              <span>{item.name}</span>
            </NavLink>
          );
        })}
      </nav>

      {/* User info & Logout */}
      <div
        style={{
          padding: '16px',
          borderTop: '1px solid var(--border-color)',
          display: 'flex',
          flexDirection: 'column',
          gap: '12px',
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
          <div
            style={{
              width: '32px',
              height: '32px',
              borderRadius: '50%',
              backgroundColor: 'var(--bg-surface)',
              border: '1px solid var(--border-color)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              fontSize: '0.8rem',
              fontWeight: 600,
              color: 'var(--primary)',
            }}
          >
            {user?.fullName ? user.fullName[0].toUpperCase() : 'U'}
          </div>
          <div style={{ overflow: 'hidden', flex: 1 }}>
            <div style={{ fontSize: '0.85rem', fontWeight: 600, color: 'var(--text-primary)', textOverflow: 'ellipsis', whiteSpace: 'nowrap', overflow: 'hidden' }}>
              {user?.fullName || 'Customer'}
            </div>
            <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', textOverflow: 'ellipsis', whiteSpace: 'nowrap', overflow: 'hidden' }}>
              {user?.email}
            </div>
          </div>
        </div>

        <button
          onClick={logout}
          className="btn btn-secondary"
          style={{ width: '100%', justifyContent: 'flex-start', padding: '8px 12px', fontSize: '0.8rem' }}
        >
          <LogOut size={16} />
          <span>Sign Out</span>
        </button>
      </div>
    </aside>
  );
};

export default Sidebar;
