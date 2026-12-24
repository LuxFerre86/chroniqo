import { render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { UserProfile } from '../../api/types';
import { AccountSection } from './AccountSection';

let currentUser: UserProfile;

vi.mock('../../auth/AuthContext', () => ({
  useAuth: () => ({ user: currentUser, refreshUser: vi.fn(), clearSession: vi.fn() }),
}));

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

function section(heading: string): HTMLElement {
  return screen.getByRole('heading', { name: heading }).closest('section') as HTMLElement;
}

beforeEach(() => {
  vi.clearAllMocks();
  currentUser = { ...profile };
});

describe('AccountSection', () => {
  it('shows the date parts but not the email and version shown in the sidebar', () => {
    render(<AccountSection />);

    const account = section('Account Information');
    expect(within(account).getByText('04/03/2025, 10:15')).toBeInTheDocument();
    expect(within(account).getByText('Never')).toBeInTheDocument();
    expect(within(account).queryByText('ada@example.com')).toBeNull();
    expect(within(account).queryByText('2026.10.0')).toBeNull();
  });

  it('falls back to Unknown when the creation date is missing', () => {
    currentUser = { ...profile, createdAt: null, lastLoginAt: '2026-11-14T08:00:00' };
    render(<AccountSection />);

    const account = section('Account Information');
    expect(within(account).getByText('Unknown')).toBeInTheDocument();
    expect(within(account).getByText('14/11/2026, 08:00')).toBeInTheDocument();
  });
});
