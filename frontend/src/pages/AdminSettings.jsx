import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, Check, KeyRound, LockKeyhole, Pencil, Save, ShieldCheck, Trash2, X } from 'lucide-react';
import { API_BASE_URL, getAdminAuthToken, getUserAuthToken, setAdminAuthToken } from '../api';

function formatCountdown(totalSeconds) {
  const seconds = Math.max(0, Number(totalSeconds) || 0);
  const hours = Math.floor(seconds / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  const remainder = seconds % 60;
  return [hours, minutes, remainder].map(value => String(value).padStart(2, '0')).join(':');
}

export default function AdminSettings() {
  const navigate = useNavigate();
  const [status, setStatus] = useState(null);
  const [hfToken, setHfToken] = useState('');
  const [hfTokenName, setHfTokenName] = useState('');
  const [editingTokenIndex, setEditingTokenIndex] = useState(null);
  const [editedTokenName, setEditedTokenName] = useState('');
  const [editedTokenValue, setEditedTokenValue] = useState('');
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState('');
  const [countdown, setCountdown] = useState(0);

  async function adminFetch(path, options = {}) {
    const userToken = getUserAuthToken();
    const token = userToken || getAdminAuthToken();
    if (!token) {
      navigate('/admin/login', { replace: true });
      throw new Error('Please sign in as an administrator.');
    }
    const response = await fetch(`${API_BASE_URL}${path}`, {
      ...options,
      headers: {
        Authorization: `Bearer ${token}`,
        ...(options.body ? { 'Content-Type': 'application/json' } : {}),
        ...options.headers
      }
    });
    let result;
    try {
      result = await response.json();
    } catch {
      if (!response.ok) {
        throw new Error(`Admin API request failed (HTTP ${response.status}); the server returned an unreadable response.`);
      }
      throw new Error('Admin API returned an unreadable response.');
    }
    if (response.status === 401 || response.status === 403) {
      if (userToken) {
        navigate('/admin/dashboard', { replace: true });
        throw new Error('Your administrator session could not access API key settings.');
      }
      setAdminAuthToken(null);
      navigate('/admin/login', { replace: true });
      throw new Error('Admin session expired. Please sign in again.');
    }
    if (!response.ok) {
      throw new Error(result.error || result.message || result.detail
        || `Admin API request failed (HTTP ${response.status}).`);
    }
    return result;
  }

  async function loadStatus() {
    try {
      const nextStatus = await adminFetch('/admin/api-keys');
      setStatus(nextStatus);
      setError('');
    } catch (requestError) {
      setError(requestError.message);
    }
  }

  useEffect(() => {
    loadStatus();
    const refresh = setInterval(loadStatus, 15000);
    return () => clearInterval(refresh);
  }, []);

  useEffect(() => {
    setCountdown(Number(status?.secondsUntilSwitch) || 0);
  }, [status]);

  useEffect(() => {
    const timer = setInterval(() => {
      setCountdown(seconds => Math.max(0, seconds - 1));
    }, 1000);
    return () => clearInterval(timer);
  }, []);

  async function saveHuggingFaceToken(value, name) {
    setSaving('addToken');
    setError('');
    setMessage('');
    try {
      setStatus(await adminFetch('/admin/api-keys/tokens', {
        method: 'POST',
        body: JSON.stringify({ huggingFaceToken: value, name })
      }));
      setHfToken('');
      setHfTokenName('');
      setMessage('Hugging Face token added and encrypted in the database.');
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setSaving('');
    }
  }

  function startEditingToken(token) {
    setEditingTokenIndex(token.index);
    setEditedTokenName(token.customName ? token.name : '');
    setEditedTokenValue('');
    setError('');
    setMessage('');
  }

  function cancelEditingToken() {
    setEditingTokenIndex(null);
    setEditedTokenName('');
    setEditedTokenValue('');
  }

  async function saveTokenEdits(index) {
    setSaving(`edit-${index}`);
    setError('');
    setMessage('');
    try {
      setStatus(await adminFetch(`/admin/api-keys/tokens/${index}`, {
        method: 'PUT',
        body: JSON.stringify({ name: editedTokenName, huggingFaceToken: editedTokenValue })
      }));
      setMessage(`Token ${index} updated.`);
      cancelEditingToken();
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setSaving('');
    }
  }

  async function removeHuggingFaceToken(token) {
    const label = token.name || `Token ${token.index}`;
    if (!window.confirm(`Remove ${label}?`)) {
      return;
    }
    setSaving(`remove-${token.index}`);
    setError('');
    setMessage('');
    try {
      setStatus(await adminFetch(`/admin/api-keys/tokens/${token.index}`, { method: 'DELETE' }));
      setMessage(`${label} removed.`);
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setSaving('');
    }
  }

  return (
    <main className="admin-settings-main relative isolate min-h-[75vh] overflow-hidden bg-[#FAF8F5] px-4 py-8 sm:px-8 sm:py-12">
      <div aria-hidden="true" className="pointer-events-none absolute inset-x-0 top-0 -z-10 h-96 bg-gradient-to-b from-[#F2EBDD] via-[#FAF8F5] to-transparent" />
      <div className="mx-auto max-w-3xl">
        <div className="admin-settings-toolbar mb-7 flex items-center justify-start gap-4">
          <Link to="/" className="inline-flex items-center gap-2 rounded-full px-3 py-2 text-sm font-semibold text-[#6E675F] transition hover:bg-white/70 hover:text-[#1A1817]">
            <ArrowLeft className="h-4 w-4" aria-hidden="true" /> Catalog
          </Link>
        </div>

        <section className="admin-settings-hero relative isolate mb-7 overflow-hidden rounded-[2rem] bg-gradient-to-br from-[#302D29] via-[#1A1817] to-[#100F0E] p-7 text-white shadow-[0_24px_70px_rgba(26,24,23,0.18)] sm:p-10">
          <div aria-hidden="true" className="pointer-events-none absolute -right-16 -top-24 -z-10 h-72 w-72 rounded-full bg-[#C59B27]/20 blur-3xl" />
          <div aria-hidden="true" className="pointer-events-none absolute -bottom-28 left-1/3 -z-10 h-56 w-56 rounded-full bg-[#8C6D3F]/20 blur-3xl" />
          <div className="flex items-center justify-between gap-6">
            <div>
              <span className="inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/5 px-3 py-1.5 text-[10px] font-bold uppercase tracking-[.2em] text-[#E7D5A5]">
                <LockKeyhole className="h-3.5 w-3.5" aria-hidden="true" /> Secure control panel
              </span>
              <h1 className="mt-5 font-serif text-5xl font-semibold tracking-tight text-[#FAF8F5] sm:text-6xl">
                SFIT <span className="text-[#D9B960]">ADMIN</span>
              </h1>
              <div className="admin-settings-hero-caption mt-4 flex items-center gap-2 text-[10px] font-bold uppercase tracking-[.22em] text-white/55">
                <span className="h-px w-8 bg-[#C59B27]" />
                Hugging Face management
              </div>
            </div>
            <div className="admin-settings-hero-icon hidden h-20 w-20 shrink-0 items-center justify-center rounded-3xl border border-[#D9B960]/25 bg-gradient-to-br from-[#D9B960]/20 to-white/5 shadow-inner sm:flex">
              <ShieldCheck className="h-10 w-10 text-[#D9B960]" strokeWidth={1.5} aria-hidden="true" />
            </div>
          </div>
        </section>

        {error && <div role="alert" className="mb-5 rounded-2xl border border-red-300 bg-red-50 p-4 text-sm text-red-800 shadow-sm">{error}</div>}
        {message && <div role="status" className="mb-5 rounded-2xl border border-green-300 bg-green-50 p-4 text-sm text-green-900 shadow-sm">{message}</div>}
        {status && !status.encryptionConfigured && <div role="alert" className="mb-5 rounded-2xl border border-amber-300 bg-amber-50 p-4 text-sm text-amber-900 shadow-sm">Set <code>SFIT_API_KEY_ENCRYPTION_SECRET</code> (at least 32 characters) in the backend environment before saving keys.</div>}

        <section className="admin-settings-model-card mb-5 rounded-[1.75rem] border border-[#E8E2D5] bg-white p-5 shadow-[0_18px_50px_rgba(26,24,23,0.07)] sm:p-8">
          <div className="admin-settings-card-heading mb-6 flex items-start justify-between gap-4">
            <div className="flex items-start gap-4">
              <div className="admin-settings-key-icon grid h-12 w-12 shrink-0 place-items-center rounded-2xl bg-[#F4EFE6] text-[#6E5228] shadow-inner">
                <KeyRound className="h-5 w-5" aria-hidden="true" />
              </div>
              <div>
                <h2 className="font-serif text-2xl font-semibold text-[#1A1817] sm:text-3xl">Hugging Face</h2>
                <p className="admin-settings-model-description mt-1 text-sm text-[#6E675F]">IDM-VTON · yisol/IDM-VTON</p>
              </div>
            </div>
            <a
              href="https://huggingface.co/settings/tokens"
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex shrink-0 items-center gap-1.5 rounded-full bg-[#1A1817] px-4 py-2.5 text-xs font-bold text-white shadow-md transition hover:-translate-y-0.5 hover:bg-[#37332D] hover:shadow-lg sm:text-sm"
            >
              Add new +
            </a>
          </div>

          <div className="admin-settings-status mb-6 flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-[#FAF8F5] px-4 py-3">
            <span className="admin-settings-status-label text-xs font-bold uppercase tracking-[.12em] text-[#6E675F]">Hugging Face status</span>
            <span
              aria-live="polite"
              className={`inline-flex items-center gap-2 rounded-full px-3 py-1.5 text-xs font-bold ${
                status?.huggingFaceConfigured
                  ? 'bg-[#E8F4E9] text-[#27643A]'
                  : 'bg-[#F0ECE5] text-[#6E675F]'
              }`}
            >
              <span className={`h-2 w-2 rounded-full ${status?.huggingFaceConfigured ? 'bg-[#3F8F57]' : 'bg-[#9E968B]'}`} />
              {status
                ? status.huggingFaceConfigured
                  ? `Configured · ${status.huggingFaceMasked}`
                  : 'Not configured'
                : 'Checking status…'}
            </span>
          </div>

          <div className="admin-settings-rotation mb-6 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-[#E8E2D5] px-4 py-3">
            <div>
              <p className="text-xs font-bold uppercase tracking-[.12em] text-[#6E675F]">Currently active</p>
              <p className="mt-1 text-sm font-semibold text-[#34312C]">
                {status?.activeTokenName || (status?.activeTokenIndex ? `Token ${status.activeTokenIndex}` : '—')} · {status?.activeTokenRole || 'NONE'} · {status?.activeTokenMasked || 'Checking…'}
              </p>
            </div>
            <div className="rounded-xl bg-[#FAF8F5] px-4 py-2 text-right">
              <p className="text-[10px] font-bold uppercase tracking-[.12em] text-[#6E675F]">Switches in</p>
              <p aria-live="polite" className="font-mono text-lg font-bold tabular-nums text-[#1A1817]">
                {formatCountdown(countdown)}
              </p>
            </div>
          </div>

          <div className="mb-6 flex items-center justify-between gap-3">
            <div>
              <h3 className="text-sm font-bold text-[#34312C]">Saved tokens</h3>
              <p className="mt-1 text-xs text-[#6E675F]">The first five rotate hourly; additional tokens are used as backups.</p>
            </div>
            <span className="rounded-full bg-[#F4EFE6] px-3 py-1.5 text-xs font-bold text-[#6E5228]">
              {status?.tokenCount || 0} saved
            </span>
          </div>

          {status?.huggingFaceTokens?.length > 0 ? (
            <ul className="mb-6 space-y-2">
              {status.huggingFaceTokens.map(token => (
                <li key={token.index} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-[#EEE9E0] px-4 py-3">
                  {editingTokenIndex === token.index ? (
                    <div className="w-full space-y-3">
                      <label className="block text-xs font-semibold text-[#34312C]">
                        Token name
                        <input
                          type="text"
                          maxLength={80}
                          value={editedTokenName}
                          onChange={event => setEditedTokenName(event.target.value)}
                          placeholder={`Default: Token ${token.index}`}
                          className="mt-1.5 w-full rounded-lg border border-[#D8D2C7] px-3 py-2 text-sm outline-none focus:border-[#8C6D3F]"
                        />
                      </label>
                      <label className="block text-xs font-semibold text-[#34312C]">
                        Replace token (optional)
                        <input
                          type="password"
                          autoComplete="new-password"
                          value={editedTokenValue}
                          onChange={event => setEditedTokenValue(event.target.value)}
                          placeholder="Leave blank to keep the current token"
                          className="mt-1.5 w-full rounded-lg border border-[#D8D2C7] px-3 py-2 text-sm outline-none focus:border-[#8C6D3F]"
                        />
                      </label>
                      <div className="flex gap-2">
                        <button
                          type="button"
                          disabled={Boolean(saving)}
                          onClick={() => saveTokenEdits(token.index)}
                          className="inline-flex items-center gap-2 rounded-full bg-[#1A1817] px-4 py-2 text-xs font-bold text-white disabled:opacity-40"
                        >
                          <Save className="h-3.5 w-3.5" aria-hidden="true" />
                          {saving === `edit-${token.index}` ? 'Saving…' : 'Save changes'}
                        </button>
                        <button
                          type="button"
                          disabled={Boolean(saving)}
                          onClick={cancelEditingToken}
                          className="inline-flex items-center gap-2 rounded-full border border-[#E8E2D5] px-4 py-2 text-xs font-semibold text-[#39352F] disabled:opacity-40"
                        >
                          <X className="h-3.5 w-3.5" aria-hidden="true" /> Cancel
                        </button>
                      </div>
                    </div>
                  ) : (
                    <>
                      <div className="flex min-w-0 items-center gap-3">
                        <span className={`h-2.5 w-2.5 shrink-0 rounded-full ${token.active ? 'bg-[#3F8F57]' : 'bg-[#C8BFAF]'}`} />
                        <div className="min-w-0">
                          <p className="text-sm font-semibold text-[#34312C]">
                            {token.name || `Token ${token.index}`}
                            <span className="ml-2 text-[10px] uppercase tracking-wider text-[#8C6D3F]">{token.role}</span>
                            {token.active && <span className="ml-2 text-[10px] font-bold uppercase text-[#27643A]">Active</span>}
                          </p>
                          <p className="truncate text-xs text-[#6E675F]">{token.masked}</p>
                        </div>
                      </div>
                      <div className="flex items-center gap-1">
                        <button
                          type="button"
                          disabled={Boolean(saving) || editingTokenIndex !== null}
                          onClick={() => startEditingToken(token)}
                          aria-label={`Edit ${token.name || `Token ${token.index}`}`}
                          className="rounded-full p-2 text-[#6E675F] transition hover:bg-[#F4EFE6] hover:text-[#6E5228] disabled:opacity-40"
                        >
                          <Pencil className="h-4 w-4" aria-hidden="true" />
                        </button>
                        <button
                          type="button"
                          disabled={Boolean(saving) || editingTokenIndex !== null}
                          onClick={() => removeHuggingFaceToken(token)}
                          aria-label={`Remove ${token.name || `Token ${token.index}`}`}
                          className="rounded-full p-2 text-[#6E675F] transition hover:bg-red-50 hover:text-red-700 disabled:opacity-40"
                        >
                          <Trash2 className="h-4 w-4" aria-hidden="true" />
                        </button>
                      </div>
                    </>
                  )}
                </li>
              ))}
            </ul>
          ) : (
            <p className="mb-6 rounded-xl bg-[#FAF8F5] px-4 py-3 text-sm text-[#6E675F]">No managed tokens saved yet.</p>
          )}

          <label className="mb-4 block text-sm font-semibold text-[#34312C]">
            Token name (optional)
            <input
              type="text"
              maxLength={80}
              value={hfTokenName}
              onChange={event => setHfTokenName(event.target.value)}
              placeholder={`Default: Token ${(status?.tokenCount || 0) + 1}`}
              className="mt-2 w-full rounded-xl border border-[#D8D2C7] bg-white px-4 py-3 text-sm outline-none transition placeholder:text-[#9E968B] focus:border-[#8C6D3F] focus:ring-4 focus:ring-[#8C6D3F]/10"
            />
          </label>

          <label className="block text-sm font-semibold text-[#34312C]">
            Add Hugging Face token
            <input
              type="password"
              autoComplete="new-password"
              value={hfToken}
              onChange={event => setHfToken(event.target.value)}
              placeholder="Paste a new token (not displayed after saving)"
              className="admin-settings-input mt-2 w-full rounded-xl border border-[#D8D2C7] bg-white px-4 py-3.5 text-sm outline-none transition placeholder:text-[#9E968B] focus:border-[#8C6D3F] focus:ring-4 focus:ring-[#8C6D3F]/10"
            />
          </label>
          <div className="admin-settings-actions mt-5 flex flex-wrap gap-3">
            <button
              disabled={!hfToken || Boolean(saving) || !status?.encryptionConfigured}
              onClick={() => saveHuggingFaceToken(hfToken, hfTokenName)}
              className="inline-flex items-center gap-2 rounded-full bg-[#1A1817] px-5 py-3 text-sm font-bold text-white shadow-sm transition hover:-translate-y-0.5 hover:bg-[#37332D] hover:shadow-md disabled:cursor-not-allowed disabled:opacity-40 disabled:hover:translate-y-0"
            >
              <Save className="h-4 w-4" aria-hidden="true" />
              {saving === 'addToken' ? 'Adding…' : 'Add token'}
            </button>
          </div>
        </section>

        <p className="admin-settings-note flex items-start gap-3 rounded-2xl border border-[#E8E2D5] bg-white/70 px-4 py-4 text-xs leading-relaxed text-[#6E675F] shadow-sm">
          <span className="admin-settings-note-icon grid h-8 w-8 shrink-0 place-items-center rounded-xl bg-[#F4EFE6] text-[#8C6D3F]">
            <Check className="h-4 w-4" aria-hidden="true" />
          </span>
          <span className="pt-1">Saved Hugging Face tokens are encrypted and never returned in full. Removing all managed tokens falls back to the backend HF_TOKEN, if configured.</span>
        </p>
      </div>
    </main>
  );
}
