import { useQuery, useQueryClient } from '@tanstack/react-query';
import type { FormEvent } from 'react';
import { useEffect, useId, useMemo, useRef, useState } from 'react';
import { api } from '../../api/endpoints';
import type { AbsenceType, TimeEntry } from '../../api/types';
import { useAuth } from '../../auth/AuthContext';
import { translatePlural, useT } from '../../i18n';
import { absenceLabel } from '../../lib/absence';
import { countDays, formatShortDate, todayIso } from '../../lib/dates';
import { isTime24h, normalizeTime, trimSeconds } from '../../lib/format';
import { invalidateTimeData, queryKeys } from '../../lib/queries';
import { Button } from '../Button';
import { Modal } from '../Modal';
import { useToast } from '../Toast';
import { AbsencePanel } from './AbsencePanel';
import { BookingsPanel } from './BookingsPanel';
import type { EditorState, Mode } from './dialogLogic';
import {
  editorFor,
  errorMessage,
  modeName,
  modeSwitch,
  newEditor,
  summarize,
  ValidationError,
} from './dialogLogic';
import { WorkingEditorPanel } from './WorkingEditorPanel';
import '../../styles/dialog.css';

interface DialogProps {
  date: string;
  onClose: () => void;
  /** Absence type to preselect instead of auto-detecting the initial mode. */
  initialAbsence?: AbsenceType;
  /** Absence date range to prefill instead of the single `date`. */
  initialRange?: { start: string; end: string };
}

