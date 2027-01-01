import { describe, expect, it } from 'vitest';
import { normalizeRange, rangeDayCount } from './gridSelection';

describe('normalizeRange', () => {
  it('keeps an already ordered range', () => {
    expect(normalizeRange('2026-11-02', '2026-11-04')).toEqual({
      start: '2026-11-02',
      end: '2026-11-04',
    });
  });

  it('flips a reversed selection', () => {
    expect(normalizeRange('2026-11-04', '2026-11-02')).toEqual({
      start: '2026-11-02',
      end: '2026-11-04',
    });
  });

  it('keeps a single day', () => {
    expect(normalizeRange('2026-11-02', '2026-11-02')).toEqual({
      start: '2026-11-02',
      end: '2026-11-02',
    });
  });
});

describe('rangeDayCount', () => {
  it('counts a single day as one', () => {
    expect(rangeDayCount({ start: '2026-11-02', end: '2026-11-02' })).toBe(1);
  });

  it('counts inclusive days', () => {
    expect(rangeDayCount({ start: '2026-11-02', end: '2026-11-08' })).toBe(7);
  });

  it('counts across month and year boundaries', () => {
    expect(rangeDayCount({ start: '2026-01-31', end: '2026-02-01' })).toBe(2);
    expect(rangeDayCount({ start: '2026-12-31', end: '2027-01-01' })).toBe(2);
  });
});
