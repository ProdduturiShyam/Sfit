import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { API_BASE_URL, getUserAuthToken, getUserAuthTokenExpiresAt, setAdminAuthToken, setUserAuthToken } from '../api';

const AuthContext = createContext(null);

async function readJson(response) {
  try {
    return await response.json();
  } catch {
    throw new Error('Authentication service returned an invalid response.');
  }
}

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => getUserAuthToken());
  const [user, setUser] = useState(null);
  const [quota, setQuota] = useState(null);
  const [isLoading, setIsLoading] = useState(() => Boolean(getUserAuthToken()));

  const logout = useCallback(() => {
    setUserAuthToken(null);
    setAdminAuthToken(null);
    setToken(null);
    setUser(null);
    setQuota(null);
  }, []);

  const refreshQuota = useCallback(async () => {
    if (!token) return null;
    const response = await fetch(`${API_BASE_URL}/auth/quota`, {
      headers: { Authorization: `Bearer ${token}` }
    });
    const data = await readJson(response);
    if (response.status === 401) {
      logout();
      return null;
    }
    if (!response.ok) {
      throw new Error(data.message || `Unable to load generation quota (${response.status}).`);
    }
    setQuota(data);
    return data;
  }, [logout, token]);

  useEffect(() => {
    if (!token) return undefined;
    const expiresAt = getUserAuthTokenExpiresAt();
    if (expiresAt === null) {
      logout();
      return undefined;
    }
    const timer = window.setTimeout(logout, Math.max(0, expiresAt - Date.now()));
    return () => window.clearTimeout(timer);
  }, [token, logout]);

  useEffect(() => {
    if (!token) {
      setIsLoading(false);
      return undefined;
    }

    let active = true;
    fetch(`${API_BASE_URL}/auth/me`, {
      headers: { Authorization: `Bearer ${token}` }
    })
      .then(async (response) => {
        const data = await readJson(response);
        if (!response.ok) throw new Error(data.message || 'Session expired.');
        return data;
      })
      .then((data) => {
        if (!active) return;
        setUser(data.user);
        setQuota(data.quota);
      })
      .catch(() => {
        if (active) logout();
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });

    return () => {
      active = false;
    };
  }, [token, logout]);

  const login = useCallback(async (username, password) => {
    const response = await fetch(`${API_BASE_URL}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password })
    });
    const data = await readJson(response);
    if (!response.ok || !data.token) {
      throw new Error(data.message || 'Unable to sign in. Check your username and password.');
    }
    setUserAuthToken(data.token);
    setToken(data.token);
    setUser(data.user);
    setQuota(data.quota);
    return data;
  }, []);

  const requestAccess = useCallback(async (request) => {
    const response = await fetch(`${API_BASE_URL}/auth/access-requests`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(request)
    });
    const data = await readJson(response);
    if (!response.ok) {
      throw new Error(data.message || 'Unable to submit your access request.');
    }
    return data;
  }, []);

  const value = useMemo(() => ({
    token,
    user,
    quota,
    isLoading,
    login,
    requestAccess,
    logout,
    refreshQuota
  }), [token, user, quota, isLoading, login, requestAccess, logout, refreshQuota]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used within an AuthProvider');
  return context;
}
