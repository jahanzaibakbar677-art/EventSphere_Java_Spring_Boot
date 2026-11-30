# EventSphere — Setup Guide

Step-by-step instructions for running EventSphere on a new machine (Windows, macOS or Linux).

## 1. Install prerequisites

| Tool | Version | Needed for |
|---|---|---|
| Docker Desktop | recent | running everything with Compose, and the integration tests (Testcontainers) |
| JDK | 21 (e.g. Eclipse Temurin) | building/running without Docker, running tests |
| Maven | 3.9+ | building and testing |
| Git | any | cloning |

Check: `docker --version`, `java -version` (must report 21), `mvn -version`.

## 2. Get the code

Unzip `02_EventSphere_Java_Spring_Boot.zip` or clone the repository, then open a terminal in
`02_EventSphere_Java_Spring_Boot/`.

## 3. Configure the environment

```bash
cp .env.example .env                 # PowerShell: Copy-Item .env.example .env
openssl rand -base64 48              # run twice: one value for JWT_SECRET, one for TICKET_TOKEN_SECRET
```

No OpenSSL on Windows? Use PowerShell:

```powershell
[Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
```

Edit `.env`: set `POSTGRES_PASSWORD`, `REDIS_PASSWORD`, `JWT_SECRET`, `TICKET_TOKEN_SECRET`. Keep
`SPRING_PROFILES_ACTIVE=dev` to load demo data, or use `prod` for an empty database and JSON logs.

## 4. Start the stack

```bash
docker compose up --build -d
docker compose ps                    # postgres and redis should be "healthy"
docker compose logs -f app           # wait for "Started EventSphereApplication"
```

Open:

- Swagger UI — http://localhost:8080/swagger-ui.html
- Health — http://localhost:8080/actuator/health (should be `{"status":"UP"}`)

Stop with `docker compose down`; add `-v` to delete the database volume (fresh start next time).

## 5. Database migrations

Migrations run automatically when the application starts (Flyway, `src/main/resources/db/migration`,
plus `db/seed` in the `dev` profile). Flyway records applied versions in `flyway_schema_history`.

Apply migrations manually, without the API (Compose network name is `<folder>_default`, check with
`docker network ls`):

```bash
docker run --rm --network 02_eventsphere_java_spring_boot_default \
  -v "$PWD/src/main/resources/db/migration:/flyway/sql" flyway/flyway:10 \
  -url=jdbc:postgresql://postgres:5432/eventsphere -user=eventsphere -password=<POSTGRES_PASSWORD> migrate
```

Reset the database: `docker compose down -v && docker compose up -d`.

## 6. Run without Docker (optional)

1. Start PostgreSQL 16 and Redis 7 (or `docker compose up -d postgres redis`).
2. Create the database and user if you are not using Compose:
   ```sql
   CREATE USER eventsphere WITH PASSWORD 'change-me';
   CREATE DATABASE eventsphere OWNER eventsphere;
   ```
3. Export variables (PowerShell uses `$env:NAME="value"`):
   ```bash
   export DB_URL=jdbc:postgresql://localhost:5432/eventsphere DB_USERNAME=eventsphere DB_PASSWORD=change-me
   export REDIS_HOST=localhost REDIS_PASSWORD=<your redis password>
   ```
4. `mvn spring-boot:run` (the `dev` profile is the default and supplies development-only secrets).

## 7. Run the tests

```bash
mvn test        # 41 unit tests, no Docker needed
mvn verify      # + 48 integration tests; Docker must be running (Testcontainers starts postgres:16-alpine)
```

Reports: `target/surefire-reports` (unit) and `target/failsafe-reports` (integration).
The integration tests use the `test` profile (`src/test/resources/application-test.yml`): caching
disabled, scheduled jobs effectively paused, test-only secrets, no demo data.

Also available: `scripts/concurrency-check.sh` runs the oversell scenario directly against PostgreSQL:

```bash
DATABASE_URL=postgresql://eventsphere:<password>@localhost:5432/eventsphere ./scripts/concurrency-check.sh
```

## 8. Try the main flow in Swagger UI

1. `POST /auth/login` as `customer@eventsphere.dev` / `Customer@12345`; click **Authorize**, paste the token.
2. `GET /events` → pick an event; `GET /events/{id}` → pick a `ticketCategories[].id`.
3. `POST /bookings` → note the booking `id`.
4. `POST /payments` with header `Idempotency-Key: any-unique-value-123` → note the payment `id`.
5. `POST /payments/{id}/simulate-success` → booking becomes CONFIRMED.
6. `GET /tickets` → copy a `verificationToken`.
7. Log in as `techwave@eventsphere.dev` / `Organizer@12345` (or the organizer of your event) and call
   `POST /tickets/verify` with the token, then `POST /tickets/{id}/check-in`.

## 9. Continuous integration

`.github/workflows/ci.yml` runs on every push and pull request: sets up Temurin JDK 21 with Maven
caching, runs `mvn -B verify` (unit + integration tests using the runner's Docker), uploads test reports,
and validates `docker-compose.yml`. A failing build marks the commit red.

## 10. Troubleshooting

| Symptom | Fix |
|---|---|
| `JWT_SECRET ... must be configured` at startup | Set `JWT_SECRET`/`TICKET_TOKEN_SECRET` (prod profile has no defaults) |
| `must decode to at least 256 bits` | Use `openssl rand -base64 48` output |
| `Set POSTGRES_PASSWORD in .env` from Compose | Create `.env` from `.env.example` |
| Health shows Redis `DOWN` | Check `REDIS_PASSWORD` matches in `.env`; `docker compose logs redis` |
| Integration tests fail with "Could not find a valid Docker environment" | Start Docker Desktop |
| `Schema-validation: missing table` | The database was created by something other than Flyway; reset it (`docker compose down -v`) |
| Port 8080/5432/6379 in use | Change `APP_PORT`, `POSTGRES_PORT`, `REDIS_PORT` in `.env` |
