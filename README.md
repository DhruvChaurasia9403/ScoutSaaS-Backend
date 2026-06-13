# ScoutSaaS — Backend

Spring Boot (Java 17) modular monolith for ScoutSaaS: discover local SMBs with weak web
presence, AI-audit them (Gemini), draft + send outreach from the user's own Gmail, follow-ups
with reply detection, a lightweight CRM, AI proposals, prepaid credits (Razorpay), analytics,
an admin console, and an MCP server for AI agents.

- **Run locally:** `./mvnw spring-boot:run` (uses an embedded PostgreSQL under the `local` profile).
- **Test:** `./mvnw test`.
- **Deploy:** see [`DEPLOY.md`](DEPLOY.md). Production uses the `prod` profile (Neon Postgres) and the included `Dockerfile`.

Secrets are provided via environment variables (or a gitignored `config/secrets-local.properties`
in local dev) — never committed.
