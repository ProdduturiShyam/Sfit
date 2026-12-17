import React, { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { ArrowRight, Eye, EyeOff, LockKeyhole, Sparkles } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export default function Login() {
  const navigate = useNavigate();
  const location = useLocation();
  const { login, requestAccess } = useAuth();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [requestNotice, setRequestNotice] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isRequesting, setIsRequesting] = useState(false);
  const [showRequestForm, setShowRequestForm] = useState(false);
  const [requestForm, setRequestForm] = useState({ username: '', email: '', password: '' });
  const isShyam = username.trim().toLowerCase() === 'shyam';

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');
    setIsSubmitting(true);
    try {
      const result = await login(username, password);
      navigate(result.user?.role === 'ADMIN' ? '/admin/dashboard' : (location.state?.from?.pathname || '/'), { replace: true });
    } catch (loginError) {
      setError(loginError.message);
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleAccessRequest = async (event) => {
    event.preventDefault();
    setError('');
    setRequestNotice('');
    setIsRequesting(true);
    try {
      await requestAccess(requestForm);
      setRequestNotice('Your access request was sent to Shyam for approval.');
      setRequestForm((current) => ({ ...current, password: '' }));
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setIsRequesting(false);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center px-4 py-10 bg-[#FAF8F5]">
      <div className="w-full max-w-md overflow-hidden rounded-3xl border border-[#E8E2D5] bg-white shadow-xl">
        <div className="bg-[#1A1817] px-8 py-8 text-white">
          <div className="mb-5 flex h-12 w-12 items-center justify-center rounded-full bg-white/10">
            <Sparkles className="h-6 w-6 text-[#C59B27]" aria-hidden="true" />
          </div>
          <p className="text-xs font-bold uppercase tracking-[0.2em] text-[#D8C6A7]">SFit Virtual Try-On</p>
          <h1 className="mt-2 font-serif text-3xl font-bold">{showRequestForm ? 'Welcome' : 'Welcome back'}</h1>
          <p className="mt-2 text-sm text-white/70">
            {showRequestForm ? 'New user — create your account.' : 'Sign in to continue to your fitting room.'}
          </p>
        </div>

        <div className="space-y-5 p-8">
          {!showRequestForm ? (
            <>
              <form onSubmit={handleSubmit} className="space-y-5">
          <div>
            <label htmlFor="username" className="mb-2 block text-sm font-bold text-[#1A1817]">Username or email</label>
            <input
              id="username"
              type="text"
              autoComplete="username"
              value={username}
              onChange={(event) => setUsername(event.target.value)}
              required
              maxLength={254}
              placeholder="Enter your username or email"
              className="w-full rounded-xl border border-[#D8D1C5] bg-[#FAF8F5] px-4 py-3 text-sm text-[#1A1817] outline-none focus:border-[#8C6D3F] focus:ring-2 focus:ring-[#8C6D3F]/20"
            />
          </div>

          <div>
            <label htmlFor="password" className="mb-2 block text-sm font-bold text-[#1A1817]">Password</label>
            <div className="relative">
              <input
                id="password"
                type={showPassword ? 'text' : 'password'}
                autoComplete="current-password"
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                required
                maxLength={72}
                className="w-full rounded-xl border border-[#D8D1C5] bg-[#FAF8F5] px-4 py-3 pr-12 text-sm text-[#1A1817] outline-none focus:border-[#8C6D3F] focus:ring-2 focus:ring-[#8C6D3F]/20"
              />
              <button
                type="button"
                onClick={() => setShowPassword((visible) => !visible)}
                aria-label={showPassword ? 'Hide password' : 'Show password'}
                aria-pressed={showPassword}
                className="absolute inset-y-0 right-0 flex w-12 items-center justify-center rounded-r-xl text-[#6E675F] hover:text-[#1A1817] focus:outline-none focus:ring-2 focus:ring-inset focus:ring-[#8C6D3F]"
              >
                {showPassword
                  ? <EyeOff className="h-4 w-4" aria-hidden="true" />
                  : <Eye className="h-4 w-4" aria-hidden="true" />}
              </button>
            </div>
          </div>

          {error && <p role="alert" className="rounded-xl border border-[#E9B8AA] bg-[#FFF5F2] px-4 py-3 text-sm text-[#7A2E1A]">{error}</p>}

          <button
            type="submit"
            disabled={isSubmitting}
            className="flex w-full items-center justify-center gap-2 rounded-full bg-[#1A1817] px-5 py-3.5 text-sm font-bold text-white transition-colors hover:bg-[#2D2A26] disabled:cursor-not-allowed disabled:opacity-60"
          >
            <LockKeyhole className="h-4 w-4 text-[#C59B27]" aria-hidden="true" />
            {isSubmitting ? 'Signing in…' : 'Sign in'}
          </button>
              </form>

              {!isShyam && (
                <button
                  type="button"
                  onClick={() => {
                    setRequestForm((current) => ({ ...current, username: username.trim() }));
                    setShowRequestForm(true);
                    setError('');
                    setRequestNotice('');
                  }}
                  className="group flex w-full cursor-pointer items-center justify-center gap-2 rounded-full border border-[#D8D1C5] bg-white px-5 py-3 text-sm font-bold text-[#1A1817] hover:bg-[#FAF7F2]"
                >
                  <span>New User?</span>
                  <ArrowRight
                    className="h-4 w-4 transition-transform duration-200 group-hover:translate-x-1"
                    aria-hidden="true"
                  />
                </button>
              )}

              <p className="text-center text-xs leading-relaxed text-[#6E675F]">
                Approved accounts include 3 try-on generations followed by a 5-minute cooldown.
              </p>
            </>
          ) : (
            <>
            <section className="space-y-4 rounded-2xl border border-[#E8E2D5] bg-[#FAF8F5] p-5" aria-labelledby="access-request-heading">
              <div>
                <h2 id="access-request-heading" className="font-serif text-xl font-bold text-[#1A1817]">Request an account</h2>
                <p className="mt-1 text-xs text-[#6E675F]">Shyam must approve your request before you can sign in.</p>
              </div>
              {error && <p role="alert" className="rounded-xl border border-[#E9B8AA] bg-[#FFF5F2] px-4 py-3 text-sm text-[#7A2E1A]">{error}</p>}
              <form onSubmit={handleAccessRequest} className="space-y-4">
                <label htmlFor="request-username" className="block text-xs font-bold text-[#57524A]">Username
                  <input
                    id="request-username"
                    required
                    minLength={3}
                    maxLength={32}
                    pattern="[A-Za-z0-9_-]+"
                    autoComplete="username"
                    value={requestForm.username}
                    onChange={(event) => setRequestForm({ ...requestForm, username: event.target.value })}
                    className="mt-1 w-full rounded-lg border border-[#D8D1C5] bg-white px-3 py-2.5 text-sm"
                  />
                </label>
                <label htmlFor="request-email" className="block text-xs font-bold text-[#57524A]">Email
                  <input
                    id="request-email"
                    type="email"
                    required
                    maxLength={254}
                    autoComplete="email"
                    value={requestForm.email}
                    onChange={(event) => setRequestForm({ ...requestForm, email: event.target.value })}
                    className="mt-1 w-full rounded-lg border border-[#D8D1C5] bg-white px-3 py-2.5 text-sm"
                  />
                </label>
                <label htmlFor="request-password" className="block text-xs font-bold text-[#57524A]">Choose a password
                  <input
                    id="request-password"
                    type="password"
                    required
                    minLength={8}
                    maxLength={72}
                    autoComplete="new-password"
                    value={requestForm.password}
                    onChange={(event) => setRequestForm({ ...requestForm, password: event.target.value })}
                    className="mt-1 w-full rounded-lg border border-[#D8D1C5] bg-white px-3 py-2.5 text-sm"
                  />
                </label>
                <button
                  type="submit"
                  disabled={isRequesting}
                  className="w-full rounded-full bg-[#1A1817] px-5 py-3 text-sm font-bold text-white disabled:cursor-not-allowed disabled:opacity-60"
                >
                  {isRequesting ? 'Sending request…' : 'Submit access request'}
                </button>
              </form>
              {requestNotice && <p role="status" className="rounded-xl border border-[#C7D9C2] bg-[#F1F7EF] px-4 py-3 text-sm text-[#31532E]">{requestNotice}</p>}
            </section>
              <button
                type="button"
                onClick={() => {
                  setShowRequestForm(false);
                  setRequestForm((current) => ({ ...current, password: '' }));
                  setError('');
                  setRequestNotice('');
                }}
                className="w-full text-sm font-semibold text-[#6E5228] underline"
              >
                Back to sign in
              </button>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
