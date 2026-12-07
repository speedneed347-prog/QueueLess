# QueueLess — Smart Digital Queue Management System

QueueLess is an Android-only Material 3 Smart Digital Queue Management System built with Kotlin, Jetpack Compose, Cloud Firestore, Firebase Authentication (Google Sign-In via Jetpack Credential Manager), Room local caching, DataStore, and Firebase Cloud Functions.

## Core Principles

- **100% Free Customer Tokens**: Customers never pay to obtain a normal queue token.
- **Zero-Trust Security**: All roles, business verifications, authoritative token sequences, and audit logs are enforced server-side via `firestore.rules` and Cloud Functions (`functions/`).
- **No Fake Data**: No hardcoded businesses, simulated customers, fake token sequences, or fabricated analytics.
- **Bilingual Support**: Built-in English (`en`) and Bengali (`bn` / বাংলা) UI with bundled `Plus Jakarta Sans`, `Inter`, `JetBrains Mono`, and `Noto Sans Bengali` fonts.

## Architecture Overview

```text
app/src/main/java/com/example/
├── core/
│   ├── common/          # UiState, EN/BN localized strings, structured JSON Firestore error handler
│   ├── database/        # Room local cache (businesses & booking history) + DataStore preferences
│   ├── designsystem/    # Reusable Material 3 components (offline banner, status pills, token chips, states)
│   ├── di/              # AppContainer resolving named Firestore database ID
│   ├── network/         # ConnectivityManager real-time NetworkMonitor
│   └── security/        # Jetpack Credential Manager Google Sign-In, auto-sign-in, NonCancellable sign-out
├── domain/
│   ├── engine/          # TokenStateMachine, EtaCalculator, BookingEligibilityValidator
│   └── model/           # @Keep @IgnoreExtraProperties Firestore data models
├── data/repository/     # User, Business, Booking, Notification, and Admin Firestore repositories
├── feature/
│   ├── auth/            # Splash, Onboarding (EN/BN), Google Sign-In
│   ├── session/         # UID-keyed SessionViewModel
│   ├── customer/        # 5-tab Customer workspace (Home, My Tokens, Discover, Alerts, Profile)
│   ├── business/        # 6-tab Business Owner workspace (Dashboard, Queue, Services, Staff, Reports, Settings)
│   ├── staff/           # Verified Staff Counter workspace
│   └── admin/           # Protected Super Admin Console (Approvals, Abuse Reports, Audit Logs)
└── ui/theme/            # Material 3 Light/Dark/Dynamic theme and typography

functions/               # Firebase Cloud Functions (TypeScript) authoritative queue engine
firestore.rules          # Production zero-trust Firestore Security Rules (17 collections)
firestore.indexes.json   # Composite indexes
firestore.test.js        # Local Firestore Emulator security rules test suite
storage.rules            # Firebase Storage rules for business verification documents
.github/workflows/       # GitHub Actions CI building app/build/outputs/apk/debug/app-debug.apk
```

## External Firebase Setup Required for Full Production

The AI Studio workspace automatically provisions **Cloud Firestore** (named database in `app/src/main/res/values/firebase_applet_config.xml`), **Google Sign-In**, and deploys `firestore.rules`. To enable additional production backend features outside AI Studio:

1. **Deploy Cloud Functions (`functions/`)**:
   ```bash
   cd functions && npm install && npm run build
   firebase deploy --only functions,firestore:indexes,storage
   ```
   Set `QUEUELESS_FIRESTORE_DB_ID` to match `firestore_database_id` in `firebase_applet_config.xml`.
2. **Firebase Cloud Messaging (FCM)**: Enable FCM in the Firebase Console and wire `FirebaseMessagingService` to write tokens to `users/{uid}.fcmToken` for server-triggered push notifications.
3. **Additional Auth Providers (Optional)**: If Phone/OTP or Email/Password sign-in is desired outside AI Studio, enable those providers in the Firebase Console Authentication tab.
4. **Super Admin Registry**: Grant additional Super Admins strictly via Firebase Console or Admin SDK by creating documents at `/admins/{uid}`. Never grant admin privileges from client code.
5. **Release Signing**: Debug APKs build via GitHub Actions without secrets (`app/build/outputs/apk/debug/app-debug.apk`). For Play Store release builds, set `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` as encrypted CI secrets and configure your production `applicationId` (e.g., `com.queueless.app`) with matching SHA-1/SHA-256 fingerprints in Firebase Console.

## Verification Commands

- **Security Rules Emulator Tests**:
  ```bash
  FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
  ```
- **Android Unit & Robolectric Tests**:
  ```bash
  gradle :app:testDebugUnitTest
  ```
- **Compile & Build Debug APK**:
  ```bash
  gradle :app:assembleDebug
  ```
