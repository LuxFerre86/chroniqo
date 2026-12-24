import type { AbsenceType } from '../../api/types';
import { useT } from '../../i18n';
import { getAbsenceTypes } from '../../lib/absence';
import { SelectField, TextField } from '../fields';
import type { Mode } from './dialogLogic';

interface AbsencePanelProps {
  mode: Mode;
  absenceStart: string;
  absenceEnd: string;
  onTypeChange: (type: AbsenceType) => void;
  onStartChange: (value: string) => void;
  onEndChange: (value: string) => void;
}

/** Type select plus date range for booking an absence. */
export function AbsencePanel({
  mode,
  absenceStart,
  absenceEnd,
  onTypeChange,
  onStartChange,
  onEndChange,
}: AbsencePanelProps) {
  const { t } = useT();
  return (
    <section className='dialog-panel' aria-label={t('entry.absence')}>
      <h3 className='dialog-panel__title'>{t('entry.absence')}</h3>
      <p className='dialog-panel__hint'>
        {getAbsenceTypes().find((a) => a.type === mode)?.hint ?? t('entry.absence.hint')}
      </p>
      <div className='dialog-grid dialog-grid--absence'>
        <SelectField
          className='dialog-grid__full'
          label={t('entry.type')}
          value={mode}
          options={getAbsenceTypes().map((a) => ({ value: a.type, label: a.label }))}
          onChange={(e) => onTypeChange(e.target.value as AbsenceType)}
        />
        <TextField
          label={t('entry.startDate')}
          type='date'
          required
          value={absenceStart}
          onChange={(e) => onStartChange(e.target.value)}
        />
        <TextField
          label={t('entry.endDate')}
          type='date'
          value={absenceEnd}
          onChange={(e) => onEndChange(e.target.value)}
        />
      </div>
    </section>
  );
}
