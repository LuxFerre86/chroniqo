import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/endpoints';
import type { BridgeDaySuggestion } from '../../api/types';
import { setActiveLanguage } from '../../i18n';
import { BridgeDayDialog, type BridgeDayRange } from './BridgeDayDialog';

vi.mock('../../api/endpoints', () => ({
  api: {
    getBridgeDays: vi.fn(),
  },
}));

function suggestion(overrides: Partial<BridgeDaySuggestion> = {}): BridgeDaySuggestion {
  return {
    startDate: '2031-05-02',
    endDate: '2031-05-02',
    vacationDays: 1,
    freeDays: 4,
    bookable: true,
    holidayNames: ['Labour Day'],
    ...overrides,
  };
}

function renderDialog(onAdopt: (range: BridgeDayRange) => void = vi.fn()) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <BridgeDayDialog year={2031} onClose={vi.fn()} onAdopt={onAdopt} />
    </QueryClientProvider>,
  );
  return { onAdopt };
}

describe('BridgeDayDialog', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    setActiveLanguage('en');
    vi.mocked(api.getBridgeDays).mockResolvedValue([]);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('lists the suggestions with range, holiday names and effect', async () => {
    vi.mocked(api.getBridgeDays).mockResolvedValue([
      suggestion(),
      suggestion({
        startDate: '2031-06-02',
        endDate: '2031-06-03',
        vacationDays: 2,
        freeDays: 5,
        holidayNames: ['Whit Monday'],
      }),
    ]);
    renderDialog();

    const rows = await screen.findAllByRole('listitem');
    expect(rows).toHaveLength(2);
    expect(rows[0]).toHaveTextContent('02/05/2031');
    expect(rows[0]).toHaveTextContent('Labour Day');
    expect(rows[0]).toHaveTextContent('1 vacation day → 4 free days');
    expect(rows[1]).toHaveTextContent('02/06/2031 – 03/06/2031');
    expect(rows[1]).toHaveTextContent('2 vacation days → 5 free days');
  });

  it('adopts a suggestion by handing its range to the parent', async () => {
    vi.mocked(api.getBridgeDays).mockResolvedValue([suggestion()]);
    const { onAdopt } = renderDialog();
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Use' }));

    expect(onAdopt).toHaveBeenCalledWith({ start: '2031-05-02', end: '2031-05-02' });
  });

  it('shows the dialog in German', async () => {
    setActiveLanguage('de');
    vi.mocked(api.getBridgeDays).mockResolvedValue([suggestion()]);
    renderDialog();

    expect(await screen.findByRole('heading', { name: 'Brückentage planen' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: '2031' })).toBeInTheDocument();
    expect(await screen.findByText('1 Urlaubstag → 4 freie Tage')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Übernehmen' })).toBeInTheDocument();
  });

  it('switches to the next year and loads its suggestions', async () => {
    renderDialog();
    const user = userEvent.setup();
    await screen.findByText('No bridge-day suggestions for 2031.');

    await user.click(screen.getByRole('button', { name: 'Next year' }));

    expect(await screen.findByRole('heading', { name: '2032' })).toBeInTheDocument();
    await waitFor(() => expect(api.getBridgeDays).toHaveBeenCalledWith(2032));
    expect(screen.getByRole('button', { name: 'This year' })).toBeInTheDocument();
  });

  it('jumps back to the current year', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2031, 0, 6, 12, 0, 0));
    renderDialog();
    const user = userEvent.setup();
    await screen.findByText('No bridge-day suggestions for 2031.');
    await user.click(screen.getByRole('button', { name: 'Next year' }));
    await screen.findByRole('heading', { name: '2032' });

    await user.click(screen.getByRole('button', { name: 'This year' }));

    expect(await screen.findByRole('heading', { name: '2031' })).toBeInTheDocument();
    await waitFor(() => expect(api.getBridgeDays).toHaveBeenLastCalledWith(2031));
    expect(screen.queryByRole('button', { name: 'This year' })).not.toBeInTheDocument();
  });

  it('cannot navigate to a year before the current one', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2031, 0, 6, 12, 0, 0));
    renderDialog();

    expect(await screen.findByText('No bridge-day suggestions for 2031.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Previous year' })).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'This year' })).not.toBeInTheDocument();
  });

  it('blocks adopting when the remaining vacation is too low', async () => {
    vi.mocked(api.getBridgeDays).mockResolvedValue([
      suggestion({ bookable: false, vacationDays: 6, freeDays: 9, holidayNames: [] }),
    ]);
    renderDialog();

    const adopt = await screen.findByRole('button', { name: 'Use' });
    expect(adopt).toBeDisabled();
    expect(screen.getByText('Not enough vacation days left')).toBeInTheDocument();
    expect(screen.queryByText('Labour Day')).not.toBeInTheDocument();
  });

  it('shows an empty state without suggestions', async () => {
    renderDialog();

    expect(await screen.findByText('No bridge-day suggestions for 2031.')).toBeInTheDocument();
    expect(screen.queryByRole('listitem')).not.toBeInTheDocument();
  });

  it('shows a load error with retry', async () => {
    vi.mocked(api.getBridgeDays).mockRejectedValueOnce(new Error('boom'));
    renderDialog();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'The suggestions could not be loaded.',
    );
    vi.mocked(api.getBridgeDays).mockResolvedValue([suggestion()]);
    await userEvent.setup().click(screen.getByRole('button', { name: 'Retry' }));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Use' })).toBeInTheDocument());
  });
});
