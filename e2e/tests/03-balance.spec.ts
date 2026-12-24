import { expect, test } from '@playwright/test';
import { bookWorkEntry, login, users } from '../lib/app';

/** Mirrors formatSignedClock: "+h:mm" for non-negative, "-h:mm" otherwise. */
function signedClock(minutes: number): string {
  const sign = minutes >= 0 ? '+' : '-';
  const absolute = Math.abs(minutes);
  return `${sign}${Math.floor(absolute / 60)}:${String(absolute % 60).padStart(2, '0')}`;
}

test.describe('balance', () => {
  test('reflects a booked hour in the signed today balance', async ({ page }) => {
    await login(page, users.balance);
    await bookWorkEntry(page, '11:00', '12:00');

    // Seeded profile: 40 h weekly target, Monday–Friday → an 8 h target on
    // workdays and no target on weekends. Expected balance = 1 h − target.
    // The weekday is taken from the browser (UTC), which matches the app.
    const weekday = await page.evaluate(() => new Date().getUTCDay());
    const targetMinutes = weekday >= 1 && weekday <= 5 ? 480 : 0;
    await expect(page.getByTestId('today-balance')).toHaveText(signedClock(60 - targetMinutes));

    // The year balance card renders a (large, negative) value for a fresh user.
    await expect(page.getByTestId('current-balance')).not.toBeEmpty();
  });
});
