import React from 'react';
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Login from '../pages/Login';
import { AuthProvider } from '../context/AuthContext';

describe('Login', () => {
  it('allows username or email login and only offers access requests to non-admin names', () => {
    const { container } = render(
      <MemoryRouter initialEntries={['/login']}>
        <AuthProvider>
          <Login />
        </AuthProvider>
      </MemoryRouter>
    );

    const username = screen.getByLabelText('Username or email');
    fireEvent.change(username, { target: { value: 'custom-user' } });
    expect(username).toHaveValue('custom-user');
    expect(container.querySelector('datalist')).toBeNull();
    expect(screen.getByRole('button', { name: 'Request Access' })).toBeInTheDocument();

    fireEvent.change(username, { target: { value: 'Shyam' } });
    expect(screen.queryByRole('button', { name: 'Request Access' })).not.toBeInTheDocument();

    const password = screen.getByLabelText('Password');
    expect(password).toHaveAttribute('type', 'password');
    fireEvent.click(screen.getByRole('button', { name: 'Show password' }));
    expect(password).toHaveAttribute('type', 'text');
    expect(screen.getByRole('button', { name: 'Hide password' })).toHaveAttribute('aria-pressed', 'true');
  });

  it('submits username, email, and chosen password for Shyam approval', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => ({ status: 'PENDING' })
    });
    vi.stubGlobal('fetch', fetchMock);
    render(
      <MemoryRouter initialEntries={['/login']}>
        <AuthProvider>
          <Login />
        </AuthProvider>
      </MemoryRouter>
    );

    fireEvent.change(screen.getByLabelText('Username or email'), { target: { value: 'new-user' } });
    fireEvent.click(screen.getByRole('button', { name: 'Request Access' }));
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'new-user@example.com' } });
    fireEvent.change(screen.getByLabelText('Choose a password'), { target: { value: 'new-user-password' } });
    fireEvent.submit(screen.getByRole('button', { name: 'Submit access request' }).closest('form'));

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({
      username: 'new-user',
      email: 'new-user@example.com',
      password: 'new-user-password'
    });
    expect(await screen.findByRole('status')).toHaveTextContent('sent to Shyam for approval');
    vi.unstubAllGlobals();
  });
});
