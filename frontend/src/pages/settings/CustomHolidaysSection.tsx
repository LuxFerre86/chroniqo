import { useQuery, useQueryClient } from '@tanstack/react-query';
import type { FormEvent } from 'react';
import { useState } from 'react';
import { api } from '../../api/endpoints';
import { Button } from '../../components/Button';
import { Checkbox, TextField } from '../../components/fields';
import { useToast } from '../../components/Toast';
import { useT } from '../../i18n';
import { formatShortDate } from '../../lib/dates';
import { invalidateTimeData, queryKeys } from '../../lib/queries';
import { errorMessage } from './errorMessage';

export function CustomHolidaysSection() {
  const { t } = useT();
  const toast = useToast();
  const queryClient = useQueryClient();
  const holidays = useQuery({
    queryKey: queryKeys.customHolidays,
    queryFn: () => api.getCustomHolidays(),
  });
  const [name, setName] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [recurring, setRecurring] = useState(false);
  const [busy, setBusy] = useState(false);

  async function refresh() {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: queryKeys.customHolidays }),
      invalidateTimeData(queryClient),
    ]);
  }

  async function handleAdd(event: FormEvent) {
    event.preventDefault();
    if (!name.trim() || !startDate) {
      toast.error(t('settings.holidays.required'));
      return;
    }
    setBusy(true);
    try {
      await api.createCustomHoliday({
        name: name.trim(),
        startDate,
        endDate: endDate || startDate,
        recurring,
      });
      toast.success(t('settings.holidays.added'), 3000);
      setName('');
      setStartDate('');
      setEndDate('');
      setRecurring(false);
      await refresh();
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  async function handleDelete(id: string) {
    setBusy(true);
    try {
      await api.deleteCustomHoliday(id);
      await refresh();
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  const items = holidays.data ?? [];
  return (
    <section className='card settings__section' aria-labelledby='settings-custom-holidays'>
      <h3 id='settings-custom-holidays' className='settings__heading'>
        {t('settings.holidays.title')}
      </h3>
      <p className='settings__hint'>{t('settings.holidays.hint')}</p>
      {items.length > 0 && (
        <ul className='holiday-list' aria-label={t('settings.holidays.listLabel')}>
          {items.map((h) => (
            <li key={h.id} className='holiday-list__item'>
              <div>
                <div className='holiday-list__name'>{h.name}</div>
                <div className='holiday-list__dates'>
                  {h.startDate === h.endDate
                    ? formatShortDate(h.startDate)
                    : `${formatShortDate(h.startDate)} – ${formatShortDate(h.endDate)}`}
                  {h.recurring && t('settings.holidays.everyYear')}
                </div>
              </div>
              <Button
                variant='tertiary'
                disabled={busy}
                aria-label={t('settings.holidays.deleteLabel', { name: h.name })}
                onClick={() => void handleDelete(h.id)}
              >
                {t('settings.holidays.delete')}
              </Button>
            </li>
          ))}
        </ul>
      )}
      <form className='form' onSubmit={(e) => void handleAdd(e)} noValidate>
        <TextField
          label={t('settings.holidays.name')}
          required
          maxLength={100}
          value={name}
          onChange={(e) => setName(e.target.value)}
        />
        <TextField
          label={t('settings.holidays.startDate')}
          type='date'
          required
          value={startDate}
          onChange={(e) => {
            setStartDate(e.target.value);
            if (endDate && endDate < e.target.value) setEndDate('');
          }}
        />
        <TextField
          label={t('settings.holidays.endDate')}
          type='date'
          min={startDate || undefined}
          value={endDate}
          helperText={t('settings.holidays.endDateHelper')}
          onChange={(e) => setEndDate(e.target.value)}
        />
        <Checkbox
          label={t('settings.holidays.recurring')}
          checked={recurring}
          onChange={(e) => setRecurring(e.target.checked)}
        />
        <div className='settings__actions'>
          <Button type='submit' variant='primary' disabled={busy}>
            {t('settings.holidays.add')}
          </Button>
        </div>
      </form>
    </section>
  );
}
