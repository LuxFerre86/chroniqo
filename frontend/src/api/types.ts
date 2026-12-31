/**
 * Facade over the generated API contract types (`types.gen.ts`, generated
 * from the committed OpenAPI spec `openapi.json` by `npm run generate:api-types`).
 *
 * The generated schema names follow the backend DTO class names; the aliases
 * below keep the established frontend names so imports stay stable. Only the
 * UI language union and the DAYS_OF_WEEK constant are hand-maintained —
 * everything else is derived from the contract and checked by CI.
 */
import type { components } from './types.gen';

type Schemas = components['schemas'];

/**
 * Restores the wire truth for response bodies: Jackson serialises every
 * response field, so all keys are always present and `null` marks an empty
 * value. The OpenAPI spec cannot distinguish "optional because absent" from
 * "nullable", so fields without a validation annotation stay optional in the
 * generated types. This helper turns exactly the nullable fields into
 * required keys with an explicit `null` union; non-nullable fields — whether
 * required or genuinely optional — stay as generated. Request bodies keep
 * their optional keys: an omitted key means "not sent".
 */
type NullableKeys<T> = { [K in keyof T]: null extends T[K] ? K : never }[keyof T];

type WireResponse<T> = {
  [K in keyof T as K extends NullableKeys<T> ? K : never]-?: Exclude<T[K], undefined>;
} & {
  [K in keyof T as K extends NullableKeys<T> ? never : K]: T[K];
};

// ---- unions derived from the contract -----------------------------------

/** Absence type a user can book; HOLIDAY is reserved for public holidays. */
export type AbsenceType = NonNullable<Schemas['AbsenceRangeRequest']['absenceType']>;
/** Absence type as it appears in day summaries, including public holidays. */
export type DayAbsenceType = NonNullable<Schemas['DaySummaryResponse']['absenceType']>;
export type DayOfWeekName = NonNullable<Schemas['UserProfileResponse']['firstDayOfWeek']>;
export type VerifyEmailStatus = NonNullable<Schemas['VerifyEmailResponse']['status']>;

export const DAYS_OF_WEEK: DayOfWeekName[] = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
];

/** The UI language is an open string in the contract but a closed set in the app. */
type Language = 'en' | 'de';

// ---- schema aliases ------------------------------------------------------

export type PasswordPolicy = Schemas['PasswordPolicy'];
/**
 * Public configuration. Unlike other responses, `pushPublicKey` keeps its
 * optional key: test fixtures and consumers treat its absence like `null`.
 */
export type AppConfig = Omit<WireResponse<Schemas['AppConfigResponse']>, 'pushPublicKey'> & {
  pushPublicKey?: string | null;
};
export type ReminderSettings = Schemas['ReminderSettingsDto'];
export type PushSubscriptionInput = Schemas['PushSubscriptionRequest'];
export type PushTestResult = Schemas['PushTestResponse'];
export type Device = WireResponse<Schemas['DeviceResponse']>;
export type LookupItem = Schemas['LookupItem'];
export type UserProfile = Omit<WireResponse<Schemas['UserProfileResponse']>, 'language'> & {
  language?: Language;
};
export type TotpSetup = Schemas['TotpSetupResponse'];
export type UpdateProfileRequest = Omit<Schemas['UpdateProfileRequest'], 'language'> & {
  language?: Language;
};
export type RegisterRequest = Omit<Schemas['RegisterRequest'], 'language'> & {
  language?: Language;
};
export type TimeEntry = WireResponse<Schemas['TimeEntryDTO']>;
export type TimeEntryInput = Schemas['TimeEntryRequest'];
export type Absence = WireResponse<Schemas['AbsenceResponse']>;
export type DaySummary = WireResponse<Schemas['DaySummaryResponse']>;
export type WeeklyProgress = Schemas['WeeklyProgressDTO'];
export type CustomHolidayInput = Schemas['CustomHolidayRequest'];
export type CustomHoliday = Schemas['CustomHolidayDTO'];
export type VacationAccount = Schemas['VacationAccountDTO'];
export type BridgeDaySuggestion = Schemas['BridgeDaySuggestionDTO'];
/**
 * The dashboard nests day summaries; the wire mapping applies to the
 * top-level keys only, so the nested fields are re-typed with the facade
 * aliases explicitly.
 */
export type Dashboard = Omit<
  WireResponse<Schemas['DashboardResponse']>,
  'today' | 'lastOpenWorkday' | 'week' | 'weeklyProgress'
> & {
  today: DaySummary | null;
  lastOpenWorkday: DaySummary | null;
  week: DaySummary[];
  weeklyProgress: WeeklyProgress;
};
