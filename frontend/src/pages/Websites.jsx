import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import {
  Globe,
  Plus,
  Server,
  Shuffle,
  Edit2,
  Trash2,
  Search,
  ExternalLink,
  ChevronLeft,
  ChevronRight,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import Modal from '../components/Modal';
import Alert from '../components/Alert';

const Websites = () => {
  const { activeTenant } = useAuth();
  const navigate = useNavigate();

  const [websites, setWebsites] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Modals
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [isEditOpen, setIsEditOpen] = useState(false);
  const [isDeleteOpen, setIsDeleteOpen] = useState(false);
  const [isVerifyOpen, setIsVerifyOpen] = useState(false);
  const [verifyTarget, setVerifyTarget] = useState(null);
  const [verifyLoading, setVerifyLoading] = useState(false);
  const [verifyError, setVerifyError] = useState('');
  const [selectedWebsite, setSelectedWebsite] = useState(null);

  // Form states
  const [name, setName] = useState('');
  const [domain, setDomain] = useState('');
  const [description, setDescription] = useState('');
  const [status, setStatus] = useState('ACTIVE');
  const [formLoading, setFormLoading] = useState(false);
  const [formError, setFormError] = useState('');

  const loadWebsites = async (pageNumber = 0) => {
    if (!activeTenant) return;
    setLoading(true);
    setError('');

    try {
      const res = await apiClient.get(`/tenants/${activeTenant.id}/websites?page=${pageNumber}&size=10`);
      setWebsites(res.data.content || []);
      setPage(res.data.page);
      setTotalPages(res.data.totalPages || 1);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load websites.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadWebsites(0);
  }, [activeTenant?.id]);

  const handleCreate = async (e) => {
    e.preventDefault();
    setFormError('');

    if (!name.trim() || !domain.trim()) {
      setFormError('Website name and domain are required.');
      return;
    }

    setFormLoading(true);
    try {
      const res = await apiClient.post(`/tenants/${activeTenant.id}/websites`, {
        name: name.trim(),
        domain: domain.trim().toLowerCase(),
        description: description.trim() || null,
      });
      const created = res?.data;
      setIsCreateOpen(false);
      setName('');
      setDomain('');
      setDescription('');
      if (created && created.domainVerified === false) {
        setSuccess('Website registered. Verify domain ownership via DNS before it can receive traffic.');
        openVerifyModal(created);
      } else {
        setSuccess('Website registered successfully with default Round Robin policy.');
      }
      loadWebsites(0);
    } catch (err) {
      setFormError(err.response?.data?.message || 'Failed to register website.');
    } finally {
      setFormLoading(false);
    }
  };

  const handleEdit = async (e) => {
    e.preventDefault();
    setFormError('');

    setFormLoading(true);
    try {
      await apiClient.put(`/tenants/${activeTenant.id}/websites/${selectedWebsite.id}`, {
        name: name.trim(),
        description: description.trim() || null,
        status,
      });
      setSuccess('Website updated successfully.');
      setIsEditOpen(false);
      loadWebsites(page);
    } catch (err) {
      setFormError(err.response?.data?.message || 'Failed to update website.');
    } finally {
      setFormLoading(false);
    }
  };

  const handleDelete = async () => {
    if (!selectedWebsite) return;
    setFormLoading(true);
    try {
      await apiClient.delete(`/tenants/${activeTenant.id}/websites/${selectedWebsite.id}`);
      setSuccess('Website deleted successfully.');
      setIsDeleteOpen(false);
      loadWebsites(page);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to delete website.');
    } finally {
      setFormLoading(false);
    }
  };

  const openEditModal = (web) => {
    setSelectedWebsite(web);
    setName(web.name);
    setDomain(web.domain);
    setDescription(web.description || '');
    setStatus(web.status);
    setFormError('');
    setIsEditOpen(true);
  };

  const openVerifyModal = (web) => {
    setVerifyTarget({
      id: web.id,
      domain: web.domain,
      recordName: web.verificationRecordName,
      token: web.verificationToken,
    });
    setVerifyError('');
    setIsVerifyOpen(true);
  };

  const handleVerifyDomain = async () => {
    if (!verifyTarget) return;
    setVerifyLoading(true);
    setVerifyError('');
    try {
      const res = await apiClient.post(`/tenants/${activeTenant.id}/websites/${verifyTarget.id}/verify-domain`);
      const result = res.data || {};
      if (result.verified) {
        setIsVerifyOpen(false);
        setSuccess(`Domain ${result.domain} verified. The load balancer now routes its traffic.`);
        loadWebsites(page);
      } else {
        setVerifyTarget((prev) => ({
          ...prev,
          recordName: result.verificationRecordName || prev.recordName,
          token: result.verificationToken || prev.token,
        }));
        setVerifyError(result.message || 'DNS TXT record not found yet.');
      }
    } catch (err) {
      setVerifyError(err.response?.data?.message || 'Domain verification failed.');
    } finally {
      setVerifyLoading(false);
    }
  };

  const openDeleteModal = (web) => {
    setSelectedWebsite(web);
    setIsDeleteOpen(true);
  };

  if (!activeTenant) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: '36px' }}>
        <p style={{ color: 'var(--text-secondary)' }}>Select an active tenant to manage websites.</p>
      </div>
    );
  }

  return (
    <div className="animate-fade-in">
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '24px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>Websites & Applications</h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Register and manage routing target websites under {activeTenant.name}
          </p>
        </div>

        <button
          onClick={() => {
            setName('');
            setDomain('');
            setDescription('');
            setFormError('');
            setIsCreateOpen(true);
          }}
          className="btn btn-primary"
        >
          <Plus size={16} />
          <span>Register Website</span>
        </button>
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />
      <Alert type="success" message={success} onClose={() => setSuccess('')} />

      <div className="card" style={{ padding: 0, overflow: 'hidden' }}>
        {websites.length === 0 && !loading ? (
          <div style={{ textAlign: 'center', padding: '48px 20px', color: 'var(--text-muted)' }}>
            <Globe size={40} style={{ margin: '0 auto 12px', opacity: 0.4 }} />
            <p style={{ fontSize: '1rem', color: 'var(--text-secondary)', marginBottom: '6px' }}>No websites registered</p>
            <p style={{ fontSize: '0.85rem', marginBottom: '18px' }}>
              Add a website with a valid domain to start assigning backend servers.
            </p>
            <button
              onClick={() => setIsCreateOpen(true)}
              className="btn btn-primary"
              style={{ fontSize: '0.85rem' }}
            >
              <Plus size={15} />
              <span>Register Website</span>
            </button>
          </div>
        ) : (
          <>
            <div style={{ overflowX: 'auto' }}>
              <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '0.875rem' }}>
                <thead>
                  <tr style={{ borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)', backgroundColor: 'var(--bg-surface)' }}>
                    <th style={{ padding: '14px 18px', fontWeight: 600 }}>Name</th>
                    <th style={{ padding: '14px 18px', fontWeight: 600 }}>Domain</th>
                    <th style={{ padding: '14px 18px', fontWeight: 600 }}>Status</th>
                    <th style={{ padding: '14px 18px', fontWeight: 600 }}>Backend Servers</th>
                    <th style={{ padding: '14px 18px', fontWeight: 600 }}>Routing Strategy</th>
                    <th style={{ padding: '14px 18px', fontWeight: 600, textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {websites.map((web) => (
                    <tr
                      key={web.id}
                      style={{
                        borderBottom: '1px solid var(--border-color)',
                        transition: 'background-color 0.15s ease',
                      }}
                    >
                      <td style={{ padding: '16px 18px', fontWeight: 600, color: '#fff' }}>
                        <div>{web.name}</div>
                        {web.description && (
                          <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)', marginTop: '2px', maxWidth: '280px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                            {web.description}
                          </div>
                        )}
                      </td>
                      <td style={{ padding: '16px 18px', fontFamily: 'monospace', color: 'var(--info)' }}>
                        {web.domain}
                      </td>
                      <td style={{ padding: '16px 18px' }}>
                        <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '6px' }}>
                          <span className={`badge ${web.status === 'ACTIVE' ? 'badge-success' : 'badge-warning'}`}>
                            {web.status}
                          </span>
                          {web.domainVerified === false && (
                            <button
                              onClick={() => openVerifyModal(web)}
                              className="badge badge-danger"
                              style={{ cursor: 'pointer', border: '1px solid rgba(239, 68, 68, 0.35)' }}
                              title="Domain ownership not verified: no traffic is routed until verified"
                            >
                              <ShieldAlert size={12} />
                              <span>Unverified</span>
                            </button>
                          )}
                        </div>
                      </td>
                      <td style={{ padding: '16px 18px' }}>
                        <button
                          onClick={() => navigate('/servers', { state: { websiteId: web.id } })}
                          className="btn btn-secondary"
                          style={{ padding: '4px 10px', fontSize: '0.78rem' }}
                        >
                          <Server size={14} />
                          <span>{web.serverCount} Servers</span>
                        </button>
                      </td>
                      <td style={{ padding: '16px 18px' }}>
                        <button
                          onClick={() => navigate('/policies', { state: { websiteId: web.id } })}
                          className="badge badge-info"
                          style={{ cursor: 'pointer', border: '1px solid rgba(6, 182, 212, 0.3)' }}
                        >
                          <Shuffle size={12} />
                          <span>{web.routingStrategy}</span>
                        </button>
                      </td>
                      <td style={{ padding: '16px 18px', textAlign: 'right' }}>
                        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'flex-end', gap: '8px' }}>
                          <button
                            onClick={() => openEditModal(web)}
                            className="btn btn-secondary"
                            style={{ padding: '6px' }}
                            title="Edit Website"
                          >
                            <Edit2 size={15} />
                          </button>
                          <button
                            onClick={() => openDeleteModal(web)}
                            className="btn btn-danger"
                            style={{ padding: '6px' }}
                            title="Delete Website"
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

            {/* Pagination Controls */}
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
                    onClick={() => loadWebsites(page - 1)}
                    style={{ padding: '4px 8px' }}
                  >
                    <ChevronLeft size={16} />
                  </button>
                  <button
                    className="btn btn-secondary"
                    disabled={page + 1 >= totalPages}
                    onClick={() => loadWebsites(page + 1)}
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

      {/* Verify Domain Ownership Modal */}
      <Modal isOpen={isVerifyOpen} onClose={() => setIsVerifyOpen(false)} title="Verify Domain Ownership">
        {verifyTarget && (
          <div>
            <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginBottom: '14px' }}>
              SmartLB will not route traffic for <strong style={{ color: '#fff' }}>{verifyTarget.domain}</strong> until
              you prove you control it. Add this TXT record at your DNS provider, then check:
            </p>
            <div style={{ fontSize: '0.82rem', marginBottom: '10px' }}>
              <div style={{ color: 'var(--text-muted)', marginBottom: '4px' }}>Record name (TXT)</div>
              <code data-testid="verify-record-name" style={{ display: 'block', padding: '8px 10px', background: 'var(--bg-surface)', borderRadius: '6px', wordBreak: 'break-all' }}>
                {verifyTarget.recordName}
              </code>
            </div>
            <div style={{ fontSize: '0.82rem', marginBottom: '16px' }}>
              <div style={{ color: 'var(--text-muted)', marginBottom: '4px' }}>Value</div>
              <code data-testid="verify-token" style={{ display: 'block', padding: '8px 10px', background: 'var(--bg-surface)', borderRadius: '6px', wordBreak: 'break-all' }}>
                {verifyTarget.token || 'A new token will be issued when you check.'}
              </code>
            </div>
            <Alert type="error" message={verifyError} onClose={() => setVerifyError('')} />
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '8px' }}>
              <button type="button" className="btn btn-secondary" onClick={() => setIsVerifyOpen(false)}>
                Later
              </button>
              <button type="button" className="btn btn-primary" onClick={handleVerifyDomain} disabled={verifyLoading}>
                <ShieldCheck size={15} />
                <span>{verifyLoading ? 'Checking DNS...' : 'Check DNS & Verify'}</span>
              </button>
            </div>
          </div>
        )}
      </Modal>

      {/* Create Website Modal */}
      <Modal isOpen={isCreateOpen} onClose={() => setIsCreateOpen(false)} title="Register Website">
        <form onSubmit={handleCreate}>
          <Alert type="error" message={formError} onClose={() => setFormError('')} />

          <div style={{ marginBottom: '14px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Application Name
            </label>
            <input
              type="text"
              className="input-field"
              placeholder="e.g., Production API"
              value={name}
              onChange={(e) => setName(e.target.value)}
              required
            />
          </div>

          <div style={{ marginBottom: '14px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Domain Name (FQDN)
            </label>
            <input
              type="text"
              className="input-field"
              placeholder="e.g., api.company.com"
              value={domain}
              onChange={(e) => setDomain(e.target.value.toLowerCase())}
              required
            />
            <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '4px' }}>
              Valid internet hostname (e.g., app.example.com). No schemes or ports.
            </div>
          </div>

          <div style={{ marginBottom: '22px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Description (Optional)
            </label>
            <textarea
              className="input-field"
              placeholder="Brief description of the service"
              rows={3}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsCreateOpen(false)} disabled={formLoading}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={formLoading}>
              {formLoading ? 'Registering...' : 'Register Website'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Edit Website Modal */}
      <Modal isOpen={isEditOpen} onClose={() => setIsEditOpen(false)} title="Edit Website">
        <form onSubmit={handleEdit}>
          <Alert type="error" message={formError} onClose={() => setFormError('')} />

          <div style={{ marginBottom: '14px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Domain (Immutable)
            </label>
            <input
              type="text"
              className="input-field"
              value={domain}
              disabled
              style={{ opacity: 0.6, cursor: 'not-allowed', fontFamily: 'monospace' }}
            />
          </div>

          <div style={{ marginBottom: '14px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Application Name
            </label>
            <input
              type="text"
              className="input-field"
              value={name}
              onChange={(e) => setName(e.target.value)}
              required
            />
          </div>

          <div style={{ marginBottom: '14px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Status
            </label>
            <select
              className="input-field"
              value={status}
              onChange={(e) => setStatus(e.target.value)}
            >
              <option value="ACTIVE">ACTIVE</option>
              <option value="INACTIVE">INACTIVE</option>
            </select>
          </div>

          <div style={{ marginBottom: '22px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Description
            </label>
            <textarea
              className="input-field"
              rows={3}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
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
      <Modal isOpen={isDeleteOpen} onClose={() => setIsDeleteOpen(false)} title="Confirm Deletion">
        <div>
          <p style={{ color: 'var(--text-secondary)', marginBottom: '16px', fontSize: '0.9rem' }}>
            Are you sure you want to delete website <strong style={{ color: '#fff' }}>{selectedWebsite?.domain}</strong>?
          </p>
          <div
            style={{
              padding: '12px',
              borderRadius: 'var(--radius-sm)',
              backgroundColor: 'var(--danger-bg)',
              color: 'var(--danger)',
              fontSize: '0.82rem',
              marginBottom: '20px',
            }}
          >
            ⚠️ Warning: This action will permanently cascade-delete all registered backend servers
            and the configured routing policy for this website.
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setIsDeleteOpen(false)} disabled={formLoading}>
              Cancel
            </button>
            <button type="button" className="btn btn-danger" onClick={handleDelete} disabled={formLoading}>
              {formLoading ? 'Deleting...' : 'Delete Website'}
            </button>
          </div>
        </div>
      </Modal>
    </div>
  );
};

export default Websites;
