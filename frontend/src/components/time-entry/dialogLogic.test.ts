import { beforeEach, describe, expect, it } from 'vitest';
import { ApiError } from '../../api/http';
import type { TimeEntry } from '../../api/types';
import { setActiveLanguage } from '../../i18n';
import {
  bookingDetails,
  bookingHeadline,
  editorFor,
  errorMessage,
  modeName,
  modeSwitch,
  newEditor,
  summarize,
  ValidationError,
} from './dialogLogic';

const entry = (overrides: Partial<TimeEntry> = {}): TimeEntry => ({
  id: 'e1',
  date: '2026-11-14',
  startTime: '09:00:00',
  endTime: '12:30:00',
  breakMinutes: 30,
  notes: 'Standup and planning',
  ...overrides,
});

beforeEach(() => {
  setActiveLanguage('en');
});

describe('dialogLogic – bookingHeadline', () => {
  it('trims seconds from start and end time', () => {
    expect(bookingHeadline(entry())).toBe('09:00 - 12:30');
  });

  it('marks an open end', () => {
    expect(bookingHeadline(entry({ endTime: null }))).toBe('09:00 - OPEN');
  });

  it('shows a placeholder without a start time', () => {
    expect(bookingHeadline(entry({ startTime: '' }))).toBe('--:-- - 12:30');
  });
});

describe('dialogLogic – bookingDetails', () => {
  it('joins break minutes and notes', () => {
    expect(bookingDetails(entry())).toBe('Break 30m · Standup and planning');
  });

  it('truncates long notes after 40 characters', () => {
    const notes = 'x'.repeat(45);
    expect(bookingDetails(entry({ breakMinutes: null, notes }))).toBe(`${'x'.repeat(40)}…`);
  });

  it('falls back to the no-details text', () => {
    expect(bookingDetails(entry({ breakMinutes: null, notes: '   ' }))).toBe('No extra details');
  });
});

describe('dialogLogic – summarize', () => {
  it('describes an empty day', () => {
    expect(summarize([])).toBe('No bookings yet for this day');
  });

  it('totals the worked time and counts open bookings', () => {
    const entries = [
      entry(),
      entry({ id: 'e2', startTime: '13:00:00', endTime: null, breakMinutes: null, notes: null }),
    ];
    expect(summarize(entries)).toBe('2 bookings · 3:00 h worked · 1 open booking');
  });
});

describe('dialogLogic – editor state', () => {
  it('defaults a new editor with the default break', () => {
    expect(newEditor('2026-11-14')).toEqual({
      id: null,
      date: '2026-11-14',
      startTime: '',
      endTime: '',
      breakMinutes: 30,
      notes: '',
    });
  });

  it('derives the editor from an entry with trimmed times', () => {
    expect(editorFor(entry())).toEqual({
      id: 'e1',
      date: '2026-11-14',
      startTime: '09:00',
      endTime: '12:30',
      breakMinutes: 30,
      notes: 'Standup and planning',
    });
  });
});

describe('dialogLogic – errorMessage', () => {
  it('passes through validation messages', () => {
    expect(errorMessage(new ValidationError('Start time is mandatory'))).toBe(
      'Start time is mandatory',
    );
  });

  it('uses the API error message', () => {
    expect(errorMessage(new ApiError(422, 'Overlapping entry'))).toBe('Overlapping entry');
  });

  it('falls back to the generic text for other errors', () => {
    expect(errorMessage(new Error('network down'))).toBe(
      'An unexpected error occurred. Please try again.',
    );
    expect(errorMessage(undefined)).toBe('An unexpected error occurred. Please try again.');
  });
});

describe('dialogLogic – modes', () => {
  it('offers the working and absence tabs', () => {
    expect(modeSwitch()).toEqual([
      { key: 'WORKING', label: 'Working time' },
      { key: 'ABSENCE', label: 'Absence' },
    ]);
  });

  it('names working time and absence types', () => {
    expect(modeName('WORKING')).toBe('Working time');
    expect(modeName('VACATION')).toBe('Vacation');
  });
});
