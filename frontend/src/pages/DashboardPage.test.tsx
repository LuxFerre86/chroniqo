import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../api/endpoints';
import type { Dashboard, DayOfWeekName, DaySummary } from '../api/types';
import { ToastProvider } from '../components/Toast';
import { TimeEntryDialogProvider } from '../components/time-entry/TimeEntryDialogProvider';
import { setActiveLanguage } from '../i18n';
import { DashboardPage } from './DashboardPage';

const auth = vi.hoisted(() => ({
  workingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'] as DayOfWeekName[],
}));

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({ user: { workingDays: auth.workingDays } }),
}));

vi.mock('../api/endpoints', () => ({
  api: {
    getDashboard: vi.fn(),
    getTimeEntries: vi.fn(),
    getAbsences: vi.fn(),
    createTimeEntry: vi.fn(),
    updateTimeEntry: vi.fn(),
    deleteTimeEntry: vi.fn(),
    saveAbsence: vi.fn(),
    deleteAbsences: vi.fn(),
    getVacationAccount: vi.fn(),
    getBridgeDays: vi.fn(),
  },
}));

const day = (date: string, workedMinutes: number): DaySummary => ({
  date,
  workday: true,
  workedMinutes,
  targetMinutes: 468,
  balanceMinutes: workedMinutes - 468,
  absenceType: null,
  absenceLabel: null,
});

