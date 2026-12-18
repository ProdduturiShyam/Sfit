import React, { useCallback, useEffect, useState } from 'react';
import { AlertCircle, Check, Clock3, KeyRound, Loader2, Plus, RefreshCw, ShieldCheck, Sparkles, Trash2, X } from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { API_BASE_URL, setAdminAuthToken } from '../api';
import { useAuth } from '../context/AuthContext';

async function adminRequest(token, path, options = {}) {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers: {
      Authorization: `Bearer ${token}`,
      ...(options.body ? { 'Content-Type': 'application/json' } : {}),
      ...options.headers
    }
  });
  if (response.status === 204) return null;
  let data = {};
  const responseText = await response.text();
  if (responseText) {
    try {
      data = JSON.parse(responseText);
    } catch {
      throw new Error(`Admin API returned an invalid response (${response.status}).`);
    }
  }
  if (!response.ok) throw new Error(data.message || `Admin request failed (${response.status}).`);
  return data;
}

function formatCooldown(cooldownUntil, now) {
  const seconds = Math.max(0, Math.ceil((new Date(cooldownUntil).getTime() - now) / 1000));
  if (seconds === 0) return 'Reset available';
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')} remaining`;
}

function inputClassName() {
  return 'mt-1 w-full rounded-lg border border-[#D8D1C5] bg-white px-3 py-2 text-sm';
}

