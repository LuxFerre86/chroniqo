import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/Toast';
import { VacationSection } from './VacationSection';

vi.mock('../../api/endpoints', () => ({
  api: {
    getVacationAccount: vi.fn(),
    setVacationEntitlement: vi.fn(),
  },
}));

import { api } from '../../api/endpoints';

const mocked = vi.mocked(api);

function renderSection() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <VacationSection />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

function section(heading: string): HTMLElement {
  return screen.getByRole('heading', { name: heading }).closest('section') as HTMLElement;
}

beforeEach(() => {
  vi.clearAllMocks();
  mocked.getVacationAccount.mockImplementation(async (year: number) => ({
    year,
    entitlement: 30,
    taken: 0,
    planned: 0,
    remaining: 30,
  }));
  mocked.setVacationEntitlement.mockResolvedValue(undefined);
});

describe('VacationSection', () => {
  it('loads and saves the annual entitlement', async () => {
    renderSection();
    const vacation = section('Vacation');
    const input = await within(vacation).findByLabelText(/^Annual Entitlement/);
    await waitFor(() => expect(input).toHaveValue(30));

    await userEvent.clear(input);
    await userEvent.type(input, '28');
    await userEvent.click(within(vacation).getByRole('button', { name: 'Save Vacation' }));

    await waitFor(() =>
      expect(mocked.setVacationEntitlement).toHaveBeenCalledWith(new Date().getFullYear(), 28),
    );
  });
});
