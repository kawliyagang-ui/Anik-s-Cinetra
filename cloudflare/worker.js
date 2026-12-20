// Cinetra AI Proxy — Cloudflare Worker (ES Module)
// Contract-identical to functions/src/aiProxy.ts (cinetraAiProxy)
// Security rules:
// - GEMINI_API_KEY is strictly a Worker secret (env.GEMINI_API_KEY); never hardcoded or logged.
// - Never log prompts, URLs, tokens, stream URLs, or user identifiers.
// - Strips URLs and sensitive keys on both inbound payloads and outbound model JSON.

const GEMINI_MODEL = "gemini-3.5-flash-lite";
const GEMINI_ENDPOINT = `https://generativelanguage.googleapis.com/v1beta/models/${GEMINI_MODEL}:generateContent`;
const FIREBASE_PROJECT_ID = "gen-lang-client-0534089753";
const FIREBASE_ISSUER = `https://securetoken.google.com/${FIREBASE_PROJECT_ID}`;
const FIREBASE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

const DEFAULT_DAILY_LIMIT = 30;
const MAX_PAYLOAD_BYTES = 32_768;
const DHAKA_TIMEZONE = "Asia/Dhaka";
const REQUEST_TIMEOUT_MS = 18_000;
const QUOTA_TTL_SECONDS = 172_800; // 48 hours

const ALLOWED_ACTIONS = new Set([
  "search_intent",
  "recommendations",
  "chat",
  "bangla_summary",
  "channel_finder",
]);

const URL_PATTERN = /\bhttps?:\/\/\S+/gi;
const MEDIA_SCHEME_PATTERN = /\b(m3u8|mpd|rtmp|rtsp):\/\/\S+/gi;
const SENSITIVE_KEY_PATTERN =
  /stream\s*url|admin\s*link|token|secret|password|\bpin\b|api[_\s-]?key|authorization/i;
const CLIENT_ID_PATTERN = /^[a-zA-Z0-9._:-]{8,128}$/;

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization, Accept",
  "Access-Control-Max-Age": "86400",
};

// In-memory JWKS cache (per Worker isolate)
let jwksCache = { keys: [], expiresAtMs: 0 };

// In-memory quota fallback used ONLY if env.AI_QUOTA KV binding is absent
const memoryQuotaMap = new Map();
let missingKvWarningLogged = false;

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...CORS_HEADERS,
    },
  });
}

function stripUrlsAndSecrets(input, maxLen) {
  if (typeof input !== "string") return "";
  return input
    .replace(URL_PATTERN, "")
    .replace(MEDIA_SCHEME_PATTERN, "")
    .replace(/[\r\n\t]+/g, " ")
    .trim()
    .slice(0, maxLen);
}

function sanitizeChannelList(raw, maxItems = 120) {
  if (!Array.isArray(raw)) return [];
  const out = [];
  for (const item of raw) {
    if (out.length >= maxItems) break;
    if (!item || typeof item !== "object") continue;
    const name = stripUrlsAndSecrets(item.name, 80);
    const group = stripUrlsAndSecrets(item.group ?? item.groupTitle, 60) || "General";
    if (!name || SENSITIVE_KEY_PATTERN.test(name)) continue;
    out.push({ name, group });
  }
  return out;
}

function sanitizeCatalogList(raw, maxItems = 60) {
  if (!Array.isArray(raw)) return [];
  const out = [];
  for (const item of raw) {
    if (out.length >= maxItems) break;
    if (!item || typeof item !== "object") continue;
    const id =
      typeof item.id === "number" && Number.isFinite(item.id) && item.id > 0
        ? Math.floor(item.id)
        : 0;
    const mediaType = item.mediaType === "tv" ? "tv" : "movie";
    const title = stripUrlsAndSecrets(item.title, 100);
    const genres = stripUrlsAndSecrets(item.genres, 120);
    const year = stripUrlsAndSecrets(item.year, 10);
    if (!title || SENSITIVE_KEY_PATTERN.test(title)) continue;
    out.push({ id, mediaType, title, genres, year });
  }
  return out;
}

