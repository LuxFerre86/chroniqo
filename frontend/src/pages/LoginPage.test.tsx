import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../api/http';
import { ToastProvider } from '../components/Toast';
import { LoginPage } from './LoginPage';

const login = vi.fn();
const completeTwoFactorLogin = vi.fn();

vi.mock('../api/endpoints', () => ({
  api: {
    getConfig: vi.fn().mockResolvedValue({
      appName: 'chroniqo',
      version: null,
      registrationEnabled: true,
      passwordPolicy: { minLength: 12, maxLength: 128, specialChars: '!@#' },
    }),
  },
}));

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({ login, completeTwoFactorLogin }),
}));

function Where() {
  const location = useLocation();
  return <div data-testid='where'>{location.pathname + location.search}</div>;
}

function renderLogin(initialEntry: string | { pathname: string; state?: unknown } = '/login') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter initialEntries={[initialEntry]}>
          <Routes>
            <Route path='/login' element={<LoginPage />} />
            <Route path='*' element={<Where />} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  );
}

describe('LoginPage', () => {
  beforeEach(() => {
    login.mockReset();
    completeTwoFactorLogin.mockReset();
  });

  it('logs in with the entered credentials and navigates to the dashboard', async () => {
    login.mockResolvedValue({ totpRequired: false });
    const user = userEvent.setup();
    renderLogin();

    await user.type(screen.getByLabelText(/^Email/), 'jane@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'secret');
    await user.click(screen.getByLabelText('Remember me'));
    await user.click(screen.getByRole('button', { name: 'Log in' }));

    await waitFor(() => expect(login).toHaveBeenCalledWith('jane@example.com', 'secret', true));
    expect(await screen.findByTestId('where')).toHaveTextContent('/');
  });

  it('validates empty and malformed input on the client without calling the server', async () => {
    const user = userEvent.setup();
    renderLogin();

    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('Please enter your email address')).toBeInTheDocument();
    expect(screen.getByText('Please enter your password')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/^Email/), 'not-an-email');
    await user.type(screen.getByLabelText(/^Password/), 'secret');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('Please enter a valid email address')).toBeInTheDocument();
    expect(login).not.toHaveBeenCalled();
  });

  it('returns to the originally requested page after login', async () => {
    login.mockResolvedValue({ totpRequired: false });
    const user = userEvent.setup();
    renderLogin({ pathname: '/login', state: { from: '/month' } });

    await user.type(screen.getByLabelText(/^Email/), 'a@b.co');
    await user.type(screen.getByLabelText(/^Password/), 'x');
    await user.click(screen.getByRole('button', { name: 'Log in' }));

    expect(await screen.findByTestId('where')).toHaveTextContent('/month');
  });

  it('shows an error notice when login fails', async () => {
    login.mockRejectedValue(new ApiError(401, 'Request failed (401)', 'LOGIN_FAILED'));
    const user = userEvent.setup();
    renderLogin();

    await user.type(screen.getByLabelText(/^Email/), 'a@b.co');
    await user.type(screen.getByLabelText(/^Password/), 'wrong');
    await user.click(screen.getByRole('button', { name: 'Log in' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Incorrect email or password, or the account is locked or not verified.',
    );
    expect(screen.queryByTestId('where')).not.toBeInTheDocument();
  });

  it('shows a toast after an account was deleted', async () => {
    renderLogin('/login?accountDeleted');
    expect(await screen.findByText('Your account was deleted successfully.')).toBeInTheDocument();
  });

  it('links to the reset-password and register pages', async () => {
    const user = userEvent.setup();
    renderLogin();
    expect(screen.getByRole('link', { name: 'Sign up' })).toHaveAttribute('href', '/register');
    await user.click(screen.getByRole('button', { name: 'Forgot password' }));
    expect(await screen.findByTestId('where')).toHaveTextContent('/reset-password');
  });

  it('links to the resend-verification page and passes the typed email', async () => {
    const user = userEvent.setup();
    renderLogin();
    await user.type(screen.getByLabelText(/^Email/), 'jane@example.com');
    await user.click(screen.getByRole('button', { name: 'Resend verification email' }));
    expect(await screen.findByTestId('where')).toHaveTextContent(
      '/resend-verification?email=jane%40example.com',
    );
  });

  it('shows the second factor step when the account requires 2FA', async () => {
    login.mockResolvedValue({ totpRequired: true });
    completeTwoFactorLogin.mockResolvedValue(undefined);
    const user = userEvent.setup();
    renderLogin();

    await user.type(screen.getByLabelText(/^Email/), 'jane@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'secret');
    await user.click(screen.getByRole('button', { name: 'Log in' }));

    expect(await screen.findByText('Code from your authenticator app')).toBeInTheDocument();
    expect(screen.queryByLabelText(/^Password/)).not.toBeInTheDocument();

    await user.type(screen.getByLabelText(/Code from your authenticator app/), '123456');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByTestId('where')).toHaveTextContent('/');
    expect(completeTwoFactorLogin).toHaveBeenCalledWith('123456');
  });

  it('switches between authenticator and recovery code input in the second step', async () => {
    login.mockResolvedValue({ totpRequired: true });
    const user = userEvent.setup();
    renderLogin();

    await user.type(screen.getByLabelText(/^Email/), 'jane@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'secret');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    await screen.findByText('Code from your authenticator app');

    await user.click(screen.getByRole('button', { name: 'Use a recovery code' }));
    expect(screen.getByLabelText(/Recovery code/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Use the authenticator code' }));
    expect(screen.getByLabelText(/Code from your authenticator app/)).toBeInTheDocument();
  });

  it('requires the code before submitting the second step', async () => {
    login.mockResolvedValue({ totpRequired: true });
    const user = userEvent.setup();
    renderLogin();

    await user.type(screen.getByLabelText(/^Email/), 'jane@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'secret');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    await screen.findByText('Code from your authenticator app');

    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('Please enter the code')).toBeInTheDocument();
    expect(completeTwoFactorLogin).not.toHaveBeenCalled();
  });

  it('returns to the credentials step when the pending verification has expired', async () => {
    login.mockResolvedValue({ totpRequired: true });
    completeTwoFactorLogin.mockRejectedValue(
      new ApiError(401, 'The verification has expired.', 'TOTP_PENDING_EXPIRED'),
    );
    const user = userEvent.setup();
    renderLogin();

    await user.type(screen.getByLabelText(/^Email/), 'jane@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'secret');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    await screen.findByText('Code from your authenticator app');

    await user.type(screen.getByLabelText(/Code from your authenticator app/), '123456');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'The verification has expired. Please sign in again.',
    );
    // Back at the credentials step, with the password field cleared.
    expect(screen.getByLabelText(/^Password/)).toHaveValue('');
  });

  it('shows the authenticator error for a wrong code', async () => {
    login.mockResolvedValue({ totpRequired: true });
    completeTwoFactorLogin.mockRejectedValue(
      new ApiError(401, 'The two-factor code is invalid or has expired.', 'TOTP_INVALID'),
    );
    const user = userEvent.setup();
    renderLogin();

    await user.type(screen.getByLabelText(/^Email/), 'jane@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'secret');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    await screen.findByText('Code from your authenticator app');

    await user.type(screen.getByLabelText(/Code from your authenticator app/), '000000');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(
      await screen.findByText('The two-factor code is invalid or has expired.'),
    ).toBeInTheDocument();
    // Still on the second-factor step: the user can retry immediately.
    expect(screen.getByLabelText(/Code from your authenticator app/)).toBeInTheDocument();
  });
});
