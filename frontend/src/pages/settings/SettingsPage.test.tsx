import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { UserProfile } from '../../api/types';
import { ToastProvider } from '../../components/Toast';
import { setActiveLanguage } from '../../i18n';
import { SettingsPage } from './SettingsPage';

let currentUser: UserProfile;

vi.mock('../../auth/AuthContext', () => ({
  useAuth: () => ({ user: currentUser, refreshUser: vi.fn(), clearSession: vi.fn() }),
}));

vi.mock('../../api/endpoints', () => ({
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

beforeEach(() => {
  vi.clearAllMocks();
  currentUser = { ...profile };
  mocked.getConfig.mockResolvedValue({
    appName: 'chroniqo',
    version: '2026.10.0',
    registrationEnabled: true,
    passwordPolicy: { minLength: 12, maxLength: 128, specialChars: '!@#$%^&*()_+-=[]{}|;:,.<>?' },
  });
  mocked.getCountries.mockResolvedValue([
    { code: 'DE', name: 'Germany' },
    { code: 'AT', name: 'Austria' },
    { code: 'MC', name: 'Monaco' },
  ]);
  mocked.getSubdivisions.mockImplementation(async (code: string) =>
    code === 'DE'
      ? [
          { code: 'BY', name: 'Bavaria' },
          { code: 'HH', name: 'Hamburg' },
        ]
      : [],
  );
  mocked.updateProfile.mockResolvedValue(profile);
  mocked.changePassword.mockResolvedValue(undefined);
  mocked.deleteAccount.mockResolvedValue(undefined);
  mocked.getVacationAccount.mockImplementation(async (year: number) => ({
    year,
    entitlement: 30,
    taken: 0,
    planned: 0,
    remaining: 30,
  }));
  mocked.setVacationEntitlement.mockResolvedValue(undefined);
  mocked.getCustomHolidays.mockResolvedValue([]);
  mocked.createCustomHoliday.mockResolvedValue({
    id: 'h3',
    name: 'x',
    startDate: '2026-06-01',
    endDate: '2026-06-01',
    recurring: false,
  });
  mocked.deleteCustomHoliday.mockResolvedValue(undefined);
});

describe('SettingsPage', () => {
  it('sets the document title and renders the sections', async () => {
    renderPage();

    expect(document.title).toBe('Settings | chroniqo');
    expect(screen.getByRole('heading', { name: 'Settings', level: 1 })).toBeInTheDocument();
    for (const name of [
      'Profile Information',
      'Change Password',
      'Account Information',
      'Danger Zone',
    ]) {
      expect(screen.getByRole('heading', { name })).toBeInTheDocument();
    }
    await screen.findByRole('option', { name: 'Hamburg' });
  });

  it('sets the German document title', async () => {
    setActiveLanguage('de');
    renderPage();

    await screen.findByRole('heading', { name: 'Einstellungen' });
    expect(document.title).toBe('Einstellungen | chroniqo');
  });
});
