# Migrating the backend off Render (fix the suspensions)

Render's free web service spins down after inactivity and can be suspended — for an
API that must answer instantly, that's a real problem. This runbook moves the
**backend only** to an **always-on** host. Nothing else moves:

| Piece | Where it lives | Changes? |
|-------|----------------|----------|
| Backend API (this repo) | Render → **Fly.io** (recommended) | **Yes — migrating** |
| Frontend SPA (`elite-b2b`) | Vercel | Stays. One env var flips (step 4). |
| Database | Neon Postgres | Stays. No change. |

**Recommended target: Fly.io.** It deploys the existing `Dockerfile` directly, and
the committed `fly.toml` keeps **one machine running 24/7** (`auto_stop_machines =
'off'`, `min_machines_running = 1`) — no cold starts, no idle suspension. That
always-on block is the entire point of the move. Railway and Koyeb are covered as
alternatives at the end (same Dockerfile, same env vars).

---

## 0. Prerequisites
- Fly.io account with a payment method. One always-on `shared-cpu-1x` / 512 MB
  machine runs a few dollars a month — there is no true free *always-on* tier
  anywhere (Render's "free" was exactly the spin-down you're escaping).
- `flyctl`: <https://fly.io/docs/flyctl/install/>
- Your current Render env vars (you'll re-enter the secrets on Fly).
- Neon DB URL / user / password (unchanged).

## 1. Create the app (uses the committed `fly.toml`)
From the repo root (`veloraa/`):
```bash
fly auth login
fly launch --no-deploy --copy-config --name veloraa-api --region sin
```
If `veloraa-api` is taken, pick another name and update `app =` in `fly.toml`.

## 2. Set secrets (never commit these)
```bash
fly secrets set \
  DB_URL='jdbc:postgresql://<host>.neon.tech/<db>?sslmode=require' \
  DB_USER='<neon-user>' \
  DB_PASSWORD='<neon-password>' \
  JWT_SECRET='<32+ byte random>' \
  TOKEN_ENCRYPTION_KEY='<random passphrase>' \
  SUPPRESS_HASH_SALT='<random salt>'
```

**Required (won't start without):** `DB_URL`, `DB_USER`, `DB_PASSWORD`.

**Security — MUST override dev defaults:** `JWT_SECRET` (≥32 bytes),
`TOKEN_ENCRYPTION_KEY` (encrypts stored Gmail tokens), `SUPPRESS_HASH_SALT`.

**Cross-site cookies** (frontend `*.vercel.app` + backend `*.fly.dev` = cross-site):
`REFRESH_COOKIE_SECURE=true`, `REFRESH_COOKIE_SAMESITE=None`.

**URLs → point back at the Vercel frontend:**
`APP_BASE_URL`, `CORS_ORIGINS`, `FRONTEND_REDIRECT=<frontend>/auth/callback`,
`GMAIL_SUCCESS_REDIRECT=<frontend>/?gmail=connected`.

**Google OAuth → point at the NEW backend domain** (and add BOTH to the Google Cloud
console → Credentials → Authorized redirect URIs, or you'll get `redirect_uri_mismatch`):
`GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`,
`GOOGLE_REDIRECT_URI=https://veloraa-api.fly.dev/api/v1/auth/google/callback`,
`GMAIL_REDIRECT_URI=https://veloraa-api.fly.dev/api/v1/inbox/gmail/callback`.

**Integrations (set what you use):**
- `GOOGLE_MAPS_API_KEY` — **primary lead source (Google Places).** Blank ⇒ free OSM
  fallback. Enable billing on the Google Cloud project.
- `OPENROUTER_API_KEY` / `GROQ_API_KEY` (+ `AI_ORDER=openrouter,groq`) — AI.
- `MAIL_API_KEY` / `MAIL_FROM_EMAIL` / `MAIL_FROM_NAME` — platform email (Resend).
- `RAZORPAY_KEY_ID` / `RAZORPAY_KEY_SECRET` / `RAZORPAY_WEBHOOK_SECRET` — payments.
- `ADMIN_EMAILS` — platform-admin emails.

Everything else (`veloraa.discovery.*`, bulk caps, outreach windows, rate limits)
has sane defaults — override only if needed.

## 3. Deploy
```bash
fly deploy
fly logs      # watch it boot
curl https://veloraa-api.fly.dev/actuator/health   # -> {"status":"UP"}
```
Flyway runs migrations automatically on startup (schema at V35).

## 4. Flip the frontend over (Vercel)
1. Vercel → project → Settings → Environment Variables:
   **`VITE_API_BASE`** = `https://veloraa-api.fly.dev/api/v1`
2. Redeploy the frontend (Vite bakes env vars at build time).
3. Smoke test: log in → run a discovery → connect Gmail → send a test.

Keep Render running until step 4 verifies, then suspend/delete it.

## 5. Always-on + keep-alive safety net
`fly.toml` already prevents idle suspension. As belt-and-suspenders (works on any
host), add a free uptime ping — **UptimeRobot** or **cron-job.org** hitting
`https://veloraa-api.fly.dev/actuator/health` every 5 min. It keeps the app warm and
alarms you the instant it's ever down.

---

## Alternatives (same Dockerfile, same step-2 env vars)

**Railway** (simplest, dashboard-only): railway.app → New Project → Deploy from
GitHub → `ScoutSaaS-Backend`. It auto-detects the Dockerfile and injects `PORT`
(the Dockerfile honours it). Add the step-2 env vars. Hobby (~$5/mo) is always-on.
Generate a public domain; use it in steps 2 & 4.

**Koyeb** (has a genuinely free always-on nano service): koyeb.com → Create Web
Service → GitHub → `ScoutSaaS-Backend`, Dockerfile builder, **Free** nano instance,
port `8081`. Add the step-2 env vars. Use the `*.koyeb.app` domain in steps 2 & 4.

## Rollback
The backend is stateless (all state is in Neon). To roll back, point Vercel's
`VITE_API_BASE` back at the Render URL and redeploy the frontend — that's the whole
rollback.
