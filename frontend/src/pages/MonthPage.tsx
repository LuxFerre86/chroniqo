import { useQuery } from '@tanstack/react-query';
import { useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router';
import { api } from '../api/endpoints';
import type { AbsenceType, DaySummary } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { Button } from '../components/Button';
import type { DateRange } from '../components/calendar/gridSelection';
import { MonthGrid } from '../components/calendar/MonthGrid';
import { SelectField } from '../components/fields';
import { Icon } from '../components/Icon';
import { Modal } from '../components/Modal';
import { TimeEntryDialog } from '../components/time-entry/TimeEntryDialog';
import { translate, useT } from '../i18n';
import { absenceCssKey, getAbsenceTypes } from '../lib/absence';
import {
  addMonths,
  currentYearMonth,
  formatMonthLabel,
  sameMonth,
  todayIso,
  type YearMonth,
} from '../lib/dates';
import { formatBalance, formatMinutes } from '../lib/format';
import { queryKeys } from '../lib/queries';
import '../styles/month.css';

const shortMonths = () =>
  Array.from({ length: 12 }, (_, i) => translate(`month.short.${i + 1}` as 'month.short.1'));
const absenceLegend = (): { type: DaySummary['absenceType']; label: string }[] => [
  { type: 'HOLIDAY', label: translate('month.holiday') },
  ...getAbsenceTypes().map(({ type, label }) => ({ type, label })),
];
const MIN_YEAR = 2000;
const MAX_YEAR = 2050;

interface Totals {
  target: number;
  worked: number;
  balance: number;
}

/** Which day/range the entry dialog opens with; absent while it is closed. */
interface DialogRequest {
  date: string;
  initialAbsence?: AbsenceType;
  initialRange?: DateRange;
}

/** Sums all days up to and including today; `month` limits the sum to a single month (1-12). */
function totalsFor(days: DaySummary[], today: string, month?: number): Totals {
  let target = 0;
  let worked = 0;
  for (const day of days) {
    if (day.date > today) continue;
    if (month !== undefined && Number(day.date.slice(5, 7)) !== month) continue;
    target += day.targetMinutes;
    worked += day.workedMinutes;
  }
  return { target, worked, balance: worked - target };
}

/** Reads YYYY-MM (e.g. from the yearly overview); invalid or out-of-range values are ignored. */
function parseMonthParam(value: string | null): YearMonth | null {
  const match = /^(\d{4})-(\d{2})$/.exec(value ?? '');
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]);
  return year >= MIN_YEAR && year <= MAX_YEAR && month >= 1 && month <= 12 ? { year, month } : null;
}

function StatSection({
  kind,
  label,
  value,
  tone,
  sub,
  hint,
}: {
  kind: 'target' | 'worked' | 'balance';
  label: string;
  value: string;
  tone?: 'positive' | 'negative';
  sub?: { label: string; value: string; tone: 'positive' | 'negative' };
  hint?: string;
}) {
  return (
    <div className={`month-stat month-stat--${kind}`}>
      <div className='month-stat__label'>{label}</div>
      <div className='month-stat__value'>
        <span className={`month-stat__month${tone ? ` is-${tone}` : ''}`}>{value}</span>
      </div>
      {hint && <div className='month-stat__sub'>{hint}</div>}
      {sub && (
        <div className='month-stat__sub'>
          {sub.label} <span className={`is-${sub.tone}`}>{sub.value}</span>
        </div>
      )}
    </div>
  );
}

function MonthPicker({
  open,
  selected,
  onSelect,
  onClose,
}: {
  open: boolean;
  selected: YearMonth;
  onSelect: (ym: YearMonth) => void;
  onClose: () => void;
}) {
  const { t } = useT();
  const [year, setYear] = useState(selected.year);
  const current = currentYearMonth();

  useEffect(() => {
    if (open) setYear(selected.year);
  }, [open, selected.year]);

  const years = useMemo(() => {
    const from = Math.min(MIN_YEAR, selected.year, current.year);
    const to = Math.max(MAX_YEAR, selected.year, current.year);
    return Array.from({ length: to - from + 1 }, (_, i) => {
      const value = String(from + i);
      return { value, label: value };
    });
  }, [selected.year, current.year]);

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={t('month.picker.title')}
      narrow
      closeOnBackdrop
      footer={
        <Button variant='tertiary' onClick={onClose}>
          {t('month.picker.close')}
        </Button>
      }
    >
      <div className='month-picker'>
        <SelectField
          label={t('month.picker.year')}
          value={String(year)}
          options={years}
          onChange={(e) => setYear(Number(e.target.value))}
        />
        <div className='month-picker__grid'>
          {shortMonths().map((name, i) => {
            const ym = { year, month: i + 1 };
            const isSelected = sameMonth(ym, selected);
            const isCurrent = sameMonth(ym, current);
            return (
              <Button
                key={name}
                variant={isSelected ? 'primary' : isCurrent ? 'outlined' : 'tertiary'}
                className={isCurrent && !isSelected ? 'btn--current' : undefined}
                aria-pressed={isSelected}
                onClick={() => onSelect(ym)}
              >
                {name}
              </Button>
            );
          })}
        </div>
      </div>
    </Modal>
  );
}

