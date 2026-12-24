import type { FormEvent } from 'react';
import { useState } from 'react';
import { api } from '../../api/endpoints';
import { ApiError } from '../../api/http';
import { useAuth } from '../../auth/AuthContext';
import { Button } from '../../components/Button';
import { PasswordField, TextField } from '../../components/fields';
import { useToast } from '../../components/Toast';
import { useT } from '../../i18n';
import { passwordHelperText, validatePassword } from '../../lib/password';
import { useAppConfig } from '../../lib/queries';
import { errorMessage } from './errorMessage';

export function PasswordSection() {
  const { t } = useT();
  const toast = useToast();
  const { user } = useAuth();
  const { passwordPolicy } = useAppConfig();
  const twoFactorEnabled = user?.twoFactorEnabled ?? false;

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [totpCode, setTotpCode] = useState('');
  const [errors, setErrors] = useState<{
    current?: string;
    next?: string;
    confirm?: string;
    totp?: string;
  }>({});
  const [saving, setSaving] = useState(false);

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const nextErrors: typeof errors = {};
    if (!currentPassword) nextErrors.current = t('settings.password.currentRequired');
    const policyError = validatePassword(newPassword, passwordPolicy);
    if (policyError) nextErrors.next = policyError;
    if (!confirmPassword) nextErrors.confirm = t('settings.password.confirmRequired');
    else if (confirmPassword !== newPassword) nextErrors.confirm = t('settings.password.mismatch');
    if (twoFactorEnabled && !totpCode.trim()) nextErrors.totp = t('settings.twofa.codeRequired');
    setErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    setSaving(true);
    try {
      await api.changePassword(
        currentPassword,
        newPassword,
        twoFactorEnabled ? totpCode.trim() : undefined,
      );
      toast.success(t('settings.password.saved'), 3000);
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setTotpCode('');
    } catch (error) {
      const message = errorMessage(error);
      if (
        error instanceof ApiError &&
        (error.errors?.newPassword || error.errors?.currentPassword)
      ) {
        setErrors({ next: error.errors.newPassword, current: error.errors.currentPassword });
      } else if (error instanceof ApiError && /current password/i.test(message)) {
        setErrors({ current: message });
      } else {
        toast.error(message);
      }
    } finally {
      setSaving(false);
    }
  };

  return (
    <section className='card settings__section' aria-labelledby='settings-password'>
      <h3 className='settings__heading' id='settings-password'>
        {t('settings.password.title')}
      </h3>
      <p className='settings__hint'>{t('settings.password.otherDevicesHint')}</p>
      <form className='form' onSubmit={onSubmit} noValidate>
        <PasswordField
          label={t('settings.password.current')}
          value={currentPassword}
          onChange={(e) => setCurrentPassword(e.target.value)}
          error={errors.current}
          autoComplete='current-password'
          required
        />
        <PasswordField
          label={t('settings.password.new')}
          value={newPassword}
          onChange={(e) => setNewPassword(e.target.value)}
          error={errors.next}
          helperText={passwordHelperText(passwordPolicy)}
          autoComplete='new-password'
          required
        />
        <PasswordField
          label={t('settings.password.confirm')}
          value={confirmPassword}
          onChange={(e) => setConfirmPassword(e.target.value)}
          error={errors.confirm}
          autoComplete='new-password'
          required
        />
        {twoFactorEnabled && (
          <TextField
            label={t('settings.password.totpCode')}
            value={totpCode}
            onChange={(e) => {
              setTotpCode(e.target.value);
              setErrors((c) => ({ ...c, totp: undefined }));
            }}
            error={errors.totp}
            helperText={t('settings.password.totpCodeHint')}
            autoComplete='one-time-code'
            required
          />
        )}
        <div className='settings__actions'>
          <Button type='submit' variant='primary' loading={saving}>
            {t('settings.password.submit')}
          </Button>
        </div>
      </form>
    </section>
  );
}
