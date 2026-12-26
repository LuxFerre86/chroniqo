import { expect, type Page } from '@playwright/test';

/**
 * Shared helpers for the smoke suite. All selectors rely on the accessible
 * labels of the UI: the seeded users render in English (`users.language =
 * 'en'` in seed.sql), so the labels are deterministic across runs.
 */

/** Password of every seeded e2e user (see seed.sql) — test-only constant. */
export const PASSWORD = 'E2eSmoke!2026';

/** Emails of the users seeded by seed.sql — one dedicated user per spec. */
export const users = {
  login: 'e2e-login@chroniqo.test',
  entry: 'e2e-entry@chroniqo.test',
  balance: 'e2e-balance@chroniqo.test',
  absence: 'e2e-absence@chroniqo.test',
  settings: 'e2e-settings@chroniqo.test',
} as const;

/** Locator for the toast region, narrowed to a specific message. */
export function toast(page: Page, text: string) {
  return page.getByRole('status').filter({ hasText: text });
}

/**
 * Signs in through the login form and waits for the dashboard.
 * With `rememberMe`, the persistent remember-me cookie is requested.
 *
 * Field selectors use role + accessible name: the required-marker bullet is
 * `aria-hidden` (so it stays out of the accessible name) while the label
 * element itself contains it, which makes `getByLabel` with `exact` fail.
 */
export async function login(page: Page, email: string, rememberMe = false): Promise<void> {
  await page.goto('/login');
  await page.getByRole('textbox', { name: 'Email' }).fill(email);
  await page.getByRole('textbox', { name: 'Password' }).fill(PASSWORD);
  if (rememberMe) await page.getByRole('checkbox', { name: 'Remember me' }).check();
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page.getByTestId('today-worked')).toBeVisible();
}

/** Opens the booking dialog via the dashboard action (defaults to today). */
export async function openBookingDialog(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Log Time' }).click();
  await expect(page.getByRole('dialog')).toBeVisible();
}

/** Closes the booking dialog via Escape and waits for it to be gone. */
export async function closeBookingDialog(page: Page): Promise<void> {
  await page.keyboard.press('Escape');
  await expect(page.getByRole('dialog')).toHaveCount(0);
}

/**
 * Books a work entry for the dialog's date (today) and closes the dialog.
 * The default break of 30 minutes is reset to 0 so `worked` equals the
 * booked range.
 */
export async function bookWorkEntry(
  page: Page,
  startTime: string,
  endTime: string,
): Promise<void> {
  await openBookingDialog(page);
  await page.getByRole('textbox', { name: 'Start time' }).fill(startTime);
  await page.getByRole('textbox', { name: 'End time' }).fill(endTime);
  await page.getByRole('spinbutton', { name: 'Break (min)' }).fill('0');
  await page.getByRole('button', { name: 'Save changes' }).click();
  await expect(toast(page, 'Time entry saved successfully')).toBeVisible();
  await closeBookingDialog(page);
}

/**
 * Returns an ISO date (yyyy-mm-dd) at least seven days ahead, on a weekday.
 * The seeded users work Monday–Friday, so the target day must be Mon–Fri.
 * Evaluated in the browser (UTC), which matches the app container's TZ.
 */
export async function futureWeekday(page: Page): Promise<string> {
  return page.evaluate(() => {
    const today = new Date();
    const isWeekday = (d: Date) => d.getDay() !== 0 && d.getDay() !== 6;
    const date = new Date(today);
    date.setDate(date.getDate() + 7);
    while (!isWeekday(date)) {
      date.setDate(date.getDate() + 1);
    }
    // The vacation account is per calendar year: near year end, stay in the current year.
    if (date.getFullYear() !== today.getFullYear()) {
      date.setTime(today.getTime());
      date.setDate(date.getDate() + 1);
      while (date.getFullYear() === today.getFullYear() && !isWeekday(date)) {
        date.setDate(date.getDate() + 1);
      }
      if (date.getFullYear() !== today.getFullYear()) {
        date.setTime(today.getTime());
        while (!isWeekday(date)) {
          date.setDate(date.getDate() - 1);
        }
      }
    }
    return date.toISOString().slice(0, 10);
  });
}
