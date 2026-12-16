import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, KeyRound, ShieldCheck } from 'lucide-react';
import { API_BASE_URL } from '../api';

export default function AdminLogin() {
  const navigate = useNavigate();
  const [username, setUsername] = useState('Shyam');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setError('');
    setLoading(true);
    try {
      const response = await fetch(`${API_BASE_URL}/admin/session`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password })
      });
      const result = await response.json();
      if (!response.ok) throw new Error(result.error || 'Unable to sign in.');
      sessionStorage.setItem('sfit-admin-token', result.token);
      navigate('/admin', { replace: true });
    } catch (requestError) {
      setError(requestError.message || 'Unable to reach the admin service.');
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="min-h-[75vh] flex items-center justify-center px-4 py-12 bg-[#FAF8F5]">
      <form onSubmit={submit} className="w-full max-w-md rounded-3xl border border-[#E8E2D5] bg-white p-8 sm:p-10 shadow-sm">
        <div className="w-12 h-12 rounded-2xl bg-[#1A1817] text-[#C59B27] grid place-items-center mb-6">
          <ShieldCheck aria-hidden="true" />
        </div>
        <p className="text-xs font-bold uppercase tracking-[.18em] text-[#8C6D3F] mb-2">Restricted area</p>
        <h1 className="font-serif text-4xl font-semibold text-[#1A1817] mb-2">Premium sign in</h1>
        <p className="text-sm text-[#6E675F] mb-7">Sign in to manage server-side AI provider credentials.</p>

        <label className="block text-sm font-semibold text-[#34312C] mb-4">
          Username
          <input
            required
            autoComplete="username"
            value={username}
            onChange={event => setUsername(event.target.value)}
            className="mt-2 w-full rounded-xl border border-[#D8D2C7] bg-white px-4 py-3 text-[#1A1817] outline-none focus:border-[#8C6D3F] focus:ring-2 focus:ring-[#8C6D3F]/20"
          />
        </label>
        <label className="block text-sm font-semibold text-[#34312C] mb-6">
          Password
          <div className="relative mt-2">
            <input
              required
              type={showPassword ? 'text' : 'password'}
              autoComplete="current-password"
              value={password}
              onChange={event => setPassword(event.target.value)}
              className="w-full rounded-xl border border-[#D8D2C7] bg-white px-4 py-3 pr-12 text-[#1A1817] outline-none focus:border-[#8C6D3F] focus:ring-2 focus:ring-[#8C6D3F]/20"
            />
            <button
              type="button"
              onClick={() => setShowPassword(current => !current)}
              className="absolute inset-y-0 right-0 grid w-12 place-items-center text-[#6E675F] hover:text-[#1A1817]"
              aria-label={showPassword ? 'Hide password' : 'Show password'}
              aria-pressed={showPassword}
            >
              {showPassword ? <EyeOff className="w-5 h-5" aria-hidden="true" /> : <Eye className="w-5 h-5" aria-hidden="true" />}
            </button>
          </div>
        </label>
        {error && <p role="alert" className="mb-4 rounded-xl border border-red-300 bg-red-50 px-4 py-3 text-sm text-red-800">{error}</p>}
        <button disabled={loading} className="w-full rounded-full bg-[#1A1817] px-5 py-3.5 font-bold text-white hover:bg-[#37332D] disabled:opacity-60">
          <KeyRound className="inline w-4 h-4 mr-2" aria-hidden="true" />
          {loading ? 'Signing in…' : 'Sign in securely'}
        </button>
        <p className="mt-5 text-xs leading-relaxed text-[#6E675F]">
          Premium credentials are configured on the backend and are never bundled with the frontend.
        </p>
        <Link to="/" className="inline-block mt-5 text-sm font-semibold text-[#6E5228] underline">Return to catalog</Link>
      </form>
    </main>
  );
}
