import React from 'react';
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Login from '../pages/Login';
import { AuthProvider, useAuth } from '../context/AuthContext';
import { AUTH_SESSION_DURATION_MS, getUserAuthHeaders, getUserAuthToken } from '../api';

describe('Login', () => {
  it('keeps the login session across refreshes for five hours', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        token: 'temporary-user-token',
        user: { id: 'user-id', username: 'test-user', role: 'USER' },
        quota: null
      })
    });
    vi.stubGlobal('fetch', fetchMock);

    function LoginProbe() {
      const { login } = useAuth();
      return <button type="button" onClick={() => login('test-user', 'test-password')}>Log in</button>;
    }

    render(
      <MemoryRouter>
        <AuthProvider>
          <LoginProbe />
        </AuthProvider>
      </MemoryRouter>
    );

    fireEvent.click(screen.getByRole('button', { name: 'Log in' }));

    await waitFor(() => expect(getUserAuthHeaders()).toEqual({
      Authorization: 'Bearer temporary-user-token'
    }));
    expect(getUserAuthToken()).toBe('temporary-user-token');
    expect(window.sessionStorage.getItem('sfit-user-token')).toBe('temporary-user-token');
    const expiresAt = Number(window.sessionStorage.getItem('sfit-user-token-expires-at'));
    expect(expiresAt).toBeGreaterThan(Date.now());
    expect(expiresAt).toBeLessThanOrEqual(Date.now() + AUTH_SESSION_DURATION_MS);
    vi.unstubAllGlobals();
  });

  it('clears a saved token after its session expiry', () => {
    window.sessionStorage.setItem('sfit-user-token', 'expired-token');
    window.sessionStorage.setItem('sfit-user-token-expires-at', String(Date.now() - 1));

    expect(getUserAuthToken()).toBeNull();
    expect(window.sessionStorage.getItem('sfit-user-token')).toBeNull();
  });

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

    fireEvent.click(screen.getByRole('button', { name: 'Request Access' }));
    expect(screen.getByRole('heading', { name: 'Welcome' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Request an account' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Username or email')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Sign in' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Request Access' })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Back to sign in' }));
    expect(screen.getByRole('heading', { name: 'Welcome back' })).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Username or email'), { target: { value: 'Shyam' } });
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
    expect(screen.getByRole('heading', { name: 'Welcome' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Username or email')).not.toBeInTheDocument();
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
