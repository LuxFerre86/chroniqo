import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../api/http';
import type { UserProfile } from '../api/types';
import { ToastProvider } from '../components/Toast';
import { setActiveLanguage } from '../i18n';
import { SettingsPage } from './SettingsPage';

const clearSession = vi.fn();
let currentUser: UserProfile;

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({ user: currentUser, refreshUser: vi.fn(), clearSession }),
}));

vi.mock('../api/endpoints', () => ({
  api: {
    getConfig: vi.fn(),
    getCountries: vi.fn(),
    getSubdivisions: vi.fn(),
    updateProfile: vi.fn(),
    changePassword: vi.fn(),
    deleteAccount: vi.fn(),
    getVacationAccount: vi.fn(),
    setVacationEntitlement: vi.fn(),
    getCustomHolidays: vi.fn(),
    createCustomHoliday: vi.fn(),
    deleteCustomHoliday: vi.fn(),
    getReminderSettings: vi.fn(),
    updateReminderSettings: vi.fn(),
    subscribePush: vi.fn(),
    unsubscribePush: vi.fn(),
    sendTestPush: vi.fn(),
    getDevices: vi.fn(),
    logoutEverywhere: vi.fn(),
    startTotpSetup: vi.fn(),
    enableTotp: vi.fn(),
    disableTotp: vi.fn(),
  },
}));

import { api } from '../api/endpoints';

const mocked = vi.mocked(api);

const profile: UserProfile = {
  email: 'ada@example.com',
  firstName: 'Ada',
  lastName: 'Lovelace',
  weeklyTargetHours: 38,
  workingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'],
  firstDayOfWeek: 'MONDAY',
  countryCode: 'DE',
  subdivisionCode: 'HH',
  createdAt: '2025-03-04T10:15:30Z',
  lastLoginAt: null,
};

const enabledProfile: UserProfile = { ...profile, twoFactorEnabled: true };

function renderPage() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <SettingsPage />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

function enableFeature(available = true) {
  mocked.getConfig.mockResolvedValue({
    appName: 'chroniqo',
    version: '2026.12.0',
    registrationEnabled: true,
    passwordPolicy: { minLength: 12, maxLength: 128, specialChars: '!@#' },
    twoFactorAvailable: available,
  });
}

beforeEach(() => {
  vi.clearAllMocks();
  setActiveLanguage('en');
  currentUser = profile;
  mocked.getConfig.mockResolvedValue({
    appName: 'chroniqo',
    version: '2026.12.0',
    registrationEnabled: true,
    passwordPolicy: { minLength: 12, maxLength: 128, specialChars: '!@#' },
  });
  mocked.getCountries.mockResolvedValue([]);
  mocked.getSubdivisions.mockResolvedValue([]);
  mocked.getVacationAccount.mockResolvedValue({
    year: 2026,
    entitlement: 30,
    taken: 0,
    planned: 0,
    remaining: 30,
  });
  mocked.getCustomHolidays.mockResolvedValue([]);
  mocked.getReminderSettings.mockResolvedValue({
    startEnabled: false,
    startTime: '09:00:00',
    endEnabled: false,
    endAfterHours: 10,
  });
  mocked.getDevices.mockResolvedValue([]);
});

