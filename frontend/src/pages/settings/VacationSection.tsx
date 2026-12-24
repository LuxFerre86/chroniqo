import { useQuery, useQueryClient } from '@tanstack/react-query';
import type { FormEvent } from 'react';
import { useEffect, useState } from 'react';
import { api } from '../../api/endpoints';
import { Button } from '../../components/Button';
import { NumberField, SelectField } from '../../components/fields';
import { useToast } from '../../components/Toast';
import { useT } from '../../i18n';
import { queryKeys } from '../../lib/queries';
import { errorMessage } from './errorMessage';

export function VacationSection() {
  const { t } = useT();
  const toast = useToast();
  const queryClient = useQueryClient();
  const currentYear = new Date().getFullYear();
  const [year, setYear] = useState(currentYear);
  const [days, setDays] = useState<number | null>(null);
  const [saving, setSaving] = useState(false);
  const account = useQuery({
    queryKey: queryKeys.vacation(year),
    queryFn: () => api.getVacationAccount(year),
  });

  const loadedEntitlement = account.data?.entitlement;
  useEffect(() => {
    if (loadedEntitlement !== undefined) setDays(loadedEntitlement);
  }, [loadedEntitlement, year]);

  const years = [currentYear - 1, currentYear, currentYear + 1, currentYear + 2];

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    if (days === null || !Number.isInteger(days) || days < 0 || days > 366) {
      toast.error(t('settings.vacation.invalid'));
      return;
    }
    setSaving(true);
    try {
      await api.setVacationEntitlement(year, days);
      toast.success(t('settings.vacation.saved'), 3000);
      await queryClient.invalidateQueries({ queryKey: ['vacation'] });
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className='card settings__section' aria-labelledby='settings-vacation'>
      <h3 id='settings-vacation' className='settings__heading'>
        {t('settings.vacation.title')}
      </h3>
      <form className='form' onSubmit={(e) => void handleSubmit(e)} noValidate>
        <SelectField
          label={t('settings.vacation.year')}
          value={String(year)}
          onChange={(e) => setYear(Number(e.target.value))}
          options={years.map((y) => ({ value: String(y), label: String(y) }))}
        />
        <NumberField
          label={t('settings.vacation.entitlement')}
          value={days}
          onChange={setDays}
          min={0}
          max={366}
          step={1}
          helperText={t('settings.vacation.entitlementHelper')}
        />
        <div className='settings__actions'>
          <Button type='submit' variant='primary' disabled={saving}>
            {saving ? t('settings.vacation.saving') : t('settings.vacation.save')}
          </Button>
        </div>
      </form>
    </section>
  );
}
