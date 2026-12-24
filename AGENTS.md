# chroniqo — Agent Instructions

Mandatory working rules for AI coding agents in this repository. They apply to every
task — no exceptions. Chat responses may use the user's language; code, commits and
documentation stay in English.

## Project Overview

- Self-hosted time tracking web app: **Spring Boot 4 (Java 25)** backend + **React 19 / TypeScript / Vite** PWA frontend, **MariaDB 11.6** with Flyway migrations.
- Backend layout: `src/main/java/com/luxferre/chroniqo` — `api` (REST controllers/DTOs), `service`, `model`, `repository`, `config`, `dto`, `util`, `i18n`, `logging`.
- Frontend layout: `frontend/` — React SPA (`pages`, `components`, `layout`, `auth`, `api`, `lib`, `i18n`, `styles`).
- Database schema: Flyway migrations in `src/main/resources/db/migration`.
- Tests: backend JUnit 5 (unit + `@SpringBootTest` integration tests on an in-memory H2 database — no MariaDB needed for `mvn test`); frontend Vitest, colocated as `*.test.ts(x)`.
- `backlog.md` tracks all work items (IDs like `B-12`, `BUG-3`, `UX-4`) with status and checklists.

## Git Workflow (mandatory)

### 1. GitHub issue per task

Every implementation starts with a GitHub issue describing the content of the
change (what will be done and why).

- **Mandatory first step of every task: before any implementation, ask the
  user whether a GitHub issue should be created for it.** Present the task
  briefly (what will be done and why) together with the question. The question
  itself is never skipped; only an explicit user decision ("no issue") lets
  the work proceed without one.
- Issues are written in English.
- If an issue is wanted: the agent drafts it as part of planning and presents
  it to the user for review before creating it on GitHub. Implementation
  (branch, code changes) starts only after the issue exists.
- Issues are created with the GitHub issue templates (`.github/ISSUE_TEMPLATE/`):
  implementation tasks use the **Implementation Task** template; blank issues are
  disabled, so every issue is filed through a template.
- The branch, commits and pull request of the task reference the issue.

### 2. Branch per task

Never work on `master` directly and never commit to it. Every implementation —
feature, bugfix or chore — lives on its own branch:

| Type                    | Pattern                    | Example                   |
|-------------------------|----------------------------|---------------------------|
| Feature                 | `feat/<short-description>` | `feat/workday-config`     |
| Bug fix                 | `fix/<short-description>`  | `fix/balance-calculation` |
| Chore / docs / refactor | `chore/<short-description>`| `chore/cleanup-pom`       |

### 3. Branch from latest master

Always create the branch from the current `master`:

```bash
git switch master
git pull --ff-only
git switch -c <type>/<description>
```

If the working tree contains uncommitted changes from other work, do not switch
silently — ask the user how to proceed first.

### 4. Definition of Done

An implementation counts as **done only when the full build including all tests passes**:

- Default (backend + frontend): `mvn verify`
- Backend-only change: `mvn verify -Dskip.frontend=true`
- Frontend-only (while iterating): `cd frontend && npm run typecheck && npm test`

A red build or failing test suite means: not done. Fix it or report it — never declare
completion with failing tests. Documentation-only changes do not require a build run,
but must still be self-reviewed.

### 5. Self-review before proposing a commit

When an implementation looks complete, the agent reviews its own work **before**
presenting it to the user:

- `git status` / `git diff`: every change is intentional — no leftover debug code,
  no commented-out code, no secrets or credentials, no unrelated files.
- Code follows the surrounding style and the project conventions below.
- New or changed behaviour is covered by tests (backend JUnit / frontend Vitest).
- User-facing strings exist in both languages: `frontend/src/i18n/de/` and `.../en/`,
  backend messages via `i18n/Messages`.
- Present to the user: summary of changes, list of touched files, the executed
  build/test commands with their results, and a proposed Conventional Commit message.

### 6. User review gate

**No commit without explicit user approval.** Wait for the user's clear go-ahead
(e.g. "commit" / "go ahead"). If changes are requested: apply them, re-verify
(Definition of Done), and present the updated result for review again.

### 7. Committing

After approval, commit on the task branch with the agreed message:

- [Conventional Commits](https://www.conventionalcommits.org/): `feat:`, `fix:`,
  `chore:`, `docs:`, `test:`, `refactor:` — enforced by commitlint; the release
  pipeline derives the changelog from commit messages.
- Imperative mood, English, e.g. `feat(i18n): frontend localization DE/EN (B-11)`.
- Reference the backlog ID when the work item has one.
- Pull requests are created from the PR template (`.github/pull_request_template.md`)
  with all sections filled out against the definition of done; N/A items are marked
  with a short reason, not silently deleted.
- **Never push** unless the user explicitly asks. Pull requests target `master`.

## Project Conventions

- **i18n DE/EN is a product feature**: UI texts, validation/error messages, emails
  and push texts must exist in both languages (`frontend/src/i18n/{de,en}/`, backend
  `i18n/Messages`).
- **Flyway**: schema changes only through new migration files; never edit an
  already-applied migration.
- **Security**: `/api` uses session cookies + CSRF; never bypass validation or
  security layers; never commit `.env` or any secrets.
- **Backend style**: Lombok is used (see `lombok.config`); keep controllers thin,
  business logic in services, validate input at the API boundary.
- **Frontend style**: React Query for server state (`frontend/src/lib/queries.ts`),
  shared UI in `frontend/src/components/`, localized strings via `frontend/src/i18n`.
- **PRs** target `master`; the PR pipeline runs backend + frontend tests, the
  production build, a Docker build and a Trivy scan automatically.
- When you complete a backlog item, update its status and checklists in
  `backlog.md` as part of the change.
