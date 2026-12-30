# Spring Boot Authentication and Authorization Service

An Authentication and authorization service with email/password login, Google login, email verification, TOTP, JWTs, Refresh Tokens and basic role-based access control.

## Stack

- Java 21 and Spring Boot
- Spring Security
- PostgreSQL 16
- Redis 7
- DynamoDB Local
- Gradle and Docker Compose
- Springdoc OpenAPI

## Features

- Local signup and BCrypt password hashing
- Email verification through Gmail SMTP
- Google OpenID Connect login
- JWT access tokens
- Rotating refresh tokens stored in DynamoDB Local
- TOTP two-factor authentication with QR-code setup
- USER and ADMIN route protection
- Swagger UI

## Architecture

### System overview

```mermaid
flowchart LR
    Client[Browser or API Client]:::client --> API[Spring Boot Auth Service]:::service
    API --> Postgres[PostgreSQL]:::database
    API --> Redis[Redis]:::cache
    API --> Dynamo[DynamoDB]:::database
    API --> Gmail[Gmail SMTP]:::external
    API <--> Google[Google OIDC]:::external

    classDef client fill:#DBEAFE,stroke:#2563EB,color:#1E3A8A
    classDef service fill:#DCFCE7,stroke:#16A34A,color:#14532D
    classDef database fill:#FEF3C7,stroke:#D97706,color:#78350F
    classDef cache fill:#FFE4E6,stroke:#E11D48,color:#881337
    classDef external fill:#F3E8FF,stroke:#9333EA,color:#581C87
```

The service keeps user identities in PostgreSQL, temporary verification state in Redis, and refresh tokens in DynamoDB Local. Gmail and Google OIDC are external integrations.

### Local signup and email verification

```mermaid
flowchart LR
    Client[API Client]:::client --> Controller[Auth Controller]:::controller
    Controller --> Service[Auth Service]:::service
    Service --> Users[User Repository]:::repository
    Users --> Postgres[(PostgreSQL)]:::database
    Service --> Redis[(Redis verification token)]:::cache
    Service --> Mail[JavaMailSender]:::service
    Mail --> Gmail[Gmail SMTP]:::external

    classDef client fill:#DBEAFE,stroke:#2563EB,color:#1E3A8A
    classDef controller fill:#E0F2FE,stroke:#0284C7,color:#0C4A6E
    classDef service fill:#DCFCE7,stroke:#16A34A,color:#14532D
    classDef repository fill:#FCE7F3,stroke:#DB2777,color:#831843
    classDef database fill:#FEF3C7,stroke:#D97706,color:#78350F
    classDef cache fill:#FFE4E6,stroke:#E11D48,color:#881337
    classDef external fill:#F3E8FF,stroke:#9333EA,color:#581C87
```

### Token validation and protected APIs

```mermaid
flowchart LR
    Client[API Client]:::client --> Filter[JWT Authentication Filter]:::security
    Filter --> JWT[JWT Service]:::service
    JWT --> Protected[Protected Controller]:::controller
    Protected --> Users[User Repository]:::repository
    Users --> Postgres[(PostgreSQL)]:::database
    Refresh[Refresh Token Service]:::service --> Dynamo[(DynamoDB)]:::database

    classDef client fill:#DBEAFE,stroke:#2563EB,color:#1E3A8A
    classDef security fill:#FEE2E2,stroke:#DC2626,color:#7F1D1D
    classDef controller fill:#E0F2FE,stroke:#0284C7,color:#0C4A6E
    classDef service fill:#DCFCE7,stroke:#16A34A,color:#14532D
    classDef repository fill:#FCE7F3,stroke:#DB2777,color:#831843
    classDef database fill:#FEF3C7,stroke:#D97706,color:#78350F
```

The access-token role controls `/api/me` and `/api/admin/**`. Refresh tokens are random values stored in DynamoDB with active and expiry fields.

### Google login