function TimeEntryDialogContent({ date, onClose, initialAbsence, initialRange }: DialogProps) {
  const queryClient = useQueryClient();
  const { t } = useT();
  const toast = useToast();
  const { user } = useAuth();
  const formId = useId();
  const formRef = useRef<HTMLFormElement>(null);
  const didInitialFocus = useRef(false);

  const [mode, setMode] = useState<Mode | null>(initialAbsence ?? null);
  const [lastAbsenceType, setLastAbsenceType] = useState<AbsenceType>(initialAbsence ?? 'VACATION');
  const [listDate, setListDate] = useState(date);
  const [editor, setEditor] = useState<EditorState>(() => newEditor(date));
  const [absenceStart, setAbsenceStart] = useState(initialRange?.start ?? date);
  const [absenceEnd, setAbsenceEnd] = useState(initialRange?.end ?? date);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [dateEditable, setDateEditable] = useState(false);
  const [confirmRemove, setConfirmRemove] = useState(false);
  const today = todayIso();

  const entriesQuery = useQuery({
    queryKey: queryKeys.timeEntries(listDate, listDate),
    queryFn: () => api.getTimeEntries(listDate, listDate),
  });
  const absencesQuery = useQuery({
    queryKey: queryKeys.absences(date, date),
    queryFn: () => api.getAbsences(date, date),
  });
  const absenceRangeEnd = absenceEnd || absenceStart;
  const absenceRangeValid = !!absenceStart && absenceRangeEnd >= absenceStart;
  const absenceRangeQuery = useQuery({
    queryKey: queryKeys.absences(absenceStart, absenceRangeEnd),
    queryFn: () => api.getAbsences(absenceStart, absenceRangeEnd),
    enabled: absenceRangeValid,
  });
  const removableCount =
    mode === null || mode === 'WORKING'
      ? 0
      : (absenceRangeQuery.data ?? []).filter((a) => a.type === mode).length;

  useEffect(() => {
    setConfirmRemove(false);
  }, [mode, absenceStart, absenceEnd]);

  const entries = useMemo(
    () =>
      [...(entriesQuery.data ?? [])].sort((a, b) =>
        trimSeconds(a.startTime).localeCompare(trimSeconds(b.startTime)),
      ),
    [entriesQuery.data],
  );

  const showList = entriesQuery.isError || entries.length > 0;
  const initiallyLoaded = !entriesQuery.isPending && !absencesQuery.isPending;
  useEffect(() => {
    if (mode !== null || !initiallyLoaded) return;
    const absence = (absencesQuery.data ?? []).find((a) => a.date === date);
    const hasEntries = (entriesQuery.data ?? []).length > 0;
    const initial: Mode =
      !hasEntries && absence ? absence.type : date > todayIso() ? 'VACATION' : 'WORKING';
    setMode(initial);
    if (initial !== 'WORKING') setLastAbsenceType(initial);
  }, [mode, initiallyLoaded, absencesQuery.data, entriesQuery.data, date]);

  // The Modal's mount-time focus only finds the container while the initial
  // queries are pending; move focus to the first field once the form appears.
  useEffect(() => {
    if (mode === null || didInitialFocus.current) return;
    didInitialFocus.current = true;
    formRef.current?.querySelector<HTMLElement>('input,select,textarea')?.focus();
  }, [mode]);

  const patchEditor = (patch: Partial<EditorState>) => {
    setError(null);
    setEditor((current) => ({ ...current, ...patch }));
  };

  const startNewBooking = (forDate: string = listDate) => {
    setError(null);
    setEditor(newEditor(forDate));
  };

  const selectEntry = (entry: TimeEntry) => {
    setError(null);
    setEditor(editorFor(entry));
  };

  const changeEditorDate = (value: string) => {
    if (editor.id === null) {
      // New booking: the date field selects which day's bookings are shown.
      setError(null);
      setEditor((current) => ({ ...current, date: value }));
      if (value) setListDate(value);
    } else {
      patchEditor({ date: value });
    }
  };

  const changeMode = (next: Mode) => {
    setError(null);
    setMode(next);
    if (next !== 'WORKING') setLastAbsenceType(next);
  };

  const showAbsenceTab = (key: 'WORKING' | 'ABSENCE') =>
    key === 'WORKING' ? mode === 'WORKING' : mode !== 'WORKING';

  const changeAbsenceStart = (value: string) => {
    setError(null);
    if (absenceEnd === '' || absenceEnd === absenceStart) setAbsenceEnd(value);
    setAbsenceStart(value);
  };

  const changeAbsenceEnd = (value: string) => {
    setError(null);
    setAbsenceEnd(value);
  };

  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    setError(null);
    try {
      await action();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  const saveWorking = () =>
    run(async () => {
      if (!editor.date) throw new ValidationError(t('entry.validation.dateNull'));
      const startTime = normalizeTime(editor.startTime);
      const endTime = normalizeTime(editor.endTime);
      if (!startTime) throw new ValidationError(t('entry.validation.startMandatory'));
      if (!isTime24h(startTime) || (endTime && !isTime24h(endTime))) {
        throw new ValidationError(t('entry.validation.timeFormat'));
      }
      const payload = {
        date: editor.date,
        startTime,
        endTime: endTime || null,
        breakMinutes: editor.breakMinutes,
        notes: editor.notes.trim() || null,
      };
      if (editor.id) await api.updateTimeEntry(editor.id, payload);
      else await api.createTimeEntry(payload);
      toast.success(t('entry.saved'));
      setListDate(editor.date);
      setEditor(newEditor(editor.date));
      await invalidateTimeData(queryClient);
    });

  const deleteBooking = (id: string) =>
    run(async () => {
      await api.deleteTimeEntry(id);
      toast.success(t('entry.deleted'));
      if (editor.id === id) setEditor(newEditor(listDate));
      await invalidateTimeData(queryClient);
    });

  const saveAbsence = (type: AbsenceType) =>
    run(async () => {
      if (!absenceStart) throw new ValidationError(t('entry.validation.startDateMandatory'));
      const end = absenceEnd || absenceStart;
      if (end < absenceStart) throw new ValidationError(t('entry.validation.endBeforeStart'));
      await api.saveAbsence(absenceStart, end, type);
      const { workdays, skippedDays } = countDays(absenceStart, end, user?.workingDays);
      const label = absenceLabel(type);
      const days = translatePlural('entry.day', workdays);
      toast.success(
        skippedDays > 0
          ? t('entry.absenceBooked.skipped', {
              label,
              days,
              skipped: translatePlural('entry.skippedDay', skippedDays),
            })
          : t('entry.absenceBooked', { label, days }),
      );
      await invalidateTimeData(queryClient);
      onClose();
    });

  const removeAbsence = (type: AbsenceType) =>
    run(async () => {
      if (!absenceStart) throw new ValidationError(t('entry.validation.startDateMandatory'));
      const end = absenceEnd || absenceStart;
      if (end < absenceStart) throw new ValidationError(t('entry.validation.endBeforeStart'));
      await api.deleteAbsences(absenceStart, end, type);
      toast.success(
        t('entry.absenceRemoved', {
          label: absenceLabel(type),
          days: translatePlural('entry.day', removableCount),
        }),
      );
      await invalidateTimeData(queryClient);
      onClose();
    });

  const futureBooking = mode === 'WORKING' && editor.date > today;

  const onSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (busy || mode === null || futureBooking) return;
    void (mode === 'WORKING' ? saveWorking() : saveAbsence(mode));
  };

  const absenceSummary =
    absenceEnd && absenceEnd !== absenceStart
      ? `${formatShortDate(absenceStart)} – ${formatShortDate(absenceEnd)}`
      : formatShortDate(absenceStart);

  const headerDate = mode === 'WORKING' || mode === null ? listDate : absenceStart || date;
  const summary = mode === null ? '' : mode === 'WORKING' ? summarize(entries) : absenceSummary;

  const title = (
    <div className='dialog-head'>
      <div className='dialog-head__row'>
        <h2 className='dialog-head__date'>{formatShortDate(headerDate)}</h2>
        {mode && <span className='dialog-head__pill'>{modeName(mode)}</span>}
      </div>
      <p className='dialog-head__summary'>{summary || '\u00a0'}</p>
    </div>
  );

  const footer =
    mode === null ? undefined : (
      <>
        <Button variant='tertiary' onClick={onClose}>
          {t('entry.close')}
        </Button>
        {mode === 'WORKING' && editor.id && (
          <Button
            variant='error'
            disabled={busy}
            onClick={() => void deleteBooking(editor.id as string)}
          >
            {t('entry.deleteBooking')}
          </Button>
        )}
        {mode !== 'WORKING' && removableCount > 0 && (
          <Button
            variant='error'
            disabled={busy}
            onClick={() => {
              if (confirmRemove) void removeAbsence(mode);
              else setConfirmRemove(true);
            }}
          >
            {confirmRemove
              ? t('entry.confirmRemove', { days: translatePlural('entry.day', removableCount) })
              : t('entry.remove', { label: absenceLabel(mode).toLowerCase() })}
          </Button>
        )}
        <Button
          type='submit'
          form={formId}
          variant='primary'
          className='modal__primary'
          loading={busy}
          disabled={futureBooking}
        >
          {t('entry.save')}
        </Button>
      </>
    );

  return (
    <Modal open onClose={onClose} title={title} footer={footer}>
      {mode === null ? (
        <div className='dialog-loading' role='status'>
          <span className='spinner' aria-hidden='true' />
          {t('entry.loading')}
        </div>
      ) : (
        <form id={formId} ref={formRef} className='dialog-body' noValidate onSubmit={onSubmit}>
          <fieldset className='dialog-modes' aria-label={t('entry.modeGroup')}>
            {modeSwitch().map((item) => (
              <Button
                key={item.key}
                variant={showAbsenceTab(item.key) ? 'primary' : 'tertiary'}
                aria-pressed={showAbsenceTab(item.key)}
                onClick={() => {
                  if (!showAbsenceTab(item.key))
                    changeMode(item.key === 'WORKING' ? 'WORKING' : lastAbsenceType);
                }}
              >
                {item.label}
              </Button>
            ))}
          </fieldset>

          {futureBooking && (
            <div className='notice notice--error' role='alert'>
              {t('entry.futureBlocked')}
            </div>
          )}

          {error && (
            <div className='notice notice--error' role='alert'>
              {error}
            </div>
          )}

          {mode === 'WORKING' ? (
            <div className={`dialog-panels`}>
              {showList && (
                <BookingsPanel
                  entries={entries}
                  pending={entriesQuery.isPending}
                  loadError={entriesQuery.isError}
                  selectedId={editor.id}
                  busy={busy}
                  onSelect={selectEntry}
                  onDelete={(id) => void deleteBooking(id)}
                  onNew={() => startNewBooking()}
                />
              )}
              <WorkingEditorPanel
                editor={editor}
                showList={showList}
                dateEditable={dateEditable}
                onEnableDateEdit={() => setDateEditable(true)}
                onChangeDate={changeEditorDate}
                onPatch={patchEditor}
              />
            </div>
          ) : (
            <AbsencePanel
              mode={mode}
              absenceStart={absenceStart}
              absenceEnd={absenceEnd}
              onTypeChange={changeMode}
              onStartChange={changeAbsenceStart}
              onEndChange={changeAbsenceEnd}
            />
          )}
        </form>
      )}
    </Modal>
  );
}

/**
 * Dialog to book working time, sick leave or vacation for a day. Open while
 * `date` (ISO) is set. When `initialAbsence` is given, the dialog starts in
 * that absence mode with the date range prefilled to `date`, or to
 * `initialRange` when a whole range is adopted (e.g. from the bridge-day
 * assistant).
 */
export function TimeEntryDialog({
  date,
  onClose,
  initialAbsence,
  initialRange,
}: {
  date: string | null;
  onClose: () => void;
  initialAbsence?: AbsenceType;
  initialRange?: { start: string; end: string };
}) {
  if (!date) return null;
  return (
    <TimeEntryDialogContent
      key={initialRange ? `${date}|${initialRange.start}|${initialRange.end}` : date}
      date={date}
      onClose={onClose}
      initialAbsence={initialAbsence}
      initialRange={initialRange}
    />
  );
}
