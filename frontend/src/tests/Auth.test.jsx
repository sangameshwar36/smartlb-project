import React from 'react';
import { describe, it, expect, beforeEach, vi, afterEach } from 'vitest';
import { renderHook, act } from '@testing-library/react';
import apiClient from '../api/client';
import { AuthProvider, useAuth } from '../context/AuthContext';

describe('Authentication & Token Handling Tests', () => {
  beforeEach(() => {
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  afterEach(() => {
    sessionStorage.clear();
  });

  describe('Axios Request Interceptor', () => {
    it('attaches Bearer token when valid token exists in sessionStorage', async () => {
      sessionStorage.setItem('smartlb_token', 'valid-jwt-token-123');

      const config = { headers: {} };
      // Invoke the request interceptor handler directly
      const requestInterceptor = apiClient.interceptors.request.handlers[0].fulfilled;
      const modifiedConfig = await requestInterceptor(config);

      const authHeader = modifiedConfig.headers.Authorization || modifiedConfig.headers.get?.('Authorization');
      expect(authHeader).toBe('Bearer valid-jwt-token-123');
    });

    it('does not duplicate Bearer prefix if token already includes Bearer', async () => {
      sessionStorage.setItem('smartlb_token', 'Bearer already-prefixed-token');

      const config = { headers: {} };
      const requestInterceptor = apiClient.interceptors.request.handlers[0].fulfilled;
      const modifiedConfig = await requestInterceptor(config);

      const authHeader = modifiedConfig.headers.Authorization || modifiedConfig.headers.get?.('Authorization');
      expect(authHeader).toBe('Bearer already-prefixed-token');
      expect(authHeader).not.toContain('Bearer Bearer');
    });

    it('does not attach Authorization header when token is undefined or string "undefined"', async () => {
      sessionStorage.setItem('smartlb_token', 'undefined');

      const config = { headers: { Authorization: 'stale-header' } };
      const requestInterceptor = apiClient.interceptors.request.handlers[0].fulfilled;
      const modifiedConfig = await requestInterceptor(config);

      const authHeader = modifiedConfig.headers.Authorization || modifiedConfig.headers.get?.('Authorization');
      expect(authHeader).toBeUndefined();
    });

    it('does not attach Authorization header when token is string "null" or empty', async () => {
      sessionStorage.setItem('smartlb_token', 'null');

      const config = { headers: {} };
      const requestInterceptor = apiClient.interceptors.request.handlers[0].fulfilled;
      const modifiedConfig = await requestInterceptor(config);

      const authHeader = modifiedConfig.headers.Authorization || modifiedConfig.headers.get?.('Authorization');
      expect(authHeader).toBeUndefined();
    });
  });

  describe('Axios Response Interceptor (401 Handling)', () => {
    it('clears sessionStorage on 401 error', async () => {
      sessionStorage.setItem('smartlb_token', 'token-to-be-cleared');
      sessionStorage.setItem('smartlb_user', '{"name":"Alice"}');
      sessionStorage.setItem('smartlb_active_tenant_id', '10');

      const error401 = { response: { status: 401 } };
      const responseInterceptorRejected = apiClient.interceptors.response.handlers[0].rejected;

      await expect(responseInterceptorRejected(error401)).rejects.toEqual(error401);

      expect(sessionStorage.getItem('smartlb_token')).toBeNull();
      expect(sessionStorage.getItem('smartlb_user')).toBeNull();
      expect(sessionStorage.getItem('smartlb_active_tenant_id')).toBeNull();
    });
  });

  describe('AuthContext login & logout', () => {
    it('extracts token from response.data.accessToken and saves to sessionStorage', async () => {
      const mockPost = vi.spyOn(apiClient, 'post').mockResolvedValueOnce({
        data: {
          accessToken: 'server-jwt-access-token',
          tokenType: 'Bearer',
          expiresInMs: 3600000,
          user: { fullName: 'Bob', email: 'bob@example.com', role: 'CUSTOMER' },
        },
      });

      const mockGet = vi.spyOn(apiClient, 'get').mockResolvedValue({
        data: [{ id: 1, name: 'Bob Corp' }],
      });

      const wrapper = ({ children }) => <AuthProvider>{children}</AuthProvider>;
      const { result } = renderHook(() => useAuth(), { wrapper });

      await act(async () => {
        await result.current.login('bob@example.com', 'password123');
      });

      expect(sessionStorage.getItem('smartlb_token')).toBe('server-jwt-access-token');
      expect(result.current.token).toBe('server-jwt-access-token');
      expect(result.current.isAuthenticated).toBe(true);
      expect(result.current.user?.email).toBe('bob@example.com');
      expect(result.current.tenants).toHaveLength(1);
    });

    it('extracts token from response.data.token fallback if server returns token alias', async () => {
      vi.spyOn(apiClient, 'post').mockResolvedValueOnce({
        data: {
          token: 'server-alias-token-xyz',
          user: { fullName: 'Charlie', email: 'charlie@example.com' },
        },
      });

      vi.spyOn(apiClient, 'get').mockResolvedValue({ data: [] });

      const wrapper = ({ children }) => <AuthProvider>{children}</AuthProvider>;
      const { result } = renderHook(() => useAuth(), { wrapper });

      await act(async () => {
        await result.current.login('charlie@example.com', 'password123');
      });

      expect(sessionStorage.getItem('smartlb_token')).toBe('server-alias-token-xyz');
      expect(result.current.token).toBe('server-alias-token-xyz');
      expect(result.current.isAuthenticated).toBe(true);
    });

    it('throws error and does not store string "undefined" if server returns empty token', async () => {
      vi.spyOn(apiClient, 'post').mockResolvedValueOnce({
        data: {
          somethingElse: 'no-token-here',
        },
      });

      const wrapper = ({ children }) => <AuthProvider>{children}</AuthProvider>;
      const { result } = renderHook(() => useAuth(), { wrapper });

      await expect(
        act(async () => {
          await result.current.login('bad@example.com', 'pwd');
        })
      ).rejects.toThrow('Authentication failed: No valid access token received from server.');

      expect(sessionStorage.getItem('smartlb_token')).toBeNull();
      expect(result.current.token).toBeNull();
      expect(result.current.isAuthenticated).toBe(false);
    });

    it('logout clears state and removes all session items', async () => {
      sessionStorage.setItem('smartlb_token', 'token-to-remove');
      sessionStorage.setItem('smartlb_user', '{"name":"Alice"}');
      sessionStorage.setItem('smartlb_active_tenant_id', '5');

      const wrapper = ({ children }) => <AuthProvider>{children}</AuthProvider>;
      const { result } = renderHook(() => useAuth(), { wrapper });

      act(() => {
        result.current.logout();
      });

      expect(sessionStorage.getItem('smartlb_token')).toBeNull();
      expect(sessionStorage.getItem('smartlb_user')).toBeNull();
      expect(sessionStorage.getItem('smartlb_active_tenant_id')).toBeNull();
      expect(result.current.token).toBeNull();
      expect(result.current.user).toBeNull();
      expect(result.current.isAuthenticated).toBe(false);
    });
  });
});
