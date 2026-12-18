const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_001";
const BOOTSTRAP_EMAIL = "admincinetra@gmail.com";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: BOOTSTRAP_EMAIL,
    email_verified: true,
  });
}

test("Unauthenticated users can read published catalog only and cannot read drafts/private data or write anything", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = new Date(Date.now() - 10000);
    await db.collection("movies").doc("pub_m1").set({
      title: "Public Movie",
      overview: "Visible without login",
      posterUrl: "",
      backdropUrl: "",
      rating: 8.2,
      releaseDate: "2026-01-01",
      runtimeMinutes: 120,
      genres: ["Action"],
      featured: true,
      trending: true,
      latest: true,
      published: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("movies").doc("draft_m1").set({
      title: "Draft Movie",
      overview: "Admin only",
      posterUrl: "",
      backdropUrl: "",
      rating: 7.0,
      releaseDate: "2026-01-01",
      runtimeMinutes: 90,
      genres: ["Drama"],
      featured: false,
      trending: false,
      latest: false,
      published: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  // Published catalog & global settings are readable without login
  await assertSucceeds(unauthDb.collection("movies").where("published", "==", true).get());
  await assertSucceeds(unauthDb.collection("tv_series").where("published", "==", true).get());
  await assertSucceeds(unauthDb.collection("watch_links").where("published", "==", true).get());
  await assertSucceeds(unauthDb.collection("app_settings").doc("global").get());
  await assertSucceeds(unauthDb.collection("app_settings").doc("providers").get());

  // Unfiltered scans, draft documents, user records, and admin registry must fail
  await assertFails(unauthDb.collection("movies").get());
  await assertFails(unauthDb.collection("movies").doc("draft_m1").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(unauthDb.collection("app_settings").get());

  // Unauthenticated writes must fail
  await assertFails(
    unauthDb.collection("movies").doc("m1").set({
      title: "Hack",
      overview: "Test",
      posterUrl: "",
      backdropUrl: "",
      rating: 5.0,
      releaseDate: "2026-01-01",
      runtimeMinutes: 100,
      genres: ["Action"],
      featured: false,
      trending: false,
      latest: false,
      published: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Email spoofing with unverified admin email is rejected", async () => {
  const spoofDb = testEnv.authenticatedContext("attacker_1", {
    email: BOOTSTRAP_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(spoofDb.collection("admins").doc("attacker_1").get());
  await assertFails(
    spoofDb.collection("movies").doc("m_spoof").set({
      title: "Spoof Movie",
      overview: "Blocked",
      posterUrl: "",
      backdropUrl: "",
      rating: 7.0,
      releaseDate: "2026-01-01",
      runtimeMinutes: 90,
      genres: ["Drama"],
      featured: false,
      trending: false,
      latest: false,
      published: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Ordinary users cannot access admins collection or escalate privileges", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  await assertFails(aliceDb.collection("admins").get());
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "super_admin",
      active: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Admin can bootstrap admin record, manage movies, seasons, episodes, links, and users", async () => {
  const admDb = adminContext().firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    admDb.collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: BOOTSTRAP_EMAIL,
      displayName: "Cinetra Admin",
      role: "super_admin",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    admDb.collection("movies").doc("movie_1").set({
      tmdbId: 550,
      title: "Inception",
      overview: "A thief who steals corporate secrets.",
      posterUrl: "https://image.tmdb.org/t/p/w500/poster.jpg",
      backdropUrl: "https://image.tmdb.org/t/p/w780/backdrop.jpg",
      rating: 8.8,
      releaseDate: "2010-07-16",
      runtimeMinutes: 148,
      genres: ["Action", "Sci-Fi"],
      featured: true,
      trending: true,
      latest: false,
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    admDb.collection("movies").doc("movie_draft").set({
      title: "Draft Movie",
      overview: "Hidden from users.",
      posterUrl: "",
      backdropUrl: "",
      rating: 6.5,
      releaseDate: "2026-05-01",
      runtimeMinutes: 110,
      genres: ["Thriller"],
      featured: false,
      trending: false,
      latest: true,
      published: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // TV series -> season -> episode hierarchy
  await assertSucceeds(
    admDb.collection("tv_series").doc("tv_1").set({
      tmdbId: 1396,
      title: "Breaking Bad",
      overview: "Chemistry teacher turned kingpin.",
      posterUrl: "https://image.tmdb.org/t/p/w500/bb.jpg",
      backdropUrl: "https://image.tmdb.org/t/p/w780/bb_bg.jpg",
      rating: 9.5,
      firstAirDate: "2008-01-20",
      genres: ["Crime", "Drama"],
      featured: true,
      popular: true,
      published: true,
      seasonCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    admDb.collection("seasons").doc("season_1").set({
      seriesId: "tv_1",
      seasonNumber: 1,
      title: "Season 1",
      overview: "First season.",
      posterUrl: "",
      episodeCount: 1,
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Orphaned episode referencing missing season must fail
  await assertFails(
    admDb.collection("episodes").doc("ep_orphan").set({
      seriesId: "tv_1",
      seasonId: "nonexistent_season",
      seasonNumber: 1,
      episodeNumber: 1,
      title: "Pilot",
      overview: "Orphaned",
      thumbnailUrl: "",
      runtimeMinutes: 58,
      airDate: "2008-01-20",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    admDb.collection("episodes").doc("ep_1").set({
      seriesId: "tv_1",
      seasonId: "season_1",
      seasonNumber: 1,
      episodeNumber: 1,
      title: "Pilot",
      overview: "Walter White diagnoses cancer.",
      thumbnailUrl: "https://image.tmdb.org/t/p/w500/ep1.jpg",
      runtimeMinutes: 58,
      airDate: "2008-01-20",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Watch link requires https://
  await assertFails(
    admDb.collection("watch_links").doc("wl_bad").set({
      mediaType: "movie",
      targetId: "movie_1",
      provider: "Streamrip",
      label: "Streamrip HD",
      url: "http://insecure.example.com/stream",
      embedMode: true,
      quality: "1080p",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    admDb.collection("watch_links").doc("wl_good").set({
      mediaType: "movie",
      targetId: "movie_1",
      provider: "Streamrip",
      label: "Streamrip HD",
      url: "https://streamrip.example.com/embed/movie_1",
      embedMode: true,
      quality: "1080p",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Provider settings doc app_settings/providers
  await assertSucceeds(
    admDb.collection("app_settings").doc("providers").set({
      streamrip_enabled: true,
      vidrift_enabled: true,
      watch_now_enabled: true,
      download_enabled: true,
      default_streaming_provider: "vidrift",
      default_download_provider: "streamrip",
      provider_priority: ["vidrift", "streamrip", "custom"],
      movies_enabled: true,
      tv_episodes_enabled: true,
      updatedAt: now,
    })
  );
});

test("Ordinary users can only read published catalog and cannot mutate catalog or other users", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = new Date(Date.now() - 10000);
    await db.collection("movies").doc("pub_m").set({
      title: "Published",
      overview: "Visible",
      posterUrl: "",
      backdropUrl: "",
      rating: 8.0,
      releaseDate: "2026-01-01",
      runtimeMinutes: 120,
      genres: ["Action"],
      featured: false,
      trending: true,
      latest: true,
      published: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("movies").doc("draft_m").set({
      title: "Draft",
      overview: "Hidden",
      posterUrl: "",
      backdropUrl: "",
      rating: 7.0,
      releaseDate: "2026-01-01",
      runtimeMinutes: 100,
      genres: ["Drama"],
      featured: false,
      trending: false,
      latest: false,
      published: false,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      status: "active",
      notifyMovies: true,
      notifySeries: true,
      notifyEpisodes: true,
      notifyAnnouncements: true,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Published query succeeds; unfiltered query and draft doc fail
  await assertSucceeds(aliceDb.collection("movies").where("published", "==", true).get());
  await assertFails(aliceDb.collection("movies").get());
  await assertFails(aliceDb.collection("movies").doc("draft_m").get());

  // User cannot modify movies
  await assertFails(aliceDb.collection("movies").doc("pub_m").update({ title: "Hacked" }));

  // User PII isolation: Alice cannot read Bob's user doc or list all users
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").get());

  // Alice can create her own active profile and update notification preferences, but cannot suspend/unsuspend herself
  const ts = new Date(Date.now() - 2000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      status: "active",
      notifyMovies: true,
      notifySeries: true,
      notifyEpisodes: true,
      notifyAnnouncements: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      notifyMovies: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      status: "suspended",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Favorites & Watchlists ownership
  await assertSucceeds(
    aliceDb.collection("favorites").doc(`${ALICE_UID}_pub_m`).set({
      userId: ALICE_UID,
      mediaType: "movie",
      targetId: "pub_m",
      title: "Published",
      posterUrl: "",
      rating: 8.0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("favorites").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("favorites").get());

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("favorites").doc(`${ALICE_UID}_pub_m`).get());
  await assertFails(bobDb.collection("favorites").doc(`${ALICE_UID}_pub_m`).delete());
});

test("Client reads and writes to notified_releases are strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("notified_releases").doc("movie_550").set({
      title: "Fight Club",
      notifiedAt: new Date(Date.now() - 5000),
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const admDb = adminContext().firestore();

  await assertFails(unauthDb.collection("notified_releases").doc("movie_550").get());
  await assertFails(aliceDb.collection("notified_releases").doc("movie_550").get());
  await assertFails(admDb.collection("notified_releases").doc("movie_550").get());
  await assertFails(admDb.collection("notified_releases").get());

  await assertFails(
    admDb.collection("notified_releases").doc("movie_999").set({
      title: "Blocked",
      notifiedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Reviews allow valid per-author posting/editing and reject URLs or authorKey spoofing", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    unauthDb.collection("reviews").doc("550").collection("items").doc("CT-AB12CD").set({
      tmdbId: "550",
      mediaType: "movie",
      authorKey: "CT-AB12CD",
      displayName: "Anik",
      rating: 5,
      text: "Great cinematography and pacing!",
      archived: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // URL in review text must fail
  await assertFails(
    unauthDb.collection("reviews").doc("550").collection("items").doc("CT-XY99ZZ").set({
      tmdbId: "550",
      mediaType: "movie",
      authorKey: "CT-XY99ZZ",
      displayName: "Spammer",
      rating: 1,
      text: "Watch free at https://spam.example.com now",
      archived: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Spoofing authorKey different from document ID must fail
  await assertFails(
    unauthDb.collection("reviews").doc("550").collection("items").doc("CT-SPOOF1").set({
      tmdbId: "550",
      mediaType: "movie",
      authorKey: "CT-OTHER1",
      displayName: "Attacker",
      rating: 2,
      text: "Attempted spoof",
      archived: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Fan Card profiles prohibit non-admin listing, allow admin listing, and validate v1.8.2 fields", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const admDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    unauthDb.collection("profiles").doc("CT-7G8H9J").set({
      profileId: "CT-7G8H9J",
      ctId: "CT-7G8H9J",
      displayName: "Cinetra Fan",
      pinHash: "0123456789abcdef0123456789abcdef",
      pinSalt: "abcdef1234567890",
      devices: [{ deviceId: "dev1", deviceName: "Pixel 8", lastActiveMs: Date.now() - 2000 }],
      deviceCount: 1,
      watchlistCount: 3,
      historyCount: 5,
      followedCount: 2,
      reviewsCount: 1,
      cardColor: "deep_red",
      avatarId: "cinema_reel",
      googleLinked: false,
      lastActiveAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    unauthDb.collection("profiles").doc("CT-7G8H9J").update({
      cardColor: "royal_blue",
      avatarId: "popcorn",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(unauthDb.collection("profiles").doc("CT-7G8H9J").get());
  await assertFails(unauthDb.collection("profiles").get());
  await assertFails(aliceDb.collection("profiles").get());
  await assertSucceeds(admDb.collection("profiles").get());
});

test("Cinetra Cloud Sync library is strictly scoped to signed-in owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sync").doc("library").set({
      watchlistJson: "[]",
      historyJson: "[]",
      followedSeriesJson: "[]",
      settingsJson: "{}",
      deviceName: "Pixel",
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("sync").doc("library").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sync").doc("library").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sync").doc("library").set({
      watchlistJson: "[]",
      updatedAt: now,
    })
  );
});

