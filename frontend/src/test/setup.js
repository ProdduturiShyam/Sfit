import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach, vi } from 'vitest';
import axe from 'axe-core';
import { setAdminAuthToken, setUserAuthToken } from '../api';

afterEach(() => {
  cleanup();
  window.localStorage.clear();
  window.sessionStorage.clear();
  setUserAuthToken(null);
  setAdminAuthToken(null);
  vi.restoreAllMocks();
});

if (!window.matchMedia) {
  window.matchMedia = () => ({
    matches: false,
    media: '',
    onchange: null,
    addListener: () => {},
    removeListener: () => {},
    addEventListener: () => {},
    removeEventListener: () => {},
    dispatchEvent: () => false
  });
}

if (!window.HTMLElement.prototype.scrollIntoView) {
  window.HTMLElement.prototype.scrollIntoView = () => {};
}

/**
 * Helper to assert zero critical or serious WCAG accessibility violations in rendered DOM.
 */
export async function expectNoA11yViolations(container) {
  const results = await axe.run(container, {
    rules: {
      // jsdom does not compute layout/color contrast; layout contrast is checked in real browser E2E
      'color-contrast': { enabled: false },
      region: { enabled: false }
    }
  });
  const criticalOrSerious = results.violations.filter(
    (v) => v.impact === 'critical' || v.impact === 'serious'
  );
  if (criticalOrSerious.length > 0) {
    throw new Error(
      `Accessibility violations:\n${criticalOrSerious
        .map((v) => `[${v.impact}] ${v.id}: ${v.help} (${v.nodes.length} nodes)`)
        .join('\n')}`
    );
  }
}
