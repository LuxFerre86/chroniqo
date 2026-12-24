import { useQueryClient } from '@tanstack/react-query';
import type { FormEvent } from 'react';
import { useEffect, useState } from 'react';
import { api } from '../../api/endpoints';
import type { DayOfWeekName } from '../../api/types';
import { DAYS_OF_WEEK } from '../../api/types';
import { useAuth } from '../../auth/AuthContext';
import { Button } from '../../components/Button';
import { NumberField, SelectField, TextField } from '../../components/fields';
import { useToast } from '../../components/Toast';
import type { Language } from '../../i18n';
import { getLanguage, LANGUAGES, useT } from '../../i18n';
import { weekdayOrder } from '../../lib/dates';
import { invalidateTimeData, useCountries, useSubdivisions } from '../../lib/queries';
import { isValidWeeklyHours } from '../../lib/weeklyHours';
import { errorMessage } from './errorMessage';

const LANGUAGE_NAMES: Record<Language, string> = { en: 'English', de: 'Deutsch' };

export function ProfileSection() {
  const { t } = useT();
  const language = getLanguage();
  const { user, refreshUser } = useAuth();
  const queryClient = useQueryClient();
  const toast = useToast();

  const [firstName, setFirstName] = useState(user?.firstName ?? '');
  const [lastName, setLastName] = useState(user?.lastName ?? '');
  const [countryCode, setCountryCode] = useState(user?.countryCode ?? '');
  const [subdivisionCode, setSubdivisionCode] = useState(user?.subdivisionCode ?? '');
  const [weeklyHours, setWeeklyHours] = useState<number | null>(user?.weeklyTargetHours ?? 40);
  const [workingDays, setWorkingDays] = useState<DayOfWeekName[]>(user?.workingDays ?? []);
  const [errors, setErrors] = useState<{ firstName?: string; lastName?: string }>({});
  const [saving, setSaving] = useState(false);

  // Restore the saved values when the profile arrives after the first render.
  const loadedEmail = user?.email;
  // biome-ignore lint/correctness/useExhaustiveDependencies: keyed on loadedEmail on purpose — a refresh after saving must not overwrite in-progress edits
  useEffect(() => {
    if (!user) return;
    setFirstName(user.firstName);
    setLastName(user.lastName);
    setCountryCode(user.countryCode ?? '');
    setSubdivisionCode(user.subdivisionCode ?? '');
    setWeeklyHours(user.weeklyTargetHours);
    setWorkingDays(user.workingDays);
    // Keyed on the account so a refresh after saving does not overwrite edits.
  }, [loadedEmail]);

  const countries = useCountries();
  const subdivisions = useSubdivisions(countryCode || null);
  const subdivisionOptions = (subdivisions.data ?? []).map((s) => ({
    value: s.code,
    label: s.name,
  }));
  const showSubdivisions = !!countryCode && subdivisionOptions.length > 0;

  const toggleDay = (day: DayOfWeekName, checked: boolean) => {
    setWorkingDays((current) => (checked ? [...current, day] : current.filter((d) => d !== day)));
  };

  const onLanguageChange = async (next: Language) => {
    if (!user || next === language) return;
    try {
      await api.updateProfile({
        firstName: user.firstName,
        lastName: user.lastName,
        weeklyTargetHours: user.weeklyTargetHours,
        workingDays: user.workingDays,
        countryCode: user.countryCode,
        subdivisionCode: user.subdivisionCode,
        language: next,
      });
      // The refreshed user carries the new language; I18nProvider then remounts the tree.
      await refreshUser();
    } catch (error) {
      toast.error(errorMessage(error));
    }
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const nextErrors: typeof errors = {};
    if (!firstName.trim()) nextErrors.firstName = t('settings.profile.firstNameRequired');
    if (!lastName.trim()) nextErrors.lastName = t('settings.profile.lastNameRequired');
    setErrors(nextErrors);
    if (nextErrors.firstName || nextErrors.lastName) return;

    if (!isValidWeeklyHours(weeklyHours)) {
      toast.error(t('settings.profile.weeklyHoursInvalid'));
      return;
    }
    if (workingDays.length === 0) {
      toast.error(t('settings.profile.workingDaysRequired'));
      return;
    }

    setSaving(true);
    try {
      await api.updateProfile({
        firstName: firstName.trim(),
        lastName: lastName.trim(),
        weeklyTargetHours: weeklyHours,
        workingDays: DAYS_OF_WEEK.filter((d) => workingDays.includes(d)),
        countryCode: countryCode || null,
        subdivisionCode: showSubdivisions && subdivisionCode ? subdivisionCode : null,
      });
      toast.success(t('settings.profile.saved'), 3000);
      await Promise.all([refreshUser(), invalidateTimeData(queryClient)]);
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  return (
    <section className='card settings__section' aria-labelledby='settings-profile'>
      <h3 className='settings__heading' id='settings-profile'>
        {t('settings.profile.title')}
      </h3>
      <form className='form' onSubmit={onSubmit} noValidate>
        <TextField
          label={t('settings.profile.firstName')}
          value={firstName}
          onChange={(e) => setFirstName(e.target.value)}
          error={errors.firstName}
          autoComplete='given-name'
          required
        />
        <TextField
          label={t('settings.profile.lastName')}
          value={lastName}
          onChange={(e) => setLastName(e.target.value)}
          error={errors.lastName}
          autoComplete='family-name'
          required
        />
        <SelectField
          label={t('settings.profile.country')}
          value={countryCode}
          onChange={(e) => {
            setCountryCode(e.target.value);
            setSubdivisionCode('');
          }}
          options={(countries.data ?? []).map((c) => ({ value: c.code, label: c.name }))}
          placeholder={t('settings.profile.countryPlaceholder')}
          helperText={t('settings.profile.countryHelper')}
        />
        {showSubdivisions && (
          <SelectField
            label={t('settings.profile.subdivision')}
            value={subdivisionCode}
            onChange={(e) => setSubdivisionCode(e.target.value)}
            options={subdivisionOptions}
            placeholder={t('settings.profile.subdivisionPlaceholder')}
          />
        )}
        <SelectField
          label={t('settings.language.label')}
          value={language}
          onChange={(e) => void onLanguageChange(e.target.value as Language)}
          options={LANGUAGES.map((l) => ({ value: l, label: LANGUAGE_NAMES[l] }))}
        />
        <TextField
          label={t('settings.profile.email')}
          value={user?.email ?? ''}
          readOnly
          helperText={t('settings.profile.emailHelper')}
        />
        <NumberField
          label={t('settings.profile.weeklyHours')}
          value={weeklyHours}
          onChange={setWeeklyHours}
          min={0}
          max={80}
          step={0.5}
          inputStep={0.1}
          helperText={t('settings.profile.weeklyHoursHelper')}
        />
        <fieldset className='settings__group'>
          <legend className='field__label'>{t('settings.profile.workingDays')}</legend>
          <div className='day-chips'>
            {weekdayOrder(user?.firstDayOfWeek).map((i) => {
              const day = DAYS_OF_WEEK[i];
              return (
                <label key={day} className='day-chip'>
                  <input
                    type='checkbox'
                    aria-label={t(`settings.day.${day}`)}
                    checked={workingDays.includes(day)}
                    onChange={(e) => toggleDay(day, e.target.checked)}
                  />
                  <span aria-hidden='true'>{t(`settings.dayShort.${day}`)}</span>
                </label>
              );
            })}
          </div>
          <span className='field__helper'>{t('settings.profile.workingDaysHelper')}</span>
        </fieldset>
        <div className='settings__actions'>
          <Button type='submit' variant='primary' loading={saving}>
            {t('settings.profile.save')}
          </Button>
        </div>
      </form>
    </section>
  );
}