function getDhakaDateKey(nowMs = Date.now()) {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: DHAKA_TIMEZONE,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date(nowMs));
  const y = parts.find((p) => p.type === "year")?.value ?? "1970";
  const m = parts.find((p) => p.type === "month")?.value ?? "01";
  const d = parts.find((p) => p.type === "day")?.value ?? "01";
  return `${y}-${m}-${d}`;
}

async function sha256Hex(raw) {
  const data = new TextEncoder().encode(raw);
  const hashBuffer = await crypto.subtle.digest("SHA-256", data);
  const bytes = new Uint8Array(hashBuffer);
  let hex = "";
  for (let i = 0; i < bytes.length; i += 1) {
    hex += bytes[i].toString(16).padStart(2, "0");
  }
  return hex;
}

function base64UrlToUint8Array(b64url) {
  const padded = b64url.replace(/-/g, "+").replace(/_/g, "/").padEnd(
    Math.ceil(b64url.length / 4) * 4,
    "="
  );
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function parseJsonBase64Url(b64url) {
  const bytes = base64UrlToUint8Array(b64url);
  return JSON.parse(new TextDecoder().decode(bytes));
}

async function getFirebaseJwks() {
  const nowMs = Date.now();
  if (jwksCache.keys.length > 0 && nowMs < jwksCache.expiresAtMs) {
    return jwksCache.keys;
  }
  const res = await fetch(FIREBASE_JWKS_URL);
  if (!res.ok) {
    throw new Error("jwks_fetch_failed");
  }
  const cacheControl = res.headers.get("cache-control") || "";
  const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
  const ttlSec = maxAgeMatch ? Math.min(Math.max(Number(maxAgeMatch[1]), 60), 21_600) : 3600;
  const body = await res.json();
  const keys = Array.isArray(body?.keys) ? body.keys : [];
  jwksCache = { keys, expiresAtMs: nowMs + ttlSec * 1000 };
  return keys;
}

async function verifyFirebaseIdToken(token) {
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [headerB64, payloadB64, sigB64] = parts;

  let header;
  let payload;
  try {
    header = parseJsonBase64Url(headerB64);
    payload = parseJsonBase64Url(payloadB64);
  } catch {
    return null;
  }

  if (header?.alg !== "RS256" || typeof header?.kid !== "string" || !header.kid) {
    return null;
  }

  const nowSec = Math.floor(Date.now() / 1000);
  if (
    payload?.aud !== FIREBASE_PROJECT_ID ||
    payload?.iss !== FIREBASE_ISSUER ||
    typeof payload?.sub !== "string" ||
    !payload.sub ||
    payload.sub.length > 128 ||
    typeof payload?.exp !== "number" ||
    payload.exp <= nowSec ||
    typeof payload?.iat !== "number" ||
    payload.iat > nowSec + 300
  ) {
    return null;
  }

  const jwks = await getFirebaseJwks();
  const jwk = jwks.find((k) => k.kid === header.kid && k.kty === "RSA");
  if (!jwk) return null;

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );

  const signingInput = new TextEncoder().encode(`${headerB64}.${payloadB64}`);
  const signature = base64UrlToUint8Array(sigB64);
  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    signature,
    signingInput
  );
  if (!valid) return null;

  return payload.sub;
}

async function resolveUserQuotaId(request, body) {
  const authHeader = request.headers.get("authorization") || "";
  if (authHeader.startsWith("Bearer ")) {
    const token = authHeader.slice(7).trim();
    if (token.length > 20 && token.length < 4096) {
      try {
        const uid = await verifyFirebaseIdToken(token);
        if (uid) {
          return `uid:${uid}`;
        }
      } catch {
        // Match aiProxy.ts behavior: fall through to validated clientId
      }
    }
  }
  const clientId = stripUrlsAndSecrets(body?.clientId, 128);
  if (CLIENT_ID_PATTERN.test(clientId)) {
    return `cid:${clientId}`;
  }
  return null;
}

function resolveDailyLimit(env) {
  const parsed = Number(env?.AI_DAILY_LIMIT);
  if (Number.isFinite(parsed) && parsed >= 1 && parsed <= 200) {
    return Math.floor(parsed);
  }
  return DEFAULT_DAILY_LIMIT;
}

