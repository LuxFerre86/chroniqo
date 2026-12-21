import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router';
import { App } from './App';
import { ApiError } from './api/http';
import { AuthProvider } from './auth/AuthContext';
import { ToastProvider } from './components/Toast';
import { I18nProvider } from './i18n';
import './styles/theme.css';
import './styles/components.css';
import './styles/layout.css';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      // Replaces the former server push: data is refreshed when the app/tab regains focus.
      refetchOnWindowFocus: true,
      retry: (failureCount, error) =>
        !(error instanceof ApiError && error.status >= 400 && error.status < 500) &&
        failureCount < 2,
    },
  },
});

// Service worker registration. The versioned script URL guarantees a fresh
// worker after every deploy: devices that cached a stale worker (whose
// precache manifest no longer matches the server) would otherwise never
// activate a new one (issue #121). The generated worker uses skipWaiting +
// clientsClaim, so a freshly installed worker takes control and the page
// reloads once to serve the new app shell.
if ('serviceWorker' in navigator) {
  let refreshing = false;
  const wasControlled = Boolean(navigator.serviceWorker.controller);
  navigator.serviceWorker.addEventListener('controllerchange', () => {
    if (wasControlled && !refreshing) {
      refreshing = true;
      window.location.reload();
    }
  });
  void navigator.serviceWorker
    .register(`/sw.js?v=${encodeURIComponent(__BUILD_ID__)}`, { scope: '/' })
    .catch((error) => console.error('Service worker registration failed:', error));
}

const rootElement = document.getElementById('root');
if (!rootElement) throw new Error('#root element missing in index.html');
createRoot(rootElement).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <AuthProvider>
          <I18nProvider>
            <ToastProvider>
              <App />
            </ToastProvider>
          </I18nProvider>
        </AuthProvider>
      </BrowserRouter>
    </QueryClientProvider>
  </StrictMode>,
);
