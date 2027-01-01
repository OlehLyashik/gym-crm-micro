# Gym CRM — Spring Boot + Spring Security (JWT)

REST API for a gym CRM (trainees, trainers, trainings). Built with Spring Boot 3, Spring Data JPA, Spring Security with JWT Bearer tokens, brute force protection, Actuator health indicators and Micrometer Prometheus metrics. Environments are configured with Spring profiles (`local`, `dev`, `stg`, `prod`).

## Microservices

| Directory | Service | Port |
|---|---|---|
| `discovery-server/` | Eureka discovery server | 8761 |
| `.` (root) | Main gym CRM | 8080 |
| `trainer-workload-service/` | Monthly workload of trainers (in-memory H2) | 8081 |

Start each one in its own terminal, in this order:

```bash
mvn -f discovery-server/pom.xml spring-boot:run
mvn -f trainer-workload-service/pom.xml spring-boot:run
mvn spring-boot:run
```

`JWT_SECRET` and `EUREKA_URL` must match between the services. Registration in Eureka can take up to a minute after start.

### Workload API (port 8081, Bearer token required)

| Method | Path | Who | Description |
|---|---|---|---|
| `POST` | `/api/v1/workloads` | service token (`ROLE_SERVICE`) | Add or delete training duration |
| `GET` | `/api/v1/workloads/{username}` | the trainer or a service | Summary by years and months |
| `GET` | `/api/v1/workloads/{username}/years/{year}/months/{month}` | the trainer or a service | One month |

Swagger UI: `http://localhost:8081/swagger-ui.html`.

Durations are in minutes. The workload service does not know about logout: a trainer token stays valid there until it expires.

### When is a training deleted?
There is no endpoint for deleting a single training. Trainings are removed when a trainee profile is deleted (cascade). Only trainings dated today or later are reported as `DELETE`; past ones were really worked and stay counted.

### Failure handling
The main service reports a change after its database commit, through a Resilience4j circuit breaker. If the workload service is unavailable, the user request still succeeds and the lost update is logged with its `transactionId`. It is not retried, and the workload data is lost on restart of the workload service.

## Requirements
- Java 21
- Maven 3.9+
- MySQL 8 (only for `dev`, `stg` and `prod`)

## Quick start
The default profile is `local`. It uses an in-memory H2 database, so no setup is needed.

```bash
mvn spring-boot:run
```

- Application: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html` (use **Authorize** and paste a JWT to call protected endpoints)
- H2 console (`local` only): `http://localhost:8080/h2-console` (JDBC URL `jdbc:h2:mem:gym_crm_local`, user `sa`, empty password)

On every start the training types `Fitness`, `Yoga`, `Zumba`, `Stretching` and `Resistance` are seeded if missing. A trainer is registered with the `id` of one of them (`specializationId`); the list is available at `GET /api/v1/training-types`.

## Profiles

| Profile | Database | Schema (`ddl-auto`) | Log level (`com.epam.gym`) |
|---|---|---|---|
| `local` | H2 in memory | `create-drop` | `DEBUG` |
| `dev` | MySQL `gym_crm_dev` (created if missing) | `update` | `DEBUG` |
| `stg` | MySQL `gym_crm_stg` | `validate` | `INFO` |
| `prod` | MySQL `gym_crm_prod` | `validate` | `WARN` |

Run with a specific profile (the quotes are needed in PowerShell):

```bash
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
```

The profile can also be set with the `SPRING_PROFILES_ACTIVE` environment variable.

`stg` and `prod` only validate the schema, so the tables must exist before the first start. The project has no migration scripts. For a training setup, start the application once with the `dev` profile and `DB_URL` pointing to the target database.

## Configuration

### Environment variables

| Variable | Used by | Description |
|---|---|---|
| `DB_URL` | `dev`, `stg`, `prod` | JDBC URL. Each profile has a default. |
| `DB_USERNAME` | `dev`, `stg`, `prod` | Database user. **Required**, no default. |
| `DB_PASSWORD` | `dev`, `stg`, `prod` | Database password. **Required**, no default. |
| `JWT_SECRET` | all | Base64-encoded HMAC secret, at least 256 bits. **Set it for `stg` and `prod`**: the built-in default is only meant for local work. |
| `JWT_EXPIRATION_MS` | all | Token lifetime in milliseconds. Default `3600000` (1 hour). |
| `CORS_ALLOWED_ORIGINS` | all | Comma-separated list of allowed origins. Default `http://localhost:3000,http://localhost:8080`. |

### Application properties (`application.yml`)

| Property | Default | Description |
|---|---|---|
| `security.brute-force.max-attempts` | `3` | Failed logins before the account is locked |
| `security.brute-force.lock-duration-minutes` | `5` | Lock duration (also the window in which failures are counted) |

## Security

### Authentication flow
1. Register with `POST /api/v1/trainees` or `POST /api/v1/trainers`. The response contains the generated `username`, the generated `password` (shown only once) and a JWT `token`.
2. Later, log in with `POST /api/v1/auth/login` to get a new JWT.
3. Send the token with every other request: `Authorization: Bearer <token>`.
4. Log out with `POST /api/v1/auth/logout`. The token stops working immediately.

