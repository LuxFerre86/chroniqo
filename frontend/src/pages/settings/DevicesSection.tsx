import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { api } from '../../api/endpoints';
import { Button } from '../../components/Button';
import { Modal } from '../../components/Modal';
import { useToast } from '../../components/Toast';
import { useT } from '../../i18n';
import { formatDateTime } from '../../lib/dates';
import { queryKeys } from '../../lib/queries';
import { errorMessage } from './errorMessage';

export function DevicesSection() {
  const { t } = useT();
  const toast = useToast();
  const queryClient = useQueryClient();
  const devices = useQuery({
    queryKey: queryKeys.devices,
    queryFn: () => api.getDevices(),
  });
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [busy, setBusy] = useState(false);

  const close = () => {
    if (busy) return;
    setConfirmOpen(false);
  };

  const onLogoutEverywhere = async () => {
    setBusy(true);
    try {
      await api.logoutEverywhere();
      await queryClient.invalidateQueries({ queryKey: queryKeys.devices });
      setConfirmOpen(false);
      toast.success(t('settings.devices.loggedOut'), 3000);
    } catch (error) {
      toast.error(errorMessage(error));
    } finally {
      setBusy(false);
    }
  };

  const items = devices.data ?? [];
  return (
    <section className='card settings__section' aria-labelledby='settings-devices'>
      <h3 id='settings-devices' className='settings__heading'>
        {t('settings.devices.title')}
      </h3>
      <p className='settings__hint'>{t('settings.devices.hint')}</p>
      {items.length === 0 ? (
        <p className='settings__hint'>{t('settings.devices.empty')}</p>
      ) : (
        <ul className='device-list' aria-label={t('settings.devices.listLabel')}>
          {items.map((device) => (
            <li key={device.id} className='device-list__item'>
              <div>
                <div className='device-list__name'>
                  {device.label ?? t('settings.devices.unknown')}
                  {device.current && (
                    <span className='device-list__badge'>{t('settings.devices.current')}</span>
                  )}
                </div>
                <div className='device-list__dates'>
                  {t('settings.devices.lastUsed')}:{' '}
                  {formatDateTime(device.lastUsedAt, t('settings.devices.unknown'))}
                </div>
              </div>
            </li>
          ))}
        </ul>
      )}
      <div className='settings__actions'>
        <Button
          variant='secondary'
          onClick={() => setConfirmOpen(true)}
          disabled={items.length === 0}
        >
          {t('settings.devices.logoutAll')}
        </Button>
      </div>

      <Modal
        open={confirmOpen}
        onClose={close}
        title={t('settings.devices.logoutAllTitle')}
        narrow
        footer={
          <>
            <Button variant='tertiary' onClick={close} disabled={busy}>
              {t('settings.devices.cancel')}
            </Button>
            <Button variant='error' onClick={() => void onLogoutEverywhere()} loading={busy}>
              {t('settings.devices.logoutAll')}
            </Button>
          </>
        }
      >
        <p className='settings__dialog-text'>{t('settings.devices.dialogText')}</p>
      </Modal>
    </section>
  );
}
