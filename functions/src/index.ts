import * as admin from "firebase-admin";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { onDocumentCreated, onDocumentUpdated } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import * as logger from "firebase-functions/logger";
import { defineSecret } from "firebase-functions/params";

export { cinetraAiProxy } from "./aiProxy";

admin.initializeApp();

const DATABASE_ID = "ai-studio-android-cinetrae-197f6f22-3da7-408d-9fe8-5ba17f9fc7c3";
const db = admin.firestore();
db.settings({ databaseId: DATABASE_ID });

const tmdbApiKey = defineSecret("TMDB_API_KEY");
const BOOTSTRAP_ADMIN_EMAIL = "admincinetra@gmail.com";

async function assertAdmin(auth: { uid: string; token?: admin.auth.DecodedIdToken } | undefined): Promise<string> {
  if (!auth?.uid) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }
  const adminSnap = await db.collection("admins").doc(auth.uid).get();
  if (adminSnap.exists && adminSnap.data()?.active === true) {
    return auth.uid;
  }
  if (auth.token?.email === BOOTSTRAP_ADMIN_EMAIL && auth.token?.email_verified === true) {
    return auth.uid;
  }
  throw new HttpsError("permission-denied", "Authorized administrator privileges are required.");
}

/**
 * Bootstrap or verify an administrator account on the trusted backend.
 */
export const verifyAdminSession = onCall(async (request) => {
  const uid = await assertAdmin(request.auth);
  const adminRef = db.collection("admins").doc(uid);
  const existing = await adminRef.get();
  if (!existing.exists && request.auth?.token?.email === BOOTSTRAP_ADMIN_EMAIL) {
    const now = admin.firestore.FieldValue.serverTimestamp();
    await adminRef.set({
      uid,
      email: request.auth.token.email,
      displayName: request.auth.token.name || "Cinetra Admin",
      role: "super_admin",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
  }
  const latest = await adminRef.get();
  return {
    authorized: true,
    uid,
    role: latest.data()?.role ?? "super_admin",
  };
});

/**
 * Server-side TMDB proxy so TMDB_API_KEY can remain strictly server-side in production.
 */
export const tmdbProxy = onCall({ secrets: [tmdbApiKey] }, async (request) => {
  if (!request.auth?.uid) {
    throw new HttpsError("unauthenticated", "Sign in required.");
  }
  const endpoint = String(request.data?.endpoint || "").trim();
  const allowedPrefixes = [
    "trending/",
    "movie/popular",
    "movie/top_rated",
    "movie/now_playing",
    "tv/popular",
    "search/multi",
    "movie/",
    "tv/",
  ];
  if (!endpoint || endpoint.includes("..") || !allowedPrefixes.some((p) => endpoint.startsWith(p))) {
    throw new HttpsError("invalid-argument", "Unsupported TMDB endpoint.");
  }
  const query = typeof request.data?.query === "string" ? request.data.query : "";
  const url = new URL(`https://api.themoviedb.org/3/${endpoint}`);
  url.searchParams.set("api_key", tmdbApiKey.value());
  if (query) {
    url.searchParams.set("query", query);
  }
  const response = await fetch(url.toString());
  if (!response.ok) {
    throw new HttpsError("internal", `TMDB request failed with status ${response.status}`);
  }
  return response.json();
});

/**
 * Admin-only user suspension / reactivation endpoint.
 */
export const setUserAccountStatus = onCall(async (request) => {
  await assertAdmin(request.auth);
  const targetUserId = String(request.data?.targetUserId || "");
  const status = request.data?.status === "suspended" ? "suspended" : "active";
  if (!targetUserId) {
    throw new HttpsError("invalid-argument", "targetUserId is required.");
  }
  await db.collection("users").doc(targetUserId).update({
    status,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });
  await admin.auth().updateUser(targetUserId, { disabled: status === "suspended" });
  return { success: true, targetUserId, status };
});

/**
 * Automatically broadcast FCM topic push notifications when an admin publishes a notification.
 */
export const broadcastPublishedNotification = onDocumentCreated(
  { document: "notifications/{notificationId}", database: DATABASE_ID },
  async (event) => {
    const data = event.data?.data();
    if (!data || data.published !== true) return;
    await admin.messaging().send({
      topic: `cinetra_${data.category || "announcement"}`,
      notification: {
        title: String(data.title || "New on Cinetra"),
        body: String(data.message || "Check out the latest release on Cinetra."),
      },
      data: {
        targetType: String(data.targetType || "none"),
        targetId: String(data.targetId || ""),
      },
    });
  }
);

/**
 * Automatically create a notification record when a movie transitions to published = true.
 */
export const onMoviePublished = onDocumentUpdated(
  { document: "movies/{movieId}", database: DATABASE_ID },
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!before || !after) return;
    if (before.published !== true && after.published === true) {
      const now = admin.firestore.FieldValue.serverTimestamp();
      await db.collection("notifications").add({
        title: `New Movie: ${after.title}`,
        message: after.overview ? String(after.overview).slice(0, 180) : "Now streaming on Cinetra.",
        category: "new_movie",
        targetType: "movie",
        targetId: event.params.movieId,
        published: true,
        createdAt: now,
        updatedAt: now,
      });
    }
  }
);

