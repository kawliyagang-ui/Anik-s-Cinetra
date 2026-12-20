# Cinetra AI Proxy — Cloudflare Workers (Free Tier)

This Worker replaces the Firebase Cloud Function `cinetraAiProxy` with a free-tier Cloudflare Worker (no Blaze billing required) while keeping the exact HTTP/JSON request and response contract expected by `AiProxyClient.kt`.

## Required GitHub Repository Secrets
Set these in **GitHub → Settings → Secrets and variables → Actions** before running the workflow (names only — never commit values):

- `CLOUDFLARE_API_TOKEN` — Cloudflare API token with **Workers Scripts: Edit** and **Workers KV Storage: Edit** permissions
- `CLOUDFLARE_ACCOUNT_ID` — Cloudflare account ID (visible in the Cloudflare dashboard URL / sidebar)
- `GEMINI_API_KEY` — Gemini API key (free tier, used server-side only for `gemini-2.5-flash-lite`)

## Deployment
1. Open **Actions → Deploy Cinetra AI Proxy (Cloudflare Workers)**.
2. Click **Run workflow** (`workflow_dispatch` only — it never runs automatically on push).
3. Copy the deployed `https://*.workers.dev` URL printed in the job summary.
4. Optionally test health check with `GET https://<your-worker>.workers.dev/` → `{"ok":true,"service":"cinetra-ai-proxy"}`.

## Wire Up in Firestore
In Firestore document **`app_settings/providers`**, set:
- `ai_enabled`: `true`
- `ai_proxy_url`: `https://<your-worker>.workers.dev` (HTTPS URL from the deploy summary)
- `ai_daily_limit`: `30`

## Free-Tier Notes
- **Cloudflare Workers Free**: 100,000 requests/day; 10 ms CPU time per request.
- **Cloudflare Workers KV Free**: 100,000 reads/day and 1,000 writes/day (note: each non-cached AI call performs 1 KV read + 1 KV write for the per-user daily quota).
- **Quota behavior**: Enforced per user per `Asia/Dhaka` day (key `sha256(userId):YYYY-MM-DD`, TTL `172800`s). If the `AI_QUOTA` KV binding is absent, the Worker falls back to an in-memory `Map` per isolate and logs a warning without user data.
- **Privacy**: Prompts, API keys, stream URLs, and tokens are never logged. Firebase ID tokens (when sent) are verified via RS256 against Google's JWKS for project `gen-lang-client-0534089753`, falling back to the validated install `clientId` when absent.
