import { useEffect } from 'react';
import { useT } from '../../i18n';
import { AccountSection } from './AccountSection';
import { CustomHolidaysSection } from './CustomHolidaysSection';
import { DangerSection } from './DangerSection';
import { DevicesSection } from './DevicesSection';
import { PasswordSection } from './PasswordSection';
import { ProfileSection } from './ProfileSection';
import { RemindersSection } from './RemindersSection';
import { TwoFactorSection } from './TwoFactorSection';
import { VacationSection } from './VacationSection';
import '../../styles/settings.css';

export function SettingsPage() {
  const { t } = useT();
  useEffect(() => {
    document.title = t('settings.pageTitle');
  }, [t]);

  return (
    <div className='page'>
      <div className='page__header'>
        <h1 className='page__title'>{t('settings.title')}</h1>
      </div>
      <div className='settings'>
        <div className='settings__col'>
          <ProfileSection />
        </div>
        <div className='settings__col'>
          <VacationSection />
          <CustomHolidaysSection />
          <RemindersSection />
          <PasswordSection />
          <TwoFactorSection />
          <DevicesSection />
          <AccountSection />
          <DangerSection />
        </div>
      </div>
    </div>
  );
}
