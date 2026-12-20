# Changelog

> **Note:** Starting with version 2026.12.3, new changelog entries are published on the
> [GitHub Releases page](https://github.com/LuxFerre86/chroniqo/releases) instead of this
> file. The entries below are the historical record up to that version.

## [2026.12.3] - 2026-12-20

### Maintenance
- Merge pull request #106 from LuxFerre86/chore/dependency-security-updates
- Merge pull request #105 from LuxFerre86/chore/issue-workflow-agentsmd
- chore(deps): frontend npm update, fix audit findings (#104)
- docs: require GitHub issue per implementation task (#103)
- chore(deps): backend Spring Boot 4.1.4, Tomcat 11.0.30, BOM patches (#104)

## [2026.12.2] - 2026-12-20

### Added
- feat(push): log push service error reason on failed delivery (B-4)
- feat(push): add test notification endpoint and settings button (B-4)


### Fixed
- fix(push): send with aes128gcm encoding, FCM rejects legacy aesgcm (B-4)
- fix(push): retry reminder until a device accepts and log delivery results (B-4)


### Maintenance
- Merge pull request #102 from LuxFerre86/feat/push-test-notification
- docs: recommend TZ setting for push reminder times (B-4)

## [2026.12.1] - 2026-12-20

### Maintenance
- Merge pull request #101 from LuxFerre86/chore/agents-instructions
- docs: add agent instructions with git workflow and project conventions

## [2026.12.0] - 2026-12-20

### Maintenance
- Merge pull request #100 from LuxFerre86/chore/readme-update
- docs: rework README with feature table and architecture diagram

## [2026.11.19] - 2026-11-15

### Added
- feat(year): yearly overview with statistics and month comparison (B-12)


### Maintenance
- Merge pull request #99 from LuxFerre86/feature/year-overview

## [2026.11.18] - 2026-11-15

### Added
- feat(i18n): frontend localization DE/EN with language switch (B-11)
- feat(i18n): backend localization (DE/EN) with user language (B-11)


### Maintenance
- Merge pull request #98 from LuxFerre86/feature/i18n

## [2026.11.17] - 2026-11-15

### Added
- web push reminders (B-4)


### Fixed
- resolve Trivy findings in push dependencies


### Maintenance
- Merge pull request #97 from LuxFerre86/feature/push-reminders
- docs: add VAPID variables to .env.example

## [2026.11.16] - 2026-11-15

### Added
- custom days off treated like public holidays (B-9)


### Maintenance
- Merge pull request #96 from LuxFerre86/feature/custom-holidays

## [2026.11.15] - 2026-11-15

### Added
- vacation account with entitlement and booking limit (B-2)
- absence types flextime day, parental leave, business trip, special leave (B-1)


### Maintenance
- Merge pull request #95 from LuxFerre86/feature/absence-types

## [2026.11.14] - 2026-11-15

### Added
- feat(ui): UX improvements UX-1 to UX-8


### Maintenance
- Merge pull request #94 from LuxFerre86/feature/ux-improvements

## [2026.11.13] - 2026-11-15

### Added
- feat(auth): allow resending the verification email
- feat(profile): support one decimal place in weekly target hours


### Fixed
- fix(time): reject bookings on absence days and clarify range message
- fix(absence): delete only the selected absence type in range
- fix(absence): flush deletes before inserting replacement absences


### Maintenance
- Merge pull request #93 from LuxFerre86/bugfix/po-review-findings

## [2026.11.12] - 2026-11-14

### Added
- feat(ui): rounded accent bar on active nav item and nav tooltips (G-06)
- feat(ui): add direction markers to dashboard balance values (G-03)
- feat(ui): account menu with avatar replaces name and logout button (G-01)


### Maintenance
- Merge pull request #92 from LuxFerre86/feature/shell-polish
- chore(ui): unify navigation label to Month; UI audit found no German text (G-05)
- refactor(ui): replace hard-coded colours with theme tokens (G-04)
- style(ui): raise tertiary text contrast to AA and min font size to 12px (G-02)

## [2026.11.11] - 2026-11-14

### Maintenance
- Merge pull request #91 from LuxFerre86/feature/settings-polish
- Settings: working days as chips ordered by the regional week start (S-03)
- Settings: drop email and version duplicated in the sidebar footer (S-02)
- Settings: two-column layout on wide screens (S-01)

## [2026.11.10] - 2026-11-14

### Maintenance
- Merge pull request #90 from LuxFerre86/feature/time-dialog-polish
- Put the primary dialog action on the right, Close on the left (Z-05)
- Use 24-hour HH:MM time fields independent of browser locale (Z-04)
- Show the date as text and make it editable on demand (Z-03)
- Make the entry type tabs a bordered segmented control (Z-02)
- Use full width for the editor when a day has no bookings (Z-01)

## [2026.11.9] - 2026-11-14

### Maintenance
- Merge pull request #89 from LuxFerre86/feature/month-view-polish
- Mobile month list: week headers with weekly sums, compact empty days (M-04)
- Clarify scope of target and worked hours with hint lines (M-03)
- Give days off and weekends their own surface instead of opacity (M-02)
- Reduce calendar noise: hide empty 0:00, heat tint, absence dots with legend (M-01)

## [2026.11.8] - 2026-11-14

### Maintenance
- Merge pull request #88 from LuxFerre86/feature/dashboard-redesign
- Replace the dashboard loading spinner with a skeleton (D-06)
- Add target line, today highlight and empty state to the week chart (D-04)
- Restructure the dashboard into a hero with progress ring and KPI column (D-02)
- Make Log Time the primary dashboard action (D-03)
- Tone down the glow of the today figure (D-05)
- Align dashboard header with the content column (D-01)

## [2026.11.7] - 2026-11-14

### Maintenance
- Merge pull request #87 from LuxFerre86/feature/scoped-month-and-year-balance
- Show month balance with year balance as secondary value
- Scope month stats to the month and label the year balance

## [2026.11.6] - 2026-11-14

### Maintenance
- Merge pull request #86 from LuxFerre86/feature/neutral-future-days
- Show neutral target on future workdays in month view

## [2026.11.5] - 2026-11-14

### Maintenance
- Merge pull request #85 from LuxFerre86/feature/locale-first-day-of-week
- Start calendars on the first day of the week of the user's country

## [2026.11.4] - 2026-11-14

### Fixed
- log authenticated user instead of anonymous


### Maintenance
- Merge pull request #84 from LuxFerre86/fix/logging-filter-user-context

## [2026.11.3] - 2026-11-14

### Fixed
- declare Lombok annotation processor explicitly for JDK 23+


### Maintenance
- Merge pull request #83 from LuxFerre86/chore/upgrade-to-java-25
- chore: upgrade project to Java 25

## [2026.11.2] - 2026-11-14

### Maintenance
- Merge pull request #82 from LuxFerre86/chore/update-dependencies-2026-11
- chore: update dependencies and reduce CVE findings

## [2026.11.1] - 2026-11-14

### Maintenance
- Merge pull request #81 from LuxFerre86/fix/github-actions-deprecations
- ci: update GitHub Actions to Node 24 versions and pin ubuntu-24.04

## [2026.11.0] - 2026-11-14

### Added
- Vaadin replacement - add frontend structure with initial React components and configuration


### Maintenance
- Merge pull request #80 from LuxFerre86/feature/vaadin-replacement

## [2026.10.0] - 2026-10-03

### Maintenance
- Merge pull request #79 from LuxFerre86/chore/update-dependencies
- chore: update dependencies

## [2026.06.2] - 2026-06-19

### Added
- enhance time entry dialog with improved layout and functionality for absence management
- allow multiple time entries per day with updated data handling and validation


### Maintenance
- Merge pull request #77 from LuxFerre86/feature/multiple-day-bookings

## [2026.06.1] - 2026-06-18

### Added
- enhance logging throughout the application for better traceability


### Maintenance
- Merge pull request #75 from LuxFerre86/feature/extended-logging

## [2026.06.0] - 2026-06-18

### Maintenance
- Merge pull request #76 from LuxFerre86/chore/update-dependencies
- chore: update dependencies

## [2026.05.0] - 2026-05-01

### Maintenance
- Merge pull request #74 from LuxFerre86/chore/dependency-update
- chore: update dependencies

## [2026.04.13] - 2026-04-07

### Added
- add "Today" button to month view for quick navigation


### Maintenance
- Merge pull request #73 from LuxFerre86/feat/added-quick-nav-today-button-to-month-view

## [2026.04.12] - 2026-04-07

### Added
- add optional notes field to time entries with validation for maximum length


### Maintenance
- Merge pull request #72 from LuxFerre86/feat/add-optional-notes-field-to-time-entries

## [2026.04.11] - 2026-04-06

### Fixed
- update JAVA_OPTS in Dockerfile to remove G1NewCollectionHeuristicPercent setting


### Maintenance
- Merge pull request #71 from LuxFerre86/fix/dockerfile

## [2026.04.10] - 2026-04-06

### Fixed
- inject Clock into SummaryService to eliminate flaky midnight test


### Maintenance
- Merge pull request #70 from LuxFerre86/chore/optimize-dashboard-view-performance
- chore: optimize dashboard view performance by refactoring balance calculation and enhancing summary data retrieval

## [2026.04.9] - 2026-04-06

### Added
- update application configuration and enhance Dockerfile for better runtime handling


### Maintenance
- Merge pull request #69 from LuxFerre86/feat/update-config-and-java-docs

## [2026.04.8] - 2026-04-06

### Added
- implement user account deletion functionality and related repository methods


### Maintenance
- Merge pull request #68 from LuxFerre86/feat/user-account-deletion-via-settings

## [2026.04.7] - 2026-04-06

### Maintenance
- Merge pull request #67 from LuxFerre86/chore/dependency-update
- chore: update dependencies to latest versions in pom.xml and package.json

## [2026.04.6] - 2026-04-06

### Maintenance
- Merge pull request #66 from LuxFerre86/chore/update-README
- chore: update README with Docker setup instructions and environment variable details

## [2026.04.5] - 2026-04-06

### Added
- add Flyway integration and initial database schema for user management


### Maintenance
- Merge pull request #65 from LuxFerre86/feat/flyway-integration

## [2026.04.4] - 2026-04-06

### Added
- introduce AbsenceTypeDTO for absence classification and update related references


### Maintenance
- Merge pull request #64 from LuxFerre86/feat/introduce-AbsenceTypeDTO

## [2026.04.3] - 2026-04-06

### Fixed
- fixed width and height for the time entry dialog on tab change


### Maintenance
- Merge pull request #63 from LuxFerre86/fix/fixed-width-and-heigh-for-time-entry-dialog

## [2026.04.2] - 2026-04-06

### Fixed
- actuator health is permitted for anonymous users


### Maintenance
- Merge pull request #62 from LuxFerre86/fix/actuator-not-public

## [2026.04.1] - 2026-04-06

### Fixed
- working hours can now be recorded both on public holidays and on days with absences.


### Maintenance
- Merge pull request #61 from LuxFerre86/fix/working-hours-on-holidays-or-absence

## [2026.04.0] - 2026-04-06

### Fixed
- SummaryServiceIntegrationTest


### Maintenance
- Merge pull request #60 from LuxFerre86/fix/summary-service-integration-test

## [2026.03.42] - 2026-03-31

### Added
- use new icon instead of clock emojis
- added custom favicon
- changed theme_color and icon for PWA


### Maintenance
- Merge pull request #58 from LuxFerre86/feat/pwa-design

## [2026.03.41] - 2026-03-30

### Added
- enhance docker compose healthcheck with use of actuator


### Maintenance
- Merge pull request #57 from LuxFerre86/feat/enhance-docker-healthcheck

## [2026.03.40] - 2026-03-29

### Added
- enhance holiday and absence handling with new DTOs and improved CSS styling


### Maintenance
- Merge pull request #56 from LuxFerre86/feature/enhance-holdiay-and-absence-handling

## [2026.03.39] - 2026-03-27

### Maintenance
- Merge pull request #55 from LuxFerre86/chore/update-dockerfile
- chore: update Dockerfile

## [2026.03.38] - 2026-03-27

### Added
- add public holiday detection based on country and subdivision codes


### Maintenance
- Merge pull request #53 from LuxFerre86/feature/public-holiday-detection-via-country-and-subdivision
- Merge branch 'master' into feature/public-holiday-detection-via-country-and-subdivision

## [2026.03.37] - 2026-03-27

### Maintenance
- Merge pull request #54 from LuxFerre86/chore/bump-up-spring-and-vaadin
- chore: bump Spring Boot to 4.0.5 and Vaadin to 25.0.8

## [2026.03.36] - 2026-03-22

### Added
- working days are now configurable individual per user


### Maintenance
- Merge pull request #52 from LuxFerre86/feat/configurable-working-days

## [2026.03.35] - 2026-03-21

### Added
- add weekly target hours in register view as mandatory field


### Maintenance
- Merge pull request #51 from LuxFerre86/feature/add-working-hours-in-register

## [2026.03.34] - 2026-03-21

### Added
- implement multi-session real-time UI synchronisation via Vaadin @Push


### Maintenance
- Merge pull request #50 from LuxFerre86/feature/refresh-views-on-update-event

## [2026.03.33] - 2026-03-15

### Maintenance
- Merge pull request #49 from LuxFerre86/chore/custom-github-release-token
- chore: using a custom PAT for pushing

## [2026.03.32] - 2026-03-15

### Maintenance
- Merge pull request #45 from LuxFerre86/chore/buy-me-a-coffee
- chore: buy me a coffee

## [2026.03.31] - 2026-03-15

### Maintenance
- Merge pull request #44 from LuxFerre86/chore/github-workflows-and-readme
- chore: improved *.md files

## [2026.03.30] - 2026-03-15

### Maintenance
- Merge pull request #43 from LuxFerre86/chore/github-workflows-and-readme
- chore: added bug/feature and PR templates and improved *.md files

## [2026.03.29] - 2026-03-15

### Maintenance
- Merge pull request #42 from LuxFerre86/chore/add-better-javadocs
- chore: improved java docs

## [2026.03.28] - 2026-03-15

### Maintenance
- Merge pull request #41 from LuxFerre86/chore/improve-test-coverage
- chore: improved test coverage

## [2026.03.27] - 2026-03-15

### Fixed
- removed not blank cookie domain validation


### Maintenance
- Merge pull request #40 from LuxFerre86/fix/removed-not-blank-cookie-domain-validation

## [2026.03.26] - 2026-03-15

### Added
- improved password validation


### Maintenance
- Merge pull request #39 from LuxFerre86/feature/improved-password-validation

## [2026.03.25] - 2026-03-15

### Maintenance
- Merge pull request #38 from LuxFerre86/chrore/docker-compose-example
- chore: mariadb port binding for localhost only
- chore: docker-compose.yaml as example/template compose

## [2026.03.24] - 2026-03-15

### Fixed
- potential NPE in auto login feature


### Maintenance
- Merge pull request #37 from LuxFerre86/fix/potential-auto-login-npe

## [2026.03.23] - 2026-03-14

### Added
- changed time picker steps to 5 minutes


### Maintenance
- Merge pull request #36 from LuxFerre86/feat/time-picker-steps

## [2026.03.22] - 2026-03-14

### Added
- added additional validation persist time records


### Maintenance
- Merge pull request #35 from LuxFerre86/feat/time-entry-persist-validation

## [2026.03.21] - 2026-03-14

### Maintenance
- Merge pull request #34 from LuxFerre86/chore/removed-roadmap
- chore: removed roadmap

## [2026.03.20] - 2026-03-14

### Maintenance
- Merge pull request #33 from LuxFerre86/chore/readme-and-security-md
- chore: improved readme.md and added and security.md

## [2026.03.19] - 2026-03-13

### Added
- added mariadb service in docker compose with initial schema


### Maintenance
- Merge pull request #32 from LuxFerre86/feature/added-mariadb-with-init-schema-in-docker-compose

## [2026.03.18] - 2026-03-13

### Fixed
- implemented mandatory property validation


### Maintenance
- Merge pull request #31 from LuxFerre86/fix/mandatory-property-validation

## [2026.03.17] - 2026-03-13

### Fixed
- auto login after email verification


### Maintenance
- Merge pull request #30 from LuxFerre86/fix/auto-login-after-verfiy

## [2026.03.16] - 2026-03-11

### Fixed
- changed app name consistent in lowercase


### Maintenance
- Merge pull request #29 from LuxFerre86/fix/app-name-in-lowercase

## [2026.03.15] - 2026-03-11

### Fixed
- missing equal sign in .env.example


### Maintenance
- Merge pull request #28 from LuxFerre86/fix/typo-env-example

## [2026.03.14] - 2026-03-11

### Added
- user registration is now disabled by default and can be enabled/dsiabled via env argument


### Maintenance
- Merge pull request #27 from LuxFerre86/feature/registration-disbaled-by-default

## [2026.03.13] - 2026-03-11

### Added
- weekly target hours can now be configured in settings with values 0-80


### Maintenance
- Merge pull request #26 from LuxFerre86/feature/weekly-target-hourse-bound-validation

## [2026.03.12] - 2026-03-11

### Fixed
- avoid too much user details in error notifications/logs


### Maintenance
- Merge pull request #25 from LuxFerre86/fix/avoid-too-much-user-details-in-exceptions-and-logs

## [2026.03.11] - 2026-03-11

### Fixed
- avoid full email addresses in app logs


### Maintenance
- Merge pull request #24 from LuxFerre86/fix/app-log-privacy

## [2026.03.10] - 2026-03-11

### Added
- added account lock after 5 unsuccessful login attempts


### Maintenance
- Merge pull request #23 from LuxFerre86/feature/improved-login-security
- chore: move user services

## [2026.03.9] - 2026-03-09

### Maintenance
- Merge pull request #22 from LuxFerre86/chore/go-public
- chore: added Trivy Scan for PR build
- chore: removed unused dependencies
- chore: added LICENSE and README.md
- chore: CONTRIBUTING.md
- chore: improved .gitignore
- chore: remember-me config as env parameters

## [2026.03.8] - 2026-03-08

### Fixed
- using jackson-core in 3.1.0 due to CVE-2026-29062


### Maintenance
- Merge pull request #21 from LuxFerre86/fix/CVE-2026-29062

## [2026.03.7] - 2026-03-08

### Added
- improved docker compose wit healthcheck


### Maintenance
- Merge pull request #20 from LuxFerre86/feature/improve-docker-compose

## [2026.03.6] - 2026-03-08

### Added
- improved PR and release pipelines


### Maintenance
- Merge pull request #19 from LuxFerre86/feature/improve-pr-and-release-pipelines

## [2026.03.5] - 2026-03-08

### Added
- improved weekly progress visualization


### Maintenance
- Merge pull request #18 from LuxFerre86/feature/improve-weekly-progress-visualization

## [2026.03.4] - 2026-03-08

### Added
- improved workday determination


### Maintenance
- Merge pull request #17 from LuxFerre86/feature/improve-workday-determination

## [2026.03.3] - 2026-03-08

### Added
- improved test coverage


### Maintenance
- Merge pull request #16 from LuxFerre86/feature/test-coverage

## [2026.03.2] - 2026-03-03

### Fixed
- show always balance and hours worked zero if a minus value was calculated / also not show worked hours and balance if weekend or absence


### Maintenance
- Merge pull request #15 from LuxFerre86/fix/calculate-correct-balance-and-worked-hours

## [2026.03.1] - 2026-03-03

### Added
- Refactoring of TimeEntryService and AbsenceService and create a wrapping TimeTrackingService feat: merged UserService and AuthenticationService


### Maintenance
- Merge pull request #14 from LuxFerre86/feature/service-layer-refactoring-part-2

## [2026.03.0] - 2026-03-01

### Added
- replaces yearService, monthService and dashboardService with new summaryService


### Fixed
- code inspections


### Maintenance
- Merge pull request #13 from LuxFerre86/feature/service-layer-refactoring

## [2026.02.11] - 2026-02-28

### Added
- successful authentication via remember-me leads to an update of the last login timestamp


### Maintenance
- Merge pull request #12 from LuxFerre86/feature/remember-me-with-last-login-audit

## [2026.02.10] - 2026-02-27

### Added
- all texts and dates on views consistently using UK locale


### Maintenance
- Merge pull request #11 from LuxFerre86/feature/texts-english

## [2026.02.9] - 2026-02-27

### Added
- upgrade spring-boot to 4.0.3 and vaadin to 25.0.6


### Maintenance
- Merge pull request #10 from LuxFerre86/feature/dependency-upgrade

## [2026.02.8] - 2026-02-27

### Added
- add remember-me check box to login view


### Maintenance
- Merge pull request #9 from LuxFerre86/feature/remember-me

## [2026.02.7] - 2026-02-23

### Added
- showing app version in navbar


### Maintenance
- Merge pull request #8 from LuxFerre86/feature/navbar-with-app-version

## [2026.02.6] - 2026-02-22

### Fixed
- make statistic card responsive for monthly view


### Maintenance
- Merge pull request #7 from LuxFerre86/feature/statistic-card-responsive

## [2026.02.5] - 2026-02-22

### Added
- added new Dashboard view as root view


### Maintenance
- Merge pull request #6 from LuxFerre86/feature/dashboard

## [2026.02.4] - 2026-02-22

### Fixed
- loginView is shown without exception


### Maintenance
- Merge pull request #5 from LuxFerre86/feature/login-and-register

## [2026.02.3] - 2026-02-22

### Maintenance
- Merge pull request #4 from LuxFerre86/feature/login-and-register
- Added new authentication feature with login, register, password reset and password forget functionality.

## [2026.02.2] - 2026-02-18

### Fixed
- statistics also considering today's time entry


### Maintenance
- Merge pull request #3 from LuxFerre86/feature/time-stats

## [2026.02.1] - 2026-02-15

### Added
- init UI locale from users browser locale with Locale.UK fallback


### Maintenance
- Merge pull request #2 from LuxFerre86/feature/user-locale

## [2026.02.0] - 2026-02-15

### Added
- improved GitHub production release


### Maintenance
- Merge pull request #1 from LuxFerre86/feature/responsive-design
- Redesign
- Initial commit
- Initial commit
- Initial commit
- Initial commit
- Initial commit
- Initial commit
- Initial commit
