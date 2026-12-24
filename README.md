# chroniqo

A self-hosted time tracking web application built with Spring Boot and React.

Track your working hours, manage absences, and monitor your work-time balance — all in a clean, privacy-friendly interface you host yourself.

![Java](https://img.shields.io/badge/Java-25-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.2-green)
![React](https://img.shields.io/badge/React-19-blue)
![License](https://img.shields.io/badge/License-AGPL%20v3-blue)

## ✨ Features

| Feature | Description |
|---------|-------------|
| Time Tracking | Daily entries with start/end/break, notes, decimal weekly targets (e.g. 37.5 h) |
| Dashboard | Today's summary, weekly progress, running balance |
| Month / Year View | Calendar overview, heatmap, monthly comparison, yearly KPIs |
| Absences | Vacation, sick, flextime day, parental leave, business trip, special leave |
| Holidays | Automatic public holidays by country/region, plus custom days off |
| Vacation Account | Yearly entitlement, taken/planned/remaining, booking limit |
| Work-Time Balance | Automatic overtime/undertime across any period |
| Push Reminders | Start/end reminders per device, Web Push (optional, VAPID) |
| DE / EN | UI, error messages, emails and push texts localized per user |
| Auth | Email verification, password reset, revocable remember-me, device management, account deletion |
| Docker | Multi-arch image, Compose, health check |

## 🏗 Architecture

```mermaid
flowchart LR
    P["PWA<br/>React 19"] -->|"REST /api<br/>session + CSRF"| A["Spring Boot 4<br/>API"]
    A --> F[Flyway]
    F --> DB[(MariaDB 13.1)]
    A --> M[SMTP<br/>Mails]
    A --> W[Web Push<br/>Reminders]
```

## 🛠 Tech Stack

| Layer      | Technology                                               |
|------------|----------------------------------------------------------|
| Backend    | Java 25, Spring Boot 4, Spring Security, Spring Data JPA |
| Frontend   | React 19, TypeScript, Vite (installable PWA)             |
| API        | REST/JSON (`/api`), session cookie + CSRF protection     |
| Database   | MariaDB 13.1                                             |
| Build      | Maven, frontend-maven-plugin (Node/npm)                  |
| Deployment | Docker, GitHub Container Registry                        |

## 🚀 Quick Start

### Option 1: Docker Compose

**Prerequisites:** Docker and Docker Compose

1. **Clone the repository:**
```bash
git clone https://github.com/luxferre86/chroniqo.git
cd chroniqo
```

2. **Create `.env`:**
```bash
cp .env.example .env
```

3. **Set required values in `.env`:**
- `APP_BASE_URL` (for local Docker usually `http://localhost:8080`)
- `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`
- `GMAIL_USERNAME`, `GMAIL_PASSWORD`
- `REMEMBER_ME_KEY` (for example `openssl rand -base64 32`)
- `MARIADB_ROOT_PASSWORD` (required by the MariaDB image when using `docker-compose.yaml`)

4. **Start the stack:**

Use prebuilt image from GHCR:
```bash
docker compose up -d
```

Use local image build (uses `docker-compose.local.yaml`):
```bash
docker compose -f docker-compose.local.yaml up -d --build
```

> **Note:** An existing local volume created with `mariadb:11.6` cannot be upgraded in place to 13.1 (MariaDB supports in-place upgrades only along consecutive release series). Recreate the volume for local development: `docker compose down -v && docker compose up -d` (this deletes local dev data; production is unaffected).

5. **Open chroniqo:**

Go to [http://localhost:8080](http://localhost:8080).

6. **View logs (optional):**
```bash
docker compose logs -f chroniqo
```

### Option 2: Manual Setup (Development)

**Prerequisites:**
- Java 25+
- Maven 3.9+
- MariaDB 13.1+
- Node.js 24+ (only for frontend development; `mvn verify` downloads its own Node)

1. **Set up MariaDB:**
```bash
mysql -u root -p
CREATE DATABASE chroniqo CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'chroniqo'@'localhost' IDENTIFIED BY 'your-password';
GRANT ALL PRIVILEGES ON chroniqo.* TO 'chroniqo'@'localhost';
FLUSH PRIVILEGES;
EXIT;
```

2. **Configure environment variables:**

Create a `.env` file or export variables:
```bash
export APP_BASE_URL=http://localhost:8080
export DATABASE_URL=jdbc:mariadb://localhost:3306/chroniqo
export DATABASE_USERNAME=chroniqo
export DATABASE_PASSWORD=your-password
export GMAIL_USERNAME=you@gmail.com
export GMAIL_PASSWORD=your-app-password
export REMEMBER_ME_KEY=$(openssl rand -base64 32)
export REGISTRATION_ENABLED=true
```

3. **Run in development mode:**

Backend (API on port 8080):
```bash
mvn spring-boot:run -Dskip.frontend=true
```

Setting `SPRING_PROFILES_ACTIVE=dev` additionally serves the Swagger UI at
`http://localhost:8080/swagger-ui.html` (login required). Keep the profile
unset everywhere outside your machine.

Frontend with hot reload (proxies `/api` to the backend; open `http://localhost:5173`):
```bash
cd frontend
npm install
npm run dev
```

4. **Build production artifact (optional):**
```bash
mvn clean verify
java -jar target/chroniqo-*.jar
```

The React app is bundled into the JAR and served together with the API at `http://localhost:8080`.

## ✅ Tests

Run unit/integration tests (backend and frontend):

```bash
mvn test
```

For a full verification run:

```bash
mvn verify
```

Tests use an in-memory H2 datasource and dedicated settings from `src/test/resources/application.properties`, so no external MariaDB is required for `mvn test`.

## ⚙️ Configuration Reference

All configuration is done via environment variables. Use [`.env.example`](.env.example) as a starting point.

### Essential Variables

| Variable            | Description                                    | Example                                |
|---------------------|------------------------------------------------|----------------------------------------|
| `APP_BASE_URL`      | **Required**. Public URL of your application   | `https://chroniqo.example.com`         |
| `DATABASE_URL`      | **Required**. JDBC connection string           | `jdbc:mariadb://mariadb:3306/chroniqo` |
| `DATABASE_USERNAME` | **Required**. Database user                    | `chroniqo`                             |
| `DATABASE_PASSWORD` | **Required**. Database password                | `strong-password`                      |
| `GMAIL_USERNAME`    | **Required**. Gmail address for sending emails | `noreply@example.com`                  |
| `GMAIL_PASSWORD`    | **Required**. Gmail App Password               | `abcdefghijklmnop`                     |
| `REMEMBER_ME_KEY`   | **Required**. Secret key (min. 32 chars)       | Generate: `openssl rand -base64 32`    |

### Optional Variables

| Variable                            | Description                 | Default     |
|-------------------------------------|-----------------------------|-------------|
| `REGISTRATION_ENABLED`              | Allow new user registration | `false`     |
| `REMEMBER_ME_SECURE_COOKIE_ENABLED` | Use HTTPS-only cookies      | `true`      |
| `REMEMBER_ME_COOKIE_DOMAIN`         | Cookie domain               | *(empty)*   |
| `FORWARD_HEADERS_STRATEGY`          | Set to `framework` behind a reverse proxy that sends `X-Forwarded-*` headers (see below) | `none` |
| `TZ`                                | Application timezone        | `UTC`       |
| `APP_VERSION`                       | Displayed version string    | `dev`       |
| `VAPID_PUBLIC_KEY` / `VAPID_PRIVATE_KEY` / `VAPID_SUBJECT` | VAPID key pair and contact (`mailto:you@example.com`) enabling Web Push reminders; without them the feature is hidden | *(empty)* |
| `TOTP_ENCRYPTION_KEY` | Base64-encoded 32-byte (256-bit) AES key that encrypts the TOTP secrets at rest; without it two-factor authentication is hidden | *(empty)* |
| `TOTP_SECURE_COOKIE_ENABLED` | `Secure` flag on the short-lived pending cookie of the 2FA login; keep it enabled behind HTTPS | `true` |
| `SPRING_PROFILES_ACTIVE` | Spring profile activation; set to `dev` only for local development to enable the Swagger UI at `/swagger-ui.html` (authentication still required) — **leave empty in production** | *(empty)* |

### Push reminders (optional)

Reminders are delivered as Web Push notifications to devices the user opts in to in the settings. Generate a key pair once (e.g. `npx web-push generate-vapid-keys`) and keep it stable, otherwise existing subscriptions stop working. Reminder times follow the server time zone (`TZ`) — set `TZ` in your `.env` (e.g. `Europe/Berlin`) so reminder times match your local wall clock instead of the container default UTC. The settings offer a test notification to verify delivery end to end.

**Data protection:** for every enabled device the push endpoint URL and its encryption keys are stored with the user account and are deleted when the device is disabled or the account is deleted. Notifications are routed through the browser vendor's push service (e.g. Google, Mozilla, Apple) and contain no time-tracking data beyond a short reminder text.

### Two-factor authentication (optional)

Users can protect their account with a time-based one-time password (TOTP, RFC 6238) in addition to their password. The feature is available only when `TOTP_ENCRYPTION_KEY` is set (generate with `openssl rand -base64 32`); without it the settings section stays hidden and the app runs unchanged.

- Secrets are generated server-side and stored AES-256-GCM encrypted; ten single-use recovery codes (only stored as SHA-256 hashes) act as a fallback and are shown exactly once during setup.
- After the password step the login asks for the authenticator code (or a recovery code); the "stay logged in" cookie is only issued after a successful second factor. Entering five wrong codes locks the account like five wrong passwords do.
- Disabling 2FA and the critical account actions (password change, account deletion) require a valid code while 2FA is active; disabling also signs out all other devices. A password reset does not disable 2FA. Users receive an info email when 2FA is enabled or disabled.

**Key loss:** `TOTP_ENCRYPTION_KEY` must be kept stable and backed up. If it is lost, users with 2FA enabled can no longer log in (the server refuses to start in that state and asks for the key). To unlock them manually, clear the `totp_enabled`, `totp_secret_cipher` and `totp_last_used_step` columns for the affected users in the `users` table (and delete their `recovery_codes` rows) — they can then sign in with the password alone and re-enable 2FA.

### Docker-specific Variable

| Variable                 | Description                                             |
|--------------------------|---------------------------------------------------------|
| `MARIADB_ROOT_PASSWORD`  | Required by MariaDB container initialization (Compose). |

## 📊 Database Schema

The schema is managed by Flyway migrations and applied on startup. See `src/main/resources/db/migration` for migration files.

> **Upgrading to `V11` (token hashing):** Authentication tokens (email verification, password reset) are now stored only as SHA-256 hashes. The migration invalidates all pending tokens, so verification and password-reset emails sent before the upgrade stop working — users simply re-request them (resend link on the login page, or the password-reset form).

> **Upgrading to `V12` (device management):** Remember-me cookies are now backed by database-stored device tokens (SHA-256 hashed, rotated on every use, revocable per device). The cookie format changed, so all users with an old remember-me cookie are simply asked to log in again on their next visit. Password changes and password resets now log out all other devices of the user; the settings offer a device list with a "log out everywhere" action that keeps the current device signed in.

| Table | Purpose |
|-------|---------|
| `users` | User accounts, authentication state, profile, language |
| `user_workdays` | Working days configuration per user |
| `time_entries` | Daily time tracking records (multiple per day) |
| `absences` | Absence bookings by type |
| `vacation_entitlements` | Yearly vacation entitlement per user |
| `custom_holidays` | User-defined days off (single day or range, optional recurring) |
| `push_subscriptions` | Web push endpoints per device |
| `reminder_settings` | Per-user reminder configuration |
| `remember_me_tokens` | Persistent remember-me tokens per device (SHA-256 hashed) |

```mermaid
erDiagram
    users ||--o{ user_workdays : "working days"
    users ||--o{ time_entries : "books"
    users ||--o{ absences : "books"
    users ||--o{ vacation_entitlements : "entitled"
    users ||--o{ custom_holidays : "defines"
    users ||--o{ push_subscriptions : "subscribes"
    users ||--o{ remember_me_tokens : "signs in from"
    users ||--|| reminder_settings : "configures"
```

## 🐳 Deployment

### Docker

chroniqo ships as a multi-arch Docker image (`linux/amd64`, `linux/arm64`) on GitHub Container Registry.

- `docker-compose.yaml`: uses `ghcr.io/luxferre86/chroniqo:latest`
- `docker-compose.local.yaml`: builds from local `Dockerfile`

Start default deployment:

```bash
docker compose up -d
```

Start local-build deployment:

```bash
docker compose -f docker-compose.local.yaml up -d --build
```

### Verifying the image

Release images are cryptographically signed (Sigstore keyless) and ship signed SBOM and provenance attestations. To confirm an image originates from this repository's release workflow before deploying (requires the [cosign CLI](https://docs.sigstore.dev/cosign/system_config/installation/)):

```bash
cosign verify \
  --certificate-identity-regexp='^https://github\.com/LuxFerre86/chroniqo/' \
  --certificate-oidc-issuer=https://token.actions.githubusercontent.com \
  ghcr.io/luxferre86/chroniqo:<version>
```

Inspect the attached SBOM and build provenance:

```bash
cosign download attestation ghcr.io/luxferre86/chroniqo:<version> | jq
docker buildx imagetools inspect ghcr.io/luxferre86/chroniqo:<version>
```

### Reverse Proxy (Nginx/Traefik)

For production deployments with HTTPS, use a reverse proxy and set `FORWARD_HEADERS_STRATEGY=framework`
so that the application recognizes the original HTTPS request (and marks its cookies as `Secure`):

**Nginx Example:**
```nginx
server {
    listen 443 ssl http2;
    server_name chroniqo.example.com;
    
    ssl_certificate /path/to/cert.pem;
    ssl_certificate_key /path/to/key.pem;
    
    location / {
        proxy_pass http://localhost:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

## 🔧 Troubleshooting

### Email verification emails not received

**Possible causes:**
- Incorrect `GMAIL_USERNAME` or `GMAIL_PASSWORD`
- Using regular Gmail password instead of App Password
- Gmail blocked the login attempt (check Gmail security settings)

**Solutions:**
1. Verify credentials in `.env`
2. Create an [App Password](https://support.google.com/accounts/answer/185833) if not done yet
3. Check application logs: `docker compose logs chroniqo`
4. Check spam folder

### Database connection failed

**Symptoms:** Application fails to start with connection errors

**Solutions:**
1. Verify MariaDB is running: `docker compose ps mariadb`
2. Check database credentials in `.env`
3. For Docker Compose: Use `DATABASE_URL=jdbc:mariadb://mariadb:3306/chroniqo`
4. For external DB: Use correct host and port
5. Check MariaDB logs: `docker compose logs mariadb`

### "baseUrl must be configured" error

**Cause:** `APP_BASE_URL` environment variable is not set

**Solution:** Add to `.env`:
```env
# Development
APP_BASE_URL=http://localhost:8080

# Production
APP_BASE_URL=https://chroniqo.example.com
```

### Login fails after registration

**Cause:** Account is not verified yet (email verification pending)

**Solution:**
1. Check your email for verification link
2. Click the link to activate your account
3. If no email received, see "Email verification emails not received" above

## 🔐 Security Best Practices

- ✅ **Never commit `.env`** – It's in `.gitignore` by default
- ✅ **Use strong passwords** – For database and remember-me key
- ✅ **Enable HTTPS in production** – Set `REMEMBER_ME_SECURE_COOKIE_ENABLED=true`
- ✅ **Restrict registration** – Set `REGISTRATION_ENABLED=false` if invite-only
- ✅ **Keep dependencies updated** – Run `mvn versions:display-dependency-updates`
- ✅ **Backup database regularly** – MariaDB volumes contain all user data

## 💾 Backup & Restore

### Backup

```bash
# Full database backup
docker compose exec mariadb mysqldump -u chroniqo -p chroniqo > chroniqo_backup_$(date +%Y%m%d).sql

# Backup Docker volumes
docker run --rm -v chroniqo_mariadb-data:/data -v $(pwd):/backup ubuntu tar czf /backup/mariadb-data-backup.tar.gz -C /data .
```

### Restore

```bash
# Restore from SQL dump
docker compose exec -T mariadb mysql -u chroniqo -p chroniqo < chroniqo_backup_YYYYMMDD.sql

# Restore Docker volume
docker run --rm -v chroniqo_mariadb-data:/data -v $(pwd):/backup ubuntu tar xzf /backup/mariadb-data-backup.tar.gz -C /data
```

## 🤝 Contributing

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.

- **Found a bug?** → [Open a Bug Report](https://github.com/luxferre86/chroniqo/issues/new?template=bug_report.yml)
- **Have an idea?** → [Open a Feature Request](https://github.com/luxferre86/chroniqo/issues/new?template=feature_request.yml) or start a [Discussion](https://github.com/luxferre86/chroniqo/discussions)
- **Want to contribute code?** → See [CONTRIBUTING.md](CONTRIBUTING.md) for setup and PR guidelines
- **Code of Conduct:** This project follows the [Contributor Covenant](CODE_OF_CONDUCT.md)

## 📄 License

This project is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)**.

You are free to use, modify, and self-host this software. If you use it to provide a network service, you must make the complete source code — including any modifications — available to your users under the same license.

For commercial use without these obligations, contact the author via GitHub for a commercial license. See [LICENSE](LICENSE) for full terms.

## 🙏 Support & Community

- **Bug reports:** [GitHub Issues](https://github.com/luxferre86/chroniqo/issues/new?template=bug_report.yml)
- **Feature requests:** [GitHub Issues](https://github.com/luxferre86/chroniqo/issues/new?template=feature_request.yml)
- **Questions & ideas:** [GitHub Discussions](https://github.com/luxferre86/chroniqo/discussions)
- **Security vulnerabilities:** See [SECURITY.md](SECURITY.md) — please do not use public issues
- **Support the project:** [☕ Buy Me a Coffee](https://www.buymeacoffee.com/luxferre86)

---

**Made with joy by [LuxFerre86](https://github.com/luxferre86)**
