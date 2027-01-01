import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/endpoints';
import { ApiError } from '../../api/http';
import type { AbsenceType, DayOfWeekName, TimeEntry } from '../../api/types';
import { setActiveLanguage } from '../../i18n';
import { ToastProvider } from '../Toast';
import { TimeEntryDialog } from './TimeEntryDialog';

const auth = vi.hoisted(() => ({
  workingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'] as DayOfWeekName[],
}));

vi.mock('../../auth/AuthContext', () => ({
  useAuth: () => ({ user: { workingDays: auth.workingDays } }),
}));

vi.mock('../../api/endpoints', () => ({
  api: {
    getTimeEntries: vi.fn(),
    getAbsences: vi.fn(),
    createTimeEntry: vi.fn(),
    updateTimeEntry: vi.fn(),
    deleteTimeEntry: vi.fn(),
    saveAbsence: vi.fn(),
    deleteAbsences: vi.fn(),
    getDashboard: vi.fn(),
    getSummary: vi.fn(),
  },
}));

const DATE = '2026-11-14';

const entry = (overrides: Partial<TimeEntry> = {}): TimeEntry => ({
  id: 'e1',
  date: DATE,
  startTime: '09:00:00',
  endTime: '12:30:00',
  breakMinutes: 30,
  notes: 'Standup and planning',
  ...overrides,
});

function renderDialog(
  onClose = vi.fn(),
  date = DATE,
  initialAbsence?: AbsenceType,
  initialRange?: { start: string; end: string },
) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ToastProvider>
          <TimeEntryDialog
            date={date}
            onClose={onClose}
            initialAbsence={initialAbsence}
            initialRange={initialRange}
          />
        </ToastProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return { onClose, client };
}