```mermaid
flowchart LR
    Browser[Browser]:::client --> Spring[Spring Security OAuth2 Client]:::security
    Spring <--> Google[Google OIDC]:::external
    Spring --> Handler[OAuth Login Success Handler]:::controller
    Handler --> Auth[Auth Service]:::service
    Auth --> Users[(PostgreSQL users)]:::database
    Auth --> Refresh[(DynamoDB)]:::database

    classDef client fill:#DBEAFE,stroke:#2563EB,color:#1E3A8A
    classDef security fill:#FEE2E2,stroke:#DC2626,color:#7F1D1D
    classDef controller fill:#E0F2FE,stroke:#0284C7,color:#0C4A6E
    classDef service fill:#DCFCE7,stroke:#16A34A,color:#14532D
    classDef database fill:#FEF3C7,stroke:#D97706,color:#78350F
    classDef external fill:#F3E8FF,stroke:#9333EA,color:#581C87
```

### TOTP setup and login

```mermaid
flowchart LR
    Client[API Client]:::client --> TwoFactor[Two Factor Service]:::service
    TwoFactor --> QR[QR-code response]:::response
    QR --> App[Authenticator App]:::external
    App --> Code[Six-digit TOTP code]:::client
    Code --> TwoFactor
    TwoFactor --> Users[(PostgreSQL user settings)]:::database

    classDef client fill:#DBEAFE,stroke:#2563EB,color:#1E3A8A
    classDef service fill:#DCFCE7,stroke:#16A34A,color:#14532D
    classDef response fill:#E0F2FE,stroke:#0284C7,color:#0C4A6E
    classDef database fill:#FEF3C7,stroke:#D97706,color:#78350F
    classDef external fill:#F3E8FF,stroke:#9333EA,color:#581C87
```

## Request sequences

### Signup and email verification

```mermaid
sequenceDiagram
    autonumber
    participant C as API Client
    participant AC as Auth Controller
    participant AS as Auth Service
    participant PG as PostgreSQL
    participant R as Redis
    participant G as Gmail SMTP

    C->>AC: POST /api/auth/signup
    AC->>AS: signup(request)
    AS->>PG: Save unverified user
    AS->>R: Save hashed verification token with TTL
    AS->>G: Send verification link
    AS-->>C: 201 Created
    C->>AC: GET /api/auth/verify-email?token=...
    AC->>AS: verifyEmail(token)
    AS->>R: Read and delete token
    AS->>PG: Mark email verified
    AS-->>C: 200 OK
```

### Password login and refresh-token rotation

```mermaid
sequenceDiagram
    autonumber
    participant C as API Client
    participant AS as Auth Service
    participant PG as PostgreSQL
    participant D as DynamoDB

    C->>AS: POST /api/auth/login
    AS->>PG: Load user and verify BCrypt hash
    AS->>D: Store refresh token
    AS-->>C: Access token and refresh token
    C->>AS: POST /api/auth/refresh
    AS->>D: Mark current refresh token inactive
    AS->>D: Store replacement token hash
    AS-->>C: Replacement token pair
```

### Google OpenID Connect login

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser
    participant S as Spring Security
    participant G as Google OIDC
    participant A as Auth Service
    participant P as PostgreSQL
    participant D as DynamoDB

    B->>S: GET /oauth2/authorization/google
    S->>G: Redirect to Google consent
    G-->>S: Authorization code callback
    S->>G: Exchange code for OIDC identity
    S->>A: Handle verified Google profile
    A->>P: Find or create user
    A->>D: Store refresh token
    A-->>B: JSON token response
```

### TOTP-protected login

```mermaid
sequenceDiagram
    autonumber
    participant C as API Client
    participant AS as Auth Service
    participant TF as Two Factor Service
    participant D as DynamoDB

    C->>AS: POST /api/auth/login
    AS-->>C: Pending two-factor token
    C->>TF: POST /api/auth/2fa/login with TOTP code
    TF->>TF: Verify current code against stored secret
    TF->>D: Store refresh token
    TF-->>C: Access token and refresh token