function dashboard(overrides: Partial<Dashboard> = {}): Dashboard {
  return {
    today: { ...day('2026-11-14', 468), balanceMinutes: 0 },
    week: [
      day('2026-11-09', 490),
      day('2026-11-10', 500),
      day('2026-11-11', 430),
      day('2026-11-12', 410),
      day('2026-11-13', 535),
      day('2026-11-14', 0),
      day('2026-11-15', 0),
    ],
    lastOpenWorkday: null,
    currentBalanceMinutes: 1041,
    weeklyProgress: { workedMinutes: 2365, targetMinutes: 2340, percentage: 101, hasTarget: true },
    ...overrides,
  };
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ToastProvider>
          <TimeEntryDialogProvider>
            <Routes>
              <Route path='/' element={<DashboardPage />} />
              <Route path='/month' element={<div>Month route</div>} />
            </Routes>
          </TimeEntryDialogProvider>
        </ToastProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('DashboardPage', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 10, 14, 12, 0, 0));
    vi.mocked(api.getTimeEntries).mockResolvedValue([]);
    vi.mocked(api.getAbsences).mockResolvedValue([]);
    vi.mocked(api.getVacationAccount).mockResolvedValue({
      year: 2026,
      entitlement: 30,
      taken: 10,
      planned: 5,
      remaining: 15,
    });
    vi.mocked(api.getBridgeDays).mockResolvedValue([]);
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.clearAllMocks();
    setActiveLanguage('en');
  });

  it('renders the dashboard in German', async () => {
    setActiveLanguage('de');
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    renderPage();

    expect(await screen.findByTestId('today-worked')).toHaveTextContent('7:48');
    expect(screen.getByText('Samstag, 14.11.2026')).toBeInTheDocument();
    expect(screen.getByText('von 7:48 h Soll')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Aktuelle Woche' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Zeit erfassen' })).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Mo 8:10h' })).toBeInTheDocument();
    expect(await screen.findByTestId('vacation-remaining')).toHaveTextContent('15 Tage übrig');
    expect(screen.getByText('10 genommen · 5 geplant · 30 gesamt')).toBeInTheDocument();
    expect(document.title).toBe('Dashboard | chroniqo');
  });

  it('renders the numbers of the dashboard', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    renderPage();

    expect(await screen.findByTestId('today-worked')).toHaveTextContent('7:48');
    expect(screen.getByText('Saturday, 14/11/2026')).toBeInTheDocument();
    expect(screen.getByText('of 7:48 h target')).toBeInTheDocument();
    expect(screen.getByTestId('today-balance')).toHaveTextContent('+0:00');
    expect(screen.getByTestId('current-balance')).toHaveTextContent('+17 h 21 min');
    expect(screen.getByTestId('weekly-percentage')).toHaveTextContent('101%');
    expect(screen.getByText('39:25h / 39h')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Mon 8:10h' })).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Sat 0h' })).toBeInTheDocument();
  });

  it('shows the vacation account', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    renderPage();

    expect(await screen.findByTestId('vacation-remaining')).toHaveTextContent('15 days left');
    expect(screen.getByText('10 taken · 5 planned · 30 total')).toBeInTheDocument();
  });

  it('shows the daily target legend when time was logged', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    renderPage();

    expect(await screen.findByText('Daily target')).toBeInTheDocument();
    expect(screen.queryByText(/Nothing logged this week yet/)).not.toBeInTheDocument();
  });

  it('shows an empty state when nothing was logged this week', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(
      dashboard({ week: [day('2026-11-09', 0), day('2026-11-10', 0)] }),
    );
    renderPage();

    expect(await screen.findByText(/Nothing logged this week yet/)).toBeInTheDocument();
  });

  it('shows negative values and a missing target', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(
      dashboard({
        today: { ...day('2026-11-14', 0), balanceMinutes: -58 },
        currentBalanceMinutes: -138,
        weeklyProgress: { workedMinutes: 0, targetMinutes: 0, percentage: 0, hasTarget: false },
      }),
    );
    renderPage();

    expect(await screen.findByTestId('today-balance')).toHaveTextContent('-0:58');
    expect(screen.getByTestId('current-balance')).toHaveTextContent('\u22122 h 18 min');
    expect(screen.getByTestId('weekly-percentage')).toHaveTextContent('–');
    expect(screen.getByText('No target this week')).toBeInTheDocument();
  });

  it('shows an error with retry', async () => {
    vi.mocked(api.getDashboard)
      .mockRejectedValueOnce(new Error('boom'))
      .mockResolvedValue(dashboard());
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent('could not be loaded');
    await userEvent.setup().click(screen.getByRole('button', { name: 'Retry' }));
    expect(await screen.findByTestId('today-worked')).toBeInTheDocument();
  });

  it('shows a running booking and stops it with the current time', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    vi.mocked(api.getTimeEntries).mockResolvedValue([
      {
        id: 'e1',
        date: '2026-11-14',
        startTime: '09:00:00',
        endTime: null,
        breakMinutes: 30,
        notes: 'x',
      },
    ]);
    vi.mocked(api.updateTimeEntry).mockResolvedValue(undefined);
    const user = userEvent.setup();
    renderPage();

    expect(await screen.findByTestId('running-entry')).toHaveTextContent('Running since 09:00');
    await user.click(screen.getByRole('button', { name: 'Stop' }));

    await waitFor(() =>
      expect(api.updateTimeEntry).toHaveBeenCalledWith('e1', {
        date: '2026-11-14',
        startTime: '09:00',
        endTime: '12:00',
        breakMinutes: 30,
        notes: 'x',
      }),
    );
    expect(await screen.findByText('Booking stopped at 12:00')).toBeInTheDocument();
  });

  it('does not show a running booking when all bookings are closed', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    renderPage();

    await screen.findByTestId('today-worked');
    expect(screen.queryByTestId('running-entry')).not.toBeInTheDocument();
  });

  it('opens the time entry dialog for today and navigates to the month view', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole('button', { name: /Log Time/ }));
    expect(await screen.findByRole('dialog')).toHaveTextContent('14/11/2026');
    expect(screen.getByRole('button', { name: /Log Time/ })).toHaveAttribute(
      'aria-keyshortcuts',
      'n',
    );
    expect(screen.getByRole('button', { name: /Log Time/ })).toHaveAttribute(
      'title',
      'Keyboard shortcut: N',
    );
    await waitFor(() =>
      expect(api.getTimeEntries).toHaveBeenCalledWith('2026-11-14', '2026-11-14'),
    );
    await user.click(screen.getByRole('button', { name: 'Close' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    await user.click(screen.getByRole('button', { name: /View Month/ }));
    expect(await screen.findByText('Month route')).toBeInTheDocument();
  });

  it('shows the gap hint for the last open workday and opens the dialog for it', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(
      dashboard({ lastOpenWorkday: day('2026-11-12', 0) }),
    );
    const user = userEvent.setup();
    renderPage();

    expect(await screen.findByTestId('gap-hint')).toHaveTextContent(
      'Thursday, 12/11/2026 was a workday without a booking or absence.',
    );
    await user.click(screen.getByRole('button', { name: 'Catch up now' }));
    expect(await screen.findByRole('dialog')).toHaveTextContent('12/11/2026');
    await waitFor(() =>
      expect(api.getTimeEntries).toHaveBeenCalledWith('2026-11-12', '2026-11-12'),
    );
  });

  it('hides the gap hint when every past workday is booked', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    renderPage();

    await screen.findByTestId('today-worked');
    expect(screen.queryByTestId('gap-hint')).not.toBeInTheDocument();
  });

  it('opens a prefilled sick booking from the quick actions', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    const user = userEvent.setup();
    renderPage();

    const quick = await screen.findByTestId('quick-absences');
    await user.click(within(quick).getByRole('button', { name: 'Sick today' }));
    expect(await screen.findByRole('dialog')).toHaveTextContent('Sick leave');
    expect(screen.getByLabelText('Type')).toHaveValue('SICK');
    expect(screen.getByLabelText(/Start date/)).toHaveValue('2026-11-14');
    expect(screen.getByLabelText(/End date/)).toHaveValue('2026-11-14');
  });

  it('opens a prefilled vacation booking from the quick actions', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    const user = userEvent.setup();
    renderPage();

    const quick = await screen.findByTestId('quick-absences');
    await user.click(within(quick).getByRole('button', { name: 'Vacation today' }));
    expect(await screen.findByRole('dialog')).toHaveTextContent('Vacation');
    expect(screen.getByLabelText('Type')).toHaveValue('VACATION');
  });

  it('hides quick absence actions when today already has bookings', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    vi.mocked(api.getTimeEntries).mockResolvedValue([
      {
        id: 'e1',
        date: '2026-11-14',
        startTime: '09:00:00',
        endTime: '17:00:00',
        breakMinutes: 30,
        notes: null,
      },
    ]);
    renderPage();

    await screen.findByTestId('today-worked');
    expect(screen.queryByTestId('quick-absences')).not.toBeInTheDocument();
  });

  it('plans bridge days from the vacation card and adopts a suggestion', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    vi.mocked(api.getBridgeDays).mockResolvedValue([
      {
        startDate: '2026-12-24',
        endDate: '2026-12-24',
        vacationDays: 1,
        freeDays: 4,
        bookable: true,
        holidayNames: ['Christmas Eve'],
      },
    ]);
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole('button', { name: 'Plan bridge days' }));
    expect(await screen.findByRole('heading', { name: 'Plan bridge days' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: '2026' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Use' }));

    // The bridge dialog closes and the absence dialog opens with the prefilled range.
    await waitFor(() =>
      expect(screen.queryByRole('heading', { name: /Plan bridge days/ })).not.toBeInTheDocument(),
    );
    expect(await screen.findByLabelText('Type')).toHaveValue('VACATION');
    expect(screen.getByLabelText(/Start date/)).toHaveValue('2026-12-24');
    expect(screen.getByLabelText(/End date/)).toHaveValue('2026-12-24');
    await waitFor(() => expect(api.getBridgeDays).toHaveBeenCalledWith(2026));
  });

  it('shows the not-bookable warning in the bridge dialog', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(dashboard());
    vi.mocked(api.getBridgeDays).mockResolvedValue([
      {
        startDate: '2026-12-21',
        endDate: '2026-12-24',
        vacationDays: 4,
        freeDays: 10,
        bookable: false,
        holidayNames: ['Christmas Eve'],
      },
    ]);
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole('button', { name: 'Plan bridge days' }));
    expect(await screen.findByText('Not enough vacation days left')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Use' })).toBeDisabled();
  });

  it('hides quick absence actions on a day without a working target', async () => {
    vi.mocked(api.getDashboard).mockResolvedValue(
      dashboard({
        today: { ...day('2026-11-14', 0), workday: false, targetMinutes: 0, balanceMinutes: 0 },
      }),
    );
    renderPage();

    await screen.findByTestId('today-worked');
    expect(screen.queryByTestId('quick-absences')).not.toBeInTheDocument();
  });
});
