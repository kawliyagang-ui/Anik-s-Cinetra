import * as admin from "firebase-admin";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { onDocumentCreated, onDocumentUpdated } from "firebase-functions/v2/firestore";
import { defineSecret } from "firebase-functions/params";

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
