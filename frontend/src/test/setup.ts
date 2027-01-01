import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach } from 'vitest';

// jsdom does not implement elementFromPoint (the calendar's range selection hit-tests with it);
// tests that exercise the selection override this stub with their own mapping.
document.elementFromPoint = () => null;

// Imported lazily: a static import here would load the real api modules before a test file's vi.mock() applies.
afterEach(async () => {
  cleanup();
  const { setActiveLanguage } = await import('../i18n');
  setActiveLanguage('en');
});
