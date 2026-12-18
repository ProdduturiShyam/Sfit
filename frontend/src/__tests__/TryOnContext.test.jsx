import React from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { TryOnProvider, useTryOn } from '../context/TryOnContext';

function MediaHarness() {
  const { capturedImages, tryOnResult, updateCapturedAngle, setTryOnResult, clearTryOnData } = useTryOn();

  return (
    <>
      <button
        onClick={() => updateCapturedAngle('front', 'data:image/jpeg;base64,cGhvdG8=', 'user-1')}
      >
        Add captured image
      </button>
      <button
        onClick={() => setTryOnResult({ angles: { front: { url: 'data:image/png;base64,aW1hZ2U=' } } })}
      >
        Add generated image
      </button>
      <button onClick={clearTryOnData}>Clear media</button>
      <output data-testid="captured">{capturedImages.front || 'empty'}</output>
      <output data-testid="generated">{tryOnResult?.angles?.front?.url || 'empty'}</output>
    </>
  );
}

describe('TryOnContext media lifecycle', () => {
  it('clears captured and generated images from memory', () => {
    render(
      <TryOnProvider>
        <MediaHarness />
      </TryOnProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: 'Add captured image' }));
    fireEvent.click(screen.getByRole('button', { name: 'Add generated image' }));
    expect(screen.getByTestId('captured')).toHaveTextContent('data:image/jpeg;base64,cGhvdG8=');
    expect(screen.getByTestId('generated')).toHaveTextContent('data:image/png;base64,aW1hZ2U=');

    fireEvent.click(screen.getByRole('button', { name: 'Clear media' }));
    expect(screen.getByTestId('captured')).toHaveTextContent('empty');
    expect(screen.getByTestId('generated')).toHaveTextContent('empty');
  });
});
