/**
 * Bridge-day suggestions for one vacation year: ranges where few vacation
 * days create a long continuous free period. The year can be switched to plan
 * ahead (e.g. the next calendar year). Adopting a suggestion hands the date
 * range to the parent so it can open the absence dialog prefilled.
 */

import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { api } from '../../api/endpoints';
import type { BridgeDaySuggestion } from '../../api/types';
import { useT } from '../../i18n';
import { formatShortDate, todayIso } from '../../lib/dates';
import { queryKeys } from '../../lib/queries';
import { Button } from '../Button';
import { Icon } from '../Icon';
import { Modal } from '../Modal';
import '../../styles/bridge.css';

/** Upper bound of the backend's year validation. */
const MAX_YEAR = 2100;

/** A suggested absence range in ISO dates. */
export interface BridgeDayRange {
  start: string;
  end: string;
}

interface BridgeDayDialogProps {
  /** Year the dialog opens with (the vacation card's year). */
  year: number;
  onClose: () => void;
  /** Opens the absence dialog with the suggestion's date range. */
  onAdopt: (range: BridgeDayRange) => void;
}

export function BridgeDayDialog({ year: initialYear, onClose, onAdopt }: BridgeDayDialogProps) {
  const { t } = useT();
  const currentYear = Number(todayIso().slice(0, 4));
  const [year, setYear] = useState(initialYear);
  const { data, isPending, isError, refetch, isFetching } = useQuery({
    queryKey: queryKeys.bridgeDays(year),
    queryFn: () => api.getBridgeDays(year),
  });

  const suggestions = data ?? [];

  return (
    <Modal
      open
      onClose={onClose}
      title={t('dashboard.bridge.title')}
      footer={
        <Button variant='tertiary' onClick={onClose}>
          {t('entry.close')}
        </Button>
      }
    >
      <div className='bridge-nav'>
        <Button
          icon
          aria-label={t('year.prev')}
          disabled={year <= currentYear}
          onClick={() => setYear((y) => y - 1)}
        >
          <Icon name='chevron-left' />
        </Button>
        <h2 className='bridge-nav__label'>{year}</h2>
        <Button
          icon
          aria-label={t('year.next')}
          disabled={year >= MAX_YEAR}
          onClick={() => setYear((y) => y + 1)}
        >
          <Icon name='chevron-right' />
        </Button>
        {year !== currentYear && (
          <Button variant='outlined' small onClick={() => setYear(currentYear)}>
            {t('year.current')}
          </Button>
        )}
      </div>
      <p className='bridge-hint'>{t('dashboard.bridge.hint')}</p>
      {isPending ? (
        <div className='dialog-loading' role='status'>
          <span className='spinner' aria-hidden='true' />
          {t('dashboard.bridge.loading')}
        </div>
      ) : isError ? (
        <div className='bridge-error'>
          <div className='notice notice--error' role='alert'>
            {t('dashboard.bridge.loadError')}
          </div>
          <Button variant='tertiary' onClick={() => void refetch()} disabled={isFetching}>
            {t('dashboard.retry')}
          </Button>
        </div>
      ) : suggestions.length === 0 ? (
        <p className='dialog-empty'>{t('dashboard.bridge.empty', { year })}</p>
      ) : (
        <ul className='bridge-list'>
          {suggestions.map((suggestion) => (
            <SuggestionRow
              key={`${suggestion.startDate}|${suggestion.endDate}`}
              suggestion={suggestion}
              onAdopt={onAdopt}
            />
          ))}
        </ul>
      )}
    </Modal>
  );
}

function SuggestionRow({
  suggestion,
  onAdopt,
}: {
  suggestion: BridgeDaySuggestion;
  onAdopt: (range: BridgeDayRange) => void;
}) {
  const { t, tp } = useT();
  const range: BridgeDayRange = { start: suggestion.startDate, end: suggestion.endDate };
  return (
    <li
      className={['bridge-suggestion', suggestion.bookable ? '' : 'bridge-suggestion--blocked']
        .filter(Boolean)
        .join(' ')}
    >
      <div className='bridge-suggestion__main'>
        <div className='bridge-suggestion__range'>
          {range.start === range.end
            ? formatShortDate(range.start)
            : `${formatShortDate(range.start)} – ${formatShortDate(range.end)}`}
        </div>
        {suggestion.holidayNames.length > 0 && (
          <div className='bridge-suggestion__names'>{suggestion.holidayNames.join(' · ')}</div>
        )}
        <div className='bridge-suggestion__effect'>
          {t('dashboard.bridge.effect', {
            cost: tp('dashboard.bridge.cost', suggestion.vacationDays),
            free: tp('dashboard.bridge.yield', suggestion.freeDays),
          })}
        </div>
        {!suggestion.bookable && (
          <div className='bridge-suggestion__warn'>{t('dashboard.bridge.notBookable')}</div>
        )}
      </div>
      <Button
        variant='primary'
        small
        onClick={() => onAdopt(range)}
        disabled={!suggestion.bookable}
      >
        {t('dashboard.bridge.adopt')}
      </Button>
    </li>
  );
}
