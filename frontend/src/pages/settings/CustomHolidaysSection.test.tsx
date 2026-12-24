import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/Toast';
import { CustomHolidaysSection } from './CustomHolidaysSection';

vi.mock('../../api/endpoints', () => ({
  api: {
    getCustomHolidays: vi.fn(),
    createCustomHoliday: vi.fn(),
    deleteCustomHoliday: vi.fn(),
  },
}));

import { api } from '../../api/endpoints';

const mocked = vi.mocked(api);

function renderSection() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <CustomHolidaysSection />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

function section(heading: string): HTMLElement {
  return screen.getByRole('heading', { name: heading }).closest('section') as HTMLElement;
}

beforeEach(() => {
  vi.clearAllMocks();
  mocked.getCustomHolidays.mockResolvedValue([
    {
      id: 'h1',
      name: 'Bridge day',
      startDate: '2026-05-15',
      endDate: '2026-05-15',
      recurring: false,
    },
    {
      id: 'h2',
      name: 'Christmas break',
      startDate: '2026-12-24',
      endDate: '2026-12-31',
      recurring: true,
    },
  ]);
  mocked.createCustomHoliday.mockResolvedValue({
    id: 'h3',
    name: 'x',
    startDate: '2026-06-01',
    endDate: '2026-06-01',
    recurring: false,
  });
  mocked.deleteCustomHoliday.mockResolvedValue(undefined);
});

describe('CustomHolidaysSection', () => {
  it('lists the entries with their dates', async () => {
    renderSection();
    const holidays = section('Custom Days Off');

    expect(await within(holidays).findByText('Bridge day')).toBeInTheDocument();
    expect(within(holidays).getByText('15/05/2026')).toBeInTheDocument();
    expect(within(holidays).getByText('24/12/2026 – 31/12/2026 · every year')).toBeInTheDocument();
  });

  it('adds a single-day entry', async () => {
    renderSection();
    const holidays = section('Custom Days Off');

    await userEvent.type(within(holidays).getByLabelText(/^Name/), 'Company day');
    await userEvent.type(within(holidays).getByLabelText(/^Start date/), '2026-06-01');
    await userEvent.click(within(holidays).getByLabelText('Repeat every year'));
    await userEvent.click(within(holidays).getByRole('button', { name: 'Add Day Off' }));

    await waitFor(() =>
      expect(mocked.createCustomHoliday).toHaveBeenCalledWith({
        name: 'Company day',
        startDate: '2026-06-01',
        endDate: '2026-06-01',
        recurring: true,
      }),
    );
  });

  it('requires name and start date', async () => {
    renderSection();
    await userEvent.click(
      within(section('Custom Days Off')).getByRole('button', { name: 'Add Day Off' }),
    );

    expect(mocked.createCustomHoliday).not.toHaveBeenCalled();
    expect(await screen.findByText('Name and start date are required.')).toBeInTheDocument();
  });

  it('deletes an entry', async () => {
    renderSection();
    await userEvent.click(await screen.findByRole('button', { name: 'Delete Bridge day' }));

    await waitFor(() => expect(mocked.deleteCustomHoliday).toHaveBeenCalledWith('h1'));
  });
});
