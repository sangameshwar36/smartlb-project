import React, { useState } from 'react';
import { Building2, Plus, ChevronDown } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import Modal from './Modal';
import Alert from './Alert';
import apiClient from '../api/client';

const Header = () => {
  const { user, tenants, activeTenant, setActiveTenant, refreshTenants } = useAuth();
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [tenantName, setTenantName] = useState('');
  const [tenantSlug, setTenantSlug] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const handleCreateTenant = async (e) => {
    e.preventDefault();
    setError('');

    const trimmedName = tenantName.trim();
    const trimmedSlug = tenantSlug.trim().toLowerCase();

    if (!trimmedName || !trimmedSlug) {
      setError('Tenant name and slug are required.');
      return;
    }

    if (!/^[a-z0-9-]+$/.test(trimmedSlug)) {
      setError('Slug may only contain lowercase letters, numbers, and hyphens.');
      return;
    }

    setLoading(true);
    try {
      const response = await apiClient.post('/tenants', {
        name: trimmedName,
        slug: trimmedSlug,
      });
      await refreshTenants();
      setActiveTenant(response.data);
      setIsModalOpen(false);
      setTenantName('');
      setTenantSlug('');
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to create tenant.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <header
      style={{
        height: '68px',
        backgroundColor: 'var(--bg-secondary)',
        borderBottom: '1px solid var(--border-color)',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'space-between',
        padding: '0 28px',
        position: 'sticky',
        top: 0,
        zIndex: 40,
      }}
    >
      {/* Tenant Selector */}
      <div style={{ display: 'flex', alignItems: 'center', gap: '16px' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', color: 'var(--text-muted)' }}>
          <Building2 size={18} />
          <span style={{ fontSize: '0.85rem', fontWeight: 500 }}>Active Tenant:</span>
        </div>

        {tenants.length > 0 ? (
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <select
              value={activeTenant?.id || ''}
              onChange={(e) => {
                const selected = tenants.find((t) => t.id.toString() === e.target.value);
                setActiveTenant(selected);
              }}
              style={{
                backgroundColor: 'var(--bg-surface)',
                color: 'var(--text-primary)',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-sm)',
                padding: '6px 12px',
                fontSize: '0.875rem',
                fontWeight: 600,
                cursor: 'pointer',
                outline: 'none',
              }}
            >
              {tenants.map((t) => (
                <option key={t.id} value={t.id}>
                  {t.name} ({t.slug})
                </option>
              ))}
            </select>
            {activeTenant && (
              <span className={`badge ${activeTenant.status === 'ACTIVE' ? 'badge-success' : 'badge-warning'}`}>
                {activeTenant.status}
              </span>
            )}
          </div>
        ) : (
          <span style={{ fontSize: '0.85rem', color: 'var(--warning)', fontStyle: 'italic' }}>
            No tenants found
          </span>
        )}

        <button
          onClick={() => setIsModalOpen(true)}
          className="btn btn-secondary"
          style={{ padding: '6px 10px', fontSize: '0.78rem' }}
          title="Create a new tenant"
        >
          <Plus size={14} />
          <span>New Tenant</span>
        </button>
      </div>

      {/* Role / Context */}
      <div style={{ display: 'flex', alignItems: 'center', gap: '14px' }}>
        <span className="badge badge-info">{user?.role || 'CUSTOMER'}</span>
      </div>

      {/* Create Tenant Modal */}
      <Modal isOpen={isModalOpen} onClose={() => setIsModalOpen(false)} title="Create New Tenant">
        <form onSubmit={handleCreateTenant}>
          <Alert type="error" message={error} onClose={() => setError('')} />

          <div style={{ marginBottom: '14px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Organization / Tenant Name
            </label>
            <input
              type="text"
              className="input-field"
              placeholder="e.g., Acme Cloud Corp"
              value={tenantName}
              onChange={(e) => {
                setTenantName(e.target.value);
                if (!tenantSlug) {
                  setTenantSlug(
                    e.target.value
                      .toLowerCase()
                      .replace(/[^a-z0-9]+/g, '-')
                      .replace(/(^-|-$)/g, '')
                  );
                }
              }}
              required
            />
          </div>

          <div style={{ marginBottom: '20px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Tenant Slug (URL-Safe Identifier)
            </label>
            <input
              type="text"
              className="input-field"
              placeholder="e.g., acme-cloud"
              value={tenantSlug}
              onChange={(e) => setTenantSlug(e.target.value.toLowerCase())}
              required
            />
            <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '4px' }}>
              Must contain lowercase letters, numbers, and hyphens only.
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setIsModalOpen(false)}
              disabled={loading}
            >
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={loading}>
              {loading ? 'Creating...' : 'Create Tenant'}
            </button>
          </div>
        </form>
      </Modal>
    </header>
  );
};

export default Header;