const LATEST_RELEASES_TOPIC = "latest_releases";
const NOTIFIED_RELEASES_COLLECTION = "notified_releases";
const MAX_NOTIFICATIONS_PER_RUN = 3;
const RECENT_WINDOW_DAYS = 45;
const TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p/w500";

interface TmdbReleaseItem {
  id?: number;
  title?: string;
  name?: string;
  poster_path?: string | null;
  release_date?: string | null;
  first_air_date?: string | null;
  popularity?: number;
  adult?: boolean;
}

interface NormalizedReleaseCandidate {
  docId: string;
  tmdbId: number;
  mediaType: "movie" | "tv";
  title: string;
  year: string;
  releaseDate: string;
  posterUrl: string;
  popularity: number;
}

function formatUtcIsoDate(date: Date): string {
  return date.toISOString().slice(0, 10);
}

function isReleasedDate(dateStr: unknown, todayIso: string): boolean {
  if (typeof dateStr !== "string") return false;
  const trimmed = dateStr.trim().slice(0, 10);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) return false;
  return trimmed <= todayIso;
}

async function fetchTmdbList(endpoint: string, params: Record<string, string>, apiKey: string): Promise<TmdbReleaseItem[]> {
  const url = new URL(`https://api.themoviedb.org/3/${endpoint}`);
  url.searchParams.set("api_key", apiKey);
  for (const [k, v] of Object.entries(params)) {
    url.searchParams.set(k, v);
  }
  const response = await fetch(url.toString());
  if (!response.ok) {
    throw new Error(`TMDB ${endpoint} returned status ${response.status}`);
  }
  const json = (await response.json()) as { results?: TmdbReleaseItem[] };
  return Array.isArray(json.results) ? json.results : [];
}

async function writeDedupeDocs(items: NormalizedReleaseCandidate[], seededSilently: boolean): Promise<void> {
  const batchLimit = 400;
  for (let i = 0; i < items.length; i += batchLimit) {
    const chunk = items.slice(i, i + batchLimit);
    const batch = db.batch();
    const now = admin.firestore.FieldValue.serverTimestamp();
    for (const item of chunk) {
      const ref = db.collection(NOTIFIED_RELEASES_COLLECTION).doc(item.docId);
      batch.set(ref, {
        title: item.title,
        mediaType: item.mediaType,
        tmdbId: item.tmdbId,
        releaseDate: item.releaseDate,
        notifiedAt: now,
        seededSilently,
      });
    }
    await batch.commit();
  }
}

/**
 * Scheduled job running every 3 hours to detect newly released TMDB titles,
 * deduplicate against notified_releases, and notify subscribers on topic latest_releases.
 */
