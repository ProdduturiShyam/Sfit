import React from 'react';
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';

vi.mock('../context/AuthContext', () => ({
  useAuth: vi.fn(() => ({
    token: 'admin-token',
    user: { id: 'sfit_admin_user', role: 'ADMIN' },
    logout: vi.fn()
  }))
}));

import AdminDashboard from '../pages/AdminDashboard';
import { useAuth } from '../context/AuthContext';

describe('AdminDashboard', () => {
  it('links to API key management and the site catalog', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      text: async () => '[]'
    });

    render(
      <MemoryRouter initialEntries={['/admin/dashboard']}>
        <AdminDashboard />
      </MemoryRouter>
    );

    await screen.findByText('No user accounts found.');
    await screen.findByText('No pending access requests.');
    expect(screen.getByRole('link', { name: /Visit Site/i })).toHaveAttribute('href', '/');
    expect(screen.getByRole('link', { name: /Manage API keys/i })).toHaveAttribute('href', '/admin');
  });

  it('lets the primary admin promote and demote a user', async () => {
    let account = {
      id: 'sfit_user_role_test',
      username: 'role-test',
      role: 'USER',
      displayName: 'Role Test',
      email: null,
      enabled: true,
      deleted: false,
      generationLimit: 3,
      cooldownMinutes: 5,
      generationsUsed: 0,
      generationsRemaining: 3,
      cooldownUntil: null
    };
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, options = {}) => {
      const path = String(url);
      if (path.endsWith('/role') && options.method === 'PATCH') {
        account = { ...account, ...JSON.parse(options.body) };
      }
      const body = path.endsWith('/admin/users') && options.method !== 'PATCH'
        ? [account]
        : [];
      return { ok: true, status: 200, text: async () => JSON.stringify(body) };
    });

    render(
      <MemoryRouter initialEntries={['/admin/dashboard']}>
        <AdminDashboard />
      </MemoryRouter>
    );

    fireEvent.click(await screen.findByRole('button', { name: 'Promote to co-admin' }));
    await screen.findByText('Co-admin');
    expect(fetchSpy).toHaveBeenCalledWith(
      expect.stringContaining('/admin/users/sfit_user_role_test/role'),
      expect.objectContaining({
        method: 'PATCH',
        body: JSON.stringify({ role: 'CO_ADMIN' })
      })
    );

    fireEvent.click(await screen.findByRole('button', { name: 'Demote co-admin' }));
    await waitFor(() => expect(account.role).toBe('USER'));
  });

  it('shows API key settings to co-admins', async () => {
    vi.mocked(useAuth).mockReturnValue({
      token: 'co-admin-token',
      user: { id: 'sfit_user_co_admin', role: 'CO_ADMIN' },
      logout: vi.fn()
    });
    vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      text: async () => '[]'
    });

    render(
      <MemoryRouter initialEntries={['/admin/dashboard']}>
        <AdminDashboard />
      </MemoryRouter>
    );

    expect(await screen.findByRole('link', { name: /Manage API keys/i })).toHaveAttribute('href', '/admin');
  });
});
