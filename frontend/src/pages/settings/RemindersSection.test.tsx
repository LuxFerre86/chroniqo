import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/Toast';
import { RemindersSection } from './RemindersSection';

vi.mock('../../api/endpoints', () => ({
  api: {
    getConfig: vi.fn(),
    getReminderSettings: vi.fn(),
    updateReminderSettings: vi.fn(),
    subscribePush: vi.fn(),
    unsubscribePush: vi.fn(),
    sendTestPush: vi.fn(),
  },
}));

import { api } from '../../api/endpoints';

const mocked = vi.mocked(api);

const baseConfig = {
  appName: 'chroniqo',
  version: '2026.10.0',
  registrationEnabled: true,
  passwordPolicy: { minLength: 12, maxLength: 128, specialChars: '!@#' },
};

const subscriptionJson = {
  endpoint: 'https://push.example/abc',
  keys: { p256dh: 'pk', auth: 'ak' },
};

let existingSubscription: unknown = null;
const subscribe = vi.fn();

function stubPushSupport(permission: NotificationPermission = 'granted') {
  const registration = {
    pushManager: {
      getSubscription: vi.fn(async () => existingSubscription),
      subscribe,
    },
  };
  Object.defineProperty(navigator, 'serviceWorker', {
    configurable: true,
    value: { ready: Promise.resolve(registration) },
  });
  vi.stubGlobal('PushManager', class {});
  vi.stubGlobal('Notification', { requestPermission: vi.fn(async () => permission) });
}

function makeSubscription() {
  return {
    endpoint: subscriptionJson.endpoint,
    toJSON: () => subscriptionJson,
    unsubscribe: vi.fn(async () => true),
  };
}

function stubSecureContext(value: boolean) {
  Object.defineProperty(window, 'isSecureContext', { configurable: true, value });
}

function renderSection() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <RemindersSection />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

/** Flush pending queries so availability decisions based on server data are settled. */
async function flushQueries() {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}

beforeEach(() => {
  vi.clearAllMocks();
  existingSubscription = null;
  stubSecureContext(true);
  mocked.getConfig.mockResolvedValue({ ...baseConfig, pushPublicKey: 'BKey' });
  mocked.getReminderSettings.mockResolvedValue({
    startEnabled: true,
    startTime: '09:00:00',
    endEnabled: true,
    endAfterHours: 10,
    weekSummaryEnabled: false,
    weekSummaryTime: '20:00:00',
  });
  mocked.subscribePush.mockResolvedValue(undefined);
  mocked.unsubscribePush.mockResolvedValue(undefined);
  mocked.sendTestPush.mockResolvedValue({ sent: 1, failed: 0, removed: 0 });
  mocked.updateReminderSettings.mockImplementation(async (s) => s);
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
  Reflect.deleteProperty(navigator, 'serviceWorker');
  Reflect.deleteProperty(window, 'isSecureContext');
});

