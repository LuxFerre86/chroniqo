import { request } from './http';
import type {
  Absence,
  AbsenceType,
  AppConfig,
  BridgeDaySuggestion,
  CustomHoliday,
  CustomHolidayInput,
  Dashboard,
  DaySummary,
  Device,
  LookupItem,
  PushSubscriptionInput,
  PushTestResult,
  RegisterRequest,
  ReminderSettings,
  TimeEntry,
  TimeEntryInput,
  TotpSetup,
  UpdateProfileRequest,
  UserProfile,
  VacationAccount,
  VerifyEmailStatus,
} from './types';

export const api = {
  // ----- public -----
  getConfig: () => request<AppConfig>('GET', '/api/config'),
  getCountries: () => request<LookupItem[]>('GET', '/api/countries'),
  getSubdivisions: (countryCode: string) =>
    request<LookupItem[]>('GET', `/api/countries/${encodeURIComponent(countryCode)}/subdivisions`),

  // ----- auth -----
  /** Login answers 204 (done) or 202 with `code: 'TOTP_REQUIRED'` (second factor outstanding). */
  login: (email: string, password: string, rememberMe: boolean) =>
    request<{ code?: string }>('POST', '/api/auth/login', {
      form: { username: email, password, ...(rememberMe ? { 'remember-me': 'true' } : {}) },
      suppressUnauthorizedHandler: true,
    }),
  /** Completes a two-factor login; the pending cookie is carried automatically. */
  verifyTwoFactor: (code: string) =>
    request<void>('POST', '/api/auth/2fa/verify', {
      body: { code },
      suppressUnauthorizedHandler: true,
    }),
  logout: () => request<void>('POST', '/api/auth/logout', { suppressUnauthorizedHandler: true }),
  register: (data: RegisterRequest) => request<void>('POST', '/api/auth/register', { body: data }),
  verifyEmail: (token: string) =>
    request<{ status: VerifyEmailStatus }>('POST', '/api/auth/verify-email', { body: { token } }),
  resendVerificationEmail: (email: string) =>
    request<void>('POST', '/api/auth/verification-email/resend', { body: { email } }),
  requestPasswordReset: (email: string) =>
    request<void>('POST', '/api/auth/password-reset/request', { body: { email } }),
  confirmPasswordReset: (token: string, newPassword: string) =>
    request<void>('POST', '/api/auth/password-reset/confirm', { body: { token, newPassword } }),

  // ----- me -----
  getMe: () => request<UserProfile>('GET', '/api/me', { suppressUnauthorizedHandler: true }),
  updateProfile: (data: UpdateProfileRequest) =>
    request<UserProfile>('PUT', '/api/me', { body: data }),
  changePassword: (currentPassword: string, newPassword: string, totpCode?: string) =>
    request<void>('PUT', '/api/me/password', {
      body: { currentPassword, newPassword, ...(totpCode ? { totpCode } : {}) },
    }),
  deleteAccount: (password: string, totpCode?: string) =>
    request<void>('DELETE', '/api/me', { body: { password, ...(totpCode ? { totpCode } : {}) } }),
  getDevices: () => request<Device[]>('GET', '/api/me/devices'),
  logoutEverywhere: () => request<void>('DELETE', '/api/me/devices'),

  // ----- two-factor authentication -----
  startTotpSetup: () => request<TotpSetup>('POST', '/api/me/totp/setup'),
  enableTotp: (code: string) =>
    request<{ recoveryCodes: string[] }>('POST', '/api/me/totp/enable', { body: { code } }),
  disableTotp: (password: string, code: string) =>
    request<void>('POST', '/api/me/totp/disable', { body: { password, code } }),

  // ----- time data -----
  getDashboard: () => request<Dashboard>('GET', '/api/dashboard'),
  getSummary: (from: string, to: string) =>
    request<DaySummary[]>('GET', '/api/summary', { query: { from, to } }),
  getTimeEntries: (from: string, to: string) =>
    request<TimeEntry[]>('GET', '/api/time-entries', { query: { from, to } }),
  createTimeEntry: (data: TimeEntryInput) =>
    request<void>('POST', '/api/time-entries', { body: data }),
  updateTimeEntry: (id: string, data: TimeEntryInput) =>
    request<void>('PUT', `/api/time-entries/${encodeURIComponent(id)}`, { body: data }),
  deleteTimeEntry: (id: string) =>
    request<void>('DELETE', `/api/time-entries/${encodeURIComponent(id)}`),
  getAbsences: (from: string, to: string) =>
    request<Absence[]>('GET', '/api/absences', { query: { from, to } }),
  saveAbsence: (startDate: string, endDate: string, absenceType: AbsenceType) =>
    request<void>('PUT', '/api/absences', { body: { startDate, endDate, absenceType } }),
  deleteAbsences: (from: string, to: string, type?: AbsenceType) =>
    request<void>('DELETE', '/api/absences', { query: { from, to, type } }),
  getVacationAccount: (year: number) =>
    request<VacationAccount>('GET', '/api/vacation', { query: { year } }),
  getBridgeDays: (year: number) =>
    request<BridgeDaySuggestion[]>('GET', '/api/vacation/bridge-days', { query: { year } }),
  setVacationEntitlement: (year: number, days: number) =>
    request<void>('PUT', '/api/vacation/entitlement', { body: { year, days } }),
  getCustomHolidays: () => request<CustomHoliday[]>('GET', '/api/custom-holidays'),
  createCustomHoliday: (input: CustomHolidayInput) =>
    request<CustomHoliday>('POST', '/api/custom-holidays', { body: input }),
  deleteCustomHoliday: (id: string) => request<void>('DELETE', `/api/custom-holidays/${id}`),
  getReminderSettings: () => request<ReminderSettings>('GET', '/api/push/settings'),
  updateReminderSettings: (settings: ReminderSettings) =>
    request<ReminderSettings>('PUT', '/api/push/settings', { body: settings }),
  subscribePush: (subscription: PushSubscriptionInput) =>
    request<void>('POST', '/api/push/subscriptions', { body: subscription }),
  unsubscribePush: (endpoint: string) =>
    request<void>('DELETE', '/api/push/subscriptions', { query: { endpoint } }),
  sendTestPush: () => request<PushTestResult>('POST', '/api/push/test'),
};
