import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import AdminSettings from '../pages/AdminSettings';
import { setAdminAuthToken, setUserAuthToken } from '../api';

describe('AdminSettings', () => {
  it('uses the signed-in Shyam token to load API key settings', async () => {
    setUserAuthToken('shyam-admin-token');
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        huggingFaceConfigured: false,
        encryptionConfigured: true,
        tokenCount: 0,
        huggingFaceTokens: [],
        secondsUntilSwitch: 0
      })
    });

    render(
      <MemoryRouter initialEntries={['/admin']}>
        <AdminSettings />
      </MemoryRouter>
    );

    await screen.findByRole('heading', { name: 'SFIT ADMIN' });
    expect(fetchMock.mock.calls[0][1].headers.Authorization).toBe('Bearer shyam-admin-token');
  });

  it('shows only Hugging Face and confirms before removing a saved token', async () => {
    const user = userEvent.setup();
    setAdminAuthToken('test-admin-token');
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        huggingFaceConfigured: true,
        huggingFaceMasked: 'hf_ab...1234',
        encryptionConfigured: true,
        tokenCount: 1,
        huggingFaceTokens: [{ index: 1, masked: 'hf_ab...1234', role: 'PRIMARY', active: true }],
        activeTokenIndex: 1,
        activeTokenRole: 'PRIMARY',
        activeTokenMasked: 'hf_ab...1234',
        secondsUntilSwitch: 3600
      })
    });
    const confirmMock = vi.spyOn(window, 'confirm').mockReturnValue(false);

    render(
      <MemoryRouter initialEntries={['/admin']}>
        <AdminSettings />
      </MemoryRouter>
    );

    expect(await screen.findByRole('heading', { name: 'SFIT ADMIN' })).toBeInTheDocument();
    expect(await screen.findByText(/Configured/)).toHaveTextContent('hf_ab...1234');
    expect(screen.queryByText(/AI provider settings|Replicate/i)).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Sign out' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Add new \+/i })).toHaveAttribute(
      'href',
      'https://huggingface.co/settings/tokens'
    );
    expect(screen.queryByRole('button', { name: /Clear managed tokens/i })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Remove Token 1' }));

    expect(confirmMock).toHaveBeenCalledOnce();
    expect(fetchMock).toHaveBeenCalledOnce();

    confirmMock.mockReturnValue(true);
    await user.click(screen.getByRole('button', { name: 'Remove Token 1' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    expect(fetchMock.mock.calls[1][0]).toContain('/admin/api-keys/tokens/1');
    expect(fetchMock.mock.calls[1][1].method).toBe('DELETE');
  });

  it('adds a token and shows the active-token countdown', async () => {
    const user = userEvent.setup();
    setAdminAuthToken('test-admin-token');
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        huggingFaceConfigured: true,
        huggingFaceMasked: 'hf_ab...1234',
        encryptionConfigured: true,
        tokenCount: 1,
        huggingFaceTokens: [{ index: 1, masked: 'hf_ab...1234', role: 'PRIMARY', active: true }],
        activeTokenIndex: 1,
        activeTokenRole: 'PRIMARY',
        activeTokenMasked: 'hf_ab...1234',
        secondsUntilSwitch: 3600
      })
    });

    render(
      <MemoryRouter initialEntries={['/admin']}>
        <AdminSettings />
      </MemoryRouter>
    );

    await user.type(await screen.findByLabelText('Token name (optional)'), 'Main VTON');
    await user.type(await screen.findByLabelText('Add Hugging Face token'), 'hf_new_token_5678');
    await user.click(screen.getByRole('button', { name: 'Add token' }));

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    expect(fetchMock.mock.calls[1][0]).toContain('/admin/api-keys/tokens');
    expect(fetchMock.mock.calls[1][1].method).toBe('POST');
    expect(fetchMock.mock.calls[1][1].body).toBe(JSON.stringify({
      huggingFaceToken: 'hf_new_token_5678',
      name: 'Main VTON'
    }));
    expect(await screen.findByText(/Switches in/)).toBeInTheDocument();
    expect(screen.getByText('01:00:00')).toBeInTheDocument();
  });

  it('displays the backend error message when adding a token fails', async () => {
    const user = userEvent.setup();
    setAdminAuthToken('test-admin-token');
    const fetchMock = vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({
          huggingFaceConfigured: false,
          huggingFaceMasked: 'NOT CONFIGURED',
          encryptionConfigured: true,
          tokenCount: 0,
          huggingFaceTokens: [],
          activeTokenIndex: null,
          activeTokenRole: 'NONE',
          activeTokenMasked: 'No token available',
          secondsUntilSwitch: 0
        })
      })
      .mockResolvedValueOnce({
        ok: false,
        status: 400,
        json: async () => ({ success: false, message: 'Enter a valid Hugging Face token.' })
      });

    render(
      <MemoryRouter initialEntries={['/admin']}>
        <AdminSettings />
      </MemoryRouter>
    );

    await user.type(await screen.findByLabelText('Add Hugging Face token'), 'not-a-token');
    await user.click(screen.getByRole('button', { name: 'Add token' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Enter a valid Hugging Face token.');
  });

  it('lets an admin rename a token and replace its secret', async () => {
    const user = userEvent.setup();
    setAdminAuthToken('test-admin-token');
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        huggingFaceConfigured: true,
        huggingFaceMasked: 'hf_ab...1234',
        encryptionConfigured: true,
        tokenCount: 1,
        huggingFaceTokens: [{
          index: 1,
          name: 'Token 1',
          customName: false,
          masked: 'hf_ab...1234',
          role: 'PRIMARY',
          active: true
        }],
        activeTokenIndex: 1,
        activeTokenRole: 'PRIMARY',
        activeTokenMasked: 'hf_ab...1234',
        secondsUntilSwitch: 3600
      })
    });

    render(
      <MemoryRouter initialEntries={['/admin']}>
        <AdminSettings />
      </MemoryRouter>
    );

    await user.click(await screen.findByRole('button', { name: 'Edit Token 1' }));
    await user.type(await screen.findByLabelText('Add Hugging Face token'), 'hf_additional_5678');
    expect(screen.getByRole('button', { name: 'Add token' })).toBeEnabled();
    await user.type(screen.getByLabelText('Token name', { exact: true }), 'Production VTON');
    await user.type(screen.getByLabelText('Replace token (optional)'), 'hf_replacement_9876');
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    expect(fetchMock.mock.calls[1][0]).toContain('/admin/api-keys/tokens/1');
    expect(fetchMock.mock.calls[1][1].method).toBe('PUT');
    expect(fetchMock.mock.calls[1][1].body).toBe(JSON.stringify({
      name: 'Production VTON',
      huggingFaceToken: 'hf_replacement_9876'
    }));
  });
});
