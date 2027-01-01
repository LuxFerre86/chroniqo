/**
 * Month calendar grid: weekday heads, week headers and one card per day.
 * Owns the range-selection gesture — mouse drag across day cards (starting
 * immediately on press), or touch long-press followed by a drag. A chip near
 * the pointer shows the live range. The selection end tracks the pointer's
 * element boundary (pointerover) so it always matches the browser's own hover
 * state, with coordinate hit-testing as fallback and at release. A finished
 * selection of at least two days is reported via `onSelectRange`; a plain
 * click/tap is reported via `onOpenDay`.
 */

import type { MouseEvent as ReactMouseEvent, PointerEvent as ReactPointerEvent } from 'react';
import {
  type CSSProperties,
  Fragment,
  useCallback,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import type { DayOfWeekName, DaySummary } from '../../api/types';
import { translate, useT } from '../../i18n';
import { absenceCssKey } from '../../lib/absence';
import {
  daysInMonth,
  firstWeekdayIndex,
  formatMonthLabel,
  formatShortDate,
  isoOf,
  parseIsoDate,
  weekdayIndex,
  weekdayOrder,
  type YearMonth,
} from '../../lib/dates';
import { formatBalance, formatMinutes } from '../../lib/format';
import { type DateRange, normalizeRange, rangeDayCount } from './gridSelection';

const WEEKEND_INDICES = [5, 6];
const HEAT_FALLBACK_MINUTES = 480;
/** How long a finger must rest on a day before the selection starts. */
const LONG_PRESS_MS = 400;
/** Finger movement in px that cancels a pending long-press because the user is scrolling. */
const TOUCH_SLOP_PX = 10;

const weekdayName = (index: number) => translate(`month.weekday.${index}` as 'month.weekday.0');

function badgeClass(type: DaySummary['absenceType']): string {
  return `badge badge--${absenceCssKey(type)}`;
}

function DayCard({
  iso,
  day,
  today,
  selected,
}: {
  iso: string;
  day: DaySummary | undefined;
  today: string;
  selected: boolean;
}) {
  const { t } = useT();
  const dayNumber = Number(iso.slice(8, 10));
  const isToday = iso === today;
  const workday = day?.workday ?? false;
  const isFuture = iso > today;
  const worked = day?.workedMinutes ?? 0;
  const balance = day?.balanceMinutes ?? 0;
  const target = day?.targetMinutes ?? 0;
  const showTarget = isFuture && workday && target > 0 && worked === 0;
  const showWorked = !showTarget && worked > 0;
  const showBalance = !!day && !showTarget && (workday || balance > 0);
  const hasBadge = !!day?.absenceType && !!day.absenceLabel;

  const label = [
    formatShortDate(iso),
    hasBadge ? day?.absenceLabel : null,
    showTarget ? t('month.day.target', { value: formatMinutes(target) }) : null,
    showWorked ? t('month.day.worked', { value: formatMinutes(worked) }) : null,
    showBalance ? t('month.day.balance', { value: formatBalance(balance) }) : null,
  ]
    .filter(Boolean)
    .join(', ');

  const isEmpty = worked === 0 && !hasBadge && (isFuture || !workday);
  const isWeekend = WEEKEND_INDICES.includes(weekdayIndex(parseIsoDate(iso)));
  const classes = [
    'day',
    isToday ? 'day--today' : '',
    workday ? '' : 'day--off',
    isWeekend ? 'day--weekend' : '',
    isEmpty ? 'day--empty' : '',
    selected ? 'day--selected' : '',
  ]
    .filter(Boolean)
    .join(' ');
  const heat =
    !isFuture && worked > 0
      ? Math.min(1, worked / (target > 0 ? target : HEAT_FALLBACK_MINUTES))
      : 0;

  return (
    <button
      type='button'
      className={classes}
      aria-label={label}
      aria-current={isToday ? 'date' : undefined}
      data-date={iso}
      style={heat > 0 ? ({ '--heat': heat.toFixed(2) } as CSSProperties) : undefined}
    >
      <div className='day__date'>
        <span className='day__weekday'>{weekdayName(weekdayIndex(parseIsoDate(iso)))}</span>
        <span className='day__num'>{dayNumber}</span>
      </div>
      {hasBadge && (
        <span
          className={`day__badge ${badgeClass(day?.absenceType ?? null)}`}
          title={day?.absenceLabel ?? undefined}
        >
          {day?.absenceLabel}
        </span>
      )}
      {showTarget && (
        <div className='day__figures'>
          <span className='day__target'>
            {t('month.day.targetShort', { value: formatMinutes(target) })}
          </span>
        </div>
      )}
      {(showWorked || showBalance) && (
        <div className='day__figures'>
          {showWorked && <span className='day__worked'>{formatMinutes(worked)}</span>}
          {showBalance && (
            <span
              className={`day__balance ${balance >= 0 ? 'balance-positive' : 'balance-negative'}`}
            >
              {formatBalance(balance)}
            </span>
          )}
        </div>
      )}
    </button>
  );
}

function WeekHeader({
  ym,
  startDay,
  endDay,
  byDate,
}: {
  ym: YearMonth;
  startDay: number;
  endDay: number;
  byDate: Map<string, DaySummary>;
}) {
  let worked = 0;
  let target = 0;
  for (let d = startDay; d <= endDay; d++) {
    const day = byDate.get(isoOf(ym, d));
    worked += day?.workedMinutes ?? 0;
    target += day?.targetMinutes ?? 0;
  }
  const range =
    startDay === endDay
      ? formatShortDate(isoOf(ym, startDay))
      : `${formatShortDate(isoOf(ym, startDay))} – ${formatShortDate(isoOf(ym, endDay))}`;

  return (
    <div className='week-head'>
      <span className='week-head__range'>{range}</span>
      <span className='week-head__sum'>
        <strong>{formatMinutes(worked)}</strong> / {formatMinutes(target)}
      </span>
    </div>
  );
}

/** Mutable gesture state; React state only mirrors what needs rendering. */
interface Gesture {
  pointerId: number;
  active: boolean;
  /** ISO date of the day where the gesture began. */
  anchor: string;
  /** ISO date the selection currently reaches. */
  end: string;
  pointerType: string;
  startX: number;
  startY: number;
  timer: number;
  /** Chip position in viewport coordinates (the chip uses fixed positioning). */
  chipX: number;
  chipY: number;
  /** Swallows the click that follows a finished drag so it cannot reopen the dialog for a single day. */
  suppressClick: boolean;
}

const idleGesture: Gesture = {
  pointerId: -1,
  active: false,
  anchor: '',
  end: '',
  pointerType: '',
  startX: 0,
  startY: 0,
  timer: 0,
  chipX: 0,
  chipY: 0,
  suppressClick: false,
};

interface MonthGridProps {
  ym: YearMonth;
  firstDay: DayOfWeekName;
  byDate: Map<string, DaySummary>;
  today: string;
  /** Opens the entry dialog for a single activated (clicked/tapped) day. */
  onOpenDay: (iso: string) => void;
  /** Opens the entry dialog for a selected range of at least two days. */
  onSelectRange: (range: DateRange) => void;
}

export function MonthGrid({
  ym,
  firstDay,
  byDate,
  today,
  onOpenDay,
  onSelectRange,
}: MonthGridProps) {
  const [pending, setPending] = useState<DateRange | null>(null);
  const gridRef = useRef<HTMLElement | null>(null);
  const chipRef = useRef<HTMLDivElement | null>(null);
  const gesture = useRef<Gesture>({ ...idleGesture });
  // Latest callbacks for the window-level listeners, which are bound once.
  const onOpenDayRef = useRef(onOpenDay);
  const onSelectRangeRef = useRef(onSelectRange);
  onOpenDayRef.current = onOpenDay;
  onSelectRangeRef.current = onSelectRange;

  /** Stable identity is required: the listener is added and removed across renders. */
  const touchBlocker = useCallback((event: TouchEvent) => {
    // While selecting, the finger drags across the grid instead of scrolling the page.
    if (gesture.current.active) event.preventDefault();
  }, []);

  const clearTimer = useCallback(() => {
    if (gesture.current.timer !== 0) {
      window.clearTimeout(gesture.current.timer);
      gesture.current.timer = 0;
    }
  }, []);

  /** Day under the pointer, or null outside the grid's day cells (pads, week headers). */
  const dayFromPoint = useCallback(
    (x: number, y: number): string | null =>
      document.elementFromPoint(x, y)?.closest('[data-date]')?.getAttribute('data-date') ?? null,
    [],
  );

  const placeChip = useCallback(() => {
    const chip = chipRef.current;
    if (!chip) return;
    const g = gesture.current;
    // Centered above the pointer: the chip must never cover the day the user
    // is judging (and clamped so it stays on screen at the grid edges).
    const width = chip.offsetWidth || 0;
    const left = Math.min(Math.max(g.chipX, 8), Math.max(window.innerWidth - width - 8, 8));
    chip.style.left = `${left}px`;
    chip.style.top = `${g.chipY}px`;
  }, []);

  /** Offsets: centered above the mouse cursor, higher above the finger on touch. */
  const updateChip = useCallback(
    (x: number, y: number) => {
      const g = gesture.current;
      g.chipX = x - (chipRef.current?.offsetWidth ?? 0) / 2;
      g.chipY = y - (g.pointerType === 'touch' ? 56 : 44);
      placeChip();
    },
    [placeChip],
  );

  const beginSelection = useCallback(
    (iso: string) => {
      const g = gesture.current;
      g.active = true;
      g.end = iso;
      updateChip(g.startX, g.startY);
      setPending(normalizeRange(g.anchor, iso));
      if (g.pointerType === 'touch') {
        gridRef.current?.addEventListener('touchmove', touchBlocker, { passive: false });
        if ('vibrate' in navigator) navigator.vibrate(15);
      }
    },
    [touchBlocker, updateChip],
  );

  const endSelection = useCallback(
    (apply: boolean) => {
      const g = gesture.current;
      clearTimer();
      gridRef.current?.removeEventListener('touchmove', touchBlocker);
      const range = g.active ? normalizeRange(g.anchor, g.end) : null;
      g.active = false;
      g.pointerId = -1;
      g.anchor = '';
      g.end = '';
      setPending(null);
      if (apply && range && rangeDayCount(range) >= 2) {
        // The browser may still deliver a click for this gesture; swallow it.
        g.suppressClick = true;
        window.setTimeout(() => {
          g.suppressClick = false;
        }, 0);
        onSelectRangeRef.current(range);
      }
    },
    [touchBlocker, clearTimer],
  );

  const handlePointerDown = (event: ReactPointerEvent) => {
    const g = gesture.current;
    if (event.button !== 0 || g.active || g.timer !== 0) return; // no extra fingers or buttons
    const iso = (event.target as HTMLElement).closest('[data-date]')?.getAttribute('data-date');
    if (!iso) return;
    g.pointerId = event.pointerId;
    g.pointerType = event.pointerType;
    g.anchor = iso;
    g.startX = event.clientX;
    g.startY = event.clientY;
    g.suppressClick = false;
    if (event.pointerType === 'touch') {
      g.timer = window.setTimeout(() => {
        g.timer = 0;
        beginSelection(iso);
      }, LONG_PRESS_MS);
      return;
    }
    // Mouse/pen: the selection starts immediately so the pressed day is visibly part of it.
    beginSelection(iso);
  };

  useEffect(() => {
    const onMove = (event: PointerEvent) => {
      const g = gesture.current;
      if (event.pointerId !== g.pointerId) return;
      if (!g.active) {
        // Touch only: moving before the long-press fired means scrolling, not selecting.
        if (g.timer !== 0) {
          const dx = event.clientX - g.startX;
          const dy = event.clientY - g.startY;
          if (dx * dx + dy * dy > TOUCH_SLOP_PX * TOUCH_SLOP_PX) clearTimer();
        }
        return;
      }
      updateChip(event.clientX, event.clientY);
      const iso = dayFromPoint(event.clientX, event.clientY);
      if (iso && iso !== g.end) {
        g.end = iso;
        setPending(normalizeRange(g.anchor, iso));
      }
    };
    const onUp = (event: PointerEvent) => {
      const g = gesture.current;
      if (event.pointerId !== g.pointerId) return;
      if (g.active) {
        // The day under the pointer at release counts, even if the last move event was missed.
        const iso = dayFromPoint(event.clientX, event.clientY);
        if (iso) g.end = iso;
      }
      endSelection(true);
    };
    const onCancel = (event: PointerEvent) => {
      if (event.pointerId !== gesture.current.pointerId) return;
      endSelection(false);
    };
    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
    window.addEventListener('pointercancel', onCancel);
    return () => {
      window.removeEventListener('pointermove', onMove);
      window.removeEventListener('pointerup', onUp);
      window.removeEventListener('pointercancel', onCancel);
      clearTimer();
      gridRef.current?.removeEventListener('touchmove', touchBlocker);
    };
    // All dependencies are stable (useCallback + refs): the listeners bind once per mount.
  }, [touchBlocker, clearTimer, dayFromPoint, beginSelection, endSelection, updateChip]);

  // A selection never spans months: drop any in-flight gesture when the grid shows another month.
  useEffect(() => {
    endSelection(false);
  }, [ym.year, ym.month, endSelection]);

  // Place the chip right when it mounts; later positions are written directly on pointermove.
  useLayoutEffect(() => {
    if (pending) placeChip();
  }, [pending, placeChip]);

  const handleClick = (event: ReactMouseEvent) => {
    if (gesture.current.suppressClick) {
      gesture.current.suppressClick = false;
      return;
    }
    const iso = (event.target as HTMLElement).closest('[data-date]')?.getAttribute('data-date');
    if (iso) onOpenDayRef.current(iso);
  };

  const handlePointerOver = (event: ReactPointerEvent) => {
    const g = gesture.current;
    if (!g.active || event.pointerId !== g.pointerId) return;
    // Element boundary instead of coordinates: the selection end must switch in
    // the same instant the browser's hover state does, or the highlight lags
    // behind what the user sees as "the cursor is on this day".
    const iso = (event.target as HTMLElement).closest('[data-date]')?.getAttribute('data-date');
    if (iso && iso !== g.end) {
      g.end = iso;
      setPending(normalizeRange(g.anchor, iso));
    }
  };

  const handleContextMenu = (event: ReactMouseEvent) => {
    // A long-press may surface the browser menu instead of continuing the drag.
    if (gesture.current.active) event.preventDefault();
  };

  const total = daysInMonth(ym);
  const leading = firstWeekdayIndex(ym, firstDay);
  const headerOrder = weekdayOrder(firstDay);

  return (
    // biome-ignore lint/a11y/useKeyWithClickEvents: the day cards inside are real buttons — keyboard activation bubbles here as a click
    <section
      ref={gridRef}
      className={['cal', pending ? 'cal--selecting' : ''].filter(Boolean).join(' ')}
      aria-label={formatMonthLabel(ym)}
      onPointerDown={handlePointerDown}
      onPointerOver={handlePointerOver}
      onClick={handleClick}
      onContextMenu={handleContextMenu}
    >
      {headerOrder.map((weekday) => (
        <div
          key={weekday}
          className={`cal__head${WEEKEND_INDICES.includes(weekday) ? ' cal__head--weekend' : ''}`}
          aria-hidden='true'
        >
          {weekdayName(weekday)}
        </div>
      ))}
      {Array.from({ length: leading }, (_, i) => `pad-${i}`).map((pad) => (
        <div key={pad} className='cal__pad' aria-hidden='true' />
      ))}
      {Array.from({ length: total }, (_, i) => {
        const iso = isoOf(ym, i + 1);
        const weekStart = i === 0 || (leading + i) % 7 === 0;
        return (
          <Fragment key={iso}>
            {weekStart && (
              <WeekHeader
                ym={ym}
                startDay={i + 1}
                endDay={Math.min(total, i + 7 - ((leading + i) % 7))}
                byDate={byDate}
              />
            )}
            <DayCard
              iso={iso}
              day={byDate.get(iso)}
              today={today}
              selected={!!pending && iso >= pending.start && iso <= pending.end}
            />
          </Fragment>
        );
      })}
      {pending && (
        <div ref={chipRef} className='cal-chip' aria-hidden='true'>
          {pending.start === pending.end
            ? formatShortDate(pending.start)
            : `${formatShortDate(pending.start)} – ${formatShortDate(pending.end)}`}
        </div>
      )}
    </section>
  );
}
