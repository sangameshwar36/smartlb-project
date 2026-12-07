import React, { useState } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { ShieldCheck, LogIn, KeyRound, Building2, ExternalLink } from 'lucide-react';
import Alert from '../components/Alert';
import apiClient from '../api/client';

const Login = () => {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  // Enterprise SSO State
  const [showSsoModal, setShowSsoModal] = useState(false);
  const [ssoEmail, setSsoEmail] = useState('');
  const [ssoLoading, setSsoLoading] = useState(false);
  const [ssoDiscovery, setSsoDiscovery] = useState(null);
  const [ssoError, setSsoError] = useState('');

  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = location.state?.from?.pathname || '/';

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!email.trim() || !password) {
      setError('Please provide both email and password.');
      return;
    }

    setLoading(true);
    try {
      await login(email.trim(), password);
      navigate(from, { replace: true });
    } catch (err) {
      const msg = err.response?.data?.message || err.response?.data?.detail || 'Invalid email or password.';
      setError(msg);
    } finally {
      setLoading(false);
    }
  };

  const handleSsoDiscover = async (e) => {
    e.preventDefault();
    setSsoError('');
    setSsoDiscovery(null);

    if (!ssoEmail.trim() || !ssoEmail.includes('@')) {
      setSsoError('Please enter a valid corporate email address (e.g., name@company.com).');
      return;
    }

    setSsoLoading(true);
    try {
      const res = await apiClient.get(`/auth/sso/discover?email=${encodeURIComponent(ssoEmail.trim())}`);
      setSsoDiscovery(res.data);
      if (!res.data.ssoConfigured) {
        setSsoError(`Enterprise SSO is not configured for domain '${res.data.corporateEmailDomain || ssoEmail.split('@')[1]}'.`);
      }
    } catch (err) {
      setSsoError(err.response?.data?.message || 'Failed to discover enterprise Identity Provider.');
    } finally {
      setSsoLoading(false);
    }
  };

  const handleProceedSso = () => {
    if (!ssoDiscovery) return;
    const targetUrl = ssoDiscovery.protocol === 'SAML2' ? ssoDiscovery.samlSsoUrl : ssoDiscovery.authorizationUrl;
    if (targetUrl) {
      window.location.href = targetUrl;
    }
  };

  return (
    <div
      style={{
        minHeight: '100vh',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        backgroundColor: 'var(--bg-primary)',
        padding: '20px',
      }}
    >
      <div
        className="card animate-fade-in"
        style={{
          width: '100%',
          maxWidth: '420px',
          padding: '36px 30px',
          borderColor: 'var(--border-color)',
        }}
      >
        <div style={{ textAlign: 'center', marginBottom: '28px' }}>
          <div
            style={{
              width: '48px',
              height: '48px',
              borderRadius: 'var(--radius-md)',
              background: 'linear-gradient(135deg, #6366f1 0%, #4f46e5 100%)',
              color: '#fff',
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'center',
              marginBottom: '14px',
              boxShadow: '0 6px 16px var(--primary-glow)',
            }}
          >
            <ShieldCheck size={28} />
          </div>
          <h1 style={{ fontSize: '1.4rem', fontWeight: 700, color: 'var(--text-primary)' }}>
            SmartLB-AI
          </h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Multi-Tenant LBaaS Management Platform
          </p>
        </div>

        <Alert type="error" message={error} onClose={() => setError('')} />

        <form onSubmit={handleSubmit}>
          <div style={{ marginBottom: '16px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Work Email
            </label>
            <input
              type="email"
              className="input-field"
              placeholder="user@example.com"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
              autoFocus
            />
          </div>

          <div style={{ marginBottom: '24px' }}>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
              Password
            </label>
            <input
              type="password"
              className="input-field"
              placeholder="••••••••"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
          </div>

          <button
            type="submit"
            className="btn btn-primary"
            style={{ width: '100%', padding: '10px', fontSize: '0.9rem', marginBottom: '14px' }}
            disabled={loading}
          >
            <LogIn size={16} />
            <span>{loading ? 'Authenticating...' : 'Sign In'}</span>
          </button>
        </form>

        <div style={{ display: 'flex', alignItems: 'center', margin: '14px 0', color: 'var(--text-muted)' }}>
          <div style={{ flex: 1, height: '1px', background: 'var(--border-color)' }}></div>
          <span style={{ padding: '0 10px', fontSize: '0.75rem', textTransform: 'uppercase', letterSpacing: '0.5px' }}>or</span>
          <div style={{ flex: 1, height: '1px', background: 'var(--border-color)' }}></div>
        </div>

        <button
          type="button"
          className="btn btn-secondary"
          style={{
            width: '100%',
            padding: '10px',
            fontSize: '0.9rem',
            marginBottom: '18px',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            gap: '8px',
            borderColor: 'var(--border-color)'
          }}
          onClick={() => setShowSsoModal(true)}
        >
          <Building2 size={16} style={{ color: 'var(--primary)' }} />
          <span>Continue with Enterprise SSO</span>
        </button>

        <div style={{ textAlign: 'center', fontSize: '0.85rem', color: 'var(--text-muted)' }}>
          Don't have an account?{' '}
          <Link to="/register" style={{ color: 'var(--primary)', fontWeight: 600 }}>
            Create one
          </Link>
        </div>

        {/* Enterprise SSO Modal */}
        {showSsoModal && (
          <div
            style={{
              position: 'fixed',
              top: 0,
              left: 0,
              right: 0,
              bottom: 0,
              backgroundColor: 'rgba(0, 0, 0, 0.75)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              zIndex: 9999,
              padding: '16px'
            }}
          >
            <div
              className="card animate-fade-in"
              style={{
                width: '100%',
                maxWidth: '420px',
                padding: '28px',
                background: 'var(--bg-card)',
                borderColor: 'var(--border-color)',
                borderRadius: 'var(--radius-lg)'
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: '10px', marginBottom: '16px' }}>
                <div style={{ padding: '8px', borderRadius: '8px', background: 'rgba(99, 102, 241, 0.1)', color: '#6366f1' }}>
                  <KeyRound size={22} />
                </div>
                <div>
                  <h3 style={{ fontSize: '1.15rem', fontWeight: 600, color: 'var(--text-primary)', margin: 0 }}>
                    Enterprise Single Sign-On
                  </h3>
                  <p style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', margin: 0 }}>
                    Authenticate with your corporate identity provider
                  </p>
                </div>
              </div>

              <Alert type="error" message={ssoError} onClose={() => setSsoError('')} />

              {!ssoDiscovery?.ssoConfigured ? (
                <form onSubmit={handleSsoDiscover}>
                  <div style={{ marginBottom: '16px' }}>
                    <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: '6px', color: 'var(--text-secondary)' }}>
                      Corporate Email Address
                    </label>
                    <input
                      type="email"
                      className="input-field"
                      placeholder="alex@acmecorp.com"
                      value={ssoEmail}
                      onChange={(e) => setSsoEmail(e.target.value)}
                      required
                      autoFocus
                    />
                    <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)', display: 'block', marginTop: '4px' }}>
                      We'll automatically discover your organization's SAML 2.0 or OIDC IdP.
                    </span>
                  </div>

                  <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      onClick={() => { setShowSsoModal(false); setSsoDiscovery(null); setSsoError(''); }}
                    >
                      Cancel
                    </button>
                    <button type="submit" className="btn btn-primary" disabled={ssoLoading}>
                      {ssoLoading ? 'Discovering...' : 'Continue with SSO'}
                    </button>
                  </div>
                </form>
              ) : (
                <div>
                  <div style={{ padding: '14px', borderRadius: '8px', background: 'rgba(16, 185, 129, 0.08)', border: '1px solid rgba(16, 185, 129, 0.2)', marginBottom: '18px' }}>
                    <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '6px' }}>
                      <span style={{ fontWeight: 600, color: '#10b981', fontSize: '0.9rem' }}>
                        IdP Verified
                      </span>
                      <span className="badge" style={{ background: '#6366f1', color: '#fff', fontSize: '0.7rem', padding: '2px 8px', borderRadius: '12px' }}>
                        {ssoDiscovery.protocol}
                      </span>
                    </div>
                    <p style={{ margin: 0, fontSize: '0.85rem', color: 'var(--text-primary)' }}>
                      <strong>{ssoDiscovery.displayName || 'Corporate SSO'}</strong> ({ssoDiscovery.corporateEmailDomain})
                    </p>
                  </div>

                  <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      onClick={() => { setSsoDiscovery(null); setSsoEmail(''); }}
                    >
                      Back
                    </button>
                    <button
                      type="button"
                      className="btn btn-primary"
                      onClick={handleProceedSso}
                      style={{ display: 'flex', alignItems: 'center', gap: '6px' }}
                    >
                      <span>Proceed to {ssoDiscovery.protocol} Login</span>
                      <ExternalLink size={14} />
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};

export default Login;
