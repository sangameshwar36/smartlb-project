import React, { createContext, useContext, useState, useEffect, useRef } from 'react';
import apiClient from '../api/client';

const AuthContext = createContext(null);

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(() => {
    const saved = sessionStorage.getItem('smartlb_user');
    if (!saved || saved === 'undefined' || saved === 'null') {
      return null;
    }
    try {
      return JSON.parse(saved);
    } catch {
      return null;
    }
  });

  const [token, setToken] = useState(() => {
    const savedToken = sessionStorage.getItem('smartlb_token');
    return savedToken && savedToken !== 'undefined' && savedToken !== 'null' && savedToken.trim() !== ''
      ? savedToken
      : null;
  });

  const [tenants, setTenants] = useState([]);
  const [activeTenant, setActiveTenant] = useState(null);
  const [loading, setLoading] = useState(true);
  const lastLoadedTokenRef = useRef(null);

  // Load tenants whenever authentication state is valid
  const loadTenants = async () => {
    try {
      const response = await apiClient.get('/tenants/me');
      const tenantList = response.data || [];
      setTenants(tenantList);

      const savedTenantId = sessionStorage.getItem('smartlb_active_tenant_id');
      if (savedTenantId) {
        const found = tenantList.find((t) => t.id.toString() === savedTenantId);
        if (found) {
          setActiveTenant(found);
          return;
        }
      }

      if (tenantList.length > 0) {
        setActiveTenant(tenantList[0]);
        sessionStorage.setItem('smartlb_active_tenant_id', tenantList[0].id.toString());
      } else {
        setActiveTenant(null);
        sessionStorage.removeItem('smartlb_active_tenant_id');
      }
    } catch (err) {
      console.error('Failed to load tenants:', err);
      setTenants([]);
      setActiveTenant(null);
    }
  };

  useEffect(() => {
    if (token) {
      if (lastLoadedTokenRef.current !== token) {
        lastLoadedTokenRef.current = token;
        loadTenants().finally(() => setLoading(false));
      }
    } else {
      lastLoadedTokenRef.current = null;
      setLoading(false);
    }
  }, [token]);

  const selectActiveTenant = (tenant) => {
    setActiveTenant(tenant);
    if (tenant) {
      sessionStorage.setItem('smartlb_active_tenant_id', tenant.id.toString());
    } else {
      sessionStorage.removeItem('smartlb_active_tenant_id');
    }
  };

  const login = async (email, password) => {
    const response = await apiClient.post('/auth/login', { email, password });
    const jwtToken = response.data?.accessToken || response.data?.token;

    if (
      !jwtToken ||
      typeof jwtToken !== 'string' ||
      jwtToken.trim() === '' ||
      jwtToken === 'undefined' ||
      jwtToken === 'null'
    ) {
      throw new Error('Authentication failed: No valid access token received from server.');
    }

    const cleanToken = jwtToken.startsWith('Bearer ') ? jwtToken.substring(7).trim() : jwtToken.trim();
    const userData = response.data?.user || { email, role: 'CUSTOMER' };

    sessionStorage.setItem('smartlb_token', cleanToken);
    sessionStorage.setItem('smartlb_user', JSON.stringify(userData));
    lastLoadedTokenRef.current = cleanToken;
    setToken(cleanToken);
    setUser(userData);

    await loadTenants();
    return userData;
  };

  const register = async (fullName, email, password) => {
    const response = await apiClient.post('/auth/register', { fullName, email, password });
    return response.data;
  };

  const logout = () => {
    lastLoadedTokenRef.current = null;
    sessionStorage.removeItem('smartlb_token');
    sessionStorage.removeItem('smartlb_user');
    sessionStorage.removeItem('smartlb_active_tenant_id');
    setToken(null);
    setUser(null);
    setTenants([]);
    setActiveTenant(null);
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        tenants,
        activeTenant,
        loading,
        setActiveTenant: selectActiveTenant,
        refreshTenants: loadTenants,
        login,
        register,
        logout,
        isAuthenticated: !!token,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};
