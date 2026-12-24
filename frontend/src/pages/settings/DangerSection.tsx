import { useState } from 'react';
import { api } from '../../api/endpoints';
import { useAuth } from '../../auth/AuthContext';
import { Button } from '../../components/Button';
import { PasswordField, TextField } from '../../components/fields';
import { Modal } from '../../components/Modal';
import { useToast } from '../../components/Toast';
import { useT } from '../../i18n';
import { errorMessage } from './errorMessage';

export function DangerSection() {
  const { t } = useT();
  const confirmWord = t('settings.danger.confirmWord');
  const { user, clearSession } = useAuth();
  const toast = useToast();
  const twoFactorEnabled = user?.twoFactorEnabled ?? false;
  const [open, setOpen] = useState(false);
  const [confirmation, setConfirmation] = useState('');
  const [password, setPassword] = useState('');
  const [totpCode, setTotpCode] = useState('');
  const [deleting, setDeleting] = useState(false);

  const close = () => {
    if (deleting) return;
    setOpen(false);
    setConfirmation('');
    setPassword('');
    setTotpCode('');
  };

  const onDelete = async () => {
    if (confirmation !== confirmWord) {
      toast.error(t('settings.danger.typeWord', { word: confirmWord }));
      return;
    }
    if (!password) {
      toast.error(t('settings.danger.needPassword'));
      return;
    }
    if (twoFactorEnabled && !totpCode.trim()) {
      toast.error(t('settings.twofa.codeRequired'));
      return;
    }

    setDeleting(true);
    try {
      await api.deleteAccount(password, twoFactorEnabled ? totpCode.trim() : undefined);
      clearSession();
      // Full reload so cookies and in-memory state are reset.
      window.location.assign('/login?accountDeleted');
    } catch (error) {
      toast.error(errorMessage(error));
      setDeleting(false);
    }
  };

  return (
    <section className='card settings__section settings__danger' aria-labelledby='settings-danger'>
      <h3 className='settings__heading' id='settings-danger'>
        {t('settings.danger.title')}
      </h3>
      <p className='settings__danger-text'>{t('settings.danger.text')}</p>
      <div className='settings__actions'>
        <Button variant='error' onClick={() => setOpen(true)}>
          {t('settings.danger.delete')}
        </Button>
      </div>

      <Modal
        open={open}
        onClose={close}
        title={t('settings.danger.delete')}
        narrow
        footer={
          <>
            <Button variant='tertiary' onClick={close} disabled={deleting}>
              {t('settings.danger.cancel')}
            </Button>
            <Button variant='error' onClick={() => void onDelete()} loading={deleting}>
              {t('settings.danger.delete')}
            </Button>
          </>
        }
      >
        <form
          className='form'
          onSubmit={(e) => {
            e.preventDefault();
            void onDelete();
          }}
        >
          <p className='settings__dialog-text'>
            {t('settings.danger.dialogText', { word: confirmWord })}
          </p>
          <TextField
            label={t('settings.danger.confirmation')}
            value={confirmation}
            onChange={(e) => setConfirmation(e.target.value)}
            placeholder={confirmWord}
            helperText={t('settings.danger.confirmationHelper', { word: confirmWord })}
            autoComplete='off'
          />
          <PasswordField
            label={t('settings.danger.currentPassword')}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            autoComplete='current-password'
          />
          {twoFactorEnabled && (
            <TextField
              label={t('settings.danger.totpCode')}
              value={totpCode}
              onChange={(e) => setTotpCode(e.target.value)}
              helperText={t('settings.password.totpCodeHint')}
              autoComplete='one-time-code'
              required
            />
          )}
        </form>
      </Modal>
    </section>
  );
}