```bash
# register a trainee
curl -X POST http://localhost:8080/api/v1/trainees \
  -H "Content-Type: application/json" \
  -d '{"firstName":"Oleh","lastName":"Liashyk"}'

# log in
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"Oleh.Liashyk","password":"<password>"}'

# call a protected endpoint
curl http://localhost:8080/api/v1/trainees/Oleh.Liashyk \
  -H "Authorization: Bearer <token>"
```

In PowerShell use `curl.exe` instead of `curl`, or use Swagger UI.

### Details
- **Credentials.** The username is `FirstName.LastName`, with a number appended if it is taken (`John.Doe`, `John.Doe1`, ...). The password is 10 random letters and digits. A person cannot be registered as both trainee and trainer.
- **Password storage.** Passwords are hashed with BCrypt (the salt is generated per password and stored inside the hash).
- **Login.** `AuthService` authenticates through Spring Security's `AuthenticationManager` (`CustomUserDetailsService` + BCrypt). Inactive accounts cannot log in.
- **JWT.** Signed with an HMAC key from `JWT_SECRET`. The token contains the username (`sub`) and the role (`ROLE_TRAINEE` or `ROLE_TRAINER`) and expires after `JWT_EXPIRATION_MS`.
- **Brute force protection.** After 3 failed logins the user is locked for 5 minutes and gets `423 Locked`. User names are compared case-insensitively. A successful login resets the counter, and failures older than the lock duration are forgotten.
- **Logout.** The token is put on an in-memory blacklist until it expires. Requests with a blacklisted token get `401`, and so does a logout without a valid token.
- **Access rules.** A user can read and change only their own data (`403` otherwise).
- **CORS.** Allowed origins come from `CORS_ALLOWED_ORIGINS`. Allowed methods: `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`. Allowed headers: `Authorization`, `Content-Type`, `X-Transaction-Id`.
- **Stateless.** No HTTP sessions and no CSRF tokens.

## API

| Method | Path | Auth | Description |
|---|---|---|---|
| `POST` | `/api/v1/trainees` | public | Register a trainee |
| `POST` | `/api/v1/trainers` | public | Register a trainer |
| `POST` | `/api/v1/auth/login` | public | Log in, returns a JWT |
| `PUT` | `/api/v1/auth/login` | Bearer | Change password |
| `POST` | `/api/v1/auth/logout` | Bearer | Log out (invalidates the token) |
| `GET`, `PUT`, `DELETE` | `/api/v1/trainees/{username}` | Bearer | Trainee profile |
| `GET`, `PUT` | `/api/v1/trainers/{username}` | Bearer | Trainer profile |
| `GET` | `/api/v1/trainees/{username}/unassigned-trainers` | Bearer | Active trainers not assigned to the trainee |
| `PUT` | `/api/v1/trainees/{username}/trainers` | Bearer | Update the trainee's trainers |
| `GET` | `/api/v1/trainees/{username}/trainings` | Bearer | Trainee trainings (`periodFrom`, `periodTo`, `trainerName`, `trainingType`) |
| `GET` | `/api/v1/trainers/{username}/trainings` | Bearer | Trainer trainings (`periodFrom`, `periodTo`, `traineeName`) |
| `PATCH` | `/api/v1/trainees/{username}/status` | Bearer | Activate or deactivate a trainee |
| `PATCH` | `/api/v1/trainers/{username}/status` | Bearer | Activate or deactivate a trainer |
| `POST` | `/api/v1/trainings` | Bearer | Add a training |
| `GET` | `/api/v1/training-types` | Bearer | List training types |

### Errors
Errors are returned as JSON: `timestamp`, `status`, `error`, `message`, `transactionId`.

| Status | When |
|---|---|
| `400` | Invalid body or parameters |
| `401` | Missing, invalid, expired or logged-out token; wrong credentials |
| `403` | Access to another user's data |
| `404` | Entity or resource not found |
| `423` | Account locked by brute force protection |

Every response has an `X-Transaction-Id` header, which also appears in the logs (passwords are masked).

## Actuator and Prometheus
Public endpoints:
- `GET /actuator/health` — includes the custom `gymDatabase` and `gymUsers` indicators
- `GET /actuator/prometheus` — includes the custom counters:
  - `gym_trainee_registrations_total`
  - `gym_trainer_registrations_total`
  - `gym_trainings_created_total`
  - `gym_auth_failures_total`
- `GET /actuator/info`

`GET /actuator/metrics` requires a Bearer token.

## Known limitations
- Brute force counters and the token blacklist are kept in memory. They are reset on restart and are not shared between several instances. Horizontal scaling needs `LoginAttemptTracker` and `TokenBlacklist` implementations backed by a shared store (for example Redis).
- The H2 console is enabled only in the `local` profile.
- There are no database migrations for `stg` and `prod` (see Profiles).

## Tests and coverage

```bash
mvn test          # run the tests
mvn clean verify  # run the tests and check coverage (at least 80% of lines)
```

The coverage report is in `target/site/jacoco/index.html`.
