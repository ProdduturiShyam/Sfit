import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, KeyRound, LogOut, Save, ShieldCheck, Trash2 } from 'lucide-react';
import { API_BASE_URL } from '../api';

export default function AdminSettings() {
  const navigate = useNavigate();
  const [status, setStatus] = useState(null);
  const [hfToken, setHfToken] = useState('');
  const [replicateToken, setReplicateToken] = useState('');
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState('');

  async function adminFetch(path, options = {}) {
    const token = sessionStorage.getItem('sfit-admin-token');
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
    const result = await response.json();
    if (response.status === 401 || response.status === 403) {
      sessionStorage.removeItem('sfit-admin-token');
      navigate('/admin/login', { replace: true });
      throw new Error('Admin session expired. Please sign in again.');
    }
    if (!response.ok) throw new Error(result.error || 'Admin API request failed.');
    return result;
  }

  async function loadStatus() {
    setError('');
    try {
      setStatus(await adminFetch('/admin/api-keys'));
    } catch (requestError) {
      setError(requestError.message);
    }
  }

  useEffect(() => { loadStatus(); }, []);

  async function save(provider, value) {
    setSaving(provider);
    setError('');
    setMessage('');
    try {
      const body = provider === 'huggingFace'
        ? { huggingFaceToken: value }
        : { replicateToken: value };
      setStatus(await adminFetch('/admin/api-keys', { method: 'PUT', body: JSON.stringify(body) }));
      setHfToken('');
      setReplicateToken('');
      setMessage(`${provider === 'huggingFace' ? 'Hugging Face' : 'Replicate'} key updated. The secret is encrypted in the database.`);
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setSaving('');
    }
  }

  function signOut() {
    sessionStorage.removeItem('sfit-admin-token');
    navigate('/admin/login', { replace: true });
  }

  return (
    <main className="min-h-[75vh] bg-[#FAF8F5] px-4 py-10 sm:px-8">
      <div className="max-w-4xl mx-auto">
        <div className="flex items-center justify-between gap-4 mb-8">
          <Link to="/" className="inline-flex items-center gap-2 text-sm font-semibold text-[#6E675F] hover:text-[#1A1817]"><ArrowLeft className="w-4 h-4"/> Catalog</Link>
          <button onClick={signOut} className="inline-flex items-center gap-2 rounded-full border border-[#E8E2D5] px-4 py-2 text-sm font-semibold text-[#39352F] hover:bg-[#F4EFE6]"><LogOut className="w-4 h-4"/> Sign out</button>
        </div>
        <div className="mb-8">
          <p className="text-xs font-bold uppercase tracking-[.18em] text-[#8C6D3F] mb-2">SFIT administration</p>
          <h1 className="font-serif text-4xl sm:text-5xl font-semibold text-[#1A1817]">AI provider settings</h1>
          <p className="mt-3 max-w-2xl text-sm leading-relaxed text-[#6E675F]">Provider secrets are sent only to the backend, encrypted before database storage, and never returned in full.</p>
        </div>

        {error && <div role="alert" className="mb-5 rounded-xl border border-red-300 bg-red-50 p-4 text-sm text-red-800">{error}</div>}
        {message && <div role="status" className="mb-5 rounded-xl border border-green-300 bg-green-50 p-4 text-sm text-green-900">{message}</div>}
        {status && !status.encryptionConfigured && <div role="alert" className="mb-5 rounded-xl border border-amber-300 bg-amber-50 p-4 text-sm text-amber-900">Set <code>SFIT_API_KEY_ENCRYPTION_SECRET</code> (at least 32 characters) in the backend environment before saving keys.</div>}

        <section className="rounded-2xl border border-[#E8E2D5] bg-white p-5 sm:p-7 mb-5">
          <div className="flex items-start gap-3 mb-5">
            <div className="rounded-xl bg-[#F4EFE6] p-3 text-[#6E5228]"><KeyRound className="w-5 h-5"/></div>
            <div>
              <h2 className="font-serif text-2xl font-semibold text-[#1A1817]">Hugging Face · IDM-VTON</h2>
              <p className="mt-1 text-sm text-[#6E675F]">Model: yisol/IDM-VTON</p>
              <a href="https://huggingface.co/settings/tokens" target="_blank" rel="noopener noreferrer" className="mt-2 inline-flex text-sm font-semibold text-[#6E5228] underline underline-offset-2 hover:text-[#1A1817]">
                Create a new token
              </a>
            </div>
          </div>
          <p className="mb-4 text-sm text-[#39352F]">Current status: <strong>{status?.huggingFaceConfigured ? `Configured (${status.huggingFaceMasked})` : 'Not configured'}</strong></p>
          <label className="block text-sm font-semibold text-[#34312C]">Replace token
            <input type="password" autoComplete="new-password" value={hfToken} onChange={e=>setHfToken(e.target.value)} placeholder="Paste a new token (not displayed after saving)" className="mt-2 w-full rounded-xl border border-[#D8D2C7] px-4 py-3 outline-none focus:border-[#8C6D3F]"/>
          </label>
          <div className="mt-4 flex flex-wrap gap-3">
            <button disabled={!hfToken || saving==='huggingFace' || !status?.encryptionConfigured} onClick={()=>save('huggingFace',hfToken)} className="inline-flex items-center gap-2 rounded-full bg-[#1A1817] px-5 py-3 text-sm font-bold text-white disabled:opacity-50"><Save className="w-4 h-4"/>{saving==='huggingFace'?'Saving…':'Save token'}</button>
            {status?.huggingFaceConfigured && <button disabled={saving==='huggingFace' || !status?.encryptionConfigured} onClick={()=>save('huggingFace','')} className="inline-flex items-center gap-2 rounded-full border border-[#E8E2D5] px-5 py-3 text-sm font-semibold text-[#39352F] disabled:opacity-50"><Trash2 className="w-4 h-4"/>Clear managed token</button>}
          </div>
        </section>

        <section className="rounded-2xl border border-[#E8E2D5] bg-white p-5 sm:p-7 mb-5">
          <div className="flex items-start gap-3 mb-5">
            <div className="rounded-xl bg-[#F4EFE6] p-3 text-[#6E5228]"><KeyRound className="w-5 h-5"/></div>
            <div><h2 className="font-serif text-2xl font-semibold text-[#1A1817]">Replicate · IDM-VTON</h2><p className="mt-1 text-sm text-[#6E675F]">Model: cuuupid/idm-vton</p></div>
          </div>
          <p className="mb-4 text-sm text-[#39352F]">Current status: <strong>{status?.replicateConfigured ? `Configured (${status.replicateMasked})` : 'Not configured'}</strong></p>
          <label className="block text-sm font-semibold text-[#34312C]">Replace token
            <input type="password" autoComplete="new-password" value={replicateToken} onChange={e=>setReplicateToken(e.target.value)} placeholder="Paste a new token (not displayed after saving)" className="mt-2 w-full rounded-xl border border-[#D8D2C7] px-4 py-3 outline-none focus:border-[#8C6D3F]"/>
          </label>
          <div className="mt-4 flex flex-wrap gap-3">
            <button disabled={!replicateToken || saving==='replicate' || !status?.encryptionConfigured} onClick={()=>save('replicate',replicateToken)} className="inline-flex items-center gap-2 rounded-full bg-[#1A1817] px-5 py-3 text-sm font-bold text-white disabled:opacity-50"><Save className="w-4 h-4"/>{saving==='replicate'?'Saving…':'Save token'}</button>
            {status?.replicateConfigured && <button disabled={saving==='replicate' || !status?.encryptionConfigured} onClick={()=>save('replicate','')} className="inline-flex items-center gap-2 rounded-full border border-[#E8E2D5] px-5 py-3 text-sm font-semibold text-[#39352F] disabled:opacity-50"><Trash2 className="w-4 h-4"/>Clear managed token</button>}
          </div>
        </section>
        <p className="flex items-start gap-2 text-xs leading-relaxed text-[#6E675F]"><ShieldCheck className="w-4 h-4 shrink-0 text-[#8C6D3F]"/>A key saved here is used for try-on. Clearing a managed key falls back to backend environment configuration. Keep your encryption secret backed up; losing it makes stored provider keys unreadable.</p>
      </div>
    </main>
  );
}
