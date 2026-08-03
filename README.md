# Spring Boot Authentication Service

Small authentication and authorization REST API built with Spring Boot, PostgreSQL, Redis, DynamoDB Local, and Docker Compose.

## What it includes

- Email and password signup with BCrypt password hashing
- Real email verification through Gmail SMTP
- Google OpenID Connect login
- JWT access tokens and rotating refresh tokens
- Refresh tokens stored as hashes in DynamoDB Local
- Optional TOTP two-factor authentication
- USER and ADMIN role checks
- Swagger UI

This is a first MVP. It does not include scoped API tokens, permission caching, AWS KMS, real AWS deployment, rate limiting, or automated tests.

## Requirements

- Java 21
- Docker and Docker Compose
- A Gmail account with an app password for email verification
- Google OAuth credentials only when testing Google login

## Configuration

Create your local environment file:

```bash
cp .env.example .env
openssl rand -base64 32
```

Set the generated value as `JWT_SECRET` in `.env`. Set `MAIL_USERNAME` to your Gmail address and `MAIL_PASSWORD` to its app password.

Gmail app passwords require two-step verification. Open your Google Account's App Passwords page, create one for this application, and place the generated password in `.env`. Do not commit `.env`.

## Start local services

```bash
docker compose up -d
docker compose ps
docker compose logs dynamodb-init
```

PostgreSQL runs on `localhost:5432`, Redis on `localhost:6379`, and DynamoDB Local on `localhost:8000`. The DynamoDB initializer creates the `refresh_tokens` table.

On first startup, PostgreSQL runs `database/schema.sql` and `database/data.sql`.

## Start the application

```bash
chmod +x gradlew
./gradlew bootRun
```

The API runs at `http://localhost:8080`.

## Swagger UI

Open `http://localhost:8080/swagger-ui/index.html` in a browser. The generated OpenAPI document is at `http://localhost:8080/v3/api-docs`.

For protected endpoints, copy an access token into Swagger's bearer-token authorization input.

## Email signup demo

Create an account using an email address you can access:

```bash
curl -X POST http://localhost:8080/api/auth/signup \
  -H "Content-Type: application/json" \
  -d '{"name":"Alice","email":"alice@example.com","password":"password123"}'
```

Open the verification link sent to that email address. The browser shows a JSON confirmation. Then log in:

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"alice@example.com","password":"password123"}'
```

Save `accessToken` and `refreshToken` from the response.

Get the signed-in user:

```bash
curl http://localhost:8080/api/me \
  -H "Authorization: Bearer <access-token>"
```

Refresh the session. This invalidates the refresh token used in the request and returns a new pair.

```bash
curl -X POST http://localhost:8080/api/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<refresh-token>"}'
```

Sign out with the latest refresh token:

```bash
curl -X POST http://localhost:8080/api/auth/logout \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<latest-refresh-token>"}'
```

## TOTP demo

Log in and keep the access token. Create a QR code, scan it with an authenticator app, and confirm the displayed code:

```bash
curl -X POST http://localhost:8080/api/auth/2fa/setup \
  -H "Authorization: Bearer <access-token>"

curl -X POST http://localhost:8080/api/auth/2fa/verify-setup \
  -H "Authorization: Bearer <access-token>" \
  -H "Content-Type: application/json" \
  -d '{"code":"123456"}'
```

The next password login returns `requiresTwoFactor: true` and a `pendingTwoFactorToken`. Complete it with the current authenticator code:

```bash
curl -X POST http://localhost:8080/api/auth/2fa/login \
  -H "Content-Type: application/json" \
  -d '{"pendingTwoFactorToken":"<pending-token>","code":"123456"}'
```

## RBAC demo

The seeded development admin account is `admin@example.com` with password `password`. It is only for local testing.

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@example.com","password":"password"}'

curl http://localhost:8080/api/admin/users \
  -H "Authorization: Bearer <admin-access-token>"
```

A normal USER token receives `403 Forbidden` from `/api/admin/users`.

## Google login setup

1. Create a Google Cloud project.
2. Open Google Auth Platform and configure Branding and Audience. Choose External and add your Google account as a test user.
3. In Data Access, use `openid`, `email`, and `profile`.
4. Create an OAuth client with application type **Web application**.
5. Add one exact authorized redirect URI:
   - `http://localhost:8080/login/oauth2/code/google` for local development.
   - `https://<codespace-name>-8080.app.github.dev/login/oauth2/code/google` for GitHub Codespaces.
6. Put the client ID and secret in `.env` as `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`.
7. In Codespaces, set port `8080` to public and set `APP_BASE_URL` to the same HTTPS forwarded URL.

Start login at `http://localhost:8080/oauth2/authorization/google`. After Google approves the login, the callback shows the access token and refresh token as JSON.

The redirect URI must match exactly. Never commit the client secret or `.env`.

## Resetting local data

The seed SQL runs only with a new PostgreSQL volume. To intentionally reset PostgreSQL and DynamoDB Local:

```bash
docker compose down -v
docker compose up -d
```

## Later improvements

1. Move browser refresh tokens to HttpOnly secure cookies.
2. Add scoped API tokens and a permission model cached in Redis.
3. Encrypt token data with AWS KMS and use managed DynamoDB.
4. Add rate limiting, audit logs, CI, monitoring, and AWS deployment.
