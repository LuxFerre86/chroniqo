import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/Toast';
import { DevicesSection } from './DevicesSection';

vi.mock('../../api/endpoints', () => ({
  api: {
    getDevices: vi.fn(),
    logoutEverywhere: vi.fn(),
  },
}));

import { api } from '../../api/endpoints';

const mocked = vi.mocked(api);

function renderSection() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <DevicesSection />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  mocked.getDevices.mockResolvedValue([]);
});

describe('DevicesSection', () => {
  it('renders the device list with the current device badge', async () => {
    mocked.getDevices.mockResolvedValue([
      {
        id: 'series-1',
        label: 'Chrome · Windows',
        lastUsedAt: '2026-12-23T10:15:00Z',
        current: true,
      },
      {
        id: 'series-2',
        label: 'Firefox · Linux',
        lastUsedAt: '2026-12-20T08:00:00Z',
        current: false,
      },
    ]);

    renderSection();

    const list = await screen.findByRole('list', { name: 'Signed-in devices' });
    const items = within(list).getAllByRole('listitem');
    expect(items).toHaveLength(2);
    expect(items[0]).toHaveTextContent('Chrome · Windows');
    expect(items[0]).toHaveTextContent('This device');
    expect(items[1]).toHaveTextContent('Firefox · Linux');
    expect(items[1]).not.toHaveTextContent('This device');
  });

  it('falls back to the unknown-device label when no label was stored', async () => {
    mocked.getDevices.mockResolvedValue([
      { id: 'series-1', label: null, lastUsedAt: '2026-12-23T10:15:00Z', current: false },
    ]);

    renderSection();

    const list = await screen.findByRole('list', { name: 'Signed-in devices' });
    expect(list).toHaveTextContent('Unknown device');
  });

  it('shows the empty state when no device is remembered', async () => {
    renderSection();

    expect(
      await screen.findByText('No devices are signed in with "stay logged in".'),
    ).toBeInTheDocument();
    const button = screen.getByRole('button', { name: 'Log out everywhere' });
    expect(button).toBeDisabled();
  });

  it('logs out everywhere after confirmation and shows a toast', async () => {
    const user = userEvent.setup();
    mocked.getDevices
      .mockResolvedValueOnce([
        {
          id: 'series-1',
          label: 'Chrome · Windows',
          lastUsedAt: '2026-12-23T10:15:00Z',
          current: true,
        },
        {
          id: 'series-2',
          label: 'Firefox · Linux',
          lastUsedAt: '2026-12-20T08:00:00Z',
          current: false,
        },
      ])
      .mockResolvedValue([
        {
          id: 'series-1',
          label: 'Chrome · Windows',
          lastUsedAt: '2026-12-23T10:15:00Z',
          current: true,
        },
      ]);
    mocked.logoutEverywhere.mockResolvedValue(undefined);

    renderSection();

    await screen.findByRole('list', { name: 'Signed-in devices' });
    await user.click(screen.getByRole('button', { name: 'Log out everywhere' }));

    const dialog = await screen.findByRole('dialog');
    expect(dialog).toHaveTextContent('All devices except this one are signed out');

    await user.click(within(dialog).getByRole('button', { name: 'Log out everywhere' }));

    await waitFor(() => {
      expect(mocked.logoutEverywhere).toHaveBeenCalledTimes(1);
    });
    await waitFor(() => {
      expect(screen.getByText('All other devices have been signed out.')).toBeInTheDocument();
    });
    // The current device stays in the refreshed list; the revoked one is gone.
    await waitFor(() => {
      expect(screen.queryByText('Firefox · Linux')).not.toBeInTheDocument();
    });
    expect(mocked.getDevices).toHaveBeenCalledTimes(2);
  });

  it('does not call the API when the confirmation dialog is cancelled', async () => {
    const user = userEvent.setup();
    mocked.getDevices.mockResolvedValue([
      {
        id: 'series-1',
        label: 'Chrome · Windows',
        lastUsedAt: '2026-12-23T10:15:00Z',
        current: true,
      },
    ]);

    renderSection();

    await screen.findByRole('list', { name: 'Signed-in devices' });
    await user.click(screen.getByRole('button', { name: 'Log out everywhere' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));

    expect(mocked.logoutEverywhere).not.toHaveBeenCalled();
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  });
});
