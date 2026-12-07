import React, { useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { Building2, Plus, Check, ExternalLink } from 'lucide-react';
import Modal from '../components/Modal';
import Alert from '../components/Alert';
import apiClient from '../api/client';

const Tenants = () => {
  const { tenants, activeTenant, setActiveTenant, refreshTenants } = useAuth();
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [name, setName] = useState('');
  const [slug, setSlug] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const handleCreate = async (e) => {
    e.preventDefault();
    setError('');

    const trimmedName = name.trim();
    const trimmedSlug = slug.trim().toLowerCase();

    if (!trimmedName || !trimmedSlug) {
      setError('Both name and slug are required.');
      return;
    }

    setLoading(true);
    try {
      const res = await apiClient.post('/tenants', { name: trimmedName, slug: trimmedSlug });
      await refreshTenants();
      setActiveTenant(res.data);
      setIsModalOpen(false);
      setName('');
      setSlug('');
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to create tenant.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="animate-fade-in">
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '24px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>Tenants & Organizations</h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Manage and switch between authorized tenant environments
          </p>
        </div>

        <button onClick={() => setIsModalOpen(true)} className="btn btn-primary">
          <Plus size={16} />
          <span>New Tenant</span>
        </button>
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />

      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fill, minmax(320px, 1fr))',
          gap: '20px',
        }}
      >
        {tenants.map((t) => {
          const isActive = activeTenant?.id === t.id;
          return (
            <div
              key={t.id}
              className="card"
              style={{
                borderColor: isActive ? 'var(--primary)' : 'var(--border-color)',
                boxShadow: isActive ? '0 0 0 1px var(--primary), 0 4px 20px var(--primary-glow)' : 'var(--shadow-card)',
                transition: 'var(--transition)',
              }}
            >
              <div style={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between', marginBottom: '14px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                  <div
                    style={{
                      width: '40px',
                      height: '40px',
                      borderRadius: 'var(--radius-sm)',
                      background: isActive ? 'var(--primary-glow)' : 'var(--bg-surface)',
                      color: isActive ? 'var(--primary)' : 'var(--text-secondary)',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                    }}
                  >
                    <Building2 size={20} />
                  </div>
                  <div>
                    <h3 style={{ fontSize: '1.1rem', fontWeight: 600, color: '#fff' }}>{t.name}</h3>
                    <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', fontFamily: 'monospace' }}>
                      {t.slug}
                    </span>
                  </div>
                </div>

                <span className={`badge ${t.status === 'ACTIVE' ? 'badge-success' : 'badge-warning'}`}>
                  {t.status}
                </span>
              </div>

              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '18px' }}>
                <div>Tenant ID: <span style={{ color: 'var(--text-primary)' }}>{t.id}</span></div>
                {t.createdAt && (
                  <div style={{ marginTop: '4px' }}>
                    Created: <span style={{ color: 'var(--text-primary)' }}>{new Date(t.createdAt).toLocaleDateString()}</span>
                  </div>
                )}
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                {isActive ? (
                  <button className="btn btn-secondary" disabled style={{ opacity: 0.9, color: 'var(--primary)', borderColor: 'var(--primary)' }}>
                    <Check size={16} />
                    <span>Active Tenant</span>
                  </button>
                ) : (
                  <button onClick={() => setActiveTenant(t)} className="btn btn-secondary">
                    <span>Switch to this Tenant</span>
                  </button>
                )}
              </div>
            </div>
          );
        })}
      </div>

      <Modal isOpen={isModalOpen} onClose={() => setIsModalOpen(false)} title="Create New Tenant">
        <form onSubmit={handleCreate}>
          <Alert type="error" message={error} onClose={() => setError('')} />

          <div style={{ marginBottom: '14px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Organization Name
            </label>
            <input
              type="text"
              className="input-field"
              placeholder="e.g., Nexus Systems"
              value={name}
              onChange={(e) => {
                setName(e.target.value);
                if (!slug) {
                  setSlug(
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
              Tenant Slug
            </label>
            <input
              type="text"
              className="input-field"
              placeholder="nexus-systems"
              value={slug}
              onChange={(e) => setSlug(e.target.value.toLowerCase())}
              required
            />
            <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '4px' }}>
              URL identifier. Lowercase letters, numbers, and hyphens only.
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsModalOpen(false)} disabled={loading}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={loading}>
              {loading ? 'Creating...' : 'Create Tenant'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};

export default Tenants;
