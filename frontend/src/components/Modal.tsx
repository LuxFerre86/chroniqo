import type { ReactNode } from 'react';
import { useEffect, useId, useRef } from 'react';
import { createPortal } from 'react-dom';

interface ModalProps {
  open: boolean;
  onClose: () => void;
  /** Header content (a plain string renders as title). */
  title: ReactNode;
  children: ReactNode;
  footer?: ReactNode;
  narrow?: boolean;
  /** Clicking the backdrop closes the dialog (default: false, like the former dialogs). */
  closeOnBackdrop?: boolean;
  className?: string;
}

const FOCUSABLE =
  'a[href],button:not([disabled]),input:not([disabled]),select:not([disabled]),textarea:not([disabled]),[tabindex]:not([tabindex="-1"])';

/**
 * Accessible modal dialog: dialog role, ESC to close, focus trap, focus
 * restore and body scroll lock. Renders as a full-screen sheet on phones.
 */
export function Modal({
  open,
  onClose,
  title,
  children,
  footer,
  narrow,
  closeOnBackdrop,
  className,
}: ModalProps) {
  const titleId = useId();
  const dialogRef = useRef<HTMLDivElement>(null);
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;

  useEffect(() => {
    if (!open) return;
    const previouslyFocused = document.activeElement as HTMLElement | null;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    const dialog = dialogRef.current;
    const firstFocusable = dialog?.querySelector<HTMLElement>(
      '[data-autofocus],input,select,textarea',
    );
    (firstFocusable ?? dialog)?.focus();

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.stopPropagation();
        onCloseRef.current();
        return;
      }
      if (event.key !== 'Tab' || !dialog) return;
      const items = Array.from(dialog.querySelectorAll<HTMLElement>(FOCUSABLE));
      if (items.length === 0) return;
      const first = items[0];
      const last = items[items.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    };
    document.addEventListener('keydown', onKeyDown);

    return () => {
      document.removeEventListener('keydown', onKeyDown);
      document.body.style.overflow = previousOverflow;
      previouslyFocused?.focus?.();
    };
  }, [open]);

  if (!open) return null;

  return createPortal(
    // biome-ignore lint/a11y/noStaticElementInteractions: decorative backdrop; keyboard/focus handling lives on the dialog itself
    <div
      className='modal-backdrop'
      role='presentation'
      onMouseDown={(e) => {
        if (closeOnBackdrop && e.target === e.currentTarget) onClose();
      }}
    >
      <div
        ref={dialogRef}
        className={['modal', narrow ? 'modal--narrow' : '', className ?? '']
          .filter(Boolean)
          .join(' ')}
        role='dialog'
        aria-modal='true'
        aria-labelledby={titleId}
        tabIndex={-1}
      >
        <div className='modal__header' id={titleId}>
          {typeof title === 'string' ? <h2 className='modal__title'>{title}</h2> : title}
        </div>
        <div className='modal__body'>{children}</div>
        {footer && <div className='modal__footer'>{footer}</div>}
      </div>
    </div>,
    document.body,
  );
}
