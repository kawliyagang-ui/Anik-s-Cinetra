# CINETRA Android Ecosystem Setup & Deployment Guide

## 1. Project Folder Structure

```
.
├── app/                         # Cinetra Main User App (com.cinetra.app) — zero admin UI/routes
├── admin/                       # Cinetra Admin App (com.cinetra.admin) — separate APK & icon
├── shared/                      # Shared theme, models, TMDB API client, brand components
├── functions/                   # Firebase Cloud Functions (admin bootstrap, user status, notifications)
├── firestore.rules              # Zero-trust Firestore security rules
├── firestore.test.js            # Automated Firestore rules unit tests (Node + Firebase Emulator)
├── storage.rules                # Firebase Storage security rules
├── firebase-blueprint.json      # Firestore collection & schema reference
├── firebase.json                # Firebase CLI / emulator configuration
├── .env.example                 # Environment variable template (TMDB_API_KEY)
└── .github/workflows/
    └── build-apks.yml           # CI workflow producing Cinetra-Main.apk & Cinetra-Admin.apk
```

Both `:app` and `:admin` share **one Firebase project** (`gen-lang-client-0534089753`) and **one Cloud Firestore database** (`ai-studio-android-cinetrae-197f6f22-3da7-408d-9fe8-5ba17f9fc7c3`), configured via `app/google-services.json`, `admin/google-services.json`, and each module's `res/values/firebase_applet_config.xml`.

---

## 2. TMDB API Key Configuration

1. Obtain a TMDB v3 API key from your TMDB developer settings.
2. Open the **Secrets panel in AI Studio** and add a secret named:
   - `TMDB_API_KEY`
3. Both `:app` and `:admin` read `BuildConfig.TMDB_API_KEY` at build time (never hardcoded in source).

---

## 3. First Administrator Initialization

1. Sign in to **Cinetra Admin** (`com.cinetra.admin`) using Google Sign-In with the designated bootstrap administrator email (`admincinetra@gmail.com`).
2. `firestore.rules` recognizes the verified bootstrap email (`admincinetra@gmail.com` with `email_verified == true`) as an administrator, allowing initial access to the Admin Console.
3. To grant additional trusted administrators access:
   - Have the user sign in once to obtain their Firebase Authentication `uid`, or add it via Firebase Console / Cloud Functions.
   - Create a document in Firestore at `admins/{uid}` with fields:
     ```json
     {
       "email": "newadmin@example.com",
       "displayName": "Operations Lead",
       "role": "ADMIN",
       "active": true
     }
     ```
   - Never rely on client-side flags or local storage for admin access; all admin reads and writes are enforced by `firestore.rules`, `storage.rules`, and Cloud Functions.

---

## 4. Deploying Storage Rules, Cloud Functions & Push Notifications

Firestore security rules are deployed to the provisioned project. To enable optional server-side Cloud Functions, Firebase Storage uploads, and FCM push delivery:

```bash
# 1. Authenticate & select the shared Firebase project
firebase login
firebase use gen-lang-client-0534089753

# 2. Deploy Storage rules and Firestore rules
firebase deploy --only firestore:rules,storage

# 3. Install & deploy Cloud Functions
cd functions
npm install
npm run build
cd ..
firebase deploy --only functions
```

In the Firebase Console, verify:
- **Firebase Storage** is enabled in the project if admins upload custom artwork files directly.
- **Cloud Messaging (FCM)** is active for push notification fan-out triggered by Cloud Functions.

---

## 5. Building Both Separate APKs

### Local Gradle Build
```bash
gradle :app:assembleDebug :admin:assembleDebug
```
Outputs:
- Main APK: `app/build/outputs/apk/debug/app-debug.apk` (`com.cinetra.app`)
- Admin APK: `admin/build/outputs/apk/debug/admin-debug.apk` (`com.cinetra.admin`)

### GitHub Actions CI
Push to `main` (or trigger `workflow_dispatch` on `.github/workflows/build-apks.yml`) with repository secret `TMDB_API_KEY` configured to produce:
- `Cinetra-Main.apk`
- `Cinetra-Admin.apk`
