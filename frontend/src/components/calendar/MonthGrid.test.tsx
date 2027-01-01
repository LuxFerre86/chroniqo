import { act, fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { DaySummary } from '../../api/types';
import { setActiveLanguage } from '../../i18n';
import type { YearMonth } from '../../lib/dates';
import { MonthGrid } from './MonthGrid';

const day = (date: string, overrides: Partial<DaySummary> = {}): DaySummary => ({
  date,
  workday: true,
  workedMinutes: 0,
  targetMinutes: 468,
  balanceMinutes: -468,
  absenceType: null,
  absenceLabel: null,
  ...overrides,
});

const DAYS: DaySummary[] = [
  day('2026-11-02', { workedMinutes: 410, balanceMinutes: -58 }),
  day('2026-11-03', { workedMinutes: 468, balanceMinutes: 0 }),
  day('2026-11-04'),
  day('2026-11-07', { workday: false, targetMinutes: 0, balanceMinutes: 0 }),
  day('2026-11-11', {
    workday: false,
    targetMinutes: 0,
    balanceMinutes: 0,
    absenceType: 'HOLIDAY',
    absenceLabel: 'St. Martin',
  }),
  day('2026-11-14'),
];

const NOVEMBER: YearMonth = { year: 2026, month: 11 };

function renderGrid(ym: YearMonth = NOVEMBER) {
  const onOpenDay = vi.fn();
  const onSelectRange = vi.fn();
  const view = render(
    <MonthGrid
      ym={ym}
      firstDay='MONDAY'
      byDate={new Map(DAYS.map((d) => [d.date, d]))}
      today='2026-11-14'
      onOpenDay={onOpenDay}
      onSelectRange={onSelectRange}
    />,
  );
  return { ...view, onOpenDay, onSelectRange };
}

const cell = (iso: string, container: HTMLElement) =>
  container.querySelector(`[data-date='${iso}']`) as HTMLElement;

const selectedDays = (container: HTMLElement) =>
  Array.from(container.querySelectorAll('.day--selected')).map((el) =>
    el.getAttribute('data-date'),
  );

/** jsdom has no elementFromPoint: map clientX to the day cards (10 px per day of the month). */
const xOf = (iso: string) => Number(iso.slice(8, 10)) * 10;

function showDayAt(container: HTMLElement) {
  elementFromPoint.mockImplementation((x: number) => {
    const dayOfMonth = Math.round(x / 10);
    if (dayOfMonth < 1) return null;
    return (
      container.querySelector(`[data-date='2026-11-${String(dayOfMonth).padStart(2, '0')}']`) ??
      null
    );
  });
}

const originalElementFromPoint = document.elementFromPoint;
const elementFromPoint = vi.fn<(x: number, y: number) => Element | null>();

const mouse = { pointerId: 1, pointerType: 'mouse', button: 0 };
const touch = { pointerId: 1, pointerType: 'touch', button: 0 };

describe('MonthGrid', () => {
  beforeEach(() => {
    document.elementFromPoint = elementFromPoint as typeof document.elementFromPoint;
  });

  afterEach(() => {
    document.elementFromPoint = originalElementFromPoint;
    vi.useRealTimers();
    vi.clearAllMocks();
    setActiveLanguage('en');
  });

  it('renders day cards with their date and week headers', () => {
    const { container } = renderGrid();

    expect(container.querySelectorAll('.day')).toHaveLength(30);
    expect(screen.getByRole('button', { name: /^02\/11\/2026/ })).toHaveAttribute(
      'data-date',
      '2026-11-02',
    );
    expect(container.querySelectorAll('.week-head')).toHaveLength(6);
  });

  it('opens a single day on click, pointer or keyboard without a range', async () => {
    const user = userEvent.setup();
    const { container, onOpenDay, onSelectRange } = renderGrid();

    await user.click(cell('2026-11-02', container));
    expect(onOpenDay).toHaveBeenCalledWith('2026-11-02');
    expect(onSelectRange).not.toHaveBeenCalled();

    cell('2026-11-03', container).focus();
    await user.keyboard('{Enter}');
    expect(onOpenDay).toHaveBeenCalledWith('2026-11-03');
  });

  it('selects a range with a mouse drag and reports it', () => {
    const { container, onOpenDay, onSelectRange } = renderGrid();
    showDayAt(container);

    // The selection starts immediately: the pressed day is visibly part of it.
    fireEvent.pointerDown(cell('2026-11-02', container), { ...mouse, clientX: xOf('2026-11-02') });
    expect(selectedDays(container)).toEqual(['2026-11-02']);

    fireEvent.pointerMove(window, { ...mouse, clientX: xOf('2026-11-03') });
    expect(selectedDays(container)).toEqual(['2026-11-02', '2026-11-03']);

    fireEvent.pointerMove(window, { ...mouse, clientX: xOf('2026-11-04') });
    expect(selectedDays(container)).toEqual(['2026-11-02', '2026-11-03', '2026-11-04']);

    fireEvent.pointerUp(window, { ...mouse, clientX: xOf('2026-11-04') });
    expect(onSelectRange).toHaveBeenCalledTimes(1);
    expect(onSelectRange).toHaveBeenCalledWith({ start: '2026-11-02', end: '2026-11-04' });
    expect(onOpenDay).not.toHaveBeenCalled();
    expect(selectedDays(container)).toEqual([]);
  });

  it('normalizes a reversed drag', () => {
    const { container, onSelectRange } = renderGrid();
    showDayAt(container);

    fireEvent.pointerDown(cell('2026-11-04', container), { ...mouse, clientX: xOf('2026-11-04') });
    fireEvent.pointerMove(window, { ...mouse, clientX: xOf('2026-11-02') });
    expect(selectedDays(container)).toEqual(['2026-11-02', '2026-11-03', '2026-11-04']);

    fireEvent.pointerUp(window, { ...mouse, clientX: xOf('2026-11-02') });
    expect(onSelectRange).toHaveBeenCalledWith({ start: '2026-11-02', end: '2026-11-04' });
  });

  it('keeps the last day when the pointer crosses gaps mid-drag', () => {
    const { container, onSelectRange } = renderGrid();
    showDayAt(container);

    fireEvent.pointerDown(cell('2026-11-02', container), { ...mouse, clientX: xOf('2026-11-02') });
    fireEvent.pointerMove(window, { ...mouse, clientX: xOf('2026-11-03') });
    expect(selectedDays(container)).toEqual(['2026-11-02', '2026-11-03']);

    // A week header or pad cell has no data-date; the selection stays where it was.
    fireEvent.pointerMove(window, { ...mouse, clientX: 2 });
    expect(selectedDays(container)).toEqual(['2026-11-02', '2026-11-03']);

    fireEvent.pointerMove(window, { ...mouse, clientX: xOf('2026-11-04') });
    fireEvent.pointerUp(window, { ...mouse, clientX: xOf('2026-11-04') });
    expect(onSelectRange).toHaveBeenCalledWith({ start: '2026-11-02', end: '2026-11-04' });
  });

  it('uses the day under the pointer at release as the end of the range', () => {
    const { container, onSelectRange } = renderGrid();
    showDayAt(container);

    fireEvent.pointerDown(cell('2026-11-02', container), { ...mouse, clientX: xOf('2026-11-02') });
    fireEvent.pointerMove(window, { ...mouse, clientX: xOf('2026-11-03') });
    // The release lands on the next day without an intervening move event.
    fireEvent.pointerUp(window, { ...mouse, clientX: xOf('2026-11-04') });
    expect(onSelectRange).toHaveBeenCalledWith({ start: '2026-11-02', end: '2026-11-04' });
  });

  it('shows the live range in a chip that follows the pointer', () => {
    const { container, onSelectRange } = renderGrid();
    showDayAt(container);

    fireEvent.pointerDown(cell('2026-11-02', container), { ...mouse, clientX: xOf('2026-11-02') });
    expect(document.querySelector('.cal-chip')).toHaveTextContent('02/11/2026');

    fireEvent.pointerMove(window, { ...mouse, clientX: xOf('2026-11-04') });
    expect(document.querySelector('.cal-chip')).toHaveTextContent('02/11/2026 – 04/11/2026');

    fireEvent.pointerUp(window, { ...mouse, clientX: xOf('2026-11-04') });
    expect(document.querySelector('.cal-chip')).toBeNull();
    expect(onSelectRange).toHaveBeenCalledWith({ start: '2026-11-02', end: '2026-11-04' });
  });

  it('extends the selection on pointerover so it matches the hover state', () => {
    const { container, onSelectRange } = renderGrid();
    showDayAt(container);

    fireEvent.pointerDown(cell('2026-11-02', container), { ...mouse, clientX: xOf('2026-11-02') });
    // A move that lands in the gap delivers no coordinate signal...
    fireEvent.pointerMove(window, { ...mouse, clientX: 2 });
    expect(selectedDays(container)).toEqual(['2026-11-02']);
    // ...while the element boundary signal extends the selection like the hover does.
    fireEvent.pointerOver(cell('2026-11-04', container), { ...mouse });
    expect(selectedDays(container)).toEqual(['2026-11-02', '2026-11-03', '2026-11-04']);

    fireEvent.pointerUp(window, { ...mouse, clientX: xOf('2026-11-04') });
    expect(onSelectRange).toHaveBeenCalledWith({ start: '2026-11-02', end: '2026-11-04' });
  });

  it('suppresses the trailing click after a range selection but not the next one', async () => {
    const { container, onOpenDay, onSelectRange } = renderGrid();
    showDayAt(container);

    fireEvent.pointerDown(cell('2026-11-02', container), { ...mouse, clientX: xOf('2026-11-02') });
    fireEvent.pointerMove(window, { ...mouse, clientX: xOf('2026-11-04') });
    fireEvent.pointerUp(window, { ...mouse, clientX: xOf('2026-11-04') });
    fireEvent.click(cell('2026-11-03', container));
    expect(onOpenDay).not.toHaveBeenCalled();
    expect(onSelectRange).toHaveBeenCalledTimes(1);

    // The suppression only lasts for the gesture that produced it.
    await act(() => new Promise((resolve) => setTimeout(resolve, 0)));
    fireEvent.click(cell('2026-11-02', container));
    expect(onOpenDay).toHaveBeenCalledWith('2026-11-02');
  });

  it('starts a touch selection only after a long-press and reports the dragged range', () => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    const { container, onOpenDay, onSelectRange } = renderGrid();
    showDayAt(container);

    fireEvent.pointerDown(cell('2026-11-02', container), { ...touch, clientX: xOf('2026-11-02') });
    act(() => vi.advanceTimersByTime(399));
    expect(selectedDays(container)).toEqual([]);

    act(() => vi.advanceTimersByTime(1));
    expect(selectedDays(container)).toEqual(['2026-11-02']);

    fireEvent.pointerMove(window, { ...touch, clientX: xOf('2026-11-04') });
    expect(selectedDays(container)).toEqual(['2026-11-02', '2026-11-03', '2026-11-04']);

    fireEvent.pointerUp(window, { ...touch, clientX: xOf('2026-11-04') });
    expect(onSelectRange).toHaveBeenCalledWith({ start: '2026-11-02', end: '2026-11-04' });
    expect(onOpenDay).not.toHaveBeenCalled();
  });

  it('lets scrolling win when the finger moves before the long-press fired', () => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    const { container, onOpenDay, onSelectRange } = renderGrid();

    fireEvent.pointerDown(cell('2026-11-02', container), { ...touch, clientX: xOf('2026-11-02') });
    fireEvent.pointerMove(window, { ...touch, clientX: xOf('2026-11-02') + 100 });
    act(() => vi.advanceTimersByTime(1000));

    expect(selectedDays(container)).toEqual([]);
    expect(onSelectRange).not.toHaveBeenCalled();
    expect(onOpenDay).not.toHaveBeenCalled();
  });

  it('opens a single day after a long-press without dragging', () => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    const { container, onOpenDay, onSelectRange } = renderGrid();

    fireEvent.pointerDown(cell('2026-11-02', container), { ...touch, clientX: xOf('2026-11-02') });
    act(() => vi.advanceTimersByTime(400));
    fireEvent.pointerUp(window, { ...touch, clientX: xOf('2026-11-02') });
    fireEvent.click(cell('2026-11-02', container));

    expect(onOpenDay).toHaveBeenCalledWith('2026-11-02');
    expect(onSelectRange).not.toHaveBeenCalled();
  });

  it('discards the selection on pointercancel', () => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    const { container, onSelectRange } = renderGrid();
    showDayAt(container);

    fireEvent.pointerDown(cell('2026-11-02', container), { ...touch, clientX: xOf('2026-11-02') });
    act(() => vi.advanceTimersByTime(400));
    fireEvent.pointerMove(window, { ...touch, clientX: xOf('2026-11-03') });
    fireEvent.pointerCancel(window, { ...touch, clientX: xOf('2026-11-03') });

    expect(selectedDays(container)).toEqual([]);
    expect(onSelectRange).not.toHaveBeenCalled();
  });

  it('drops a pending selection when the month changes', () => {
    const onOpenDay = vi.fn();
    const onSelectRange = vi.fn();
    const view = render(
      <MonthGrid
        ym={NOVEMBER}
        firstDay='MONDAY'
        byDate={new Map(DAYS.map((d) => [d.date, d]))}
        today='2026-11-14'
        onOpenDay={onOpenDay}
        onSelectRange={onSelectRange}
      />,
    );
    showDayAt(view.container);

    fireEvent.pointerDown(cell('2026-11-02', view.container), {
      ...mouse,
      clientX: xOf('2026-11-02'),
    });
    fireEvent.pointerMove(window, { ...mouse, clientX: xOf('2026-11-03') });
    expect(selectedDays(view.container)).toHaveLength(2);

    view.rerender(
      <MonthGrid
        ym={{ year: 2026, month: 12 }}
        firstDay='MONDAY'
        byDate={new Map()}
        today='2026-11-14'
        onOpenDay={onOpenDay}
        onSelectRange={onSelectRange}
      />,
    );
    expect(selectedDays(view.container)).toEqual([]);
  });
});
