import * as admin from "firebase-admin";
import * as logger from "firebase-functions/logger";
import { defineSecret } from "firebase-functions/params";
import { onRequest } from "firebase-functions/v2/https";
import { createHash } from "crypto";

const geminiApiKey = defineSecret("GEMINI_API_KEY");
const GEMINI_MODEL = "gemini-2.5-flash-lite";
const DEFAULT_DAILY_LIMIT = 30;
const MAX_PAYLOAD_BYTES = 32_768;
const DHAKA_TIMEZONE = "Asia/Dhaka";
const AI_USAGE_COLLECTION = "ai_usage";
const REQUEST_TIMEOUT_MS = 18_000;

type AiAction =
  | "search_intent"
  | "recommendations"
  | "chat"
  | "bangla_summary"
  | "channel_finder";

const ALLOWED_ACTIONS: ReadonlySet<string> = new Set<AiAction>([
  "search_intent",
  "recommendations",
  "chat",
  "bangla_summary",
  "channel_finder",
]);

const URL_PATTERN = /\bhttps?:\/\/\S+/gi;
const SENSITIVE_KEY_PATTERN =
  /stream\s*url|admin\s*link|token|secret|password|pin\b|api[_\s-]?key|authorization/i;

function stripUrlsAndSecrets(input: unknown, maxLen: number): string {
  if (typeof input !== "string") return "";
  return input
    .replace(URL_PATTERN, "")
    .replace(/\b(m3u8|mpd|rtmp|rtsp):\/\/\S+/gi, "")
    .replace(/[\r\n\t]+/g, " ")
    .trim()
    .slice(0, maxLen);
}

function sanitizeChannelList(raw: unknown, maxItems = 120): Array<{ name: string; group: string }> {
  if (!Array.isArray(raw)) return [];
  const out: Array<{ name: string; group: string }> = [];
  for (const item of raw) {
    if (out.length >= maxItems) break;
    if (!item || typeof item !== "object") continue;
    const rec = item as Record<string, unknown>;
    const name = stripUrlsAndSecrets(rec.name, 80);
    const group = stripUrlsAndSecrets(rec.group ?? rec.groupTitle, 60) || "General";
    if (!name || SENSITIVE_KEY_PATTERN.test(name)) continue;
    out.push({ name, group });
  }
  return out;
}

function sanitizeCatalogList(
  raw: unknown,
  maxItems = 60
): Array<{ id: number; mediaType: string; title: string; genres: string; year: string }> {
  if (!Array.isArray(raw)) return [];
  const out: Array<{ id: number; mediaType: string; title: string; genres: string; year: string }> = [];
  for (const item of raw) {
    if (out.length >= maxItems) break;
    if (!item || typeof item !== "object") continue;
    const rec = item as Record<string, unknown>;
    const id = typeof rec.id === "number" && Number.isFinite(rec.id) && rec.id > 0 ? Math.floor(rec.id) : 0;
    const mediaType = rec.mediaType === "tv" ? "tv" : "movie";
    const title = stripUrlsAndSecrets(rec.title, 100);
    const genres = stripUrlsAndSecrets(rec.genres, 120);
    const year = stripUrlsAndSecrets(rec.year, 10);
    if (!title) continue;
    out.push({ id, mediaType, title, genres, year });
  }
  return out;
}

function getDhakaDateKey(nowMs: number = Date.now()): string {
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

function buildSafeUserKey(rawKey: string): string {
  return createHash("sha256").update(rawKey).digest("hex").slice(0, 24);
}

async function resolveUserQuotaKey(req: {
  headers: Record<string, string | string[] | undefined>;
  body?: Record<string, unknown>;
}): Promise<string | null> {
  const authHeader = typeof req.headers.authorization === "string" ? req.headers.authorization : "";
  if (authHeader.startsWith("Bearer ")) {
    const token = authHeader.slice(7).trim();
    if (token.length > 20 && token.length < 4096) {
      try {
        const decoded = await admin.auth().verifyIdToken(token);
        if (decoded.uid) {
          return `uid_${buildSafeUserKey(decoded.uid)}`;
        }
      } catch {
        // Fall through to install ID check so non-expired anonymous/fan users still hit strict quota
      }
    }
  }
  const clientId = stripUrlsAndSecrets(req.body?.clientId, 128);
  if (/^[a-zA-Z0-9._:-]{8,128}$/.test(clientId)) {
    return `cid_${buildSafeUserKey(clientId)}`;
  }
  return null;
}

async function resolveDailyLimit(): Promise<number> {
  try {
    const snap = await admin.firestore().collection("app_settings").doc("providers").get();
    const rawLimit = snap.data()?.ai_daily_limit;
    if (typeof rawLimit === "number" && Number.isFinite(rawLimit) && rawLimit >= 1 && rawLimit <= 200) {
      return Math.floor(rawLimit);
    }
  } catch {
    // Use safe default
  }
  return DEFAULT_DAILY_LIMIT;
}

async function consumeDailyQuota(
  userKey: string,
  dhakaDate: string,
  limit: number
): Promise<{ allowed: boolean; used: number; remaining: number }> {
  const docRef = admin.firestore().collection(AI_USAGE_COLLECTION).doc(`${userKey}_${dhakaDate}`);
  return admin.firestore().runTransaction(async (tx) => {
    const snap = await tx.get(docRef);
    const currentCount = typeof snap.data()?.count === "number" ? snap.data()!.count : 0;
    if (currentCount >= limit) {
      return { allowed: false, used: currentCount, remaining: 0 };
    }
    const nextCount = currentCount + 1;
    tx.set(
      docRef,
      {
        count: nextCount,
        limit,
        dateKey: dhakaDate,
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    return { allowed: true, used: nextCount, remaining: Math.max(0, limit - nextCount) };
  });
}

function buildPrompt(action: AiAction, body: Record<string, unknown>): { system: string; user: string } {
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
          const rec = h as Record<string, unknown>;
          const role = rec.role === "assistant" ? "assistant" : "user";
          const text = stripUrlsAndSecrets(rec.text, 280);
          return text ? { role, text } : null;
        })
        .filter((x): x is { role: string; text: string } => x !== null);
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
  }
}

