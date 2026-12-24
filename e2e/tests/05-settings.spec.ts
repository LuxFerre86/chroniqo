import { expect, test } from '@playwright/test';
import { login, toast, users } from '../lib/app';

test.describe('settings', () => {
  test('changes the weekly target hours and persists the change', async ({ page }) => {
    await login(page, users.settings);
    await page.goto('/settings');

    const weeklyHours = page.getByRole('spinbutton', { name: 'Weekly Target Hours' });
    await expect(weeklyHours).toHaveValue('40');
    await weeklyHours.fill('38.5');

    await page.getByRole('button', { name: 'Save Changes' }).click();
    await expect(toast(page, 'Profile updated successfully!')).toBeVisible();

    // The change survives a reload (round-trip through the API and database).
    await page.reload();
    await expect(page.getByRole('spinbutton', { name: 'Weekly Target Hours' })).toHaveValue('38.5');
  });
});
