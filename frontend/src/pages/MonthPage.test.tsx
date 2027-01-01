import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../api/endpoints';
import type { DayOfWeekName, DaySummary } from '../api/types';
import { ToastProvider } from '../components/Toast';
import { TimeEntryDialogProvider } from '../components/time-entry/TimeEntryDialogProvider';
import { setActiveLanguage } from '../i18n';
import { MonthPage } from './MonthPage';

const auth = vi.hoisted(() => ({ firstDayOfWeek: 'MONDAY' as DayOfWeekName }));

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({ user: { firstDayOfWeek: auth.firstDayOfWeek } }),
}));

vi.mock('../api/endpoints', () => ({
  api: {
    getSummary: vi.fn(),
    getTimeEntries: vi.fn(),
    getAbsences: vi.fn(),
    createTimeEntry: vi.fn(),
    updateTimeEntry: vi.fn(),
    deleteTimeEntry: vi.fn(),
    saveAbsence: vi.fn(),
    deleteAbsences: vi.fn(),
  },
}));

const day = (date: string, overrides: Partial<DaySummary> = {}): DaySummary => ({
  date,
  workday: true,
  workedMinutes: 0,
  targetMinutes: 468,
  balanceMinutes: -468,
  absenceType: null,
  absenceLabel: null,
  ...overrides,
});

const SUMMARIES: DaySummary[] = [
  day('2026-10-30', { workedMinutes: 500, balanceMinutes: 32 }),
  day('2026-11-02', { workedMinutes: 410, balanceMinutes: -58 }),
  day('2026-11-03', { workedMinutes: 468, balanceMinutes: 0 }),
  day('2026-11-07', { workday: false, targetMinutes: 0, balanceMinutes: 0 }),
  day('2026-11-11', {
    workday: false,
    targetMinutes: 0,
    balanceMinutes: 0,
    absenceType: 'HOLIDAY',
    absenceLabel: 'St. Martin',
  }),
  day('2026-11-16'),
];

