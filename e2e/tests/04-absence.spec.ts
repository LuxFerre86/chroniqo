import { expect, test } from '@playwright/test';
import { futureWeekday, login, openBookingDialog, users } from '../lib/app';

test.describe('absence booking', () => {
  test('books a vacation day and reduces the vacation account', async ({ page }) => {
    await login(page, users.absence);

    // Seeded entitlement: 30 days in the current year, nothing taken yet.
    await expect(page.getByTestId('vacation-remaining')).toHaveText('30 days left');

    await openBookingDialog(page);
    await page.getByRole('button', { name: 'Absence' }).click();
    await page.getByRole('combobox', { name: 'Type' }).selectOption({ label: 'Vacation' });

    // A single future weekday; weekend days are skipped when booking absences.
    // Date inputs carry no ARIA role, so they are addressed via their label.
    const targetDate = await futureWeekday(page);
    await page.getByLabel('Start date').fill(targetDate);
    // The end date follows automatically while both fields show the same day.

    await page.getByRole('button', { name: 'Save changes' }).click();
    await expect(
      page.getByRole('status').filter({ hasText: 'Vacation booked: 1 day' }),
    ).toBeVisible();

    // Saving an absence closes the dialog; the planned day reduces the account.
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(page.getByTestId('vacation-remaining')).toHaveText('29 days left');
  });
});
