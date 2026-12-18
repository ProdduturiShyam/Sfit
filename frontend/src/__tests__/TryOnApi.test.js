import { afterEach, describe, expect, it, vi } from 'vitest';
import { processTryOn } from '../api';

describe('processTryOn cancellation', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('propagates session cancellation to the upload request', async () => {
    let fetchSignal;
    vi.stubGlobal('fetch', vi.fn((url, options) => {
      fetchSignal = options.signal;
      return new Promise((resolve, reject) => {
        fetchSignal.addEventListener('abort', () => {
          reject(new DOMException('Aborted', 'AbortError'));
        });
      });
    }));

    const sessionController = new AbortController();
    const request = processTryOn({}, { signal: sessionController.signal });
    await vi.waitFor(() => expect(fetchSignal).toBeDefined());

    sessionController.abort();

    await expect(request).rejects.toHaveProperty('name', 'AbortError');
    expect(fetchSignal.aborted).toBe(true);
  });
});
