import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../api/http';
import type { UserProfile } from '../../api/types';
import { ToastProvider } from '../../components/Toast';
import { PasswordSection } from './PasswordSection';

let currentUser: UserProfile;

vi.mock('../../auth/AuthContext', () => ({
  useAuth: () => ({ user: currentUser, refreshUser: vi.fn(), clearSession: vi.fn() }),
}));

vi.mock('../../api/endpoints', () => ({
  api: {
    getConfig: vi.fn(),
    changePassword: vi.fn(),
  },
}));

import { api } from '../../api/endpoints';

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

const VALID_PASSWORD = 'NewPassword1234!';

function renderSection() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <PasswordSection />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

function section(heading: string): HTMLElement {
  return screen.getByRole('heading', { name: heading }).closest('section') as HTMLElement;
}

beforeEach(() => {
  vi.clearAllMocks();
  currentUser = { ...profile };
  mocked.getConfig.mockResolvedValue({
    appName: 'chroniqo',
    version: '2026.10.0',
    registrationEnabled: true,
    passwordPolicy: { minLength: 12, maxLength: 128, specialChars: '!@#$%^&*()_+-=[]{}|;:,.<>?' },
  });
  mocked.changePassword.mockResolvedValue(undefined);
});

describe('PasswordSection', () => {
  async function fillPasswords(current: string, next: string, confirm: string) {
    const form = section('Change Password');
    await userEvent.type(within(form).getByLabelText(/^Current Password/), current);
    await userEvent.type(within(form).getByLabelText(/^New Password/), next);
    await userEvent.type(within(form).getByLabelText(/^Confirm New Password/), confirm);
    await userEvent.click(within(form).getByRole('button', { name: 'Change Password' }));
  }

  it('shows the policy hint from the app config', async () => {
    renderSection();

    expect(
      within(section('Change Password')).getByText(/At least 12 characters/),
    ).toBeInTheDocument();
  });

  it('validates required fields', async () => {
    renderSection();

    await userEvent.click(
      within(section('Change Password')).getByRole('button', { name: 'Change Password' }),
    );

    expect(await screen.findByText('Current password is required')).toBeInTheDocument();
    expect(screen.getByText('Password is required')).toBeInTheDocument();
    expect(screen.getByText('Please confirm your new password')).toBeInTheDocument();
    expect(mocked.changePassword).not.toHaveBeenCalled();
  });

  it('rejects a new password that violates the policy', async () => {
    renderSection();

    await fillPasswords('OldPassword1!', 'short', 'short');

    expect(await screen.findByText('Password must be at least 12 characters')).toBeInTheDocument();
    expect(mocked.changePassword).not.toHaveBeenCalled();
  });

  it('rejects mismatching confirmation', async () => {
    renderSection();

    await fillPasswords('OldPassword1!', VALID_PASSWORD, 'Different1234!');

    expect(await screen.findByText('Passwords do not match')).toBeInTheDocument();
    expect(mocked.changePassword).not.toHaveBeenCalled();
  });

  it('changes the password and clears the fields', async () => {
    renderSection();

    await fillPasswords('OldPassword1!', VALID_PASSWORD, VALID_PASSWORD);

    expect(await screen.findByText('Password changed successfully!')).toBeInTheDocument();
    expect(mocked.changePassword).toHaveBeenCalledWith('OldPassword1!', VALID_PASSWORD, undefined);
    const form = section('Change Password');
    expect(within(form).getByLabelText(/^Current Password/)).toHaveValue('');
    expect(within(form).getByLabelText(/^New Password/)).toHaveValue('');
    expect(within(form).getByLabelText(/^Confirm New Password/)).toHaveValue('');
  });

  it('shows a wrong current password as field error', async () => {
    mocked.changePassword.mockRejectedValue(new ApiError(400, 'Current password is incorrect'));
    renderSection();

    await fillPasswords('WrongPassword1!', VALID_PASSWORD, VALID_PASSWORD);

    const form = section('Change Password');
    expect(await within(form).findByText('Current password is incorrect')).toBeInTheDocument();
    expect(within(form).getByLabelText(/^New Password/)).toHaveValue(VALID_PASSWORD);
  });

  it('shows other server errors as toast', async () => {
    mocked.changePassword.mockRejectedValue(new ApiError(500, 'Boom'));
    renderSection();

    await fillPasswords('OldPassword1!', VALID_PASSWORD, VALID_PASSWORD);

    expect(await screen.findByText('Boom')).toBeInTheDocument();
  });

  it('shows a code field while 2FA is active', async () => {
    currentUser = enabledProfile;
    renderSection();

    expect(await screen.findByLabelText(/Two-Factor Code/)).toBeInTheDocument();
  });

  it('does not show a code field without 2FA', async () => {
    renderSection();

    await screen.findByRole('heading', { name: 'Change Password' });
    expect(screen.queryByLabelText(/Two-Factor Code/)).not.toBeInTheDocument();
  });
});
