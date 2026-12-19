# Security Summary

The DNHA ACADEMY Android application has been audited and configured for Firebase production deployment and Google Play Store publishing.

### Key Security & Store-Readiness Improvements

1. **Authentication & Credential Hardening**
   - Removed all hardcoded default passwords and auto-filled login credentials from `InitialDataSeeder.kt`, `LoginScreen.kt`, and `AuthViewModel.kt`.
   - Implemented **Google Sign-In via Jetpack Credential Manager** (`GetSignInWithGoogleOption` for interactive sign-in and `GetGoogleIdOption` for silent startup session restoration) in `GoogleAuthManager.kt`, paired with clean session teardown using `NonCancellable` listener and credential cleanup.
   - Upgraded local credential hashing utilities in `VehicleNormalizer.kt` from plain SHA-256 to salted **PBKDF2WithHmacSHA256** (120,000 iterations, 16-byte `SecureRandom` salt, constant-time comparison).
   - Configured **Firebase App Check** (`AppCheckHelper.kt`) inside `MainActivity.onCreate()` before UI rendering, ViewModels, or Firebase operations (Debug provider for debug/test runs, reCAPTCHA Enterprise provider using `R.string.recaptcha_site_key` for release builds).

2. **Database Isolation, Security Rules & PII Protection**
   - Connected `CloudSyncManager.kt` strictly to the provisioned named Firestore database (`R.string.firestore_database_id`) instead of the unprovisioned default instance, and gated all snapshot listeners behind an authenticated Firebase session (`Firebase.auth.currentUser?.uid`).
   - Separated employee personal data (names, employee numbers, contact numbers, departments) in the admin-only `/vehicles` collection from the non-PII `/vehicle_directory` index queried by standard authenticated users via `.whereEqualTo("tenantId", "dnha_academy")`.
   - Authored and deployed zero-trust `firestore.rules` (aligned with `firebase-blueprint.json`) enforcing:
     - Default-deny catch-all rule (`match /{document=**}`).
     - Strict `email_verified == true` verification for the bootstrapped administrator email (`vksu1995@gmail.com`) and explicit `/admins/{uid}` verification.
     - Owner-only PII reads and updates under `/users/{userId}`, blocking self-assigned `ADMIN` role escalation.
     - Immutable `createdAt` timestamps (`<= request.time`), strict field allowlists (`keys().hasAll` / `keys().hasOnly` / `affectedKeys().hasOnly`), bounded string/number checks, and document ID format validation.

3. **Android Manifest, Backup & Network Hardening**
   - Removed unused `android.permission.RECORD_AUDIO` from `AndroidManifest.xml` (voice dictation uses the zero-permission system `RecognizerIntent`).
   - Disabled cloud/device backup and cleartext traffic (`android:allowBackup="false"`, `android:usesCleartextTraffic="false"`) and explicitly excluded databases, preferences, and files in `backup_rules.xml` and `data_extraction_rules.xml`.
   - Enabled R8 code shrinking, obfuscation, and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`) for `release` builds in `app/build.gradle.kts`, with keep rules for crash symbolication, Firebase Firestore, Room, and Moshi in `proguard-rules.pro`.

4. **Parser, File Upload & Error-Handling Protections**
   - Added a 25 MB size cap on uploaded register files in `AdminDashboardScreen.kt` / `AdminViewModel.kt`.
   - Hardened `ExcelRegisterParser.kt` against archive decompression bombs (max 200 entries, 15 MB per entry, 40 MB total) and XML external entity / DOCTYPE injection, and capped `PdfRegisterParser.kt` Flate stream decompression at 20 MB with guaranteed `Inflater.end()` cleanup.
   - Replaced raw exception text exposure in `AiAssistantViewModel.kt` with clean user-facing error messaging and added structured Firestore error logging (`FirestoreErrorHandler.kt`).

---

## PoC Verification

All security boundaries and application builds were verified directly after the final edits:

1. **Firestore Security Rules Verification (`firestore.test.js`)**
   - Executed `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js` against the single-database local Firestore emulator (`ai-studio-android-dnhaacad-2e06a7c2-39da-4c1d-a77e-9111184523ec`).
   - **Result**: **6/6 test suites passed** confirming:
     - Unauthenticated reads/writes are denied across all collections.
     - Spoofed admin email tokens with `email_verified: false` are rejected from admin collections and role escalation.
     - Standard users cannot escalate roles, read another user's `/users/{uid}` PII, read/write `/vehicles` PII, or run unfiltered `vehicle_directory` queries, while authorized filtered `tenantId == "dnha_academy"` queries succeed.
     - Ghost fields, oversized strings, invalid IDs, future timestamps, PII leaks into `/vehicle_directory`, and `createdAt` mutations are blocked.
   - Deployed verified `firestore.rules` to the live Firebase project (`gen-lang-client-0609311073`).

2. **Codebase & Build Verification**
   - Static check across `app/src/main/` confirmed zero instances of prohibited auth fallbacks, hardcoded passwords, OAuth client strings, or parameterless `Firestore.getInstance()`.
   - Executed `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` and `./gradlew :app:compileReleaseKotlin` — both completed with `BUILD SUCCESSFUL`.
