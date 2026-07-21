# Deploying ScoutSaaS

> **Render suspending your backend?** See **[HOST-MIGRATION.md](HOST-MIGRATION.md)** for
> the step-by-step move to an always-on host (Fly.io, with Railway/Koyeb alternatives).
> A ready-to-use `fly.toml` is committed in this repo.

Three pieces: **Postgres** (Neon), the **Spring Boot backend** (Docker), and the **React SPA** (static host). Free tiers work for a soft launch.

## 0. Rotate secrets first
The Google OAuth + Gemini keys in `config/secrets-local.properties` were shared during development — generate fresh ones for production and set everything below as **environment variables** (never commit them). Also generate strong random values for `JWT_SECRET` (≥32 chars) and `TOKEN_ENCRYPTION_KEY`.

## 1. Database — Neon (free)
1. neon.tech → create a project (pick a region near you: AWS `ap-south-1` Mumbai or Singapore).
2. Copy the connection details and build a JDBC URL:
   `jdbc:postgresql://<host>.neon.tech/<db>?sslmode=require`
3. Note the username + password. Flyway runs all migrations automatically on first boot.

## 2. Backend — any container host (Render shown; Railway/Fly/Koyeb identical idea)
A `Dockerfile` is included (multi-stage Maven build → JRE). The app reads `$PORT`.
1. Push the repo to GitHub.
2. Render → **New → Web Service** → pick the repo → **Root Directory: `veloraa`** → it auto-detects the Dockerfile.
3. Set the env vars (see the table below).
4. Deploy. You get a URL like `https://scoutsaas-api.onrender.com`.

> Free tiers sleep after inactivity (cold starts ~30s). For a real launch use a small always-on plan (~$5–7/mo) — Fly.io/Render/Railway all have Singapore/Mumbai regions.

## 3. Frontend — Vercel / Netlify / Cloudflare Pages (free)
1. **Root Directory: `elite-b2b`**, build command `npm run build`, output dir `dist`.
2. Env var `VITE_API_BASE = https://<your-backend>/api/v1`.
3. Deploy. You get a URL like `https://scoutsaas.vercel.app` (or your own domain).

## 4. Wire them together
- Backend `CORS_ORIGINS = https://<frontend-url>`
- Backend `FRONTEND_REDIRECT = https://<frontend-url>/auth/callback`
- Backend `GMAIL_SUCCESS_REDIRECT = https://<frontend-url>/?gmail=connected`
- **Google Cloud Console → OAuth client**: add Authorized redirect URIs
  `https://<backend>/api/v1/auth/google/callback` and `https://<backend>/api/v1/inbox/gmail/callback`,
  and Authorized JavaScript origin `https://<frontend-url>`.

## 5. The login-cookie / domain rule (important)
Login uses an HttpOnly **refresh cookie** set by the backend. Browsers only send it cross-site if configured right:
- **Best (simplest):** put both on your own domain — frontend `app.scoutsaas.com`, backend `api.scoutsaas.com`. Same registrable domain ⇒ keep `REFRESH_COOKIE_SAMESITE=Lax`, set `REFRESH_COOKIE_SECURE=true`. Done.
- **Different domains** (e.g. `*.vercel.app` + `*.onrender.com`): set `REFRESH_COOKIE_SAMESITE=None` **and** `REFRESH_COOKIE_SECURE=true`, or login won't persist.

## 6. Razorpay (optional — add anytime)
Until you set these, everything works except buying credits (the Buy button shows "Payments are not configured"). When ready: set `RAZORPAY_KEY_ID/KEY_SECRET/WEBHOOK_SECRET`, and in the Razorpay dashboard register the webhook `https://<backend>/api/v1/billing/webhook` (events `payment.captured`, `order.paid`) with the same webhook secret. No redeploy of code needed — just env vars + restart.

## 7. Verify
Open the frontend → Continue with Google → because your email is in `ADMIN_EMAILS`, the **Admin** tab appears → run a discovery, analyze a lead, etc.

---

## Backend environment variables

| Var | Required | Example / note |
|-----|----------|----------------|
| `SPRING_PROFILES_ACTIVE` | ✅ | `prod` (uses Neon, set by the Dockerfile already) |
| `DB_URL` | ✅ | `jdbc:postgresql://...neon.tech/db?sslmode=require` |
| `DB_USER` / `DB_PASSWORD` | ✅ | from Neon |
| `JWT_SECRET` | ✅ | random ≥32 chars |
| `TOKEN_ENCRYPTION_KEY` | ✅ | random; encrypts stored Gmail tokens |
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` | ✅ | from Google Cloud Console |
| `GOOGLE_REDIRECT_URI` | ✅ | `https://<backend>/api/v1/auth/google/callback` |
| `GMAIL_REDIRECT_URI` | ✅ | `https://<backend>/api/v1/inbox/gmail/callback` |
| `GEMINI_API_KEY` | ✅ | for audits + drafting |
| `ADMIN_EMAILS` | ✅ | `www.thedc2@gmail.com` |
| `CORS_ORIGINS` | ✅ | `https://<frontend-url>` (comma-sep for multiple) |
| `FRONTEND_REDIRECT` | ✅ | `https://<frontend-url>/auth/callback` |
| `GMAIL_SUCCESS_REDIRECT` | ✅ | `https://<frontend-url>/?gmail=connected` |
| `REFRESH_COOKIE_SECURE` | ✅ | `true` in prod |
| `REFRESH_COOKIE_SAMESITE` | ↺ | `Lax` (same domain) or `None` (cross-domain) |
| `RAZORPAY_KEY_ID` / `KEY_SECRET` / `WEBHOOK_SECRET` | later | enables credit purchases |

## Frontend environment variables
| Var | Example |
|-----|---------|
| `VITE_API_BASE` | `https://<backend>/api/v1` |