export function MonthPage() {
  const { t } = useT();
  const { user } = useAuth();
  const [searchParams] = useSearchParams();
  const [ym, setYm] = useState<YearMonth>(
    () => parseMonthParam(searchParams.get('month')) ?? currentYearMonth(),
  );
  const [pickerOpen, setPickerOpen] = useState(false);
  const [dialog, setDialog] = useState<DialogRequest | null>(null);

  useEffect(() => {
    document.title = t('month.pageTitle');
  }, [t]);

  const from = `${ym.year}-01-01`;
  const to = `${ym.year}-12-31`;
  const { data, isPending, isError, refetch } = useQuery({
    queryKey: queryKeys.summary(from, to),
    queryFn: () => api.getSummary(from, to),
  });

  const today = todayIso();
  const current = currentYearMonth();

  const byDate = useMemo(() => new Map((data ?? []).map((d) => [d.date, d])), [data]);
  const monthTotals = useMemo(
    () => totalsFor(data ?? [], today, ym.month),
    [data, today, ym.month],
  );
  const yearTotals = useMemo(() => totalsFor(data ?? [], today), [data, today]);

  const legend = useMemo(() => {
    const prefix = `0${ym.month}`.slice(-2);
    const present = new Set(
      (data ?? []).filter((d) => d.date.slice(5, 7) === prefix).map((d) => d.absenceType),
    );
    return absenceLegend().filter((item) => present.has(item.type));
  }, [data, ym.month, t]);

  const firstDay = user?.firstDayOfWeek ?? 'MONDAY';
  const isFutureMonth = ym.year * 12 + ym.month > current.year * 12 + current.month;
  const hint = sameMonth(ym, current)
    ? t('month.hint.current')
    : isFutureMonth
      ? t('month.hint.future')
      : t('month.hint.full');
  const tone = (n: number) => (n >= 0 ? 'positive' : 'negative');

  const selectMonth = (next: YearMonth) => {
    setYm(next);
    setPickerOpen(false);
  };

  const openDay = (iso: string) => setDialog({ date: iso });
  const openVacationRange = (range: DateRange) =>
    setDialog({ date: range.start, initialAbsence: 'VACATION', initialRange: range });

  return (
    <div className='page month'>
      <div className='month-nav'>
        <span aria-hidden='true' />
        <div className='month-nav__group'>
          <Button icon aria-label={t('month.prev')} onClick={() => setYm((v) => addMonths(v, -1))}>
            <Icon name='chevron-left' />
          </Button>
          <Button
            className='month-nav__label'
            aria-haspopup='dialog'
            onClick={() => setPickerOpen(true)}
          >
            {formatMonthLabel(ym)}
          </Button>
          <Button icon aria-label={t('month.next')} onClick={() => setYm((v) => addMonths(v, 1))}>
            <Icon name='chevron-right' />
          </Button>
        </div>
        <div className='month-nav__today-slot'>
          {!sameMonth(ym, current) && (
            <Button
              variant='outlined'
              small
              className='month-nav__today'
              onClick={() => setYm(current)}
            >
              {t('month.today')}
            </Button>
          )}
        </div>
      </div>

      {isPending ? (
        <div className='centered-state' role='status'>
          <span className='spinner' aria-hidden='true' />
          {t('month.loading')}
        </div>
      ) : isError ? (
        <div>
          <div className='notice notice--error' role='alert'>
            {t('month.loadError')}
          </div>
          <p>
            <Button onClick={() => void refetch()}>{t('month.retry')}</Button>
          </p>
        </div>
      ) : (
        <>
          <section className='card month-stats' aria-label={t('month.stats')}>
            <StatSection
              kind='target'
              label={t('month.target')}
              value={formatMinutes(monthTotals.target)}
              hint={hint}
            />
            <StatSection
              kind='worked'
              label={t('month.worked')}
              value={formatMinutes(monthTotals.worked)}
              hint={hint}
            />
            <StatSection
              kind='balance'
              label={t('month.balance')}
              value={formatBalance(monthTotals.balance)}
              tone={tone(monthTotals.balance)}
              sub={{
                label: t('month.year', { year: ym.year }),
                value: formatBalance(yearTotals.balance),
                tone: tone(yearTotals.balance),
              }}
            />
          </section>

          <MonthGrid
            ym={ym}
            firstDay={firstDay}
            byDate={byDate}
            today={today}
            onOpenDay={openDay}
            onSelectRange={openVacationRange}
          />

          {legend.length > 0 && (
            <ul className='cal-legend' aria-label={t('month.legend')}>
              {legend.map((item) => (
                <li key={item.type} className='cal-legend__item'>
                  <span
                    className={`cal-legend__dot badge--${absenceCssKey(item.type)}`}
                    aria-hidden='true'
                  />
                  {item.label}
                </li>
              ))}
            </ul>
          )}
        </>
      )}

      <MonthPicker
        open={pickerOpen}
        selected={ym}
        onSelect={selectMonth}
        onClose={() => setPickerOpen(false)}
      />
      <TimeEntryDialog
        date={dialog?.date ?? null}
        initialAbsence={dialog?.initialAbsence}
        initialRange={dialog?.initialRange}
        onClose={() => setDialog(null)}
      />
    </div>
  );
}
