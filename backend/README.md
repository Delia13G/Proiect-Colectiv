# Cliq Backend (Quarkus + Java 21 + PostgreSQL)

## Quick Start (Local Development)

### 1. Generate Local JWT RSA Keys (one-time)
Private keys are **not committed** to Git. Generate local dev keys in the gitignored `.certs/` folder:

```bash
cd backend
./scripts/generate-jwt-keys.sh
```

In production/staging, set `JWT_PRIVATE_KEY_LOCATION` and `JWT_PUBLIC_KEY_LOCATION` via environment variables.

### 2. Start PostgreSQL & Quarkus Dev Mode
```bash
docker compose up -d
cd backend
./mvnw quarkus:dev
```

- **Swagger UI**: `http://localhost:8080/q/swagger-ui`
- **OpenAPI Spec**: `http://localhost:8080/q/openapi`
- **Quarkus Dev UI**: `http://localhost:8080/q/dev`

Flyway automatically runs `db/migration/V1__init_core.sql` (and `db/dev-seed/V2__dev_seed_data.sql` in `%dev`).

> **Upgrading from pre-Flyway local DB?** If your local `db_proiect` volume still has old tables created by `drop-and-create`, reset the volume once so Flyway can initialize cleanly:
> ```bash
> docker compose down -v && docker compose up -d
> ```
> Demo accounts seeded in `%dev`: `andreea@example.com`, `vlad@example.com`, `elena@example.com` (password: `DemoPass123!`).

### 3. Run Automated Tests
Tests use **Quarkus Dev Services PostgreSQL** and dynamically generated ephemeral RSA keys (`JwtTestKeyResource`)—no manual DB or key setup required:

```bash
cd backend
./mvnw test
```

## Package & Migration Ownership (Team of 4)

- **Dev 1 (Core/Auth/Profiles/Media)**: `com.proiect.common`, `com.proiect.auth`, `com.proiect.profile`, `com.proiect.media`
- **Dev 2 (PRO Lens + Notifications)**: `com.proiect.pro`, `com.proiect.notification` (implement `NotificationPublisher`)
- **Dev 3 (SOCIAL + DATING Lenses)**: `com.proiect.social`, `com.proiect.dating`
- **Dev 4 (Chat + WebSockets)**: `com.proiect.chat` (implement `ChatProvisioningService` & `RealtimeEventBus`)

> **Flyway Migration Naming**: Use timestamped versions (`VYYYYMMDD_HHMM__short_description.sql`) in `src/main/resources/db/migration/` to avoid version collisions across parallel branches.