describe('TimeEntryDialog', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    setActiveLanguage('en');
    auth.workingDays = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'];
    vi.mocked(api.getTimeEntries).mockResolvedValue([]);
    vi.mocked(api.getAbsences).mockResolvedValue([]);
    vi.mocked(api.createTimeEntry).mockResolvedValue(undefined);
    vi.mocked(api.updateTimeEntry).mockResolvedValue(undefined);
    vi.mocked(api.deleteTimeEntry).mockResolvedValue(undefined);
    vi.mocked(api.saveAbsence).mockResolvedValue(undefined);
    vi.mocked(api.deleteAbsences).mockResolvedValue(undefined);
  });

  it('rejects times that are not valid 24-hour values', async () => {
    const user = userEvent.setup();
    renderDialog();

    await screen.findByText('New booking');
    fireEvent.change(screen.getByLabelText(/Start time/), { target: { value: '25:99' } });
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('HH:MM (24-hour)');
    expect(api.createTimeEntry).not.toHaveBeenCalled();
  });

  it('renders nothing without a date', () => {
    render(<TimeEntryDialog date={null} onClose={() => undefined} />);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('shows the header and an empty state in German', async () => {
    setActiveLanguage('de');
    renderDialog();

    expect(await screen.findByText('Neue Buchung')).toBeInTheDocument();
    const dialog = screen.getByRole('dialog');
    expect(dialog).toHaveTextContent('14.11.2026');
    expect(dialog).toHaveTextContent('Arbeitszeit');
    expect(dialog).toHaveTextContent('Noch keine Buchungen für diesen Tag');
    expect(screen.getByRole('button', { name: 'Änderungen speichern' })).toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: 'Änderungen speichern' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Die Startzeit ist erforderlich');
  });

  it('shows the header and an empty state in working mode', async () => {
    renderDialog();

    expect(await screen.findByText('New booking')).toBeInTheDocument();
    const dialog = screen.getByRole('dialog');
    expect(dialog).toHaveTextContent('14/11/2026');
    expect(dialog).toHaveTextContent('Working time');
    expect(dialog).toHaveTextContent('No bookings yet for this day');
    expect(screen.getByText(/Add the first booking for this day/)).toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Bookings' })).toBeNull();
    expect(screen.queryByLabelText(/^Date/)).toBeNull();
    await userEvent.setup().click(screen.getByRole('button', { name: 'Change date' }));
    expect(screen.getByLabelText(/^Date/)).toBeInTheDocument();
    expect(screen.getByLabelText(/Break \(min\)/)).toHaveValue(30);
    expect(screen.queryByRole('button', { name: 'Delete booking' })).not.toBeInTheDocument();
  });

  it('saves a new booking with HH:mm times and an open end', async () => {
    const user = userEvent.setup();
    renderDialog();
    await screen.findByText('New booking');

    fireEvent.change(screen.getByLabelText(/Start time/), { target: { value: '09:00' } });
    await user.type(screen.getByLabelText(/Notes/), '  Focus work  ');
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    await waitFor(() =>
      expect(api.createTimeEntry).toHaveBeenCalledWith({
        date: DATE,
        startTime: '09:00',
        endTime: null,
        breakMinutes: 30,
        notes: 'Focus work',
      }),
    );
    expect(await screen.findByText('Time entry saved successfully')).toBeInTheDocument();
    expect(screen.getByText('New booking')).toBeInTheDocument();
    expect(screen.getByLabelText(/Start time/)).toHaveValue('');
  });

  it('requires a start time', async () => {
    const user = userEvent.setup();
    renderDialog();
    await screen.findByText('New booking');

    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Start time is mandatory');
    expect(api.createTimeEntry).not.toHaveBeenCalled();
  });

  it('lists bookings sorted by start time and updates the selected one', async () => {
    vi.mocked(api.getTimeEntries).mockResolvedValue([
      entry({ id: 'late', startTime: '13:00:00', endTime: null, breakMinutes: null, notes: null }),
      entry(),
    ]);
    const user = userEvent.setup();
    renderDialog();

    const items = await screen.findAllByRole('listitem');
    expect(items[0]).toHaveTextContent('09:00 - 12:30');
    expect(items[0]).toHaveTextContent('Break 30m · Standup and planning');
    expect(items[1]).toHaveTextContent('13:00 - OPEN');
    expect(items[1]).toHaveTextContent('No extra details');
    expect(screen.getByRole('dialog')).toHaveTextContent(
      '2 bookings · 3:00 h worked · 1 open booking',
    );

    await user.click(
      within(items[0]).getByRole('button', { name: /09:00 - 12:30/, pressed: false }),
    );
    expect(screen.getByText('Editing booking')).toBeInTheDocument();
    expect(screen.getByLabelText(/Start time/)).toHaveValue('09:00');
    expect(screen.getByLabelText(/End time/)).toHaveValue('12:30');

    fireEvent.change(screen.getByLabelText(/End time/), { target: { value: '13:00' } });
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    await waitFor(() =>
      expect(api.updateTimeEntry).toHaveBeenCalledWith('e1', {
        date: DATE,
        startTime: '09:00',
        endTime: '13:00',
        breakMinutes: 30,
        notes: 'Standup and planning',
      }),
    );
    expect(api.createTimeEntry).not.toHaveBeenCalled();
  });

  it('deletes a booking directly from the list', async () => {
    vi.mocked(api.getTimeEntries).mockResolvedValue([entry()]);
    const user = userEvent.setup();
    renderDialog();

    await user.click(await screen.findByRole('button', { name: /Delete booking 09:00 - 12:30/ }));

    await waitFor(() => expect(api.deleteTimeEntry).toHaveBeenCalledWith('e1'));
    expect(await screen.findByText('Time entry deleted')).toBeInTheDocument();
  });

  it('deletes the booking that is being edited via the footer', async () => {
    vi.mocked(api.getTimeEntries).mockResolvedValue([entry()]);
    const user = userEvent.setup();
    renderDialog();

    await user.click(await screen.findByRole('button', { name: 'Edit booking 09:00 - 12:30' }));
    await user.click(screen.getByRole('button', { name: 'Delete booking' }));

    await waitFor(() => expect(api.deleteTimeEntry).toHaveBeenCalledWith('e1'));
    expect(await screen.findByText('New booking')).toBeInTheDocument();
  });

  it('preselects the given absence type and date range via initialAbsence', async () => {
    renderDialog(vi.fn(), DATE, 'SICK');

    expect(await screen.findByLabelText('Type')).toHaveValue('SICK');
    expect(screen.getByLabelText(/Start date/)).toHaveValue(DATE);
    expect(screen.getByLabelText(/End date/)).toHaveValue(DATE);
    expect(screen.getByRole('dialog')).toHaveTextContent('Sick leave');
    // Nothing booked yet on that day, so there is nothing to remove.
    expect(screen.queryByRole('button', { name: 'Remove sick leave' })).not.toBeInTheDocument();
  });

  it('prefills an adopted vacation range via initialRange', async () => {
    renderDialog(vi.fn(), '2031-05-01', 'VACATION', { start: '2031-05-01', end: '2031-05-03' });

    expect(await screen.findByLabelText('Type')).toHaveValue('VACATION');
    expect(screen.getByLabelText(/Start date/)).toHaveValue('2031-05-01');
    expect(screen.getByLabelText(/End date/)).toHaveValue('2031-05-03');
    expect(screen.getByRole('dialog')).toHaveTextContent('Vacation');
    // The prefilled range can be booked right away.
    fireEvent.change(screen.getByLabelText(/End date/), { target: { value: '2031-05-04' } });
    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    await waitFor(() =>
      expect(api.saveAbsence).toHaveBeenCalledWith('2031-05-01', '2031-05-04', 'VACATION'),
    );
  });

  it('opens directly in absence mode and saves a date range', async () => {
    vi.mocked(api.getAbsences).mockResolvedValue([{ date: DATE, type: 'VACATION' }]);
    const user = userEvent.setup();
    const { onClose } = renderDialog();

    expect(await screen.findByRole('button', { name: 'Remove vacation' })).toBeInTheDocument();
    expect(screen.getByRole('dialog')).toHaveTextContent('Vacation');
    expect(screen.getByLabelText(/Start date/)).toHaveValue(DATE);
    expect(screen.getByLabelText(/End date/)).toHaveValue(DATE);

    fireEvent.change(screen.getByLabelText(/End date/), { target: { value: '2026-11-18' } });
    expect(screen.getByRole('dialog')).toHaveTextContent('14/11/2026 – 18/11/2026');
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    await waitFor(() =>
      expect(api.saveAbsence).toHaveBeenCalledWith(DATE, '2026-11-18', 'VACATION'),
    );
    expect(
      await screen.findByText('Vacation booked: 3 days (2 non-working days skipped)'),
    ).toBeInTheDocument();
    await waitFor(() => expect(onClose).toHaveBeenCalled());
  });

  it('counts configured working days when booking an absence range', async () => {
    auth.workingDays = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'];
    vi.mocked(api.getAbsences).mockResolvedValue([{ date: DATE, type: 'VACATION' }]);
    const user = userEvent.setup();
    const { onClose } = renderDialog();

    await screen.findByRole('button', { name: 'Remove vacation' });
    fireEvent.change(screen.getByLabelText(/End date/), { target: { value: '2026-11-18' } });
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    await waitFor(() =>
      expect(api.saveAbsence).toHaveBeenCalledWith(DATE, '2026-11-18', 'VACATION'),
    );
    expect(
      await screen.findByText('Vacation booked: 4 days (1 non-working day skipped)'),
    ).toBeInTheDocument();
    await waitFor(() => expect(onClose).toHaveBeenCalled());
  });

  it('moves the end date along with the start date and validates the range', async () => {
    const user = userEvent.setup();
    renderDialog();
    await screen.findByText('New booking');

    await user.click(screen.getByRole('button', { name: 'Absence' }));
    await user.selectOptions(screen.getByLabelText('Type'), 'SICK');
    fireEvent.change(screen.getByLabelText(/Start date/), { target: { value: '2026-11-10' } });
    expect(screen.getByLabelText(/End date/)).toHaveValue('2026-11-10');

    fireEvent.change(screen.getByLabelText(/End date/), { target: { value: '2026-11-09' } });
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'End date must be on or after start date',
    );
    expect(api.saveAbsence).not.toHaveBeenCalled();
  });

  it('removes an absence', async () => {
    vi.mocked(api.getAbsences).mockResolvedValue([{ date: DATE, type: 'SICK' }]);
    const user = userEvent.setup();
    const { onClose } = renderDialog();

    await user.click(await screen.findByRole('button', { name: 'Remove sick leave' }));
    expect(api.deleteAbsences).not.toHaveBeenCalled();
    await user.click(screen.getByRole('button', { name: 'Confirm: remove 1 day' }));

    await waitFor(() => expect(api.deleteAbsences).toHaveBeenCalledWith(DATE, DATE, 'SICK'));
    expect(await screen.findByText('Sick leave removed: 1 day')).toBeInTheDocument();
    await waitFor(() => expect(onClose).toHaveBeenCalled());
  });

  it('books a business trip via the type select', async () => {
    const user = userEvent.setup();
    renderDialog();
    await screen.findByText('New booking');

    await user.click(screen.getByRole('button', { name: 'Absence' }));
    await user.selectOptions(screen.getByLabelText('Type'), 'BUSINESS_TRIP');
    expect(screen.getByText(/daily target counts as worked/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    await waitFor(() => expect(api.saveAbsence).toHaveBeenCalledWith(DATE, DATE, 'BUSINESS_TRIP'));
    expect(await screen.findByText(/Business trip booked/)).toBeInTheDocument();
  });

  it('opens future days in vacation mode and blocks working time there', async () => {
    const user = userEvent.setup();
    renderDialog(vi.fn(), '2099-01-05');

    expect(await screen.findByLabelText(/Start date/)).toHaveValue('2099-01-05');

    await user.click(screen.getByRole('button', { name: 'Working time' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'cannot be booked for a future date',
    );
    expect(screen.getByRole('button', { name: 'Save changes' })).toBeDisabled();
  });

  it('hides the remove button when there is nothing to remove', async () => {
    vi.mocked(api.getAbsences).mockResolvedValue([]);
    const user = userEvent.setup();
    renderDialog();
    await screen.findByText('New booking');

    await user.click(screen.getByRole('button', { name: 'Absence' }));
    expect(await screen.findByLabelText(/Start date/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Remove vacation' })).not.toBeInTheDocument();
  });

  it('prefers working mode when the day has bookings, even with an absence', async () => {
    vi.mocked(api.getTimeEntries).mockResolvedValue([entry()]);
    vi.mocked(api.getAbsences).mockResolvedValue([{ date: DATE, type: 'SICK' }]);
    renderDialog();

    expect(await screen.findByText('New booking')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Remove sick leave' })).not.toBeInTheDocument();
  });

  it('shows server errors inline and clears them on the next input', async () => {
    vi.mocked(api.createTimeEntry).mockRejectedValue(
      new ApiError(422, 'Time range overlaps with existing entry (09:00 - 12:00)'),
    );
    const user = userEvent.setup();
    renderDialog();
    await screen.findByText('New booking');

    fireEvent.change(screen.getByLabelText(/Start time/), { target: { value: '10:00' } });
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Time range overlaps with existing entry (09:00 - 12:00)',
    );

    fireEvent.change(screen.getByLabelText(/Start time/), { target: { value: '12:00' } });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('shows a generic message for unexpected errors', async () => {
    vi.mocked(api.createTimeEntry).mockRejectedValue(new Error('network down'));
    const user = userEvent.setup();
    renderDialog();
    await screen.findByText('New booking');

    fireEvent.change(screen.getByLabelText(/Start time/), { target: { value: '10:00' } });
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'An unexpected error occurred. Please try again.',
    );
  });

  it('closes on Escape', async () => {
    const onClose = vi.fn();
    const user = userEvent.setup();
    renderDialog(onClose);
    await screen.findByText('New booking');

    await user.keyboard('{Escape}');

    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('moves focus to the first field once the content has loaded', async () => {
    renderDialog();

    const startField = await screen.findByLabelText(/Start time/);
    expect(startField).toHaveFocus();
  });
});
