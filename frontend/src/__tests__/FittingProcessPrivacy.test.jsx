import React, { useState } from 'react';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import FittingProcess from '../pages/FittingProcess';
import { TryOnProvider, useTryOn } from '../context/TryOnContext';
import { processTryOn } from '../api';
import { useAuth } from '../context/AuthContext';

vi.mock('../api', () => ({
  processTryOn: vi.fn()
}));

vi.mock('../context/AuthContext', () => ({
  useAuth: vi.fn()
}));

function Harness() {
  const [showFitting, setShowFitting] = useState(false);
  const { updateCapturedAngle, selectProductForTryOn, tryOnResult } = useTryOn();

  return (
    <>
      <button
        onClick={() => {
          updateCapturedAngle('front', 'data:image/png;base64,cGhvdG8=');
          selectProductForTryOn({
            id: 'product-1',
            name: 'Test shirt',
            image: 'https://example.com/shirt.png'
          });
          setShowFitting(true);
        }}
      >
        Start fitting
      </button>
      <button onClick={() => setShowFitting(false)}>Leave fitting</button>
      <output data-testid="result">{tryOnResult?.angles?.front?.url || 'empty'}</output>
      {showFitting && <FittingProcess />}
    </>
  );
}

describe('FittingProcess media privacy', () => {
  let resolveGeneration;
  let requestSignal;

  beforeEach(() => {
    useAuth.mockReturnValue({
      token: 'user-token-1',
      refreshQuota: vi.fn().mockResolvedValue(null)
    });
    processTryOn.mockImplementation((payload, options) => {
      requestSignal = options.signal;
      return new Promise((resolve) => {
        resolveGeneration = resolve;
      });
    });
  });

  it('does not restore an in-flight result after the fitting flow is left', async () => {
    render(
      <MemoryRouter>
        <TryOnProvider>
          <Harness />
        </TryOnProvider>
      </MemoryRouter>
    );

    fireEvent.click(screen.getByRole('button', { name: 'Start fitting' }));
    await waitFor(() => expect(processTryOn).toHaveBeenCalled());
    fireEvent.click(screen.getByRole('button', { name: 'Leave fitting' }));

    expect(requestSignal.aborted).toBe(true);
    await act(async () => {
      resolveGeneration({
        success: true,
        angles: { front: { url: 'data:image/png;base64,b2xkLXVzZXI=' } }
      });
    });

    expect(screen.getByTestId('result')).toHaveTextContent('empty');
  });
});
