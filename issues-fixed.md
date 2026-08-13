I've identified the root cause of your Gmail sender issue.

## Diagnosis

The code in `AuthService.java` and the configuration in `application.yml` are **correct**. The `spring-boot-starter-mail` dependency is present, and the SMTP settings (host `smtp.gmail.com`, port `587`, STARTTLS enabled) are properly configured.

The problem is in your **`.env` file**:

```
MAIL_USERNAME=rahul.vanchanagiri@gmail.com
MAIL_PASSWORD=
```

Your `.env.example` even documents the requirement: `MAIL_PASSWORD=your-16-digit-gmail-app-password`. The value  is **not a valid Gmail App Password**. Gmail's SMTP server rejects regular account passwords — it requires a 16-character **App Password** (e.g., `abcd efgh ijkl mnop`), which is only available when **2-Step Verification** is enabled on the Google account.

## Plan

1. **Generate a Gmail App Password** (you'll do this manually):
   - Enable 2-Step Verification on the Gmail account at https://myaccount.google.com/security
   - Go to https://myaccount.google.com/apppasswords
   - Create an app password for "Mail" — Google will give you a 16-character code

2. **Update `.env`** with the correct credentials:
   - Set `MAIL_USERNAME` to the exact Gmail address that owns the app password
   - Set `MAIL_PASSWORD` to the 16-character app password (spaces are fine, e.g. `abcd efgh ijkl mnop`)

3. **Improve error visibility** (optional but recommended): Add a try/catch with logging around `mailSender.send(...)` in `sendVerificationEmail()` so that if sending fails, the actual SMTP error (e.g., `535 5.7.8 Username and Password not accepted`) is logged instead of failing silently. This will make future issues much easier to diagnose.

4. **Restart the app** and test signup to confirm the verification email is delivered.

To implement steps 2 and 3, please **toggle to Act mode** and provide the correct app password (or update `.env` yourself and I'll handle the code improvements).