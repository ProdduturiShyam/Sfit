// FILE: frontend/src/api/index.js

const RAW_BASE_URL = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/+$/, '');
export const API_BASE_URL = RAW_BASE_URL
  ? (RAW_BASE_URL.endsWith('/api') ? RAW_BASE_URL : `${RAW_BASE_URL}/api`)
  : '/api';

export const AUTH_SESSION_DURATION_MS = 5 * 60 * 60 * 1000;

const USER_TOKEN_KEY = 'sfit-user-token';
const USER_TOKEN_EXPIRY_KEY = 'sfit-user-token-expires-at';
const ADMIN_TOKEN_KEY = 'sfit-admin-token';
const ADMIN_TOKEN_EXPIRY_KEY = 'sfit-admin-token-expires-at';

function getStoredToken(tokenKey, expiryKey) {
  const token = sessionStorage.getItem(tokenKey);
  const expiresAt = Number(sessionStorage.getItem(expiryKey));
  if (!token || !Number.isFinite(expiresAt) || expiresAt <= Date.now()) {
    sessionStorage.removeItem(tokenKey);
    sessionStorage.removeItem(expiryKey);
    return null;
  }
  return token;
}

function setStoredToken(tokenKey, expiryKey, token) {
  if (!token) {
    sessionStorage.removeItem(tokenKey);
    sessionStorage.removeItem(expiryKey);
    return;
  }
  sessionStorage.setItem(tokenKey, token);
  sessionStorage.setItem(expiryKey, String(Date.now() + AUTH_SESSION_DURATION_MS));
}

export function setUserAuthToken(token) {
  setStoredToken(USER_TOKEN_KEY, USER_TOKEN_EXPIRY_KEY, token);
}

export function getUserAuthToken() {
  return getStoredToken(USER_TOKEN_KEY, USER_TOKEN_EXPIRY_KEY);
}

export function getUserAuthTokenExpiresAt() {
  return getUserAuthToken() ? Number(sessionStorage.getItem(USER_TOKEN_EXPIRY_KEY)) : null;
}

export function getUserAuthHeaders() {
  const token = getUserAuthToken();
  return token ? { Authorization: `Bearer ${token}` } : {};
}

export function getAdminAuthToken() {
  return getStoredToken(ADMIN_TOKEN_KEY, ADMIN_TOKEN_EXPIRY_KEY);
}

export function setAdminAuthToken(token) {
  setStoredToken(ADMIN_TOKEN_KEY, ADMIN_TOKEN_EXPIRY_KEY, token);
}

/**
 * Fetch clothing catalog from backend
 */
export async function getProducts(params = {}) {
  const query = new URLSearchParams(params).toString();
  const response = await fetch(`${API_BASE_URL}/products${query ? `?${query}` : ''}`, {
    headers: getUserAuthHeaders()
  });
  if (!response.ok) {
    throw new Error(`Failed to fetch products: ${response.status} ${response.statusText}`);
  }
  return await response.json();
}

/**
 * Fetch a single product by ID
 */
export async function getProductById(id) {
  const response = await fetch(`${API_BASE_URL}/products/${encodeURIComponent(id)}`, {
    headers: getUserAuthHeaders()
  });
  if (!response.ok) {
    throw new Error(`Failed to fetch product ${id}: ${response.status} ${response.statusText}`);
  }
  return await response.json();
}

/**
 * Submit user images and garment information to AI Virtual Try-On backend.
 */
export async function processTryOn(payload, { signal } = {}) {
  const formData = new FormData();

  if (payload.front) formData.append('front', payload.front);
  if (payload.back) formData.append('back', payload.back);
  if (payload.left) formData.append('left', payload.left);
  if (payload.right) formData.append('right', payload.right);
  if (payload.productId) formData.append('productId', payload.productId);
  if (payload.preferredSize) formData.append('preferredSize', payload.preferredSize);
  if (payload.garmentImage) formData.append('garmentImage', payload.garmentImage);
  if (payload.garmentName) formData.append('garmentName', payload.garmentName);
  if (payload.category) formData.append('category', payload.category);

  const controller = new AbortController();
  const timeoutId = setTimeout(() => controller.abort(), 120000);
  const abortOnCallerSignal = () => controller.abort();

  let response;
  try {
    if (signal?.aborted) {
      controller.abort();
    } else {
      signal?.addEventListener('abort', abortOnCallerSignal, { once: true });
    }

    response = await fetch(`${API_BASE_URL}/try-on`, {
      method: 'POST',
      body: formData,
      headers: getUserAuthHeaders(),
      signal: controller.signal
    });
  } catch (error) {
    if (signal?.aborted) throw error;
    if (error.name === 'AbortError') {
      throw new Error('Virtual try-on took too long and timed out. Please try again.');
    }
    throw error;
  } finally {
    clearTimeout(timeoutId);
    signal?.removeEventListener('abort', abortOnCallerSignal);
  }

  const responseText = await response.text();
  let data;
  try {
    data = responseText ? JSON.parse(responseText) : {};
  } catch {
    throw new Error(`AI fitting processing failed: Server returned invalid format (${response.status})`);
  }

  if (!response.ok || !data.success) {
    const errorMessage = data.details || data.error || data.message || `AI fitting processing failed (${response.status})`;
    const error = new Error(errorMessage);
    error.stage = data.stage || 'try-on';
    error.details = data.details;
    error.status = response.status;
    error.retryAfterSeconds = Number(response.headers.get('Retry-After')) || 0;
    throw error;
  }

  return data;
}

/**
 * Extract garment image and product details from shopping websites.
 */
export async function extractProductFromUrl(url) {
  const response = await fetch(`${API_BASE_URL}/extract-url`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...getUserAuthHeaders() },
    body: JSON.stringify({ url })
  });

  const responseText = await response.text();
  let data;
  try {
    data = responseText ? JSON.parse(responseText) : {};
  } catch {
    throw new Error(`Extraction service returned invalid response format (${response.status})`);
  }

  if (!response.ok || !data.success) {
    const err = new Error(data.error || data.message || `Unable to extract garment image (${response.status})`);
    err.status = response.status;
    err.isFashion = data.isFashion;
    throw err;
  }

  return data;
}
