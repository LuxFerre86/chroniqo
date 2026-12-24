-- Seed data for the Playwright smoke suite (e2e/): one dedicated, verified
-- user per spec so the specs stay independent and parallel-safe.
--
-- The e2e compose stack always starts with an empty database (fresh
-- containers), so the inserts never collide with existing rows.
-- Password for every account: E2eSmoke!2026 (bcrypt, cost 12) — a test-only
-- constant for throwaway accounts, not a secret.

INSERT INTO users (id, email, password_hash, first_name, last_name,
                   weekly_target_hours, enabled, created_at, language)
VALUES
  ('e2e00001-0000-4000-8000-000000000001', 'e2e-login@chroniqo.test',
   '$2b$12$ZaJeJz7XpijFCP33z6ryJuqLMlW42gmt4vzpx1eN5HrfrTo0cdXVq', 'Eva', 'Login', 40, 1, NOW(), 'en'),
  ('e2e00002-0000-4000-8000-000000000002', 'e2e-entry@chroniqo.test',
   '$2b$12$ZaJeJz7XpijFCP33z6ryJuqLMlW42gmt4vzpx1eN5HrfrTo0cdXVq', 'Eva', 'Entry', 40, 1, NOW(), 'en'),
  ('e2e00003-0000-4000-8000-000000000003', 'e2e-balance@chroniqo.test',
   '$2b$12$ZaJeJz7XpijFCP33z6ryJuqLMlW42gmt4vzpx1eN5HrfrTo0cdXVq', 'Eva', 'Balance', 40, 1, NOW(), 'en'),
  ('e2e00004-0000-4000-8000-000000000004', 'e2e-absence@chroniqo.test',
   '$2b$12$ZaJeJz7XpijFCP33z6ryJuqLMlW42gmt4vzpx1eN5HrfrTo0cdXVq', 'Eva', 'Absence', 40, 1, NOW(), 'en'),
  ('e2e00005-0000-4000-8000-000000000005', 'e2e-settings@chroniqo.test',
   '$2b$12$ZaJeJz7XpijFCP33z6ryJuqLMlW42gmt4vzpx1eN5HrfrTo0cdXVq', 'Eva', 'Settings', 40, 1, NOW(), 'en');

-- Monday to Friday for every seeded user (drives the daily target hours).
INSERT INTO user_workdays (user_id, workday)
SELECT u.id, d.workday
FROM users u
CROSS JOIN (
  SELECT 'MONDAY' AS workday UNION ALL SELECT 'TUESDAY' UNION ALL SELECT 'WEDNESDAY'
  UNION ALL SELECT 'THURSDAY' UNION ALL SELECT 'FRIDAY'
) d
WHERE u.email LIKE 'e2e-%@chroniqo.test';

-- Vacation account for the absence spec: 30 days in the current year.
INSERT INTO vacation_entitlements (id, user_id, entitlement_year, days)
SELECT UUID(), u.id, YEAR(CURDATE()), 30
FROM users u
WHERE u.email = 'e2e-absence@chroniqo.test';
