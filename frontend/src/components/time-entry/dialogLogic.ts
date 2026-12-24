import { ApiError } from '../../api/http';
import type { AbsenceType, TimeEntry } from '../../api/types';
import { translate, translatePlural } from '../../i18n';
import { absenceLabel } from '../../lib/absence';
import { formatMinutes, trimSeconds, worked } from '../../lib/format';

/** Mode of the time entry dialog: working time or one of the absence types. */
export type Mode = 'WORKING' | AbsenceType;

export const DEFAULT_BREAK_MINUTES = 30;

/** Thrown for client-side validation failures; the message is shown inline in the dialog. */
export class ValidationError extends Error {}

export function errorMessage(error: unknown): string {
  if (error instanceof ValidationError) return error.message;
  return error instanceof ApiError && error.message
    ? error.message
    : translate('entry.error.generic');
}

export function modeSwitch(): { key: 'WORKING' | 'ABSENCE'; label: string }[] {
  return [
    { key: 'WORKING', label: translate('entry.mode.working') },
    { key: 'ABSENCE', label: translate('entry.mode.absence') },
  ];
}

export function modeName(mode: Mode): string {
  return mode === 'WORKING' ? translate('entry.mode.working') : absenceLabel(mode);
}

export function bookingHeadline(entry: TimeEntry): string {
  return `${trimSeconds(entry.startTime) || '--:--'} - ${entry.endTime ? trimSeconds(entry.endTime) : translate('entry.open')}`;
}

export function bookingDetails(entry: TimeEntry): string {
  const parts: string[] = [];
  if (entry.breakMinutes) parts.push(translate('entry.break', { minutes: entry.breakMinutes }));
  const notes = entry.notes?.trim();
  if (notes) parts.push(notes.length > 40 ? `${notes.slice(0, 40)}…` : notes);
  return parts.length > 0 ? parts.join(' · ') : translate('entry.noDetails');
}

export function summarize(entries: TimeEntry[]): string {
  if (entries.length === 0) return translate('entry.noBookings');
  const minutes = entries.reduce(
    (sum, e) => sum + worked(e.startTime, e.endTime, e.breakMinutes),
    0,
  );
  const open = entries.filter((e) => !e.endTime).length;
  const parts = [
    translatePlural('entry.booking', entries.length),
    translate('entry.worked', { value: formatMinutes(minutes) }),
  ];
  if (open > 0) parts.push(translatePlural('entry.openBooking', open));
  return parts.join(' · ');
}

/** Editable working-time form state derived from an existing entry or an empty one. */
export interface EditorState {
  id: string | null;
  date: string;
  startTime: string;
  endTime: string;
  breakMinutes: number | null;
  notes: string;
}

export function newEditor(date: string): EditorState {
  return {
    id: null,
    date,
    startTime: '',
    endTime: '',
    breakMinutes: DEFAULT_BREAK_MINUTES,
    notes: '',
  };
}

export function editorFor(entry: TimeEntry): EditorState {
  return {
    id: entry.id,
    date: entry.date,
    startTime: trimSeconds(entry.startTime),
    endTime: trimSeconds(entry.endTime),
    breakMinutes: entry.breakMinutes,
    notes: entry.notes ?? '',
  };
}
