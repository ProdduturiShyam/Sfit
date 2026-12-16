import { test, expect } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

async function assertAccessible(page, contextName) {
  await page.waitForFunction(() =>
    document.getAnimations().every((anim) => anim.playState !== 'running' || anim.effect?.getComputedTiming()?.iterations === Infinity)
  ).catch(() => {});
  await page.waitForTimeout(350);
  const results = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  const seriousOrCritical = results.violations.filter(
    (v) => v.impact === 'critical' || v.impact === 'serious'
  );
  expect(
    seriousOrCritical,
    `Accessibility violations on ${contextName}: ${JSON.stringify(seriousOrCritical, null, 2)}`
  ).toEqual([]);
}

test.describe('SFit Full End-to-End 4-Step Virtual Try-On, Accessibility & Performance', () => {
  test('catalog -> body capture -> AI fitting -> fit analysis + axe & timing checks', async ({
    page
  }) => {
    // 1. Load Catalog and verify performance timing, favicon & removed UI elements
    await page.goto('/');
    await expect(page).toHaveTitle('SFit – AI Virtual Try-On for Clothes');
    const iconResp = await page.request.get('/sfit-logo.svg');
    expect(iconResp.status()).toBe(200);
    expect(iconResp.headers()['content-type']).toContain('image/svg+xml');
    await expect(page.getByRole('heading', { name: /Virtually Wear/i })).toBeVisible();
    await expect(page.getByText('HIGHLANDER Men Slim Fit Navy Shirt')).toBeVisible();

    await expect(page.getByText('AI FASHION', { exact: true })).toHaveCount(0);
    await expect(page.getByRole('link', { name: /Sign In/i })).toHaveCount(0);
    await expect(page.getByRole('link', { name: /Bag/i })).toHaveCount(0);
    await expect(page.getByText('Try sample:', { exact: true })).toHaveCount(0);
    await expect(page.getByLabel('Try-on progress').getByText('Checkout')).toHaveCount(0);

    const navTiming = await page.evaluate(() => {
      const [entry] = performance.getEntriesByType('navigation');
      return entry
        ? {
            ttfb: entry.responseStart - entry.requestStart,
            domContentLoaded: entry.domContentLoadedEventEnd
          }
        : null;
    });
    expect(navTiming).not.toBeNull();
    expect(navTiming.ttfb).toBeLessThan(1500);
    expect(navTiming.domContentLoaded).toBeLessThan(10000);

    // Accessibility check on Catalog
    await assertAccessible(page, 'Catalog');

    // Keyboard interaction check: open & close Chatbot via keyboard/Escape
    const chatBtn = page.getByRole('button', { name: /SFit Fashion Assistant/i });
    await chatBtn.focus();
    await page.keyboard.press('Enter');
    await expect(page.getByRole('dialog', { name: /SFit AI Stylist/i })).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(page.getByRole('dialog', { name: /SFit AI Stylist/i })).toBeHidden();

    // 2. Pick a garment -> navigate to BodyCapture (Step 2)
    await page.getByRole('button', { name: /Try On This Garment/i }).first().click();
    await expect(page).toHaveURL(/\/capture$/);
    await assertAccessible(page, 'BodyCapture');

    // 3. Select sample posture photo and launch Try-On (mock mode in E2E)
    await page.getByRole('button', { name: /Sample Photo/i }).click();
    await page.getByRole('button', { name: /Drape Outfit on My Photo/i }).click();

    // 4. Verify Fit Analysis result page (Step 4) without Checkout CTA
    await expect(page).toHaveURL(/\/result$/, { timeout: 15000 });
    await expect(page.getByRole('heading', { name: /Garment Draped on Your Photo/i })).toBeVisible();
    await expect(page.getByRole('button', { name: /Download Try-On Image/i })).toBeVisible();
    await assertAccessible(page, 'FitResult');

    // 5. Return to Catalog via Try Another Outfit
    await page.getByRole('button', { name: /Try Another Outfit/i }).click();
    await expect(page).toHaveURL(/\/$/);
  });
});
