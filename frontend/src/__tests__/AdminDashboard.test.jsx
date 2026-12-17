import React from 'react';
import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({ token: 'admin-token' })
}));

import AdminDashboard from '../pages/AdminDashboard';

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
});