describe('RemindersSection', () => {
  it('is hidden when the server has no push key', async () => {
    stubPushSupport();
    mocked.getConfig.mockResolvedValue({ ...baseConfig, pushPublicKey: null });
    renderSection();
    await flushQueries();

    expect(screen.queryByRole('heading', { name: 'Reminders' })).not.toBeInTheDocument();
  });

  it('is hidden when the browser lacks push support', async () => {
    renderSection();
    await flushQueries();

    expect(screen.queryByRole('heading', { name: 'Reminders' })).not.toBeInTheDocument();
  });

  it('enables reminders on this device and stores the subscription', async () => {
    stubPushSupport();
    subscribe.mockResolvedValue(makeSubscription());
    renderSection();

    await userEvent.click(await screen.findByRole('button', { name: 'Enable on this device' }));

    await waitFor(() =>
      expect(mocked.subscribePush).toHaveBeenCalledWith({
        endpoint: 'https://push.example/abc',
        p256dh: 'pk',
        auth: 'ak',
      }),
    );
    expect(
      await screen.findByRole('button', { name: 'Disable on this device' }),
    ).toBeInTheDocument();
  });

  it('does not subscribe when the permission is denied', async () => {
    stubPushSupport('denied');
    renderSection();

    await userEvent.click(await screen.findByRole('button', { name: 'Enable on this device' }));

    expect(await screen.findByText(/Notifications are blocked/)).toBeInTheDocument();
    expect(subscribe).not.toHaveBeenCalled();
    expect(mocked.subscribePush).not.toHaveBeenCalled();
  });

  it('disables reminders on this device', async () => {
    const existing = makeSubscription();
    existingSubscription = existing;
    stubPushSupport();
    renderSection();

    await userEvent.click(await screen.findByRole('button', { name: 'Disable on this device' }));

    await waitFor(() =>
      expect(mocked.unsubscribePush).toHaveBeenCalledWith('https://push.example/abc'),
    );
    expect(existing.unsubscribe).toHaveBeenCalled();
    expect(
      await screen.findByRole('button', { name: 'Enable on this device' }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Send test notification' }),
    ).not.toBeInTheDocument();
  });

  it('sends a test notification and reports success', async () => {
    existingSubscription = makeSubscription();
    stubPushSupport();
    mocked.sendTestPush.mockResolvedValue({ sent: 1, failed: 0, removed: 0 });
    renderSection();

    await userEvent.click(await screen.findByRole('button', { name: 'Send test notification' }));

    expect(mocked.sendTestPush).toHaveBeenCalledTimes(1);
    expect(await screen.findByText(/sent to 1 device/)).toBeInTheDocument();
  });

  it('reports a failed test delivery', async () => {
    existingSubscription = makeSubscription();
    stubPushSupport();
    mocked.sendTestPush.mockResolvedValue({ sent: 0, failed: 1, removed: 0 });
    renderSection();

    await userEvent.click(await screen.findByRole('button', { name: 'Send test notification' }));

    expect(await screen.findByText(/No device accepted/)).toBeInTheDocument();
  });

  it('loads and saves the schedule', async () => {
    stubPushSupport();
    renderSection();

    const time = await screen.findByLabelText('Start reminder time');
    await waitFor(() => expect(time).toHaveValue('09:00'));
    const hours = screen.getByLabelText('Running entry reminder after (hours)');
    expect(hours).toHaveValue(10);

    await userEvent.clear(hours);
    await userEvent.type(hours, '8');
    await userEvent.click(screen.getByRole('button', { name: 'Save Reminders' }));

    await waitFor(() =>
      expect(mocked.updateReminderSettings).toHaveBeenCalledWith({
        startEnabled: true,
        startTime: '09:00',
        endEnabled: true,
        endAfterHours: 8,
        weekSummaryEnabled: false,
        weekSummaryTime: '20:00',
      }),
    );
  });

  it('loads and saves the weekly summary', async () => {
    stubPushSupport();
    renderSection();

    const checkbox = await screen.findByRole('checkbox', { name: 'Weekly summary on Friday' });
    const time = screen.getByLabelText('Weekly summary time');
    expect(checkbox).not.toBeChecked();
    expect(time).toHaveValue('20:00');
    expect(time).toBeDisabled();

    await userEvent.click(checkbox);
    await userEvent.clear(time);
    await userEvent.type(time, '16:30');
    await userEvent.click(screen.getByRole('button', { name: 'Save Reminders' }));

    await waitFor(() =>
      expect(mocked.updateReminderSettings).toHaveBeenCalledWith(
        expect.objectContaining({
          weekSummaryEnabled: true,
          weekSummaryTime: '16:30',
        }),
      ),
    );
  });

  it('rejects an out-of-range duration', async () => {
    stubPushSupport();
    renderSection();

    const hours = await screen.findByLabelText('Running entry reminder after (hours)');
    await userEvent.clear(hours);
    await userEvent.type(hours, '30');
    await userEvent.click(screen.getByRole('button', { name: 'Save Reminders' }));

    expect(await screen.findByText(/between 1 and 24 hours/)).toBeInTheDocument();
    expect(mocked.updateReminderSettings).not.toHaveBeenCalled();
  });

  it('shows a hint instead of the enable button without a secure context', async () => {
    stubSecureContext(false);
    stubPushSupport();
    renderSection();

    expect(await screen.findByText(/secure connection/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Enable on this device' })).not.toBeInTheDocument();
  });

  it('surfaces an error when enabling does not finish in time', async () => {
    stubPushSupport();
    subscribe.mockImplementation(() => new Promise(() => undefined));
    renderSection();

    // Locate the button with real timers first: RTL's waitFor does not advance vitest fake timers.
    const enable = await screen.findByRole('button', { name: 'Enable on this device' });

    vi.useFakeTimers();
    fireEvent.click(enable);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(10_000);
    });
    vi.useRealTimers();

    expect(await screen.findByText(/took too long/i)).toBeInTheDocument();
    expect(mocked.subscribePush).not.toHaveBeenCalled();
  });
});
