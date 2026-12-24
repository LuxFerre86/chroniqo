import type { FormEvent } from 'react';
import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import { ApiError } from '../api/http';
import { useAuth } from '../auth/AuthContext';
import { Button } from '../components/Button';
import { Checkbox, PasswordField, TextField } from '../components/fields';
import { useToast } from '../components/Toast';
import { useT } from '../i18n';
import { useAppConfig } from '../lib/queries';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function LoginPage() {
  const { t } = useT();
  const { login, completeTwoFactorLogin } = useAuth();
  const { appName } = useAppConfig();
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const [searchParams, setSearchParams] = useSearchParams();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [rememberMe, setRememberMe] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<{ email?: string; password?: string }>({});
  const [busy, setBusy] = useState(false);
  // Second factor (AUTH-2): shown after the server answers the password step with TOTP_REQUIRED.
  const [awaitingTotp, setAwaitingTotp] = useState(false);
  const [totpCode, setTotpCode] = useState('');
  const [recoveryMode, setRecoveryMode] = useState(false);
  const [totpError, setTotpError] = useState<string | null>(null);

  useEffect(() => {
    document.title = t('auth.login.docTitle', { appName });
  }, [appName, t]);

  const accountDeleted = searchParams.has('accountDeleted');
  // biome-ignore lint/correctness/useExhaustiveDependencies: one-shot navigation flag; re-running on every searchParams/t change would re-show the toast
  useEffect(() => {
    if (!accountDeleted) return;
    toast.success(t('auth.login.accountDeleted'), 4000);
    const next = new URLSearchParams(searchParams);
    next.delete('accountDeleted');
    setSearchParams(next, { replace: true });
  }, [accountDeleted]);

  const destination = () => (location.state as { from?: string } | null)?.from || '/';

  function showLoginError(e: unknown) {
    const hasDetail =
      e instanceof ApiError && e.message !== t('error.requestFailed', { status: e.status });
    setError(hasDetail ? e.message : t('auth.login.defaultError'));
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    if (busy) return;
    setError(null);
    const nextErrors: { email?: string; password?: string } = {};
    if (!email.trim()) nextErrors.email = t('auth.login.emailRequired');
    else if (!EMAIL_PATTERN.test(email.trim())) nextErrors.email = t('auth.emailInvalid');
    if (!password) nextErrors.password = t('auth.login.passwordRequired');
    setFieldErrors(nextErrors);
    if (nextErrors.email || nextErrors.password) return;

    setBusy(true);
    try {
      const result = await login(email.trim(), password, rememberMe);
      if (result.totpRequired) {
        setAwaitingTotp(true);
        setTotpCode('');
        setTotpError(null);
        return;
      }
      navigate(destination(), { replace: true });
    } catch (e) {
      showLoginError(e);
    } finally {
      setBusy(false);
    }
  }

  async function handleVerify(event: FormEvent) {
    event.preventDefault();
    if (busy) return;
    if (!totpCode.trim()) {
      setTotpError(t('auth.totp.codeRequired'));
      return;
    }
    setBusy(true);
    setError(null);
    setTotpError(null);
    try {
      await completeTwoFactorLogin(totpCode.trim());
      navigate(destination(), { replace: true });
    } catch (e) {
      if (e instanceof ApiError && e.code === 'TOTP_PENDING_EXPIRED') {
        // The pending state is gone: back to the credentials step.
        setAwaitingTotp(false);
        setTotpCode('');
        setPassword('');
        setError(t('auth.totp.pendingExpired'));
      } else {
        const hasDetail =
          e instanceof ApiError && e.message !== t('error.requestFailed', { status: e.status });
        setTotpError(hasDetail ? e.message : t('auth.totp.defaultError'));
      }
    } finally {
      setBusy(false);
    }
  }

  function backToCredentials() {
    setAwaitingTotp(false);
    setTotpCode('');
    setTotpError(null);
    setError(null);
    setPassword('');
  }

  return (
    <div className='auth-page'>
      <div className='auth-card'>
        <div className='auth-card__head'>
          <img className='auth-card__logo' src='/icons/icon-48x48.png' alt='' />
          <h1 className='auth-card__title'>{appName}</h1>
          <p className='auth-card__subtitle'>
            {awaitingTotp ? t('auth.totp.subtitle') : t('auth.login.subtitle')}
          </p>
        </div>

        {awaitingTotp ? (
          <form className='form' onSubmit={handleVerify} noValidate>
            {error && (
              <div className='notice notice--error' role='alert'>
                {error}
              </div>
            )}
            <TextField
              label={recoveryMode ? t('auth.totp.recoveryLabel') : t('auth.totp.codeLabel')}
              value={totpCode}
              onChange={(e) => {
                setTotpCode(e.target.value);
                setTotpError(null);
              }}
              error={totpError ?? undefined}
              placeholder={
                recoveryMode ? t('auth.totp.recoveryPlaceholder') : t('auth.totp.codePlaceholder')
              }
              autoComplete='one-time-code'
              inputMode={recoveryMode ? 'text' : 'numeric'}
              autoFocus
              required
            />
            <Button type='submit' variant='primary' block loading={busy}>
              {t('auth.totp.submit')}
            </Button>
            <Button
              type='button'
              variant='link'
              onClick={() => {
                setRecoveryMode((mode) => !mode);
                setTotpCode('');
                setTotpError(null);
              }}
            >
              {recoveryMode ? t('auth.totp.useTotp') : t('auth.totp.useRecovery')}
            </Button>
            <Button type='button' variant='link' onClick={backToCredentials}>
              {t('auth.totp.backToLogin')}
            </Button>
          </form>
        ) : (
          <>
            <form className='form' onSubmit={handleSubmit} noValidate>
              {error && (
                <div className='notice notice--error' role='alert'>
                  {error}
                </div>
              )}
              <TextField
                label={t('auth.email')}
                type='email'
                name='email'
                autoComplete='username'
                required
                autoFocus
                value={email}
                error={fieldErrors.email}
                onChange={(e) => {
                  setEmail(e.target.value);
                  setFieldErrors((c) => ({ ...c, email: undefined }));
                }}
              />
              <PasswordField
                label={t('auth.password')}
                name='password'
                autoComplete='current-password'
                required
                value={password}
                error={fieldErrors.password}
                onChange={(e) => {
                  setPassword(e.target.value);
                  setFieldErrors((c) => ({ ...c, password: undefined }));
                }}
              />
              <Checkbox
                label={t('auth.login.rememberMe')}
                checked={rememberMe}
                onChange={(e) => setRememberMe(e.target.checked)}
              />
              <Button type='submit' variant='primary' block loading={busy}>
                {t('auth.login.submit')}
              </Button>
            </form>

            <Button variant='link' onClick={() => navigate('/reset-password')}>
              {t('auth.login.forgotPassword')}
            </Button>
            <Button
              variant='link'
              onClick={() =>
                navigate(
                  email.trim()
                    ? `/resend-verification?email=${encodeURIComponent(email.trim())}`
                    : '/resend-verification',
                )
              }
            >
              {t('auth.login.resendVerification')}
            </Button>

            <div className='auth-card__footer'>
              <span>{t('auth.login.noAccount')}</span>
              <Link className='btn btn--link' to='/register'>
                {t('auth.login.signUp')}
              </Link>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
