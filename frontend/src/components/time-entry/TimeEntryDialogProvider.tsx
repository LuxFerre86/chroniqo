import type { ReactNode } from 'react';
import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { AbsenceType } from '../../api/types';
import { todayIso } from '../../lib/dates';
import { TimeEntryDialog } from './TimeEntryDialog';

/** What the dialog opens with; `date` defaults to today when omitted. */
interface EntryDialogOpen {
  date?: string;
  initialAbsence?: AbsenceType;
  initialRange?: { start: string; end: string };
}

/** Resolved request while the dialog is open; absent while it is closed. */
interface EntryDialogRequest {
  date: string;
  initialAbsence?: AbsenceType;
  initialRange?: { start: string; end: string };
}

interface EntryDialogApi {
  /** Opens the time-entry dialog; without arguments for today. */
  open: (request?: EntryDialogOpen) => void;
}

const EntryDialogContext = createContext<EntryDialogApi | null>(null);

const TYPING_TAGS = new Set(['INPUT', 'TEXTAREA', 'SELECT']);

/** True when the key event target is a text-entry surface, so a bare letter shortcut must not hijack typing. */
function isTypingTarget(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false;
  return target.isContentEditable || TYPING_TAGS.has(target.tagName);
}

/**
 * Single owner of the time-entry dialog: every page opens it through the
 * context, and the global `N` shortcut opens it for today. The shortcut is
 * skipped while typing, with modifier keys held and while any modal or menu is
 * already open.
 */
export function TimeEntryDialogProvider({ children }: { children: ReactNode }) {
  const [request, setRequest] = useState<EntryDialogRequest | null>(null);

  const open = useCallback((req?: EntryDialogOpen) => {
    setRequest({
      date: req?.date ?? todayIso(),
      initialAbsence: req?.initialAbsence,
      initialRange: req?.initialRange,
    });
  }, []);

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'n' && event.key !== 'N') return;
      if (event.altKey || event.ctrlKey || event.metaKey) return;
      if (isTypingTarget(event.target)) return;
      // Another dialog or the account menu is open: never stack modals.
      if (document.querySelector('.modal-backdrop, [role="menu"]')) return;
      event.preventDefault();
      open();
    };
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [open]);

  const api = useMemo<EntryDialogApi>(() => ({ open }), [open]);

  return (
    <EntryDialogContext.Provider value={api}>
      {children}
      <TimeEntryDialog
        date={request?.date ?? null}
        initialAbsence={request?.initialAbsence}
        initialRange={request?.initialRange}
        onClose={() => setRequest(null)}
      />
    </EntryDialogContext.Provider>
  );
}

export function useTimeEntryDialog(): EntryDialogApi {
  const ctx = useContext(EntryDialogContext);
  if (!ctx) throw new Error('useTimeEntryDialog must be used within a TimeEntryDialogProvider');
  return ctx;
}
