import React, { useState, useEffect } from 'react';
import { useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import {
  Server,
  Plus,
  Edit2,
  Trash2,
  Globe,
  ToggleLeft,
  ToggleRight,
  ShieldCheck,
  ChevronLeft,
  ChevronRight,
} from 'lucide-react';
import Modal from '../components/Modal';
import Alert from '../components/Alert';

const BackendServers = () => {
  const { activeTenant } = useAuth();
  const location = useLocation();

  const [websites, setWebsites] = useState([]);
  const [selectedWebsiteId, setSelectedWebsiteId] = useState(location.state?.websiteId || '');
  const [servers, setServers] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Modals
  const [isRegisterOpen, setIsRegisterOpen] = useState(false);
  const [isEditOpen, setIsEditOpen] = useState(false);
  const [isDeleteOpen, setIsDeleteOpen] = useState(false);
  const [selectedServer, setSelectedServer] = useState(null);

  // Form fields
  const [name, setName] = useState('');
  const [host, setHost] = useState('');
  const [port, setPort] = useState(8080);
  const [weight, setWeight] = useState(1);
  const [enabled, setEnabled] = useState(true);
  const [formLoading, setFormLoading] = useState(false);
  const [formError, setFormError] = useState('');

  // Load tenant's websites
  useEffect(() => {
    if (!activeTenant) return;
    const fetchWebsites = async () => {
      try {
        const res = await apiClient.get(`/tenants/${activeTenant.id}/websites?page=0&size=50`);
        const list = res.data.content || [];
        setWebsites(list);
        if (list.length > 0) {
          if (!selectedWebsiteId || !list.some((w) => w.id.toString() === selectedWebsiteId.toString())) {
            setSelectedWebsiteId(list[0].id.toString());
          }
        } else {
          setSelectedWebsiteId('');
        }
      } catch (err) {
        setError(err.response?.data?.message || 'Failed to load websites.');
      }
    };
    fetchWebsites();
  }, [activeTenant?.id]);

  // Load servers when website selection changes
  const loadServers = async (pageNumber = 0) => {
    if (!activeTenant || !selectedWebsiteId) {
      setServers([]);
      setLoading(false);
      return;
    }

    setLoading(true);
    setError('');

    try {
      const res = await apiClient.get(
        `/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/servers?page=${pageNumber}&size=10`
      );
      setServers(res.data.content || []);
      setPage(res.data.page);
      setTotalPages(res.data.totalPages || 1);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load backend servers.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadServers(0);
  }, [activeTenant?.id, selectedWebsiteId]);

  const handleRegister = async (e) => {
    e.preventDefault();
    setFormError('');

    const trimmedName = name.trim();
    const trimmedHost = host.trim().toLowerCase();
    const parsedPort = parseInt(port, 10);
    const parsedWeight = parseInt(weight, 10);

    if (!trimmedName || !trimmedHost) {
      setFormError('Server name and host are required.');
      return;
    }

    if (isNaN(parsedPort) || parsedPort < 1 || parsedPort > 65535) {
      setFormError('Port must be between 1 and 65535.');
      return;
    }

    if (isNaN(parsedWeight) || parsedWeight < 1 || parsedWeight > 100) {
      setFormError('Weight must be between 1 and 100.');
      return;
    }

    setFormLoading(true);
    try {
      await apiClient.post(`/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/servers`, {
        name: trimmedName,
        host: trimmedHost,
        port: parsedPort,
        weight: parsedWeight,
        enabled,
      });
      setSuccess('Backend server registered successfully.');
      setIsRegisterOpen(false);
      setName('');
      setHost('');
      setPort(8080);
      setWeight(1);
      setEnabled(true);
      loadServers(0);
    } catch (err) {
      setFormError(err.response?.data?.message || 'Failed to register server.');
    } finally {
      setFormLoading(false);
    }
  };

  const handleEdit = async (e) => {
    e.preventDefault();
    setFormError('');

    const trimmedName = name.trim();
    const trimmedHost = host.trim().toLowerCase();
    const parsedPort = parseInt(port, 10);
    const parsedWeight = parseInt(weight, 10);

    setFormLoading(true);
    try {
      await apiClient.put(
        `/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/servers/${selectedServer.id}`,
        {
          name: trimmedName,
          host: trimmedHost,
          port: parsedPort,
          weight: parsedWeight,
          enabled,
        }
      );
      setSuccess('Backend server updated successfully.');
      setIsEditOpen(false);
      loadServers(page);
    } catch (err) {
      setFormError(err.response?.data?.message || 'Failed to update server.');
    } finally {
      setFormLoading(false);
    }
  };

  const handleToggleStatus = async (srv) => {
    try {
      const nextStatus = !srv.enabled;
      await apiClient.patch(
        `/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/servers/${srv.id}/status`,
        { enabled: nextStatus }
      );
      setServers((prev) =>
        prev.map((s) => (s.id === srv.id ? { ...s, enabled: nextStatus } : s))
      );
      setSuccess(`Server ${srv.name} marked as ${nextStatus ? 'ENABLED' : 'DISABLED'}.`);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to update server status.');
    }
  };

  const handleDelete = async () => {
    if (!selectedServer) return;
    setFormLoading(true);
    try {
      await apiClient.delete(
        `/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/servers/${selectedServer.id}`
      );
      setSuccess('Backend server removed.');
      setIsDeleteOpen(false);
      loadServers(page);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to delete server.');
    } finally {
      setFormLoading(false);
    }
  };

  const openEditModal = (srv) => {
    setSelectedServer(srv);
    setName(srv.name);
    setHost(srv.host);
    setPort(srv.port);
    setWeight(srv.weight);
    setEnabled(srv.enabled);
    setFormError('');
    setIsEditOpen(true);
  };

  const openDeleteModal = (srv) => {
    setSelectedServer(srv);
    setIsDeleteOpen(true);
  };

  const currentWebsite = websites.find((w) => w.id.toString() === selectedWebsiteId?.toString());

  if (!activeTenant) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: '36px' }}>
        <p style={{ color: 'var(--text-secondary)' }}>Select an active tenant to manage servers.</p>
      </div>
    );
  }

  return (
    <div className="animate-fade-in">
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '24px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>Backend Servers</h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Register and configure upstream backend server nodes
          </p>
        </div>

        {websites.length > 0 && (
          <button
            onClick={() => {
              setName('');
              setHost('');
              setPort(8080);
              setWeight(1);
              setEnabled(true);
              setFormError('');
              setIsRegisterOpen(true);
            }}
            className="btn btn-primary"
          >
            <Plus size={16} />
            <span>Register Server</span>
          </button>
        )}
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />
      <Alert type="success" message={success} onClose={() => setSuccess('')} />

      {/* Website Selection Filter Bar */}
      <div
        className="card"
        style={{
          display: 'flex',
          alignItems: 'center',
          gap: '16px',
          marginBottom: '20px',
          padding: '16px 20px',
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', color: 'var(--text-muted)' }}>
          <Globe size={18} />
          <span style={{ fontSize: '0.85rem', fontWeight: 500 }}>Target Application:</span>
        </div>

        {websites.length > 0 ? (
          <select
            value={selectedWebsiteId}
            onChange={(e) => setSelectedWebsiteId(e.target.value)}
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
              minWidth: '220px',
            }}
          >
            {websites.map((w) => (
              <option key={w.id} value={w.id}>
                {w.name} ({w.domain})
              </option>
            ))}
          </select>
        ) : (
          <span style={{ fontSize: '0.85rem', color: 'var(--warning)' }}>
            No websites available. Register a website first.
          </span>
        )}
      </div>

      {/* Backend Servers Table */}
      <div className="card" style={{ padding: 0, overflow: 'hidden' }}>
        {websites.length === 0 ? (
          <div style={{ textAlign: 'center', padding: '48px 20px', color: 'var(--text-muted)' }}>
            <Server size={40} style={{ margin: '0 auto 12px', opacity: 0.4 }} />
            <p style={{ fontSize: '1rem', color: 'var(--text-secondary)' }}>No websites found in this tenant</p>
            <p style={{ fontSize: '0.85rem', marginTop: '6px' }}>
              Create a website before registering backend servers.
            </p>
          </div>
        ) : servers.length === 0 && !loading ? (
          <div style={{ textAlign: 'center', padding: '48px 20px', color: 'var(--text-muted)' }}>
            <Server size={40} style={{ margin: '0 auto 12px', opacity: 0.4 }} />
            <p style={{ fontSize: '1rem', color: 'var(--text-secondary)' }}>
              No backend servers registered for {currentWebsite?.name || 'this website'}
            </p>
            <p style={{ fontSize: '0.85rem', marginTop: '6px', marginBottom: '18px' }}>
              Add upstream server instances (host IP or hostname + port) to prepare for load balancing.
            </p>
            <button onClick={() => setIsRegisterOpen(true)} className="btn btn-primary" style={{ fontSize: '0.85rem' }}>
              <Plus size={15} />
              <span>Register First Server</span>
            </button>
          </div>
        ) : (
          <>
            <div style={{ overflowX: 'auto' }}>
              <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '0.875rem' }}>
                <thead>
                  <tr style={{ borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)', backgroundColor: 'var(--bg-surface)' }}>
                    <th style={{ padding: '14px 18px', fontWeight: 600 }}>Server Name</th>
                    <th style={{ padding: '14px 18px', fontWeight: 600 }}>Host & Port</th>
                    <th style={{ padding: '14px 18px', fontWeight: 600 }}>Weight</th>
                    <th style={{ padding: '14px 18px', fontWeight: 600 }}>Administrative Status</th>
                    <th style={{ padding: '14px 18px', fontWeight: 600 }}>Created</th>
                    <th style={{ padding: '14px 18px', fontWeight: 600, textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {servers.map((srv) => (
                    <tr
                      key={srv.id}
                      style={{
                        borderBottom: '1px solid var(--border-color)',
                        transition: 'background-color 0.15s ease',
                      }}
                    >
                      <td style={{ padding: '16px 18px', fontWeight: 600, color: '#fff' }}>
                        {srv.name}
                      </td>
                      <td style={{ padding: '16px 18px', fontFamily: 'monospace', color: 'var(--info)' }}>
                        {srv.host}:{srv.port}
                      </td>
                      <td style={{ padding: '16px 18px', color: 'var(--text-primary)' }}>
                        <span className="badge badge-info">{srv.weight}</span>
                      </td>
                      <td style={{ padding: '16px 18px' }}>
                        <button
                          onClick={() => handleToggleStatus(srv)}
                          style={{
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: '6px',
                            background: 'transparent',
                            border: 'none',
                            cursor: 'pointer',
                            color: srv.enabled ? 'var(--success)' : 'var(--text-muted)',
                            fontSize: '0.82rem',
                            fontWeight: 600,
                          }}
                        >
                          {srv.enabled ? <ToggleRight size={26} /> : <ToggleLeft size={26} />}
                          <span>{srv.enabled ? 'ENABLED' : 'DISABLED'}</span>
                        </button>
                      </td>
                      <td style={{ padding: '16px 18px', color: 'var(--text-muted)', fontSize: '0.8rem' }}>
                        {new Date(srv.createdAt).toLocaleDateString()}
                      </td>
                      <td style={{ padding: '16px 18px', textAlign: 'right' }}>
                        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'flex-end', gap: '8px' }}>
                          <button
                            onClick={() => openEditModal(srv)}
                            className="btn btn-secondary"
                            style={{ padding: '6px' }}
                            title="Edit Server"
                          >
                            <Edit2 size={15} />
                          </button>
                          <button
                            onClick={() => openDeleteModal(srv)}
                            className="btn btn-danger"
                            style={{ padding: '6px' }}
                            title="Delete Server"
                          >
                            <Trash2 size={15} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            {totalPages > 1 && (
              <div
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  padding: '12px 18px',
                  borderTop: '1px solid var(--border-color)',
                  fontSize: '0.82rem',
                  color: 'var(--text-muted)',
                }}
              >
                <div>Page {page + 1} of {totalPages}</div>
                <div style={{ display: 'flex', gap: '8px' }}>
                  <button
                    className="btn btn-secondary"
                    disabled={page === 0}
                    onClick={() => loadServers(page - 1)}
                    style={{ padding: '4px 8px' }}
                  >
                    <ChevronLeft size={16} />
                  </button>
                  <button
                    className="btn btn-secondary"
                    disabled={page + 1 >= totalPages}
                    onClick={() => loadServers(page + 1)}
                    style={{ padding: '4px 8px' }}
                  >
                    <ChevronRight size={16} />
                  </button>
                </div>
              </div>
            )}
          </>
        )}
      </div>

      {/* Register Server Modal */}
      <Modal isOpen={isRegisterOpen} onClose={() => setIsRegisterOpen(false)} title="Register Backend Server">
        <form onSubmit={handleRegister}>
          <Alert type="error" message={formError} onClose={() => setFormError('')} />

          <div style={{ marginBottom: '14px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Server Name
            </label>
            <input
              type="text"
              className="input-field"
              placeholder="e.g., App Node 1"
              value={name}
              onChange={(e) => setName(e.target.value)}
              required
            />
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: '12px', marginBottom: '14px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                Host (IPv4 or Hostname)
              </label>
              <input
                type="text"
                className="input-field"
                placeholder="10.0.0.1 or node1.internal"
                value={host}
                onChange={(e) => setHost(e.target.value.toLowerCase())}
                required
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                Port
              </label>
              <input
                type="number"
                className="input-field"
                min={1}
                max={65535}
                value={port}
                onChange={(e) => setPort(e.target.value)}
                required
              />
            </div>
          </div>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginBottom: '14px' }}>
            Enter address without scheme (no http://). Ports 1–65535.
          </div>

          <div style={{ marginBottom: '16px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Traffic Weight (1–100)
            </label>
            <input
              type="number"
              className="input-field"
              min={1}
              max={100}
              value={weight}
              onChange={(e) => setWeight(e.target.value)}
              required
            />
            <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '4px' }}>
              Used when Weighted Round Robin routing policy is enabled.
            </div>
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '22px' }}>
            <input
              type="checkbox"
              id="serverEnabled"
              checked={enabled}
              onChange={(e) => setEnabled(e.target.checked)}
              style={{ width: '16px', height: '16px', accentColor: 'var(--primary)' }}
            />
            <label htmlFor="serverEnabled" style={{ fontSize: '0.875rem', color: 'var(--text-primary)', cursor: 'pointer' }}>
              Administratively Enabled
            </label>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsRegisterOpen(false)} disabled={formLoading}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={formLoading}>
              {formLoading ? 'Registering...' : 'Register Server'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Edit Server Modal */}
      <Modal isOpen={isEditOpen} onClose={() => setIsEditOpen(false)} title="Edit Backend Server">
        <form onSubmit={handleEdit}>
          <Alert type="error" message={formError} onClose={() => setFormError('')} />

          <div style={{ marginBottom: '14px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Server Name
            </label>
            <input
              type="text"
              className="input-field"
              value={name}
              onChange={(e) => setName(e.target.value)}
              required
            />
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: '12px', marginBottom: '14px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                Host
              </label>
              <input
                type="text"
                className="input-field"
                value={host}
                onChange={(e) => setHost(e.target.value.toLowerCase())}
                required
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                Port
              </label>
              <input
                type="number"
                className="input-field"
                min={1}
                max={65535}
                value={port}
                onChange={(e) => setPort(e.target.value)}
                required
              />
            </div>
          </div>

          <div style={{ marginBottom: '16px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Weight (1–100)
            </label>
            <input
              type="number"
              className="input-field"
              min={1}
              max={100}
              value={weight}
              onChange={(e) => setWeight(e.target.value)}
              required
            />
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '22px' }}>
            <input
              type="checkbox"
              id="editServerEnabled"
              checked={enabled}
              onChange={(e) => setEnabled(e.target.checked)}
              style={{ width: '16px', height: '16px', accentColor: 'var(--primary)' }}
            />
            <label htmlFor="editServerEnabled" style={{ fontSize: '0.875rem', color: 'var(--text-primary)', cursor: 'pointer' }}>
              Administratively Enabled
            </label>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsEditOpen(false)} disabled={formLoading}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={formLoading}>
              {formLoading ? 'Saving...' : 'Save Changes'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Delete Confirmation Modal */}
      <Modal isOpen={isDeleteOpen} onClose={() => setIsDeleteOpen(false)} title="Confirm Server Deletion">
        <div>
          <p style={{ color: 'var(--text-secondary)', marginBottom: '18px', fontSize: '0.9rem' }}>
            Are you sure you want to remove backend server <strong style={{ color: '#fff' }}>{selectedServer?.name}</strong> ({selectedServer?.host}:{selectedServer?.port})?
          </p>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsDeleteOpen(false)} disabled={formLoading}>
              Cancel
            </button>
            <button type="button" className="btn btn-danger" onClick={handleDelete} disabled={formLoading}>
              {formLoading ? 'Deleting...' : 'Delete Server'}
            </button>
          </div>
        </div>
      </Modal>
    </div>
  );
};

export default BackendServers;