export const checkLatestReleases = onSchedule(
  {
    schedule: "every 3 hours",
    region: "asia-south1",
    secrets: [tmdbApiKey],
    timeZone: "UTC",
  },
  async () => {
    const apiKey = (tmdbApiKey.value() || process.env.TMDB_API_KEY || "").trim();
    if (!apiKey || apiKey === "MY_TMDB_API_KEY") {
      logger.warn("[checkLatestReleases] skipped: TMDB_API_KEY secret is not configured.");
      return;
    }

    const nowDate = new Date();
    const todayIso = formatUtcIsoDate(nowDate);
    const windowStartIso = formatUtcIsoDate(new Date(nowDate.getTime() - RECENT_WINDOW_DAYS * 24 * 60 * 60 * 1000));

    const [nowPlayingMovies, discoverMovies, onTheAirTv, discoverTv] = await Promise.all([
      fetchTmdbList("movie/now_playing", { page: "1" }, apiKey),
      fetchTmdbList(
        "discover/movie",
        {
          sort_by: "popularity.desc",
          "primary_release_date.lte": todayIso,
          "primary_release_date.gte": windowStartIso,
          include_adult: "false",
          page: "1",
        },
        apiKey
      ),
      fetchTmdbList("tv/on_the_air", { page: "1" }, apiKey),
      fetchTmdbList(
        "discover/tv",
        {
          sort_by: "popularity.desc",
          "first_air_date.lte": todayIso,
          "first_air_date.gte": windowStartIso,
          include_adult: "false",
          page: "1",
        },
        apiKey
      ),
    ]);

    const candidatesMap = new Map<string, NormalizedReleaseCandidate>();

    for (const raw of [...nowPlayingMovies, ...discoverMovies]) {
      const id = Number(raw.id);
      const title = String(raw.title || "").trim();
      const releaseDate = String(raw.release_date || "").trim().slice(0, 10);
      if (!Number.isFinite(id) || id <= 0 || !title || raw.adult === true) continue;
      if (!isReleasedDate(releaseDate, todayIso) || releaseDate < windowStartIso) continue;
      const docId = `movie_${id}`;
      if (candidatesMap.has(docId)) continue;
      candidatesMap.set(docId, {
        docId,
        tmdbId: id,
        mediaType: "movie",
        title,
        year: releaseDate.slice(0, 4),
        releaseDate,
        posterUrl: raw.poster_path ? `${TMDB_IMAGE_BASE}${raw.poster_path}` : "",
        popularity: Number(raw.popularity || 0),
      });
    }

    for (const raw of [...onTheAirTv, ...discoverTv]) {
      const id = Number(raw.id);
      const title = String(raw.name || "").trim();
      const firstAirDate = String(raw.first_air_date || "").trim().slice(0, 10);
      if (!Number.isFinite(id) || id <= 0 || !title || raw.adult === true) continue;
      if (!isReleasedDate(firstAirDate, todayIso) || firstAirDate < windowStartIso) continue;
      const docId = `tv_${id}`;
      if (candidatesMap.has(docId)) continue;
      candidatesMap.set(docId, {
        docId,
        tmdbId: id,
        mediaType: "tv",
        title,
        year: firstAirDate.slice(0, 4),
        releaseDate: firstAirDate,
        posterUrl: raw.poster_path ? `${TMDB_IMAGE_BASE}${raw.poster_path}` : "",
        popularity: Number(raw.popularity || 0),
      });
    }

    const candidates = Array.from(candidatesMap.values()).sort((a, b) => b.popularity - a.popularity);
    if (candidates.length === 0) {
      logger.info("[checkLatestReleases] checked=0 new=0 sent=0");
      return;
    }

    const seedCheck = await db.collection(NOTIFIED_RELEASES_COLLECTION).limit(1).get();
    if (seedCheck.empty) {
      await writeDedupeDocs(candidates, true);
      logger.info(`[checkLatestReleases] checked=${candidates.length} new=${candidates.length} sent=0 seed=true`);
      return;
    }

    const existingIds = new Set<string>();
    const refChunkSize = 100;
    for (let i = 0; i < candidates.length; i += refChunkSize) {
      const refs = candidates.slice(i, i + refChunkSize).map((item) => db.collection(NOTIFIED_RELEASES_COLLECTION).doc(item.docId));
      const snaps = await db.getAll(...refs);
      for (const snap of snaps) {
        if (snap.exists) {
          existingIds.add(snap.id);
        }
      }
    }

    const newItems = candidates.filter((item) => !existingIds.has(item.docId));
    if (newItems.length === 0) {
      logger.info(`[checkLatestReleases] checked=${candidates.length} new=0 sent=0`);
      return;
    }

    const toNotify = newItems.slice(0, MAX_NOTIFICATIONS_PER_RUN);
    const toSilence = newItems.slice(MAX_NOTIFICATIONS_PER_RUN);
    let sentCount = 0;

    for (const item of toNotify) {
      const titleYear = item.year ? `${item.title} (${item.year})` : item.title;
      const body = `${titleYear} is now available — tap to watch`;
      const message: admin.messaging.TopicMessage = {
        topic: LATEST_RELEASES_TOPIC,
        notification: {
          title: "🎬 New on Cinetra",
          body,
          ...(item.posterUrl ? { imageUrl: item.posterUrl } : {}),
        },
        android: {
          priority: "high",
          notification: {
            channelId: "cinetra_new_releases",
            color: "#E50914",
            ...(item.posterUrl ? { imageUrl: item.posterUrl } : {}),
          },
        },
        data: {
          tmdbId: String(item.tmdbId),
          mediaType: item.mediaType,
          title: item.title,
          ...(item.posterUrl ? { posterUrl: item.posterUrl } : {}),
        },
      };

      try {
        await admin.messaging().send(message);
        await db.collection(NOTIFIED_RELEASES_COLLECTION).doc(item.docId).set({
          title: item.title,
          mediaType: item.mediaType,
          tmdbId: item.tmdbId,
          releaseDate: item.releaseDate,
          notifiedAt: admin.firestore.FieldValue.serverTimestamp(),
          seededSilently: false,
        });
        sentCount += 1;
      } catch (err) {
        logger.error(`[checkLatestReleases] failed sending ${item.docId}`, err);
      }
    }

    if (toSilence.length > 0) {
      await writeDedupeDocs(toSilence, true);
    }

    logger.info(`[checkLatestReleases] checked=${candidates.length} new=${newItems.length} sent=${sentCount}`);
  }
);