async function consumeDailyQuota(env, rawUserId, dhakaDate, limit) {
  const hashedUser = await sha256Hex(rawUserId);
  const kvKey = `${hashedUser}:${dhakaDate}`;

  if (env?.AI_QUOTA && typeof env.AI_QUOTA.get === "function" && typeof env.AI_QUOTA.put === "function") {
    const existingRaw = await env.AI_QUOTA.get(kvKey);
    const currentCount = existingRaw ? Math.max(0, parseInt(existingRaw, 10) || 0) : 0;
    if (currentCount >= limit) {
      return { allowed: false, used: currentCount, remaining: 0 };
    }
    const nextCount = currentCount + 1;
    await env.AI_QUOTA.put(kvKey, String(nextCount), { expirationTtl: QUOTA_TTL_SECONDS });
    return { allowed: true, used: nextCount, remaining: Math.max(0, limit - nextCount) };
  }

  // Fallback when KV binding is absent (still enforces daily cap within this isolate)
  if (!missingKvWarningLogged) {
    missingKvWarningLogged = true;
    console.warn("[cinetra-ai-proxy] AI_QUOTA KV binding missing; using in-memory quota fallback");
  }
  const nowMs = Date.now();
  const entry = memoryQuotaMap.get(kvKey);
  const currentCount = entry && entry.expiresAtMs > nowMs ? entry.count : 0;
  if (currentCount >= limit) {
    return { allowed: false, used: currentCount, remaining: 0 };
  }
  const nextCount = currentCount + 1;
  memoryQuotaMap.set(kvKey, { count: nextCount, expiresAtMs: nowMs + QUOTA_TTL_SECONDS * 1000 });
  if (memoryQuotaMap.size > 5000) {
    for (const [k, v] of memoryQuotaMap.entries()) {
      if (v.expiresAtMs <= nowMs) memoryQuotaMap.delete(k);
    }
  }
  return { allowed: true, used: nextCount, remaining: Math.max(0, limit - nextCount) };
}

function buildPrompt(action, body) {
  switch (action) {
    case "search_intent": {
      const query = stripUrlsAndSecrets(body.query, 240);
      return {
        system:
          "You parse Bangla, Banglish, or English movie/TV search requests into strict JSON. " +
          "Never include URLs, links, or stream sources. " +
          'Return ONLY JSON: {"keywords":"string","mediaType":"all|movie|tv","genres":["string"],"language":"string","yearHint":"string","explanation":"short plain line"}.',
        user: `User query: ${query}`,
      };
    }
    case "recommendations": {
      const preferredGenres = stripUrlsAndSecrets(body.preferredGenres, 200);
      const historyTitles = stripUrlsAndSecrets(body.historyTitles, 300);
      const candidates = sanitizeCatalogList(body.candidates, 50);
      return {
        system:
          "You recommend real movies/TV shows ONLY from the provided candidates list. Never invent titles or URLs. " +
          'Return ONLY JSON: {"items":[{"id":123,"mediaType":"movie|tv","title":"exact title from candidates","reason":"short 1-line reason"}]}. Max 8 items.',
        user: JSON.stringify({ preferredGenres, historyTitles, candidates }),
      };
    }
    case "bangla_summary": {
      const title = stripUrlsAndSecrets(body.title, 120);
      const mediaType = body.mediaType === "tv" ? "TV Series" : "Movie";
      const year = stripUrlsAndSecrets(body.year, 10);
      const genres = stripUrlsAndSecrets(body.genres, 120);
      const overview = stripUrlsAndSecrets(body.overview, 1400);
      return {
        system:
          "Write a concise, natural, spoiler-free summary in Bangla (বাংলা) based strictly on the provided metadata and overview. " +
          "Keep it 2-4 sentences. Never invent plot details or include URLs. " +
          'Return ONLY JSON: {"summaryBn":"Bangla summary text"}.',
        user: JSON.stringify({ title, mediaType, year, genres, overview }),
      };
    }
    case "channel_finder": {
      const query = stripUrlsAndSecrets(body.query, 240);
      const channels = sanitizeChannelList(body.channels, 140);
      return {
        system:
          "You help users find matching published Live Sports channels in Bangla, Banglish, or English. " +
          "Use ONLY channel names from the provided channels list. Never invent channels, fixtures, scores, or URLs. " +
          'Return ONLY JSON: {"reply":"short plain message","matchedChannels":[{"name":"exact channel name","group":"group","confidence":"high|medium"}],"note":"plain note if none confident"}.',
        user: JSON.stringify({ query, channels }),
      };
    }
    case "chat": {
      const message = stripUrlsAndSecrets(body.message, 500);
      const rawHistory = Array.isArray(body.history) ? body.history.slice(-6) : [];
      const history = rawHistory
        .map((h) => {
          if (!h || typeof h !== "object") return null;
          const role = h.role === "assistant" ? "assistant" : "user";
          const text = stripUrlsAndSecrets(h.text, 280);
          return text ? { role, text } : null;
        })
        .filter((x) => x !== null);
      const catalog = sanitizeCatalogList(body.catalog, 40);
      const channels = sanitizeChannelList(body.channels, 80);
      return {
        system:
          "You are Cinetra's helpful movie, TV, and Live Sports guide. Reply concisely in the user's language (Bangla, Banglish, or English). " +
          "Ground recommendations ONLY in the provided catalog and published channels lists. Never output URLs, stream links, Admin links, or invented fixtures/scores. " +
          'Return ONLY JSON: {"reply":"plain helpful answer","suggestedTitles":[{"id":123,"mediaType":"movie|tv","title":"exact title"}],"suggestedChannels":[{"name":"exact channel name","group":"group"}]}.',
        user: JSON.stringify({ message, history, catalog, channels }),
      };
    }
    default:
      return null;
  }
}