function extractJsonText(rawText: string): Record<string, unknown> {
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
        return scrubUrlsDeep(parsed) as Record<string, unknown>;
      }
    } catch {
      // fall through
    }
  }
  return { reply: stripUrlsAndSecrets(cleaned, 700) };
}

function scrubUrlsDeep(value: unknown): unknown {
  if (typeof value === "string") {
    return value.replace(URL_PATTERN, "").replace(/\b(m3u8|mpd|rtmp|rtsp):\/\/\S+/gi, "").trim();
  }
  if (Array.isArray(value)) {
    return value.map((item) => scrubUrlsDeep(item));
  }
  if (value && typeof value === "object") {
    const out: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(value as Record<string, unknown>)) {
      if (SENSITIVE_KEY_PATTERN.test(k)) continue;
      out[k] = scrubUrlsDeep(v);
    }
    return out;
  }
  return value;
}

export const cinetraAiProxy = onRequest(
  {
    region: "asia-south1",
    secrets: [geminiApiKey],
    maxInstances: 10,
    timeoutSeconds: 30,
  },
  async (req, res) => {
    res.set("Content-Type", "application/json; charset=utf-8");
    res.set("Cache-Control", "no-store");

    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "method_not_allowed", message: "POST only." });
      return;
    }

    const rawLength = Number(req.headers["content-length"] ?? 0);
    if (rawLength > MAX_PAYLOAD_BYTES) {
      res.status(413).json({ ok: false, error: "payload_too_large", message: "Request payload too large." });
      return;
    }

    const apiKey = geminiApiKey.value()?.trim() ?? "";
    if (!apiKey) {
      res.status(503).json({
        ok: false,
        error: "ai_unavailable",
        message: "AI proxy secret is not configured yet.",
      });
      return;
    }

    const body = req.body && typeof req.body === "object" ? (req.body as Record<string, unknown>) : {};
    const action = typeof body.action === "string" ? body.action.trim() : "";
    if (!ALLOWED_ACTIONS.has(action)) {
      res.status(400).json({ ok: false, error: "invalid_action", message: "Unsupported AI action." });
      return;
    }

    if (action === "bangla_summary" && !stripUrlsAndSecrets(body.overview, 1400)) {
      res.status(400).json({ ok: false, error: "missing_overview", message: "Overview is required." });
      return;
    }

    const userKey = await resolveUserQuotaKey({ headers: req.headers, body });
    if (!userKey) {
      res.status(400).json({ ok: false, error: "missing_client_id", message: "Valid client identifier required." });
      return;
    }

    const dhakaDate = getDhakaDateKey();
    const dailyLimit = await resolveDailyLimit();
    const quota = await consumeDailyQuota(userKey, dhakaDate, dailyLimit);
    if (!quota.allowed) {
      res.status(429).json({
        ok: false,
        error: "daily_limit_reached",
        used: quota.used,
        limit: dailyLimit,
        remaining: 0,
        resetDate: dhakaDate,
        message:
          `আজকের AI সীমা শেষ (${quota.used}/${dailyLimit})। রাত ১২টা (ঢাকা সময়) আবার চেষ্টা করুন। / Daily AI limit reached (${quota.used}/${dailyLimit}). Resets at midnight Asia/Dhaka.`,
      });
      return;
    }

    const prompt = buildPrompt(action as AiAction, body);
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);

    try {
      const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${GEMINI_MODEL}:generateContent`;
      const geminiRes = await fetch(endpoint, {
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
        logger.warn(`[cinetraAiProxy] Gemini upstream status=${geminiRes.status} action=${action}`);
        res.status(502).json({
          ok: false,
          error: "upstream_error",
          used: quota.used,
          limit: dailyLimit,
          remaining: quota.remaining,
          resetDate: dhakaDate,
          message: "AI service is temporarily unavailable. Please try again.",
        });
        return;
      }

      const json = (await geminiRes.json()) as {
        candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }>;
      };
      const rawText = json.candidates?.[0]?.content?.parts?.[0]?.text ?? "";
      if (!rawText) {
        res.status(502).json({
          ok: false,
          error: "empty_response",
          used: quota.used,
          limit: dailyLimit,
          remaining: quota.remaining,
          resetDate: dhakaDate,
          message: "AI returned an empty response.",
        });
        return;
      }

      const data = extractJsonText(rawText);
      res.status(200).json({
        ok: true,
        action,
        data,
        used: quota.used,
        limit: dailyLimit,
        remaining: quota.remaining,
        resetDate: dhakaDate,
      });
    } catch (err) {
      const isAbort = err instanceof Error && err.name === "AbortError";
      logger.warn(`[cinetraAiProxy] error=${isAbort ? "timeout" : "network"} action=${action}`);
      res.status(isAbort ? 504 : 502).json({
        ok: false,
        error: isAbort ? "timeout" : "network_error",
        used: quota.used,
        limit: dailyLimit,
        remaining: quota.remaining,
        resetDate: dhakaDate,
        message: isAbort ? "AI request timed out." : "AI service could not be reached.",
      });
    } finally {
      clearTimeout(timer);
    }
  }
);