export default function AdminDashboard() {
  const navigate = useNavigate();
  const { token, user, logout } = useAuth();
  const isPrimaryAdmin = user?.id === 'sfit_admin_user';
  const [users, setUsers] = useState([]);
  const [accessRequests, setAccessRequests] = useState([]);
  const [now, setNow] = useState(Date.now());
  const [loading, setLoading] = useState(true);
  const [requestsLoading, setRequestsLoading] = useState(true);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [showCreateForm, setShowCreateForm] = useState(false);
  const [newUser, setNewUser] = useState({ username: '', email: '', displayName: '', password: '' });
  const [profileDrafts, setProfileDrafts] = useState({});
  const [passwordDrafts, setPasswordDrafts] = useState({});
  const [limitDrafts, setLimitDrafts] = useState({});
  const [historyByUser, setHistoryByUser] = useState({});
  const [historyOpen, setHistoryOpen] = useState({});
  const [historyLoading, setHistoryLoading] = useState({});

  const loadUsers = useCallback(async () => {
    setError('');
    try {
      const data = await adminRequest(token, '/admin/users');
      setUsers(data);
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setLoading(false);
    }
  }, [token]);

  const loadRequests = useCallback(async () => {
    if (!isPrimaryAdmin) {
      setRequestsLoading(false);
      return;
    }
    try {
      const data = await adminRequest(token, '/admin/access-requests');
      setAccessRequests(data);
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setRequestsLoading(false);
    }
  }, [isPrimaryAdmin, token]);

  const refreshDashboard = useCallback(
    () => Promise.all([loadUsers(), isPrimaryAdmin ? loadRequests() : Promise.resolve()]),
    [isPrimaryAdmin, loadRequests, loadUsers]
  );

  useEffect(() => {
    refreshDashboard();
  }, [refreshDashboard]);

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  useEffect(() => {
    const resetTimes = users
      .map((user) => user.cooldownUntil ? new Date(user.cooldownUntil).getTime() : null)
      .filter((time) => time !== null && time > Date.now());
    if (resetTimes.length === 0) return undefined;
    const timer = window.setTimeout(
      () => loadUsers(),
      Math.max(0, Math.min(...resetTimes) - Date.now()) + 100
    );
    return () => window.clearTimeout(timer);
  }, [users, loadUsers]);

  const runAction = async (id, action, successMessage) => {
    setBusy(id);
    setError('');
    setNotice('');
    try {
      await action();
      await refreshDashboard();
      setNotice(successMessage);
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy('');
    }
  };

  const createUser = async (event) => {
    event.preventDefault();
    await runAction('new-user', async () => {
      await adminRequest(token, '/admin/users', {
        method: 'POST',
        body: JSON.stringify({ ...newUser, email: newUser.email || null })
      });
      setNewUser({ username: '', email: '', displayName: '', password: '' });
      setShowCreateForm(false);
    }, 'User account created.');
  };

  const reviewAccessRequest = (accessRequest, decision) => runAction(
    `request-${accessRequest.id}`,
    () => adminRequest(token, `/admin/access-requests/${encodeURIComponent(accessRequest.id)}/${decision}`, {
      method: 'POST'
    }),
    decision === 'approve'
      ? `Approved ${accessRequest.username}'s access request.`
      : `Rejected ${accessRequest.username}'s access request.`
  );

  const updateProfile = (user) => runAction(user.id, async () => {
    const draft = profileDrafts[user.id] || {};
    await adminRequest(token, `/admin/users/${encodeURIComponent(user.id)}/profile`, {
      method: 'PATCH',
      body: JSON.stringify({
        username: draft.username ?? user.username,
        email: draft.email ?? user.email ?? null,
        displayName: draft.displayName ?? user.displayName
      })
    });
  }, `Updated ${user.username}'s profile.`);

  const updatePassword = (user) => runAction(user.id, async () => {
    await adminRequest(token, `/admin/users/${encodeURIComponent(user.id)}/password`, {
      method: 'PUT',
      body: JSON.stringify({ password: passwordDrafts[user.id] || '' })
    });
    setPasswordDrafts((current) => ({ ...current, [user.id]: '' }));
  }, `Password reset for ${user.username}.`);

  const updateLimits = (user) => runAction(user.id, async () => {
    const draft = limitDrafts[user.id] || {};
    await adminRequest(token, `/admin/users/${encodeURIComponent(user.id)}/limits`, {
      method: 'PUT',
      body: JSON.stringify({
        generationLimit: Number(draft.generationLimit ?? user.generationLimit),
        cooldownMinutes: Number(draft.cooldownMinutes ?? user.cooldownMinutes)
      })
    });
  }, `Updated ${user.username}'s generation limits.`);

  const resetQuota = (user) => {
    if (!window.confirm(`Reset ${user.username}'s generation usage and cooldown?`)) return;
    return runAction(user.id, () => adminRequest(token, `/admin/users/${encodeURIComponent(user.id)}/quota/reset`, {
      method: 'POST'
    }), `Reset ${user.username}'s generation usage and cooldown.`);
  };

  const setUserEnabled = (user) => runAction(user.id, () => adminRequest(
    token,
    `/admin/users/${encodeURIComponent(user.id)}/enabled`,
    { method: 'PATCH', body: JSON.stringify({ enabled: !user.enabled }) }
  ), `${user.username} is now ${user.enabled ? 'disabled' : 'enabled'}.`);

  const updateRole = (user) => {
    const role = user.role === 'CO_ADMIN' ? 'USER' : 'CO_ADMIN';
    const action = role === 'CO_ADMIN' ? 'Promote' : 'Demote';
    if (!window.confirm(`${action} ${user.username} ${role === 'CO_ADMIN' ? 'to' : 'from'} co-admin?`)) return;
    return runAction(user.id, () => adminRequest(
      token,
      `/admin/users/${encodeURIComponent(user.id)}/role`,
      { method: 'PATCH', body: JSON.stringify({ role }) }
    ), `${user.username} is now ${role === 'CO_ADMIN' ? 'a co-admin' : 'a regular user'}.`);
  };

  const deleteUser = (user) => {
    if (!window.confirm(`Permanently delete ${user.username} and all their orders, usage history, and uploaded photos? This cannot be undone.`)) return;
    return runAction(user.id, () => adminRequest(token, `/admin/users/${encodeURIComponent(user.id)}`, {
      method: 'DELETE'
    }), `Deleted ${user.username}'s account.`);
  };

  const handleLogout = () => {
    setAdminAuthToken(null);
    if (logout) logout();
    navigate('/admin/login', { replace: true });
  };

  const toggleHistory = async (user) => {
    if (historyOpen[user.id]) {
      setHistoryOpen((current) => ({ ...current, [user.id]: false }));
      return;
    }
    setHistoryOpen((current) => ({ ...current, [user.id]: true }));

    setHistoryLoading((current) => ({ ...current, [user.id]: true }));
    try {
      const history = await adminRequest(token, `/admin/users/${encodeURIComponent(user.id)}/usage-history`);
      setHistoryByUser((current) => ({ ...current, [user.id]: history }));
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setHistoryLoading((current) => ({ ...current, [user.id]: false }));
    }
  };

  return (
    <div className="min-h-screen bg-[#FAF8F5] px-4 py-8 sm:px-6 lg:px-8">
      <div className="mx-auto max-w-7xl">
        <header className="mb-8 flex flex-wrap items-center justify-between gap-4">
          <div>
            <div className="mb-2 flex items-center gap-2 text-xs font-bold uppercase tracking-[0.18em] text-[#6E5228]">
              <ShieldCheck className="h-4 w-4" aria-hidden="true" /> Administrator
            </div>
            <h1 className="font-serif text-3xl font-bold text-[#1A1817] sm:text-4xl">SFit Admin Dashboard</h1>
            <p className="mt-2 text-sm text-[#6E675F]">Review access requests and manage user accounts, quotas, and usage history.</p>
          </div>
          <div className="flex flex-wrap gap-2">
            <Link to="/" className="inline-flex items-center gap-2 rounded-full bg-[#1A1817] px-4 py-2.5 text-sm font-bold text-white hover:bg-[#2D2A26]">
              <Sparkles className="h-4 w-4 text-[#C59B27]" aria-hidden="true" /> Visit Site
            </Link>
            {user?.role === 'ADMIN' || user?.role === 'CO_ADMIN' ? (
              <Link to="/admin" className="inline-flex items-center gap-2 rounded-full border border-[#D8D1C5] bg-white px-4 py-2.5 text-sm font-bold text-[#1A1817] hover:bg-[#FAF7F2]">
                <KeyRound className="h-4 w-4" aria-hidden="true" /> Manage API keys
              </Link>
            ) : null}
            <button type="button" onClick={refreshDashboard} className="inline-flex items-center gap-2 rounded-full border border-[#D8D1C5] bg-white px-4 py-2.5 text-sm font-bold text-[#1A1817] hover:bg-[#FAF7F2]">
              <RefreshCw className="h-4 w-4" aria-hidden="true" /> Refresh
            </button>
            <button type="button" onClick={handleLogout} className="inline-flex items-center gap-2 rounded-full border border-[#D8D1C5] bg-white px-4 py-2.5 text-sm font-bold text-[#7A2E1A] hover:bg-[#FFF5F2]">
              <X className="h-4 w-4" aria-hidden="true" /> Log out
            </button>
            <button type="button" onClick={() => setShowCreateForm((shown) => !shown)} className="inline-flex items-center gap-2 rounded-full bg-[#1A1817] px-4 py-2.5 text-sm font-bold text-white hover:bg-[#2D2A26]">
              <Plus className="h-4 w-4 text-[#C59B27]" aria-hidden="true" /> Add user
            </button>
          </div>
        </header>

        {error && <div role="alert" className="mb-5 flex items-start gap-2 rounded-xl border border-[#E9B8AA] bg-[#FFF5F2] p-4 text-sm text-[#7A2E1A]"><AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />{error}</div>}
        {notice && <p role="status" className="mb-5 rounded-xl border border-[#C7D9C2] bg-[#F1F7EF] p-4 text-sm text-[#31532E]">{notice}</p>}

        {isPrimaryAdmin && <section className="mb-8 overflow-hidden rounded-2xl border border-[#E8E2D5] bg-white shadow-sm" aria-labelledby="access-requests-heading">
          <div className="flex items-center justify-between border-b border-[#EEE8DE] px-5 py-4">
            <div>
              <h2 id="access-requests-heading" className="font-serif text-xl font-bold text-[#1A1817]">Pending access requests</h2>
              <p className="mt-1 text-xs text-[#6E675F]">Only Shyam can approve or reject requests.</p>
            </div>
            <span className="rounded-full bg-[#F4EFE6] px-3 py-1 text-xs font-bold text-[#6E5228]">{accessRequests.length} pending</span>
          </div>
          {requestsLoading ? (
            <div className="flex items-center justify-center gap-2 p-8 text-sm text-[#6E675F]"><Loader2 className="h-4 w-4 animate-spin" />Loading requests…</div>
          ) : accessRequests.length === 0 ? (
            <p className="p-6 text-center text-sm text-[#6E675F]">No pending access requests.</p>
          ) : (
            <div className="divide-y divide-[#EEE8DE]">
              {accessRequests.map((request) => (
                <div key={request.id} className="flex flex-wrap items-center justify-between gap-4 px-5 py-4">
                  <div>
                    <p className="font-bold text-[#1A1817]">{request.username}</p>
                    <p className="mt-1 text-xs text-[#6E675F]">{request.email}</p>
                    <p className="mt-1 text-xs text-[#6E675F]">Requested {new Date(request.submittedAt).toLocaleString()}</p>
                  </div>
                  <div className="flex gap-2">
                    <button type="button" onClick={() => reviewAccessRequest(request, 'approve')} disabled={busy === `request-${request.id}`} className="inline-flex items-center gap-1 rounded-full bg-[#31532E] px-3 py-2 text-xs font-bold text-white disabled:opacity-50">
                      <Check className="h-3.5 w-3.5" aria-hidden="true" /> Approve
                    </button>
                    <button type="button" onClick={() => reviewAccessRequest(request, 'reject')} disabled={busy === `request-${request.id}`} className="inline-flex items-center gap-1 rounded-full border border-[#E9B8AA] px-3 py-2 text-xs font-bold text-[#7A2E1A] disabled:opacity-50">
                      <X className="h-3.5 w-3.5" aria-hidden="true" /> Reject
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>}

        {showCreateForm && (
          <form onSubmit={createUser} className="mb-6 grid gap-3 rounded-2xl border border-[#E8E2D5] bg-white p-5 shadow-sm sm:grid-cols-5">
            <label className="text-xs font-bold text-[#57524A]">Username
              <input required minLength="3" maxLength="32" pattern="[A-Za-z0-9_-]+" value={newUser.username} onChange={(event) => setNewUser({ ...newUser, username: event.target.value })} className={inputClassName()} />
            </label>
            <label className="text-xs font-bold text-[#57524A]">Email (optional)
              <input type="email" maxLength="254" value={newUser.email} onChange={(event) => setNewUser({ ...newUser, email: event.target.value })} className={inputClassName()} />
            </label>
            <label className="text-xs font-bold text-[#57524A]">Display name
              <input required maxLength="80" value={newUser.displayName} onChange={(event) => setNewUser({ ...newUser, displayName: event.target.value })} className={inputClassName()} />
            </label>
            <label className="text-xs font-bold text-[#57524A]">Initial password
              <input required minLength="8" maxLength="72" type="password" autoComplete="new-password" value={newUser.password} onChange={(event) => setNewUser({ ...newUser, password: event.target.value })} className={inputClassName()} />
            </label>
            <button disabled={busy === 'new-user'} className="self-end rounded-lg bg-[#1A1817] px-4 py-2 text-sm font-bold text-white disabled:opacity-50">
              {busy === 'new-user' ? 'Creating…' : 'Create account'}
            </button>
          </form>
        )}

        <section className="overflow-hidden rounded-2xl border border-[#E8E2D5] bg-white shadow-sm" aria-labelledby="users-heading">
          <div className="border-b border-[#EEE8DE] px-5 py-4">
            <h2 id="users-heading" className="font-serif text-xl font-bold text-[#1A1817]">User accounts</h2>
          </div>
          {loading ? (
            <div className="flex items-center justify-center gap-2 p-12 text-sm text-[#6E675F]"><Loader2 className="h-4 w-4 animate-spin" />Loading accounts…</div>
          ) : users.length === 0 ? (
            <p className="p-8 text-center text-sm text-[#6E675F]">No user accounts found.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[980px] text-left text-sm">
                <thead className="bg-[#F4EFE6] text-xs uppercase tracking-wide text-[#57524A]">
                  <tr><th className="px-5 py-4">Account</th><th className="px-5 py-4">Status</th><th className="px-5 py-4">Usage</th><th className="px-5 py-4">Cooldown</th><th className="px-5 py-4">Actions</th></tr>
                </thead>
                <tbody className="divide-y divide-[#EEE8DE]">
                  {users.map((user) => {
                    const profile = profileDrafts[user.id] || {};
                    const limits = limitDrafts[user.id] || {};
                    const isCoAdmin = user.role === 'CO_ADMIN';
                    return (
                      <tr key={user.id} className="align-top">
                        <td className="px-5 py-4">
                          <p className="font-bold text-[#1A1817]">{user.displayName}</p>
                          <p className="mt-1 text-xs text-[#6E675F]">{user.username}</p>
                          <p className="mt-1 text-xs font-semibold text-[#6E5228]">{isCoAdmin ? 'Co-admin' : 'User'}</p>
                          {user.email && <p className="mt-1 text-xs text-[#6E675F]">{user.email}</p>}
                        </td>
                        <td className="px-5 py-4">
                          <span className={`rounded-full px-2.5 py-1 text-xs font-bold ${user.deleted ? 'bg-[#FFF5F2] text-[#7A2E1A]' : user.enabled ? 'bg-[#F1F7EF] text-[#31532E]' : 'bg-[#F4EFE6] text-[#6E675F]'}`}>
                            {user.deleted ? 'Deleted' : user.enabled ? 'Enabled' : 'Disabled'}
                          </span>
                        </td>
                        <td className="px-5 py-4">
                          {isCoAdmin ? <p className="text-xs text-[#6E675F]">Admin account</p> : (
                            <>
                              <p className="font-semibold text-[#1A1817]">{user.generationsUsed} / {user.generationLimit} used</p>
                              <p className="mt-1 text-xs text-[#6E675F]">{user.generationsRemaining} remaining</p>
                            </>
                          )}
                        </td>
                        <td className="px-5 py-4 text-xs text-[#6E675F]">
                          {isCoAdmin ? 'Not applicable' : (
                            <>
                              {user.cooldownUntil ? formatCooldown(user.cooldownUntil, now) : 'Not active'}
                              <p className="mt-1">Cooldown: {user.cooldownMinutes} min</p>
                            </>
                          )}
                        </td>
                        <td className="px-5 py-4">
                          {isPrimaryAdmin && !user.deleted && (
                            <button
                              type="button"
                              onClick={() => updateRole(user)}
                              disabled={busy === user.id}
                              className="mb-2 rounded-full border border-[#D8D1C5] px-3 py-1.5 text-xs font-bold text-[#1A1817] hover:bg-[#FAF7F2] disabled:opacity-50"
                            >
                              {isCoAdmin ? 'Demote co-admin' : 'Promote to co-admin'}
                            </button>
                          )}
                          {!user.deleted && !isCoAdmin && (
                            <>
                              <div className="flex flex-wrap gap-2">
                                <button type="button" onClick={() => resetQuota(user)} disabled={busy === user.id} className="rounded-full border border-[#D8D1C5] px-3 py-1.5 text-xs font-bold text-[#1A1817] hover:bg-[#FAF7F2] disabled:opacity-50">Reset usage</button>
                                <button type="button" onClick={() => setUserEnabled(user)} disabled={busy === user.id} className="rounded-full border border-[#D8D1C5] px-3 py-1.5 text-xs font-bold text-[#1A1817] hover:bg-[#FAF7F2] disabled:opacity-50">
                                  {user.enabled ? 'Disable' : 'Enable'}
                                </button>
                                <button type="button" onClick={() => deleteUser(user)} disabled={busy === user.id} aria-label={`Delete ${user.username}`} className="rounded-full border border-[#E9B8AA] p-1.5 text-[#7A2E1A] hover:bg-[#FFF5F2] disabled:opacity-50"><Trash2 className="h-4 w-4" aria-hidden="true" /></button>
                              </div>
                              <details className="mt-3">
                            <summary className="cursor-pointer text-xs font-bold text-[#6E5228]">Manage account</summary>
                            <div className="mt-3 space-y-3 rounded-xl bg-[#FAF8F5] p-3">
                              <label className="block text-xs font-semibold text-[#57524A]">Username
                                <input value={profile.username ?? user.username} onChange={(event) => setProfileDrafts({ ...profileDrafts, [user.id]: { ...profile, username: event.target.value } })} className={inputClassName()} />
                              </label>
                              <label className="block text-xs font-semibold text-[#57524A]">Email
                                <input type="email" value={profile.email ?? user.email ?? ''} onChange={(event) => setProfileDrafts({ ...profileDrafts, [user.id]: { ...profile, email: event.target.value } })} className={inputClassName()} />
                              </label>
                              <label className="block text-xs font-semibold text-[#57524A]">Display name
                                <input value={profile.displayName ?? user.displayName} onChange={(event) => setProfileDrafts({ ...profileDrafts, [user.id]: { ...profile, displayName: event.target.value } })} className={inputClassName()} />
                              </label>
                              <button type="button" onClick={() => updateProfile(user)} disabled={busy === user.id} className="rounded-full bg-[#1A1817] px-3 py-1.5 text-xs font-bold text-white disabled:opacity-50">Save profile</button>
                              <label className="block text-xs font-semibold text-[#57524A]">Set new password
                                <input type="password" autoComplete="new-password" minLength="8" maxLength="72" value={passwordDrafts[user.id] || ''} onChange={(event) => setPasswordDrafts({ ...passwordDrafts, [user.id]: event.target.value })} className={inputClassName()} />
                              </label>
                              <button type="button" onClick={() => updatePassword(user)} disabled={busy === user.id || (passwordDrafts[user.id] || '').length < 8} className="rounded-full bg-[#1A1817] px-3 py-1.5 text-xs font-bold text-white disabled:opacity-50">Reset password</button>
                              <div className="grid grid-cols-2 gap-2">
                                <label className="text-xs font-semibold text-[#57524A]">Generations
                                  <input type="number" min="1" max="100" value={limits.generationLimit ?? user.generationLimit} onChange={(event) => setLimitDrafts({ ...limitDrafts, [user.id]: { ...limits, generationLimit: event.target.value } })} className={inputClassName()} />
                                </label>
                                <label className="text-xs font-semibold text-[#57524A]">Cooldown minutes
                                  <input type="number" min="1" max="1440" value={limits.cooldownMinutes ?? user.cooldownMinutes} onChange={(event) => setLimitDrafts({ ...limitDrafts, [user.id]: { ...limits, cooldownMinutes: event.target.value } })} className={inputClassName()} />
                                </label>
                              </div>
                              <button type="button" onClick={() => updateLimits(user)} disabled={busy === user.id} className="rounded-full bg-[#1A1817] px-3 py-1.5 text-xs font-bold text-white disabled:opacity-50">Save limits</button>
                              <button type="button" onClick={() => toggleHistory(user)} className="inline-flex items-center gap-1 rounded-full border border-[#D8D1C5] px-3 py-1.5 text-xs font-bold text-[#1A1817]">
                                <Clock3 className="h-3.5 w-3.5" aria-hidden="true" /> {historyOpen[user.id] ? 'Hide usage history' : 'View usage history'}
                              </button>
                              {historyOpen[user.id] && (
                                <div className="overflow-x-auto rounded-lg border border-[#E8E2D5] bg-white">
                                  {historyLoading[user.id] ? (
                                    <p className="p-3 text-xs text-[#6E675F]">Loading history…</p>
                                  ) : (historyByUser[user.id] || []).length === 0 ? (
                                    <p className="p-3 text-xs text-[#6E675F]">No usage history yet.</p>
                                  ) : (
                                    <table className="w-full text-left text-xs">
                                      <thead className="bg-[#F4EFE6]"><tr><th className="p-2">Time</th><th className="p-2">Result</th><th className="p-2">Attempt</th></tr></thead>
                                      <tbody className="divide-y divide-[#EEE8DE]">
                                        {historyByUser[user.id].map((event) => (
                                          <tr key={event.id}>
                                            <td className="p-2">{new Date(event.occurredAt).toLocaleString()}</td>
                                            <td className="p-2">{event.outcome === 'ACCEPTED' ? 'Allowed' : 'Cooldown blocked'}</td>
                                            <td className="p-2">{event.attemptNumber} / {event.generationLimit}</td>
                                          </tr>
                                        ))}
                                      </tbody>
                                    </table>
                                  )}
                                </div>
                              )}
                                </div>
                                </details>
                              </>
                            )}
                            {user.deleted && (
                              <button type="button" onClick={() => toggleHistory(user)} className="rounded-full border border-[#D8D1C5] px-3 py-1.5 text-xs font-bold text-[#1A1817]">
                                {historyOpen[user.id] ? 'Hide usage history' : 'View retained history'}
                              </button>
                            )}
                            {user.deleted && historyOpen[user.id] && (
                              <div className="mt-3 overflow-x-auto rounded-lg border border-[#E8E2D5] bg-white">
                                {historyLoading[user.id] ? (
                                  <p className="p-3 text-xs text-[#6E675F]">Loading history…</p>
                                ) : (historyByUser[user.id] || []).length === 0 ? (
                                  <p className="p-3 text-xs text-[#6E675F]">No usage history yet.</p>
                                ) : (
                                  <table className="w-full text-left text-xs">
                                    <thead className="bg-[#F4EFE6]"><tr><th className="p-2">Time</th><th className="p-2">Result</th><th className="p-2">Attempt</th></tr></thead>
                                    <tbody className="divide-y divide-[#EEE8DE]">
                                      {historyByUser[user.id].map((event) => (
                                        <tr key={event.id}>
                                          <td className="p-2">{new Date(event.occurredAt).toLocaleString()}</td>
                                          <td className="p-2">{event.outcome === 'ACCEPTED' ? 'Allowed' : 'Cooldown blocked'}</td>
                                          <td className="p-2">{event.attemptNumber} / {event.generationLimit}</td>
                                        </tr>
                                      ))}
                                    </tbody>
                                  </table>
                                )}
                              </div>
                            )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
