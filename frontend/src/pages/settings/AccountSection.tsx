import { useAuth } from '../../auth/AuthContext';
import { useT } from '../../i18n';
import { formatDateTime } from '../../lib/dates';

export function AccountSection() {
  const { t } = useT();
  const { user } = useAuth();

  return (
    <section className='card settings__section' aria-labelledby='settings-account'>
      <h3 className='settings__heading' id='settings-account'>
        {t('settings.account.title')}
      </h3>
      <div className='settings__stats'>
        <div className='settings__stat'>
          <div className='settings__stat-label'>{t('settings.account.memberSince')}</div>
          <div className='settings__stat-value'>
            {formatDateTime(user?.createdAt, t('settings.account.unknown'))}
          </div>
        </div>
        <div className='settings__stat'>
          <div className='settings__stat-label'>{t('settings.account.lastLogin')}</div>
          <div className='settings__stat-value'>
            {formatDateTime(user?.lastLoginAt, t('settings.account.never'))}
          </div>
        </div>
      </div>
    </section>
  );
}
