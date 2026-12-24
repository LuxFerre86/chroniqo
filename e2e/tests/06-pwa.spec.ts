import { expect, test } from '@playwright/test';

/**
 * Covers the BUG-6 class (stale service worker / cache headers after deploys)
 * against the real artifact: the app shell and the service worker must never
 * be stored, while fingerprinted assets must be cacheable "forever".
 */
test.describe('pwa shell and caching', () => {
  test('serves the app shell and service worker with no-store', async ({ request }) => {
    const shell = await request.get('/');
    expect(shell.ok()).toBeTruthy();
    expect(shell.headers()['cache-control']).toBe('no-store');

    // The versioned service worker URL used by the app registration.
    const serviceWorker = await request.get('/sw.js?v=e2e-smoke');
    expect(serviceWorker.ok()).toBeTruthy();
    expect(serviceWorker.headers()['cache-control']).toBe('no-store');
  });

  test('serves fingerprinted assets as immutable', async ({ request }) => {
    const shell = await request.get('/');
    const asset = (await shell.text()).match(/\/assets\/[^"']+\.js/);
    expect(asset, 'index.html must reference a hashed asset').toBeTruthy();

    const assetResponse = await request.get(asset![0]);
    expect(assetResponse.ok()).toBeTruthy();
    const cacheControl = assetResponse.headers()['cache-control'];
    expect(cacheControl).toContain('max-age=31536000');
    expect(cacheControl).toContain('immutable');
  });

  test('registers the service worker on page load', async ({ page, baseURL }) => {
    await page.goto('/login');
    await expect
      .poll(
        async () =>
          page.evaluate(() => navigator.serviceWorker.getRegistration().then((r) => r?.scope ?? null)),
        { timeout: 15_000 },
      )
      .toBe(new URL('/', baseURL).href);
  });
});
