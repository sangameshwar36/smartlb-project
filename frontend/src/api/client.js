import axios from 'axios';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

const apiClient = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

// Attach Authorization header if token exists in sessionStorage
apiClient.interceptors.request.use(
  (config) => {
    const token = sessionStorage.getItem('smartlb_token');

    if (
      token &&
      token !== 'undefined' &&
      token !== 'null' &&
      token.trim() !== ''
    ) {
      // Avoid adding the Bearer prefix twice.
      const rawToken = token.startsWith('Bearer ') ? token.substring(7).trim() : token.trim();
      const authHeaderValue = `Bearer ${rawToken}`;

      if (typeof config.headers?.set === 'function') {
        config.headers.set('Authorization', authHeaderValue);
      } else {
        config.headers.Authorization = authHeaderValue;
      }
    } else {
      if (typeof config.headers?.delete === 'function') {
        config.headers.delete('Authorization');
      } else if (config.headers) {
        delete config.headers.Authorization;
      }
    }

    return config;
  },
  (error) => Promise.reject(error)
);

// Intercept 401 Unauthorized responses to clear stale credentials
apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response && error.response.status === 401) {
      sessionStorage.removeItem('smartlb_token');
      sessionStorage.removeItem('smartlb_user');
      sessionStorage.removeItem('smartlb_active_tenant_id');
      if (
        typeof window !== 'undefined' &&
        window.location &&
        window.location.pathname !== '/login' &&
        window.location.pathname !== '/register'
      ) {
        window.location.href = '/login';
      }
    }
    return Promise.reject(error);
  }
);

export default apiClient;
