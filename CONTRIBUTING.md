# Contributing to chroniqo

Thank you for your interest in contributing! By participating you agree to abide by our [Code of Conduct](CODE_OF_CONDUCT.md). Here's everything you need to get started.

## Development Setup

### Prerequisites

- Java 25
- Maven 3.9+
- Docker & Docker Compose (for running MariaDB locally)
- Node.js 24+ (only needed for working on the frontend with `npm`; the Maven build downloads its own Node for `mvn verify`)

### Getting Started

1. **Clone the repository**
   ```bash
   git clone https://github.com/luxferre86/chroniqo.git
   cd chroniqo
   ```

2. **Configure your environment**
   ```bash
   cp .env.example .env
   # Edit .env with your local values
   ```

3. **Start a local MariaDB**
   ```bash
   docker run -d \
     --name chroniqo-db \
     -e MYSQL_DATABASE=chroniqo \
     -e MYSQL_USER=chroniqo \
     -e MYSQL_PASSWORD=change-me \
     -e MYSQL_ROOT_PASSWORD=root \
     -p 3306:3306 \
     mariadb:13.1
   ```

4. **Run the application**

   Backend (REST API on `http://localhost:8080`, serves the built frontend if present):
   ```bash
   mvn spring-boot:run -Dskip.frontend=true
   ```

   Frontend with hot reload (in a second terminal, proxies `/api` to the backend):
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
   Open `http://localhost:5173`. For local HTTP development set
   `REMEMBER_ME_SECURE_COOKIE_ENABLED=false` in your `.env`.

5. **Run the tests**
   ```bash
   mvn verify                 # backend + frontend (Vitest) tests and the production frontend build
   mvn verify -Dskip.frontend=true   # backend only
   cd frontend && npm test    # frontend only
   mvn verify -Pintegration-db -Dskip.frontend=true   # backend suite on MariaDB (Docker required)
   cd e2e && npm run e2e      # Playwright smoke suite against the Docker image (Docker required, see below)
   ```

   The default runs use an in-memory H2 database whose schema is Hibernate-generated.
   The `integration-db` profile runs the whole backend suite against a real MariaDB
   13.1 (Testcontainers) with every Flyway migration applied — this is the only run
   that exercises the migration scripts, so use it when touching `db/migration/**` or
   the persistence layer. Docker must be running locally for that profile. CI runs the
   same suite in a nightly job and on PRs that touch the migrations; the default PR
   build stays on H2 to keep its runtime unchanged.

6. **Install the API type generator** (only needed when working on the frontend
   outside the Maven build; `mvn verify` installs it automatically)
   ```bash
   cd frontend/tools/api-types && npm ci
   ```

### E2E Smoke Tests (Playwright)

The `e2e/` package holds a small Playwright smoke suite that runs against the
built Docker image (bundled SPA + backend + MariaDB 13.1) — the same setup the
nightly CI job (`.github/workflows/e2e.yml`) uses. It covers the five core
flows (login incl. remember-me, time entry, absence, balance, settings) plus
the PWA cache-header contract, and never runs in the PR build.

Prerequisites: a running Docker daemon and the boot jar.

```bash
mvnw package -DskipTests            # or ./mvnw on Linux — also builds frontend/dist
cd e2e
npm ci
npx playwright install chromium     # once per machine
npm run e2e                         # fresh stack → seed → tests (stack stays up on failure)
npm run compose:down                # tear the stack down afterwards
```

The suite seeds its own verified users per spec (`e2e/seed.sql`, English UI,
test-only password) and serves the app on `http://localhost:18080` — override
with `E2E_BASE_URL` if that port is taken. A single spec runs via
`npx playwright test tests/03-balance.spec.ts`. Keep the suite flake-free:
no wall-clock assertions, no push notifications; expectations are computed
from the seed data.

### Project layout

- `src/main/java` – Spring Boot backend (`api` = REST controllers/DTOs, `service`, `config` = security)
- `frontend/` – React + TypeScript + Vite single-page app (PWA); built by the `frontend-maven-plugin` and packaged into the JAR under `static/`

## Frontend Conventions

- **Component size**: React components over ~300 lines are candidates for splitting.
  Prefer one file per section/feature component in a folder next to the page (e.g.
  `frontend/src/pages/settings/`), and keep pure helpers in their own module so they
  stay unit-testable.
- **Tests are colocated**: every component gets its `*.test.tsx` next to the source
  file, exercising that component directly (with its providers) — not the surrounding
  page as a whole.

## API Contract (OpenAPI + generated types)

The REST API contract lives in the committed file `frontend/openapi.json`; the
frontend types in `frontend/src/api/types.gen.ts` are generated from it, and
`frontend/src/api/types.ts` is a thin facade that keeps the established
frontend type names. The Swagger UI is available in the dev profile — run the
backend with `-Dspring-boot.run.profiles=dev` or `SPRING_PROFILES_ACTIVE=dev`
and open `/swagger-ui.html` after logging in.

When you change a backend DTO or endpoint:

1. Run the backend tests: `mvn test -Dtest=OpenApiContractTest -Dskip.frontend=true`.
   The contract test rewrites `frontend/openapi.json` and fails when the
   committed spec is stale — review the diff and commit the updated file.
2. Regenerate the frontend types: `cd frontend && npm run generate:api-types`
   (runs automatically before `build`, `typecheck` and `dev`). Commit the
   updated `types.gen.ts` together with the spec.
3. Fix the frontend code that no longer typechecks against the new contract —
   `tsc --noEmit` catches breakage at build time instead of at runtime.

CI enforces both directions: the backend contract test fails on a stale spec,
and the lint job regenerates `types.gen.ts` and fails when it was not
regenerated after a spec change.

## Branch Naming

| Type | Pattern | Example |
|------|---------|---------|
| Feature | `feat/<short-description>` | `feat/workday-config` |
| Bug fix | `fix/<short-description>` | `fix/balance-calculation` |
| Chore / refactoring | `chore/<short-description>` | `chore/cleanup-pom` |

## Commit Messages

This project uses [Conventional Commits](https://www.conventionalcommits.org/).
The release pipeline uses commit messages to generate the changelog automatically,
which is published with each entry on the [Releases page](https://github.com/LuxFerre86/chroniqo/releases).

```
feat: add configurable working days per user
fix: correct balance calculation for midnight-spanning entries
chore: remove unused test dependencies
```

## Pull Requests

- Open PRs against `master`
- Make sure `mvn verify` passes locally before pushing
- Keep PRs focused – one logical change per PR
- The PR pipeline runs backend and frontend tests, the production build, a Docker build and a Trivy scan automatically

## Reporting Issues

Use the **Bug Report** template when opening a [GitHub Issue](https://github.com/luxferre86/chroniqo/issues/new/choose). Please include:
- A clear description of the problem
- Steps to reproduce
- Expected vs. actual behaviour
- Your environment (OS, Java version, browser if UI-related)

## Requesting Features

For small, focused improvements, use the **Feature Request** template on [GitHub Issues](https://github.com/luxferre86/chroniqo/issues/new/choose).

For larger ideas or open-ended discussions (e.g. "should we support X?"), open a thread in [GitHub Discussions](https://github.com/luxferre86/chroniqo/discussions) instead — this keeps the issue tracker focused on actionable tasks.

When requesting a feature, please describe:
- The problem you are trying to solve
- Your proposed solution (even if rough)
- Any alternatives you have considered

## ☕ Supporting the project

If chroniqo has been useful to you and you'd like to say thanks, you can
[buy me a coffee](https://www.buymeacoffee.com/luxferre86). Not expected, always appreciated.
