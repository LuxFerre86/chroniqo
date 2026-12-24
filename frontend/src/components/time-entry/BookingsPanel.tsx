import type { TimeEntry } from '../../api/types';
import { useT } from '../../i18n';
import { Button } from '../Button';
import { Icon } from '../Icon';
import { bookingDetails, bookingHeadline, summarize } from './dialogLogic';

interface BookingsPanelProps {
  entries: TimeEntry[];
  pending: boolean;
  loadError: boolean;
  selectedId: string | null;
  busy: boolean;
  onSelect: (entry: TimeEntry) => void;
  onDelete: (id: string) => void;
  onNew: () => void;
}

/** List of the day's bookings with select, delete and add actions. */
export function BookingsPanel({
  entries,
  pending,
  loadError,
  selectedId,
  busy,
  onSelect,
  onDelete,
  onNew,
}: BookingsPanelProps) {
  const { t } = useT();
  return (
    <section className='dialog-panel' aria-label={t('entry.bookings')}>
      <h3 className='dialog-panel__title'>{t('entry.bookings')}</h3>
      <p className='dialog-panel__hint'>{summarize(entries)}</p>
      {pending ? (
        <div className='dialog-loading' role='status'>
          <span className='spinner' aria-hidden='true' />
          {t('entry.loading')}
        </div>
      ) : loadError ? (
        <div className='notice notice--error' role='alert'>
          {t('entry.bookingsLoadError')}
        </div>
      ) : (
        <ul className='bookings'>
          {entries.map((entry) => {
            const selected = selectedId === entry.id;
            return (
              <li key={entry.id} className={`booking${selected ? ' booking--selected' : ''}`}>
                <button
                  type='button'
                  className='booking__main'
                  aria-pressed={selected}
                  onClick={() => onSelect(entry)}
                >
                  <span className='booking__time'>{bookingHeadline(entry)}</span>
                  <span className='booking__details'>{bookingDetails(entry)}</span>
                </button>
                <div className='booking__actions'>
                  <Button
                    icon
                    variant='tertiary'
                    aria-label={t('entry.editBooking', {
                      booking: bookingHeadline(entry),
                    })}
                    onClick={() => onSelect(entry)}
                  >
                    <Icon name='edit' />
                  </Button>
                  <Button
                    icon
                    variant='tertiary'
                    className='btn--danger-text'
                    aria-label={t('entry.deleteBookingItem', {
                      booking: bookingHeadline(entry),
                    })}
                    disabled={busy}
                    onClick={(e) => {
                      e.stopPropagation();
                      onDelete(entry.id);
                    }}
                  >
                    <Icon name='trash' />
                  </Button>
                </div>
              </li>
            );
          })}
        </ul>
      )}
      <div>
        <Button variant='tertiary' onClick={onNew}>
          <Icon name='plus' />
          {t('entry.addBooking')}
        </Button>
      </div>
    </section>
  );
}