```

## Data storage

| Component | Use |
| --- | --- |
| PostgreSQL | User profiles, roles, provider details, and TOTP settings |
| Redis | Email-verification tokens with a 24-hour expiry |
| DynamoDB Local | Refresh tokens, active state, and expiry timestamps |

## API overview

| Method | Endpoint | Purpose |
| --- | --- | --- |
| POST | `/api/auth/signup` | Register a local account |
| GET | `/api/auth/verify-email` | Verify an email token |
| POST | `/api/auth/login` | Log in with email and password |
| POST | `/api/auth/refresh` | Rotate a refresh token |
| POST | `/api/auth/logout` | Revoke a refresh token |
| GET | `/oauth2/authorization/google` | Start Google login |
| POST | `/api/auth/2fa/setup` | Generate a TOTP secret and QR code |
| POST | `/api/auth/2fa/verify-setup` | Enable TOTP after code verification |
| POST | `/api/auth/2fa/login` | Finish a TOTP-protected login |
| GET | `/api/me` | Return the signed-in user |
| GET | `/api/admin/users` | List users for ADMIN only |

## Local run

Requirements: Java 21, Docker, a Gmail app password, and Google OAuth credentials for the Google-login flow.

```bash
cp .env.example .env
openssl rand -base64 32
```

Add the generated value to `JWT_SECRET` in `.env`. The service will not start without it. Add the Gmail address and app password to `MAIL_USERNAME` and `MAIL_PASSWORD`.

```bash
sdk list java
sdk install java 21.0.12-amzn

docker compose up -d
docker compose ps
docker compose logs dynamodb-init
chmod +x gradlew
./gradlew bootRun
```

The API listens on `http://localhost:8080`. PostgreSQL, Redis, and DynamoDB Local listen on ports `5432`, `6379`, and `8000`.

## Tests

```bash
./gradlew test
```

The unit tests cover signup, login, TOTP login state, JWT claims, and bearer-token role extraction. JaCoCo writes an HTML report to `build/reports/jacoco/test/html/index.html`. GitHub Actions runs the same command on pushes and pull requests.

## API documentation

- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

Use the access token from a login response as a bearer token for protected API calls.

## Local account flow

```bash
curl -X POST http://localhost:8080/api/auth/signup \
  -H "Content-Type: application/json" \
  -d '{"name":"Alice","email":"alice@example.com","password":"password123"}'
```

The submitted address receives a verification link. After verification:

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"alice@example.com","password":"password123"}'

curl http://localhost:8080/api/me \
  -H "Authorization: Bearer <access-token>"
```

Refresh-token rotation:

```bash
curl -X POST http://localhost:8080/api/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<refresh-token>"}'
```

The response contains a replacement access token and refresh token. Reusing the previous refresh token returns `401 Unauthorized`.

## TOTP flow

```bash
curl -X POST http://localhost:8080/api/auth/2fa/setup \
  -H "Authorization: Bearer <access-token>"

curl -X POST http://localhost:8080/api/auth/2fa/verify-setup \
  -H "Authorization: Bearer <access-token>" \
  -H "Content-Type: application/json" \
  -d '{"code":"123456"}'
```

The setup response contains a QR-code data URI for an authenticator app. TOTP-enabled accounts receive a pending token at password or Google login and complete the session through `/api/auth/2fa/login`.

## RBAC check

The seed data contains a development-only admin account:

```text
email: admin@example.com
password: password
```

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@example.com","password":"password"}'

curl http://localhost:8080/api/admin/users \
  -H "Authorization: Bearer <admin-access-token>"
```

USER tokens receive `403 Forbidden` from `/api/admin/users`.

## Google OAuth setup

1. Create a project in Google Cloud Console.
2. Configure Branding and Audience in Google Auth Platform. Select External and add test users.
3. Select the `openid`, `email`, and `profile` scopes in Data Access.
4. Create a **Web application** OAuth client.
5. Add an authorized redirect URI:
   - Local: `http://localhost:8080/login/oauth2/code/google`
   - Codespaces: `https://<codespace-name>-8080.app.github.dev/login/oauth2/code/google`
6. Add the client ID and client secret to `.env`.
7. For Codespaces, expose port `8080` publicly and set `APP_BASE_URL` to the forwarded HTTPS URL.

Google login starts at `http://localhost:8080/oauth2/authorization/google`. The callback returns the token response as JSON, or a pending two-factor token when TOTP is enabled.

## Reset local data

```bash
docker compose down -v
docker compose up -d
```

## Scope

This version demonstrates the core login and authorization flows locally. Scoped API tokens, permission caching, AWS KMS, managed DynamoDB, rate limiting, audit logs, monitoring, and deployment are planned extensions.
