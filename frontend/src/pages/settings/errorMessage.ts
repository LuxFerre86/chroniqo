import { translate } from '../../i18n';

/** User-facing message for an arbitrary error; unknown shapes fall back to the generic text. */
export function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : translate('settings.error.generic');
}
