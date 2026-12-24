import { expect, test } from '@playwright/test';
import { login, users } from '../lib/app';

test.describe('login', () => {
  test('restores the session from the remember-me cookie after the session is gone', async ({
    page,
  }) => {
    await login(page, users.login, true);

    // Logging in with "Remember me" issues the persistent device token.
    const cookieNames = (await page.context().cookies()).map((cookie) => cookie.name);
    expect(cookieNames).toContain('remember-me');

    // Simulate a returning browser: the session cookie expires, the
    // remember-me cookie stays and must transparently restore the session.
    await page.context().clearCookies({ name: 'JSESSIONID' });
    await page.reload();
    await expect(page.getByTestId('today-worked')).toBeVisible();

    // The restored session has issued a fresh session cookie.
    const restoredCookies = (await page.context().cookies()).map((cookie) => cookie.name);
    expect(restoredCookies).toContain('JSESSIONID');
  });
});