function scrubUrlsDeep(value) {
  if (typeof value === "string") {
    return value.replace(URL_PATTERN, "").replace(MEDIA_SCHEME_PATTERN, "").trim();
  }
  if (Array.isArray(value)) {
    return value.map((item) => scrubUrlsDeep(item));
  }
  if (value && typeof value === "object") {
    const out = {};
    for (const [k, v] of Object.entries(value)) {
      if (SENSITIVE_KEY_PATTERN.test(k)) continue;
      out[k] = scrubUrlsDeep(v);
    }
    return out;
  }
  return value;
}

function extractJsonText(rawText) {
  const cleaned = rawText
    .replace(/^```json\s*/i, "")
    .replace(/^```\s*/i, "")
    .replace(/\s*```$/i, "")
    .trim();
  const start = cleaned.indexOf("{");
  const end = cleaned.lastIndexOf("}");
  if (start >= 0 && end > start) {
    try {
      const parsed = JSON.parse(cleaned.slice(start, end + 1));
      if (parsed && typeof parsed === "object") {
        return scrubUrlsDeep(parsed);
      }
    } catch {
      // Fall through to plain reply wrapper
    }
  }
  return { reply: stripUrlsAndSecrets(cleaned, 700) };
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    if (request.method === "GET" && (url.pathname === "/" || url.pathname === "")) {
      return jsonResponse({ ok: true, service: "cinetra-ai-proxy" }, 200);
    }

    if (request.method !== "POST") {
      return jsonResponse(
        { ok: false, error: "method_not_allowed", message: "POST only." },
        405
      );
    }

    const contentLength = Number(request.headers.get("content-length") || 0);
    if (contentLength > MAX_PAYLOAD_BYTES) {
      return jsonResponse(
        { ok: false, error: "payload_too_large", message: "Request payload too large." },
        413
      );
    }

    const apiKey = typeof env?.GEMINI_API_KEY === "string" ? env.GEMINI_API_KEY.trim() : "";
    if (!apiKey) {
      return jsonResponse(
        {
          ok: false,
          error: "ai_unavailable",
          message: "AI proxy secret is not configured yet.",
        },
        503
      );
    }

    let rawBody;
    try {
      rawBody = await request.text();
    } catch {
      return jsonResponse(
        { ok: false, error: "invalid_body", message: "Could not read request body." },
        400
      );
    }

    if (new TextEncoder().encode(rawBody).byteLength > MAX_PAYLOAD_BYTES) {
      return jsonResponse(
        { ok: false, error: "payload_too_large", message: "Request payload too large." },
        413
      );
    }

    let body;
    try {
      const parsed = rawBody ? JSON.parse(rawBody) : {};
      body = parsed && typeof parsed === "object" && !Array.isArray(parsed) ? parsed : {};
    } catch {
      return jsonResponse(
        { ok: false, error: "invalid_json", message: "Request body must be valid JSON." },
        400
      );
    }

    const action = typeof body.action === "string" ? body.action.trim() : "";
    if (!ALLOWED_ACTIONS.has(action)) {
      return jsonResponse(
        { ok: false, error: "invalid_action", message: "Unsupported AI action." },
        400
      );
    }

    if (action === "bangla_summary" && !stripUrlsAndSecrets(body.overview, 1400)) {
      return jsonResponse(
        { ok: false, error: "missing_overview", message: "Overview is required." },
        400
      );
    }

    const userId = await resolveUserQuotaId(request, body);
    if (!userId) {
      return jsonResponse(
        { ok: false, error: "missing_client_id", message: "Valid client identifier required." },
        400
      );
    }

    const dhakaDate = getDhakaDateKey();
    const dailyLimit = resolveDailyLimit(env);
    const quota = await consumeDailyQuota(env, userId, dhakaDate, dailyLimit);
    if (!quota.allowed) {
      return jsonResponse(
        {
          ok: false,
          error: "daily_limit_reached",
          used: quota.used,
          limit: dailyLimit,
          remaining: 0,
          resetDate: dhakaDate,
          message: `আজকের AI সীমা শেষ (${quota.used}/${dailyLimit})। রাত ১২টা (ঢাকা সময়) আবার চেষ্টা করুন। / Daily AI limit reached (${quota.used}/${dailyLimit}). Resets at midnight Asia/Dhaka.`,
        },
        429
      );
    }

    const prompt = buildPrompt(action, body);
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);

    try {
      const geminiRes = await fetch(GEMINI_ENDPOINT, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": apiKey,
        },
        signal: controller.signal,
        body: JSON.stringify({
          systemInstruction: {
            parts: [{ text: prompt.system }],
          },
          contents: [
            {
              role: "user",
              parts: [{ text: prompt.user }],
            },
          ],
          generationConfig: {
            temperature: 0.35,
            maxOutputTokens: 600,
            responseMimeType: "application/json",
          },
        }),
      });

      if (!geminiRes.ok) {
        console.warn(`[cinetra-ai-proxy] upstream status=${geminiRes.status} action=${action}`);
        return jsonResponse(
          {
            ok: false,
            error: "upstream_error",
            used: quota.used,
            limit: dailyLimit,
            remaining: quota.remaining,
            resetDate: dhakaDate,
            message: "AI service is temporarily unavailable. Please try again.",
          },
          502
        );
      }

      const json = await geminiRes.json();
      const rawText = json?.candidates?.[0]?.content?.parts?.[0]?.text ?? "";
      if (!rawText) {
        return jsonResponse(
          {
            ok: false,
            error: "empty_response",
            used: quota.used,
            limit: dailyLimit,
            remaining: quota.remaining,
            resetDate: dhakaDate,
            message: "AI returned an empty response.",
          },
          502
        );
      }

      const data = extractJsonText(rawText);
      return jsonResponse(
        {
          ok: true,
          action,
          data,
          used: quota.used,
          limit: dailyLimit,
          remaining: quota.remaining,
          resetDate: dhakaDate,
        },
        200
      );
    } catch (err) {
      const isAbort = err instanceof Error && err.name === "AbortError";
      console.warn(`[cinetra-ai-proxy] error=${isAbort ? "timeout" : "network"} action=${action}`);
      return jsonResponse(
        {
          ok: false,
          error: isAbort ? "timeout" : "network_error",
          used: quota.used,
          limit: dailyLimit,
          remaining: quota.remaining,
          resetDate: dhakaDate,
          message: isAbort ? "AI request timed out." : "AI service could not be reached.",
        },
        isAbort ? 504 : 502
      );
    } finally {
      clearTimeout(timer);
    }
  },
};
