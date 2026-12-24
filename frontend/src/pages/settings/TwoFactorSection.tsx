import type { FormEvent } from 'react';
import { useState } from 'react';
import { api } from '../../api/endpoints';
import type { TotpSetup } from '../../api/types';
import { useAuth } from '../../auth/AuthContext';
import { Button } from '../../components/Button';
import { PasswordField, TextField } from '../../components/fields';
import { Modal } from '../../components/Modal';
import { useToast } from '../../components/Toast';
import { useT } from '../../i18n';
import { useAppConfig } from '../../lib/queries';
import { errorMessage } from './errorMessage';

export function TwoFactorSection() {
  const { t } = useT();
  const { user, refreshUser } = useAuth();
  const { twoFactorAvailable } = useAppConfig();
  const toast = useToast();

  const enabled = user?.twoFactorEnabled ?? false;
  // Setup wizard states: idle → qr shown → confirm code → recovery codes (once).
  const [setup, setSetup] = useState<TotpSetup | null>(null);
  const [confirmCode, setConfirmCode] = useState('');
  const [recoveryCodes, setRecoveryCodes] = useState<string[] | null>(null);
  const [disableOpen, setDisableOpen] = useState(false);
  const [disablePassword, setDisablePassword] = useState('');
  const [disableCode, setDisableCode] = useState('');
  const [busy, setBusy] = useState(false);

  if (!twoFactorAvailable) return null;

  async function startSetup() {
    setBusy(true);
    try {
      setSetup(await api.startTotpSetup());
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  function cancelSetup() {
    setSetup(null);
    setConfirmCode('');
  }

  async function confirmSetup(event: FormEvent) {
    event.preventDefault();
    if (busy) return;
    if (!confirmCode.trim()) {
      toast.error(t('settings.twofa.codeRequired'));
      return;
    }
    setBusy(true);
    try {
      const result = await api.enableTotp(confirmCode.trim());
      setSetup(null);
      setConfirmCode('');
      setRecoveryCodes(result.recoveryCodes);
      await refreshUser();
      toast.success(t('settings.twofa.enabledToast'), 3000);
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  async function copyRecoveryCodes() {
    try {
      await navigator.clipboard.writeText((recoveryCodes ?? []).join('\n'));
      toast.success(t('settings.twofa.recoveryCopied'), 3000);
    } catch {
      toast.error(t('settings.twofa.recoveryCopyFailed'));
    }
  }

  function finishRecoveryCodes() {
    setRecoveryCodes(null);
  }

  const closeDisable = () => {
    if (busy) return;
    setDisableOpen(false);
    setDisablePassword('');
    setDisableCode('');
  };

  const onDisable = async (event?: FormEvent) => {
    event?.preventDefault();
    if (busy) return;
    if (!disablePassword) {
      toast.error(t('settings.twofa.passwordRequired'));
      return;
    }
    if (!disableCode.trim()) {
      toast.error(t('settings.twofa.codeRequired'));
      return;
    }
    setBusy(true);
    try {
      await api.disableTotp(disablePassword, disableCode.trim());
      setDisableOpen(false);
      setDisablePassword('');
      setDisableCode('');
      await refreshUser();
      toast.success(t('settings.twofa.disabledToast'), 3000);
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className='card settings__section' aria-labelledby='settings-twofa'>
      <h3 id='settings-twofa' className='settings__heading'>
        {t('settings.twofa.title')}
      </h3>
      <p className='settings__hint'>{t('settings.twofa.hint')}</p>

      {recoveryCodes && (
        <div className='settings__group'>
          <span className='field__label'>{t('settings.twofa.recoveryTitle')}</span>
          <ul className='recovery-codes' aria-label={t('settings.twofa.recoveryTitle')}>
            {recoveryCodes.map((code) => (
              <li key={code} className='recovery-codes__item'>
                {code}
              </li>
            ))}
          </ul>
          <p className='field__helper'>{t('settings.twofa.recoveryHint')}</p>
          <div className='settings__actions'>
            <Button variant='secondary' onClick={() => void copyRecoveryCodes()}>
              {t('settings.twofa.recoveryCopy')}
            </Button>
            <Button variant='primary' onClick={finishRecoveryCodes}>
              {t('settings.twofa.recoveryDone')}
            </Button>
          </div>
        </div>
      )}

      {!recoveryCodes && setup && (
        <form className='form' onSubmit={(e) => void confirmSetup(e)} noValidate>
          <img
            className='totp-qr'
            src={`data:image/svg+xml;utf8,${encodeURIComponent(setup.qrSvg)}`}
            alt={t('settings.twofa.qrAlt')}
            width={200}
            height={200}
          />
          <TextField
            label={t('settings.twofa.manualSecret')}
            value={setup.secret}
            readOnly
            helperText={t('settings.twofa.manualSecretHint')}
          />
          <TextField
            label={t('settings.twofa.confirmLabel')}
            value={confirmCode}
            onChange={(e) => setConfirmCode(e.target.value)}
            placeholder={t('auth.totp.codePlaceholder')}
            autoComplete='one-time-code'
            inputMode='numeric'
            required
          />
          <div className='settings__actions'>
            <Button type='submit' variant='primary' loading={busy}>
              {t('settings.twofa.confirm')}
            </Button>
            <Button type='button' variant='tertiary' onClick={cancelSetup} disabled={busy}>
              {t('settings.twofa.cancel')}
            </Button>
          </div>
        </form>
      )}

      {!recoveryCodes && !setup && (
        <>
          <p className='settings__hint'>
            {enabled ? t('settings.twofa.statusEnabled') : t('settings.twofa.statusDisabled')}
          </p>
          <div className='settings__actions'>
            {enabled ? (
              <Button variant='secondary' onClick={() => setDisableOpen(true)}>
                {t('settings.twofa.disable')}
              </Button>
            ) : (
              <Button variant='primary' onClick={() => void startSetup()} loading={busy}>
                {t('settings.twofa.enable')}
              </Button>
            )}
          </div>
        </>
      )}

      <Modal
        open={disableOpen}
        onClose={closeDisable}
        title={t('settings.twofa.disableTitle')}
        narrow
        footer={
          <>
            <Button variant='tertiary' onClick={closeDisable} disabled={busy}>
              {t('settings.twofa.cancel')}
            </Button>
            <Button variant='error' onClick={() => void onDisable()} loading={busy}>
              {t('settings.twofa.disable')}
            </Button>
          </>
        }
      >
        <form className='form' onSubmit={(e) => void onDisable(e)}>
          <p className='settings__dialog-text'>{t('settings.twofa.disableText')}</p>
          <PasswordField
            label={t('settings.twofa.disablePassword')}
            value={disablePassword}
            onChange={(e) => setDisablePassword(e.target.value)}
            autoComplete='current-password'
            required
          />
          <TextField
            label={t('settings.twofa.disableCode')}
            value={disableCode}
            onChange={(e) => setDisableCode(e.target.value)}
            autoComplete='one-time-code'
            required
          />
        </form>
      </Modal>
    </section>
  );
}