describe('SettingsPage two-factor section', () => {
  it('is hidden when the server has no encryption key configured', async () => {
    enableFeature(false);
    renderPage();

    await screen.findByRole('heading', { name: 'Devices' });
    expect(screen.queryByText('Two-Factor Authentication')).not.toBeInTheDocument();
  });

  it('shows the inactive state and starts the setup wizard', async () => {
    enableFeature();
    mocked.startTotpSetup.mockResolvedValue({
      otpauthUri: 'otpauth://totp/chroniqo:ada@example.com?secret=ABCD',
      secret: 'ABCD2345ABCD2345',
      qrSvg: '<svg xmlns="http://www.w3.org/2000/svg"></svg>',
    });
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Set up 2FA' }));

    expect(await screen.findByAltText('QR code for the authenticator app')).toHaveAttribute(
      'src',
      expect.stringContaining('data:image/svg+xml'),
    );
    expect(screen.getByDisplayValue('ABCD2345ABCD2345')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Activate 2FA' })).toBeInTheDocument();
  });

  it('requires the confirmation code before activating', async () => {
    enableFeature();
    mocked.startTotpSetup.mockResolvedValue({
      otpauthUri: 'otpauth://totp/x',
      secret: 'ABCD2345ABCD2345',
      qrSvg: '<svg/>',
    });
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Set up 2FA' }));
    await screen.findByAltText('QR code for the authenticator app');
    await userEvent.click(screen.getByRole('button', { name: 'Activate 2FA' }));

    expect(await screen.findByText('Please enter the code.')).toBeInTheDocument();
    expect(mocked.enableTotp).not.toHaveBeenCalled();
  });

  it('activates 2FA and shows the recovery codes exactly once', async () => {
    enableFeature();
    mocked.startTotpSetup.mockResolvedValue({
      otpauthUri: 'otpauth://totp/x',
      secret: 'ABCD2345ABCD2345',
      qrSvg: '<svg/>',
    });
    mocked.enableTotp.mockResolvedValue({
      recoveryCodes: ['ABCD-EFGH', 'JKLM-NPQR', 'STUV-WXYZ'],
    });
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Set up 2FA' }));
    await userEvent.type(screen.getByLabelText(/Confirm with a code/), '123456');
    await userEvent.click(screen.getByRole('button', { name: 'Activate 2FA' }));

    expect(mocked.enableTotp).toHaveBeenCalledWith('123456');
    const codes = await screen.findByLabelText('Recovery codes');
    expect(within(codes).getAllByRole('listitem')).toHaveLength(3);
    expect(screen.getByText(/Each code works exactly once/)).toBeInTheDocument();

    // Dismissing the codes removes them for good — they are never shown again.
    await userEvent.click(screen.getByRole('button', { name: 'I saved the codes' }));
    expect(screen.queryByLabelText('Recovery codes')).not.toBeInTheDocument();
  });

  it('shows an error when the confirmation code is wrong', async () => {
    enableFeature();
    mocked.startTotpSetup.mockResolvedValue({
      otpauthUri: 'otpauth://totp/x',
      secret: 'ABCD2345ABCD2345',
      qrSvg: '<svg/>',
    });
    mocked.enableTotp.mockRejectedValue(
      new ApiError(400, 'The two-factor code is invalid or has expired.', 'TOTP_INVALID'),
    );
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Set up 2FA' }));
    await userEvent.type(screen.getByLabelText(/Confirm with a code/), '000000');
    await userEvent.click(screen.getByRole('button', { name: 'Activate 2FA' }));

    expect(
      await screen.findByText('The two-factor code is invalid or has expired.'),
    ).toBeInTheDocument();
    // Still in the setup wizard; 2FA stays inactive until a valid code arrives.
    expect(screen.getByLabelText(/Confirm with a code/)).toBeInTheDocument();
  });

  it('disables 2FA with password and code and reports success', async () => {
    enableFeature();
    currentUser = enabledProfile;
    mocked.disableTotp.mockResolvedValue(undefined);
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Disable 2FA' }));

    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText(/Current Password/), 'Secur3P@ssword');
    await userEvent.type(within(dialog).getByLabelText(/Two-Factor Code/), '123456');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Disable 2FA' }));

    await waitFor(() =>
      expect(mocked.disableTotp).toHaveBeenCalledWith('Secur3P@ssword', '123456'),
    );
    expect(
      await screen.findByText('Two-factor authentication has been disabled.'),
    ).toBeInTheDocument();
  });

  it('requires the password in the disable dialog', async () => {
    enableFeature();
    currentUser = enabledProfile;
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Disable 2FA' }));

    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText(/Two-Factor Code/), '123456');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Disable 2FA' }));

    expect(await screen.findByText('Please enter your current password.')).toBeInTheDocument();
    expect(mocked.disableTotp).not.toHaveBeenCalled();
  });

  it('shows a code field in the password section while 2FA is active', async () => {
    enableFeature();
    currentUser = enabledProfile;
    renderPage();

    expect(await screen.findByLabelText(/Two-Factor Code/)).toBeInTheDocument();
  });

  it('does not show a code field in the password section without 2FA', async () => {
    enableFeature();
    renderPage();

    await screen.findByRole('heading', { name: 'Change Password' });
    expect(screen.queryByLabelText(/Two-Factor Code/)).not.toBeInTheDocument();
  });
});
