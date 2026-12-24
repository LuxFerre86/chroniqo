import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../api/http';
import type { UserProfile } from '../../api/types';
import { ToastProvider } from '../../components/Toast';
import { setActiveLanguage } from '../../i18n';
import { ProfileSection } from './ProfileSection';

const refreshUser = vi.fn();
let currentUser: UserProfile;

vi.mock('../../auth/AuthContext', () => ({
  useAuth: () => ({ user: currentUser, refreshUser, clearSession: vi.fn() }),
}));

vi.mock('../../api/endpoints', () => ({
  api: {
    getCountries: vi.fn(),
    getSubdivisions: vi.fn(),
    updateProfile: vi.fn(),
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

function renderSection() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <ProfileSection />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  currentUser = { ...profile };
  refreshUser.mockResolvedValue(profile);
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
});

describe('ProfileSection', () => {
  it('loads the saved profile values', async () => {
    renderSection();

    expect(screen.getByLabelText(/^First Name/)).toHaveValue('Ada');
    expect(screen.getByLabelText(/^Last Name/)).toHaveValue('Lovelace');
    expect(screen.getByLabelText(/^Email/)).toHaveValue('ada@example.com');
    expect(screen.getByLabelText(/^Email/)).toHaveAttribute('readonly');
    expect(screen.getByLabelText(/^Weekly Target Hours/)).toHaveValue(38);
    expect(screen.getByRole('checkbox', { name: 'Monday' })).toBeChecked();
    expect(screen.getByRole('checkbox', { name: 'Friday' })).toBeChecked();
    expect(screen.getByRole('checkbox', { name: 'Saturday' })).not.toBeChecked();
    expect(screen.getByRole('checkbox', { name: 'Sunday' })).not.toBeChecked();

    await waitFor(() => expect(screen.getByLabelText('Country')).toHaveValue('DE'));
    await waitFor(() => expect(screen.getByLabelText('State / Region')).toHaveValue('HH'));
  });

  it('hides the region select when the country has no subdivisions or none is selected', async () => {
    renderSection();
    await screen.findByLabelText('State / Region');

    await userEvent.selectOptions(screen.getByLabelText('Country'), 'MC');
    await waitFor(() => expect(screen.queryByLabelText('State / Region')).not.toBeInTheDocument());

    await userEvent.selectOptions(screen.getByLabelText('Country'), '');
    expect(screen.queryByLabelText('State / Region')).not.toBeInTheDocument();
  });

  it('resets the region when the country changes', async () => {
    mocked.getSubdivisions.mockImplementation(async (code: string) => [
      { code: `${code}-1`, name: `Region ${code}` },
    ]);
    renderSection();
    await waitFor(() => expect(screen.getByLabelText('State / Region')).toHaveValue(''));

    await userEvent.selectOptions(screen.getByLabelText('Country'), 'AT');

    await screen.findByRole('option', { name: 'Region AT' });
    expect(screen.getByLabelText('State / Region')).toHaveValue('');
  });

  it('sends the expected payload, refreshes the user and shows a success toast', async () => {
    renderSection();
    await waitFor(() => expect(screen.getByLabelText('State / Region')).toHaveValue('HH'));

    const firstName = screen.getByLabelText(/^First Name/);
    await userEvent.clear(firstName);
    await userEvent.type(firstName, '  Augusta ');
    const hours = screen.getByLabelText(/^Weekly Target Hours/);
    await userEvent.clear(hours);
    await userEvent.type(hours, '30');
    await userEvent.click(screen.getByRole('checkbox', { name: 'Friday' }));
    await userEvent.click(screen.getByRole('checkbox', { name: 'Sunday' }));
    await userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    await waitFor(() => expect(mocked.updateProfile).toHaveBeenCalledTimes(1));
    expect(mocked.updateProfile).toHaveBeenCalledWith({
      firstName: 'Augusta',
      lastName: 'Lovelace',
      weeklyTargetHours: 30,
      workingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'SUNDAY'],
      countryCode: 'DE',
      subdivisionCode: 'HH',
    });
    expect(await screen.findByText('Profile updated successfully!')).toBeInTheDocument();
    expect(refreshUser).toHaveBeenCalledTimes(1);
  });

  it('sends null for country and region when no country is selected', async () => {
    currentUser = { ...profile, countryCode: null, subdivisionCode: null };
    renderSection();

    await userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    await waitFor(() => expect(mocked.updateProfile).toHaveBeenCalled());
    expect(mocked.updateProfile).toHaveBeenCalledWith(
      expect.objectContaining({ countryCode: null, subdivisionCode: null }),
    );
  });

  it('requires first and last name', async () => {
    renderSection();

    await userEvent.clear(screen.getByLabelText(/^First Name/));
    await userEvent.clear(screen.getByLabelText(/^Last Name/));
    await userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    expect(await screen.findByText('First name is required')).toBeInTheDocument();
    expect(screen.getByText('Last name is required')).toBeInTheDocument();
    expect(mocked.updateProfile).not.toHaveBeenCalled();
  });

  it('requires at least one working day', async () => {
    currentUser = { ...profile, workingDays: ['MONDAY'] };
    renderSection();

    await userEvent.click(screen.getByRole('checkbox', { name: 'Monday' }));
    await userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    expect(await screen.findByText('Please select at least one working day.')).toBeInTheDocument();
    expect(mocked.updateProfile).not.toHaveBeenCalled();
  });

  it('validates the weekly target hours range', async () => {
    renderSection();

    const hours = screen.getByLabelText(/^Weekly Target Hours/);
    await userEvent.clear(hours);
    await userEvent.type(hours, '81');
    await userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    expect(
      await screen.findByText(/^Weekly target hours must be between 0 and 80/),
    ).toBeInTheDocument();
    expect(mocked.updateProfile).not.toHaveBeenCalled();
  });

  it('accepts a decimal weekly target like 37.5', async () => {
    renderSection();

    const hours = screen.getByLabelText(/^Weekly Target Hours/);
    await userEvent.clear(hours);
    await userEvent.type(hours, '37.5');
    await userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    await waitFor(() =>
      expect(mocked.updateProfile).toHaveBeenCalledWith(
        expect.objectContaining({ weeklyTargetHours: 37.5 }),
      ),
    );
  });

  it('rejects more than one decimal place', async () => {
    renderSection();

    const hours = screen.getByLabelText(/^Weekly Target Hours/);
    await userEvent.clear(hours);
    await userEvent.type(hours, '37.55');
    await userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    expect(
      await screen.findByText(/^Weekly target hours must be between 0 and 80/),
    ).toBeInTheDocument();
    expect(mocked.updateProfile).not.toHaveBeenCalled();
  });

  it('shows server errors as toast', async () => {
    mocked.updateProfile.mockRejectedValue(new ApiError(400, 'Invalid subdivision'));
    renderSection();

    await userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    expect(await screen.findByText('Invalid subdivision')).toBeInTheDocument();
    expect(refreshUser).not.toHaveBeenCalled();
  });

  it('orders the working day chips by the regional week start', () => {
    currentUser = { ...profile, firstDayOfWeek: 'SUNDAY' };
    renderSection();

    const group = screen.getByRole('group', { name: 'Working Days' });
    const names = within(group)
      .getAllByRole('checkbox')
      .map((c) => c.getAttribute('aria-label'));
    expect(names).toEqual([
      'Sunday',
      'Monday',
      'Tuesday',
      'Wednesday',
      'Thursday',
      'Friday',
      'Saturday',
    ]);
  });

  it('saves the chosen language and refreshes the user', async () => {
    renderSection();
    const select = await screen.findByLabelText('Language');
    expect(select).toHaveValue('en');
    expect(within(select).getByRole('option', { name: 'Deutsch' })).toBeInTheDocument();

    await userEvent.selectOptions(select, 'de');

    await waitFor(() =>
      expect(mocked.updateProfile).toHaveBeenCalledWith(
        expect.objectContaining({ language: 'de' }),
      ),
    );
    expect(refreshUser).toHaveBeenCalled();
  });

  it('shows an error toast when saving the language fails', async () => {
    mocked.updateProfile.mockRejectedValue(new ApiError(500, 'Boom'));
    renderSection();
    await userEvent.selectOptions(await screen.findByLabelText('Language'), 'de');

    expect(await screen.findByText('Boom')).toBeInTheDocument();
    expect(refreshUser).not.toHaveBeenCalled();
  });

  it('renders German texts when the active language is German', async () => {
    setActiveLanguage('de');
    renderSection();

    expect(await screen.findByLabelText('Sprache')).toHaveValue('de');
    const group = screen.getByRole('group', { name: 'Arbeitstage' });
    expect(
      within(group)
        .getAllByRole('checkbox')
        .map((c) => c.getAttribute('aria-label'))[0],
    ).toBe('Montag');
    expect(screen.getByRole('heading', { name: 'Profilinformationen' })).toBeInTheDocument();
  });
});
