/** Helpers for multi-day range selection in the calendar grid. ISO dates are "YYYY-MM-DD". */

import { parseIsoDate } from '../../lib/dates';

/** An inclusive range of days, ordered from the earlier to the later day. */
export interface DateRange {
  start: string;
  end: string;
}

/** Orders two ISO dates so a drag in any direction yields a start-to-end range. */
export function normalizeRange(a: string, b: string): DateRange {
  return a <= b ? { start: a, end: b } : { start: b, end: a };
}

/** Number of days in an inclusive range; a single day counts as 1. */
export function rangeDayCount({ start, end }: DateRange): number {
  const ms = parseIsoDate(end).getTime() - parseIsoDate(start).getTime();
  // Rounding absorbs DST shifts (23/25 h days) between local midnights.
  return Math.round(ms / 86_400_000) + 1;
}
