import { expect, test } from '@playwright/test';
import { bookWorkEntry, login, users } from '../lib/app';

test.describe('time entry booking', () => {
  test('books a one-hour work entry for today and shows it on the dashboard', async ({ page }) => {
    await login(page, users.entry);
    await bookWorkEntry(page, '09:00', '10:00');

    // Fresh user with exactly one booked hour: the today ring shows 1:00.
    await expect(page.getByTestId('today-worked')).toContainText('1:00');
    await expect(page.getByTestId('running-entry')).toHaveCount(0);
  });
});