function renderPage(path = '/') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <ToastProvider>
          <TimeEntryDialogProvider>
            <MonthPage />
          </TimeEntryDialogProvider>
        </ToastProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('MonthPage', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 10, 14, 12, 0, 0));
    vi.mocked(api.getSummary).mockResolvedValue(SUMMARIES);
    vi.mocked(api.getTimeEntries).mockResolvedValue([]);
    vi.mocked(api.getAbsences).mockResolvedValue([]);
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.clearAllMocks();
    auth.firstDayOfWeek = 'MONDAY';
    setActiveLanguage('en');
  });

  it('renders weekdays, hints and legend in German', async () => {
    setActiveLanguage('de');
    renderPage();

    const cell = await screen.findByRole('button', { name: /^02\.11\.2026/ });
    expect(cell).toHaveAccessibleName('02.11.2026, 6:50 h gearbeitet, Saldo -0:58 h');
    expect(headerLabels()).toEqual(['Mo', 'Di', 'Mi', 'Do', 'Fr', 'Sa', 'So']);
    expect(screen.getAllByText('bis heute', { selector: '.month-stat__sub' })).toHaveLength(2);
    expect(screen.getByRole('list', { name: 'Legende' })).toHaveTextContent('Feiertag');
    expect(screen.getByRole('button', { name: 'Nächster Monat' })).toBeInTheDocument();
    expect(document.title).toBe('Monat | chroniqo');
  });

  const headerLabels = () =>
    Array.from(document.querySelectorAll('.cal__head')).map((el) => el.textContent);

  it('opens the month given in the month query parameter', async () => {
    renderPage('/month?month=2026-10');

    expect(await screen.findByRole('button', { name: /^30\/10\/2026/ })).toBeInTheDocument();
    expect(api.getSummary).toHaveBeenCalledWith('2026-01-01', '2026-12-31');
  });

  it('starts the calendar on Monday by default', async () => {
    renderPage();

    await screen.findByRole('button', { name: /^02\/11\/2026/ });
    expect(headerLabels()).toEqual(['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']);
    // 1 Nov 2026 is a Sunday: six empty cells precede it
    expect(document.querySelectorAll('.cal__pad')).toHaveLength(6);
  });

  it("starts the calendar on the user's first day of the week", async () => {
    auth.firstDayOfWeek = 'SUNDAY';
    renderPage();

    await screen.findByRole('button', { name: /^02\/11\/2026/ });
    expect(headerLabels()).toEqual(['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat']);
    expect(document.querySelectorAll('.cal__pad')).toHaveLength(0);
    const weekend = Array.from(document.querySelectorAll('.cal__head--weekend')).map(
      (el) => el.textContent,
    );
    expect(weekend).toEqual(['Sun', 'Sat']);
  });

  it('shows month target, worked and balance plus the year balance up to today', async () => {
    renderPage();

    const stats = await screen.findByLabelText('Statistics');
    expect(api.getSummary).toHaveBeenCalledTimes(1);
    expect(api.getSummary).toHaveBeenCalledWith('2026-01-01', '2026-12-31');

    // target and worked: Nov 2 + Nov 3 only (the 16th is in the future); year balance additionally includes Oct 30
    expect(within(stats).getAllByText('up to today')).toHaveLength(2);
    expect(within(stats).getByText('15:36 h')).toBeInTheDocument();
    expect(within(stats).getByText('14:38 h')).toBeInTheDocument();
    expect(within(stats).getByText('-0:58 h')).toHaveClass('is-negative');
    expect(within(stats).getByText(/^Year 2026/)).toBeInTheDocument();
    expect(within(stats).getByText('-0:26 h')).toHaveClass('is-negative');
  });

  it('shows a neutral target instead of worked time and balance on future workdays', async () => {
    renderPage();

    const future = await screen.findByRole('button', { name: /^16\/11\/2026/ });
    expect(future).toHaveAccessibleName('16/11/2026, target 7:48 h');
    expect(within(future).getByText('Target 7:48 h')).toHaveClass('day__target');
    expect(future.querySelector('.day__balance')).toBeNull();
    expect(future.querySelector('.day__worked')).toBeNull();
  });

  it('keeps worked time and balance for today and past days', async () => {
    renderPage();

    const past = await screen.findByRole('button', { name: /^03\/11\/2026/ });
    expect(past.querySelector('.day__balance')).not.toBeNull();
    expect(within(past).queryByText(/^Target/)).not.toBeInTheDocument();
  });

  it('renders the calendar cells with badges and balance chips', async () => {
    renderPage();

    const cell = await screen.findByRole('button', { name: /^02\/11\/2026/ });
    expect(within(cell).getByText('6:50 h')).toBeInTheDocument();
    expect(within(cell).getByText('-0:58 h')).toHaveClass('balance-negative');

    const holiday = screen.getByRole('button', { name: /^11\/11\/2026/ });
    expect(within(holiday).getByText('St. Martin')).toHaveClass('badge--holiday');
    expect(within(holiday).queryByText(/h$/)).not.toBeInTheDocument();

    const today = screen.getByRole('button', { name: /^14\/11\/2026/ });
    expect(today).toHaveClass('day--today');
    expect(screen.getAllByRole('button', { name: /^\d\d\/11\/2026/ })).toHaveLength(30);
  });

  it('colors worked days by intensity and hides empty 0:00 figures', async () => {
    vi.mocked(api.getSummary).mockResolvedValue([...SUMMARIES, day('2026-11-04')]);
    renderPage();

    const worked = await screen.findByRole('button', { name: /^02\/11\/2026/ });
    expect(worked.style.getPropertyValue('--heat')).toBe('0.88');

    const empty = screen.getByRole('button', { name: /^04\/11\/2026/ });
    expect(empty.style.getPropertyValue('--heat')).toBe('');
    expect(within(empty).queryByText('0:00 h')).not.toBeInTheDocument();
    expect(within(empty).getByText('-7:48 h')).toHaveClass('balance-negative');
  });

  it('marks days off and weekends with their own surface classes', async () => {
    renderPage();

    const saturday = await screen.findByRole('button', { name: /^07\/11\/2026/ });
    expect(saturday).toHaveClass('day--off', 'day--weekend');
    const holiday = screen.getByRole('button', { name: /^11\/11\/2026/ });
    expect(holiday).toHaveClass('day--off');
    expect(holiday).not.toHaveClass('day--weekend');
  });

  it('renders week headers with date range and weekly sums that are not buttons', async () => {
    renderPage();

    await screen.findByLabelText('Statistics');
    const heads = document.querySelectorAll('.week-head');
    expect(heads).toHaveLength(6);
    expect(heads[1].textContent).toMatch(/^02\/11\/2026 . 08\/11\/2026/);
    expect(screen.getByLabelText('Legend')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /â€“/ })).toBeNull();
  });

  it('marks empty future and off days as compact', async () => {
    renderPage();

    const future = await screen.findByRole('button', { name: /^16\/11\/2026/ });
    expect(future).toHaveClass('day--empty');
    expect(screen.getByRole('button', { name: /^07\/11\/2026/ })).toHaveClass('day--empty');
    expect(screen.getByRole('button', { name: /^02\/11\/2026/ })).not.toHaveClass('day--empty');
  });

  it('lists only the absence types present in the month in the legend', async () => {
    renderPage();

    const legend = await screen.findByRole('list', { name: 'Legend' });
    expect(within(legend).getByText('Public holiday')).toBeInTheDocument();
    expect(within(legend).queryByText('Vacation')).not.toBeInTheDocument();
  });

  it('navigates between months without refetching the year and offers a Today shortcut', async () => {
    const user = userEvent.setup();
    renderPage();
    await screen.findByLabelText('Statistics');

    expect(screen.queryByRole('button', { name: 'Today' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Next month' }));
    expect(screen.getByRole('button', { name: 'December 2026' })).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /^\d\d\/12\/2026/ })).toHaveLength(31);
    expect(api.getSummary).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole('button', { name: 'Today' }));
    expect(screen.getByRole('button', { name: 'November 2026' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Today' })).not.toBeInTheDocument();
  });

  it('selects a month in the picker', async () => {
    const user = userEvent.setup();
    renderPage();
    await screen.findByLabelText('Statistics');

    await user.click(screen.getByRole('button', { name: 'November 2026' }));
    const dialog = await screen.findByRole('dialog', { name: 'Select Month' });
    await user.selectOptions(within(dialog).getByLabelText('Year'), '2027');
    await user.click(within(dialog).getByRole('button', { name: 'Mar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(screen.getByRole('button', { name: 'March 2027' })).toBeInTheDocument();
    await waitFor(() => expect(api.getSummary).toHaveBeenCalledWith('2027-01-01', '2027-12-31'));
  });

  it('opens the dialog for the clicked day (mouse and keyboard)', async () => {
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole('button', { name: /^02\/11\/2026/ }));
    const dialog = await screen.findByRole('dialog');
    expect(dialog).toHaveTextContent('02/11/2026');
    await waitFor(() =>
      expect(api.getTimeEntries).toHaveBeenCalledWith('2026-11-02', '2026-11-02'),
    );
    await user.click(within(dialog).getByRole('button', { name: 'Close' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    screen.getByRole('button', { name: /^03\/11\/2026/ }).focus();
    await user.keyboard('{Enter}');
    expect(await screen.findByRole('dialog')).toHaveTextContent('03/11/2026');
  });

  it('opens the vacation dialog prefilled with the selected range', async () => {
    // jsdom has no elementFromPoint: map clientX to the day cards (10 px per day of the month).
    const original = document.elementFromPoint;
    document.elementFromPoint = (x: number) => {
      const dayOfMonth = Math.round(x / 10);
      if (dayOfMonth < 1) return null;
      return document.querySelector(`[data-date='2026-11-${String(dayOfMonth).padStart(2, '0')}']`);
    };
    try {
      renderPage();

      const start = await screen.findByRole('button', { name: /^02\/11\/2026/ });
      fireEvent.pointerDown(start, {
        pointerId: 1,
        pointerType: 'mouse',
        button: 0,
        clientX: 20,
        clientY: 0,
      });
      fireEvent.pointerMove(window, {
        pointerId: 1,
        pointerType: 'mouse',
        clientX: 40,
        clientY: 0,
      });
      fireEvent.pointerUp(window, { pointerId: 1, clientX: 40, clientY: 0 });

      const dialog = await screen.findByRole('dialog');
      expect(within(dialog).getByLabelText('Type')).toHaveValue('VACATION');
      expect(within(dialog).getByLabelText(/^Start date/)).toHaveValue('2026-11-02');
      expect(within(dialog).getByLabelText(/^End date/)).toHaveValue('2026-11-04');
      await waitFor(() => expect(api.getAbsences).toHaveBeenCalledWith('2026-11-02', '2026-11-04'));
    } finally {
      document.elementFromPoint = original;
    }
  });
});
