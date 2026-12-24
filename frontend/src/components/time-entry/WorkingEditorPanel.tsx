import { useT } from '../../i18n';
import { formatShortDate } from '../../lib/dates';
import { normalizeTime } from '../../lib/format';
import { Button } from '../Button';
import { NumberField, TextAreaField, TextField } from '../fields';
import type { EditorState } from './dialogLogic';

interface WorkingEditorPanelProps {
  editor: EditorState;
  showList: boolean;
  dateEditable: boolean;
  onEnableDateEdit: () => void;
  onChangeDate: (value: string) => void;
  onPatch: (patch: Partial<EditorState>) => void;
}

/** Form fields for booking or editing one working-time entry. */
export function WorkingEditorPanel({
  editor,
  showList,
  dateEditable,
  onEnableDateEdit,
  onChangeDate,
  onPatch,
}: WorkingEditorPanelProps) {
  const { t } = useT();
  return (
    <section className='dialog-panel dialog-panel--editor' aria-label={t('entry.editor')}>
      <h3 className='dialog-panel__title'>
        {editor.id ? t('entry.editing') : t('entry.newBooking')}
      </h3>
      <p className='dialog-panel__hint'>
        {editor.id ? t('entry.editingHint') : showList ? t('entry.newHint') : t('entry.firstHint')}
      </p>
      <div className='dialog-grid'>
        {dateEditable ? (
          <TextField
            className='dialog-grid__full'
            label={t('entry.date')}
            type='date'
            required
            value={editor.date}
            onChange={(e) => onChangeDate(e.target.value)}
          />
        ) : (
          <div className='dialog-grid__full dialog-date'>
            <span>{t('entry.forDate', { date: formatShortDate(editor.date) })}</span>
            <Button variant='tertiary' small onClick={onEnableDateEdit}>
              {t('entry.changeDate')}
            </Button>
          </div>
        )}
        <TextField
          label={t('entry.startTime')}
          type='text'
          inputMode='numeric'
          placeholder={t('entry.timePlaceholder')}
          maxLength={5}
          autoComplete='off'
          required
          value={editor.startTime}
          onChange={(e) => onPatch({ startTime: e.target.value })}
          onBlur={() => onPatch({ startTime: normalizeTime(editor.startTime) })}
        />
        <TextField
          label={t('entry.endTime')}
          type='text'
          inputMode='numeric'
          placeholder={t('entry.timePlaceholder')}
          maxLength={5}
          autoComplete='off'
          value={editor.endTime}
          onChange={(e) => onPatch({ endTime: e.target.value })}
          onBlur={() => onPatch({ endTime: normalizeTime(editor.endTime) })}
        />
        <NumberField
          className='dialog-grid__full'
          label={t('entry.break.label')}
          helperText={t('entry.break.helper')}
          min={0}
          max={480}
          step={5}
          value={editor.breakMinutes}
          onChange={(value) => onPatch({ breakMinutes: value })}
        />
        <TextAreaField
          className='dialog-grid__full'
          label={t('entry.notes')}
          helperText={t('entry.notes.helper')}
          maxLength={500}
          value={editor.notes}
          onChange={(e) => onPatch({ notes: e.target.value })}
        />
      </div>
    </section>
  );
}
