import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../api/http';
import type { UserProfile } from '../../api/types';
import { ToastProvider } from '../../components/Toast';
import { DangerSection } from './DangerSection';

const clearSession = vi.fn();
let currentUser: UserProfile;

vi.mock('../../auth/AuthContext', () => ({
  useAuth: () => ({ user: currentUser, refreshUser: vi.fn(), clearSession }),
}));

vi.mock('../../api/endpoints', () => ({
  api: {
    deleteAccount: vi.fn(),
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
  return render(
    <ToastProvider>
      <DangerSection />
    </ToastProvider>,
  );
}

function section(heading: string): HTMLElement {
  return screen.getByRole('heading', { name: heading }).closest('section') as HTMLElement;
}

beforeEach(() => {
  vi.clearAllMocks();
  currentUser = { ...profile };
  mocked.deleteAccount.mockResolvedValue(undefined);
});

describe('DangerSection', () => {
  const assign = vi.fn();

  beforeEach(() => {
    assign.mockReset();
    vi.stubGlobal('location', { ...window.location, assign });
  });

  async function openDialog() {
    await userEvent.click(
      within(section('Danger Zone')).getByRole('button', { name: 'Delete Account' }),
    );
    return screen.getByRole('dialog', { name: 'Delete Account' });
  }

  it('opens a dialog explaining the consequences', async () => {
    renderSection();

    const dialog = await openDialog();

    expect(within(dialog).getByText(/This action cannot be undone/)).toBeInTheDocument();
    expect(within(dialog).getByPlaceholderText('DELETE')).toBeInTheDocument();
    expect(within(dialog).getByText('Type DELETE in uppercase to confirm')).toBeInTheDocument();
  });

  it('closes on Cancel and discards the input', async () => {
    renderSection();
    let dialog = await openDialog();
    await userEvent.type(within(dialog).getByPlaceholderText('DELETE'), 'DEL');

    await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    dialog = await openDialog();
    expect(within(dialog).getByPlaceholderText('DELETE')).toHaveValue('');
  });

  it('requires the DELETE confirmation', async () => {
    renderSection();
    const dialog = await openDialog();

    await userEvent.type(within(dialog).getByPlaceholderText('DELETE'), 'delete');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Delete Account' }));

    expect(
      await screen.findByText('Please type DELETE to confirm account removal.'),
    ).toBeInTheDocument();
    expect(mocked.deleteAccount).not.toHaveBeenCalled();
  });

  it('requires the current password', async () => {
    renderSection();
    const dialog = await openDialog();

    await userEvent.type(within(dialog).getByPlaceholderText('DELETE'), 'DELETE');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Delete Account' }));

    expect(await screen.findByText('Please enter your current password.')).toBeInTheDocument();
    expect(mocked.deleteAccount).not.toHaveBeenCalled();
  });

  it('deletes the account, clears the session and reloads to the login page', async () => {
    renderSection();
    const dialog = await openDialog();

    await userEvent.type(within(dialog).getByPlaceholderText('DELETE'), 'DELETE');
    await userEvent.type(within(dialog).getByLabelText(/^Current Password/), 'OldPassword1!');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Delete Account' }));

    await waitFor(() => expect(assign).toHaveBeenCalledWith('/login?accountDeleted'));
    expect(mocked.deleteAccount).toHaveBeenCalledWith('OldPassword1!', undefined);
    expect(clearSession).toHaveBeenCalledTimes(1);
  });

  it('shows server errors and keeps the dialog open', async () => {
    mocked.deleteAccount.mockRejectedValue(new ApiError(400, 'Password is incorrect'));
    renderSection();
    const dialog = await openDialog();

    await userEvent.type(within(dialog).getByPlaceholderText('DELETE'), 'DELETE');
    await userEvent.type(within(dialog).getByLabelText(/^Current Password/), 'wrong');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Delete Account' }));

    expect(await screen.findByText('Password is incorrect')).toBeInTheDocument();
    expect(screen.getByRole('dialog')).toBeInTheDocument();
    expect(clearSession).not.toHaveBeenCalled();
    expect(assign).not.toHaveBeenCalled();
  });
});
