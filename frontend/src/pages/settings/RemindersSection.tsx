import { useQuery, useQueryClient } from '@tanstack/react-query';
import type { FormEvent } from 'react';
import { useEffect, useState } from 'react';
import { api } from '../../api/endpoints';
import { Button } from '../../components/Button';
import { Checkbox, TextField } from '../../components/fields';
import { useToast } from '../../components/Toast';
import { useT } from '../../i18n';
import {
  getCurrentSubscription,
  isPushSupported,
  subscribeThisDevice,
  toSubscriptionInput,
  withTimeout,
} from '../../lib/push';
import { queryKeys, useAppConfig } from '../../lib/queries';
import { errorMessage } from './errorMessage';

/** Devices must not wait forever when the service worker never becomes ready. */
const ENABLE_TIMEOUT_MS = 10_000;

export function RemindersSection() {
  const { t, tp } = useT();
  const { pushPublicKey } = useAppConfig();
  const toast = useToast();
  const queryClient = useQueryClient();
  const supported = isPushSupported();
  const available = supported && !!pushPublicKey;
  const settings = useQuery({
    queryKey: queryKeys.reminderSettings,
    queryFn: () => api.getReminderSettings(),
    enabled: available,
  });
  const [deviceActive, setDeviceActive] = useState(false);
  const [startEnabled, setStartEnabled] = useState(true);
  const [startTime, setStartTime] = useState('09:00');
  const [endEnabled, setEndEnabled] = useState(true);
  const [endAfterHours, setEndAfterHours] = useState('10');
  const [weekSummaryEnabled, setWeekSummaryEnabled] = useState(false);
  const [weekSummaryTime, setWeekSummaryTime] = useState('20:00');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!available) return;
    void (async () => {
      const existing = await getCurrentSubscription();
      setDeviceActive(existing !== null);
      if (existing) await api.subscribePush(toSubscriptionInput(existing)).catch(() => undefined);
    })();
  }, [available]);

  useEffect(() => {
    if (!settings.data) return;
    setStartEnabled(settings.data.startEnabled);
    setStartTime(settings.data.startTime.slice(0, 5));
    setEndEnabled(settings.data.endEnabled);
    setEndAfterHours(String(settings.data.endAfterHours));
    setWeekSummaryEnabled(settings.data.weekSummaryEnabled);
    setWeekSummaryTime(settings.data.weekSummaryTime.slice(0, 5));
  }, [settings.data]);

  if (!available) return null;

  async function enableDevice() {
    setBusy(true);
    try {
      const permission = await Notification.requestPermission();
      if (permission !== 'granted') {
        toast.error(t('settings.reminders.blocked'));
        return;
      }
      const subscription = await withTimeout(
        subscribeThisDevice(pushPublicKey as string),
        ENABLE_TIMEOUT_MS,
        t('settings.reminders.enableTimeout'),
      );
      await api.subscribePush(toSubscriptionInput(subscription));
      setDeviceActive(true);
      toast.success(t('settings.reminders.enabled'), 3000);
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  async function disableDevice() {
    setBusy(true);
    try {
      const subscription = await getCurrentSubscription();
      if (subscription) {
        await api.unsubscribePush(subscription.endpoint);
        await subscription.unsubscribe();
      }
      setDeviceActive(false);
      toast.success(t('settings.reminders.disabled'), 3000);
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  async function sendTest() {
    setBusy(true);
    try {
      const result = await api.sendTestPush();
      if (result.sent > 0) {
        toast.success(tp('settings.reminders.testSent', result.sent));
      } else {
        toast.error(t('settings.reminders.testFailed'));
      }
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  async function handleSave(event: FormEvent) {
    event.preventDefault();
    const hours = Number(endAfterHours);
    if (
      !startTime ||
      !Number.isInteger(hours) ||
      hours < 1 ||
      hours > 24 ||
      (weekSummaryEnabled && !weekSummaryTime)
    ) {
      toast.error(t('settings.reminders.invalid'));
      return;
    }
    setBusy(true);
    try {
      await api.updateReminderSettings({
        startEnabled,
        startTime,
        endEnabled,
        endAfterHours: hours,
        weekSummaryEnabled,
        weekSummaryTime,
      });
      await queryClient.invalidateQueries({ queryKey: queryKeys.reminderSettings });
      toast.success(t('settings.reminders.saved'), 3000);
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className='card settings__section' aria-labelledby='settings-reminders'>
      <h3 id='settings-reminders' className='settings__heading'>
        {t('settings.reminders.title')}
      </h3>
      <p className='settings__hint'>{t('settings.reminders.hint')}</p>
      <div className='settings__actions'>
        {!window.isSecureContext ? (
          <p className='settings__hint'>{t('settings.reminders.insecure')}</p>
        ) : (
          <>
            {deviceActive ? (
              <Button variant='outlined' disabled={busy} onClick={() => void disableDevice()}>
                {t('settings.reminders.disableDevice')}
              </Button>
            ) : (
              <Button variant='primary' disabled={busy} onClick={() => void enableDevice()}>
                {t('settings.reminders.enableDevice')}
              </Button>
            )}
            {deviceActive && (
              <Button variant='tertiary' disabled={busy} onClick={() => void sendTest()}>
                {t('settings.reminders.test')}
              </Button>
            )}
          </>
        )}
      </div>
      <form className='form' onSubmit={(e) => void handleSave(e)} noValidate>
        <Checkbox
          label={t('settings.reminders.startEnabled')}
          checked={startEnabled}
          onChange={(e) => setStartEnabled(e.target.checked)}
        />
        <TextField
          label={t('settings.reminders.startTime')}
          type='time'
          value={startTime}
          disabled={!startEnabled}
          onChange={(e) => setStartTime(e.target.value)}
          helperText={t('settings.reminders.startTimeHelper')}
        />
        <Checkbox
          label={t('settings.reminders.endEnabled')}
          checked={endEnabled}
          onChange={(e) => setEndEnabled(e.target.checked)}
        />
        <TextField
          label={t('settings.reminders.endAfterHours')}
          type='number'
          min={1}
          max={24}
          step={1}
          value={endAfterHours}
          disabled={!endEnabled}
          onChange={(e) => setEndAfterHours(e.target.value)}
        />
        <Checkbox
          label={t('settings.reminders.weekSummaryEnabled')}
          checked={weekSummaryEnabled}
          onChange={(e) => setWeekSummaryEnabled(e.target.checked)}
        />
        <TextField
          label={t('settings.reminders.weekSummaryTime')}
          type='time'
          value={weekSummaryTime}
          disabled={!weekSummaryEnabled}
          onChange={(e) => setWeekSummaryTime(e.target.value)}
          helperText={t('settings.reminders.weekSummaryHelper')}
        />
        <div className='settings__actions'>
          <Button type='submit' variant='primary' disabled={busy}>
            {t('settings.reminders.save')}
          </Button>
        </div>
      </form>
    </section>
  );
}
