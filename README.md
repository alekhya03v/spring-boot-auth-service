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
- Rotating refresh tokens stored as hashes in DynamoDB Local
- TOTP two-factor authentication with QR-code setup
- USER and ADMIN route protection
- Swagger UI

## Data storage

| Component | Use |
| --- | --- |
| PostgreSQL | User profiles, roles, provider details, and TOTP settings |
| Redis | Email-verification tokens with a 24-hour expiry |
| DynamoDB Local | Refresh-token hashes, active state, and expiry timestamps |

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

Add the generated value to `JWT_SECRET` in `.env`. Add the Gmail address and app password to `MAIL_USERNAME` and `MAIL_PASSWORD`.

```bash
docker compose up -d
docker compose ps
docker compose logs dynamodb-init
chmod +x gradlew
./gradlew bootRun
```

The API listens on `http://localhost:8080`. PostgreSQL, Redis, and DynamoDB Local listen on ports `5432`, `6379`, and `8000`.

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

The setup response contains a QR-code data URI for an authenticator app. TOTP-enabled accounts receive a pending token at password login and complete the session through `/api/auth/2fa/login`.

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

Google login starts at `http://localhost:8080/oauth2/authorization/google`. The callback returns the token response as JSON.

## Reset local data

```bash
docker compose down -v
docker compose up -d
```

## Scope

This version demonstrates the core login and authorization flows locally. Scoped API tokens, permission caching, AWS KMS, managed DynamoDB, rate limiting, audit logs, CI, monitoring, and deployment are planned extensions.
