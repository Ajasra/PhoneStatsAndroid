# PhoneStats — Implementation Plan

**Version:** 1.0  
**Date:** 2026-12-21  
**Companion Docs:** [PRD.md](./PRD.md) · [SPEC.md](./SPEC.md)

---

## 1. Local Toolchain Status & Build Options

Checked on this Windows machine (`2026-12-21`):
- **Java:** JDK 8 (`jdk-8.0.262.10-hotspot`) — *Android Gradle Plugin 8.x requires JDK 17+.*
- **Android SDK / Studio:** Not currently installed (`ANDROID_HOME` / `ANDROID_SDK_ROOT` unset, no SDK at `%LOCALAPPDATA%\Android\Sdk`, no `adb` on `PATH`).

### Choose Your Build Path Before Phase 0
- **Option A — Local Build (Best for fast iteration & `adb` testing):**
  - Install **JDK 17** (e.g., Eclipse Temurin 17 via `winget install EclipseAdoptium.Temurin.17.JDK`) and either **Android Studio** or the **Android Command-Line Tools** (`sdkmanager` with `platform-tools`, `platforms;android-35`, `build-tools;35.0.0`).
  - Build locally with `gradlew.bat assembleDebug` and install via `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
- **Option B — Cloud Build via GitHub Actions (Zero local SDK setup):**
  - We commit `.github/workflows/build-apk.yml` using `ubuntu-latest` + JDK 17 + Android SDK.
  - Every push runs unit tests and produces a downloadable debug APK artifact you can sideload directly onto your phone.

*(Recommendation: add the GitHub Actions workflow in Phase 0 regardless, so you always have reproducible APK builds even if you later set up local SDK tools.)*

---

## 2. Phased Delivery Plan

### Phase 0 — Project Scaffolding & CI
**Goal:** Compilable empty Android app with exact dependencies, offline manifest, and automated APK build.

- Initialize Git repository and standard Android Kotlin DSL structure (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, Gradle wrapper).
- Configure SDK versions (`minSdk = 28`, `targetSdk = 35`, `compileSdk = 35`) and Jetpack Compose + Material 3 + Room (KSP) + WorkManager + Coroutines + JUnit dependencies.
- Write `AndroidManifest.xml` (`PACKAGE_USAGE_STATS`, `RECEIVE_BOOT_COMPLETED`, `<queries>`, `NotificationTrackerService`, `FileProvider`) — verify `INTERNET` permission is **absent**.
- Create `res/xml/file_paths.xml` scoped to `cache/exports/`.
- Create `PhoneStatsApp.kt` with manual `AppContainer` and periodic `UsageSyncWorker` scheduling stub.
- Add `.github/workflows/build-apk.yml` (runs `./gradlew testDebugUnitTest assembleDebug` and uploads APK artifact).

**Exit Criteria:** Clean build passes (`testDebugUnitTest assembleDebug`) and merged manifest contains no `INTERNET` permission.

---

### Phase 1 — Data Layer & Collection Engine
**Goal:** Rock-solid local storage, deterministic session reconstruction, low-battery periodic sync, and privacy-strict notification listener.

- Implement `TimeUtils.kt` (local `date_ymd`, `slot_15m` `0..95` bucket, DST-safe 15-minute boundary math, `time_label` formatting like `21:30`, duration formatting).
- Implement Room layer: `Entities.kt`, `Daos.kt`, `PhoneStatsDatabase.kt` (with `slot_15m` column & indexes defined in [SPEC.md](./SPEC.md)).
- Implement pure Kotlin `SessionReconstructor.kt`:
  - Handle `ACTIVITY_RESUMED`, `ACTIVITY_PAUSED`, `ACTIVITY_STOPPED`, `SCREEN_NON_INTERACTIVE`, `KEYGUARD_SHOWN`, `DEVICE_SHUTDOWN`.
  - Collapse internal activity switches within the same package.
  - Debounce `< 1 s` transient overlays.
  - Split sessions crossing **15-minute (`:00`, `:15`, `:30`, `:45`) and midnight boundaries** (`is_launch = true` only on first segment).
  - Handle unclosed trailing session safely.
- Write comprehensive **JVM unit tests** (`SessionReconstructorTest.kt`):
  - Single short session, rapid open/close, internal activity switching.
  - 15-minute boundary split (e.g., `14:10` → `14:35` produces 3 segments in slots `56`, `57`, `58` with only 1 launch) and midnight split (verifying no double-counted open).
  - Screen-off termination and device shutdown termination.
  - `< 1 s` flicker debounce and overlapping re-sync idempotency.
  - DST transition 15-minute splitting.
- Implement `UsageSyncWorker.kt` (4-hour `PeriodicWorkRequest` + `syncNow()` helper + 7-day initial backfill + 5-minute idempotent lookback window).
- Implement `NotificationTrackerService.kt`:
  - Filter `FLAG_ONGOING_EVENT`, `FLAG_FOREGROUND_SERVICE`, `FLAG_GROUP_SUMMARY`, `isOngoing`, own package.
  - Bounded deduplication cache by `(sbn.key, postTime)`.
  - Never read notification title/body extras.
- Implement `UsageRepository.kt` (app metadata resolution via `PackageManager`, default launcher exclusion, retention pruning).

**Exit Criteria:** All `SessionReconstructorTest` cases pass; Worker & Service compile cleanly with zero wake locks or polling loops.

---

### Phase 2 — Analytics Repository & CSV Export Engine
**Goal:** Fast Day/Week/Month/Custom aggregations and spreadsheet-ready CSV/ZIP exports.

- Implement `AnalyticsRepository.kt`:
  - Summary rows (full-outer merge of sessions + notifications so notification-only apps appear).
  - **96-slot (`0..95`) 15-minute distribution** series (zero-filled) for overall phone and single app.
  - Daily breakdown series per app.
  - `peak_slot_15m` computation.
- Implement pure Kotlin `CsvExporter.kt`:
  - RFC 4180 escaping, CRLF line endings, UTF-8 with BOM (`\uFEFF`).
  - Generators for `summary`, `slots_15m_long`, `slots_15m_matrix` (96 columns `t00_00`–`t23_45`), and `sessions` (with `slot_15m`).
  - Multi-file `ZipOutputStream` bundler.
- Write **JVM unit tests** (`CsvExporterTest.kt` & `AnalyticsRepositoryTest.kt`):
  - Quotes, commas, newlines, and Unicode/emoji app names.
  - BOM prefix presence (`0xEF 0xBB 0xBF`).
  - Exact **96 columns** (`t00_00`–`t23_45`) in `slots_15m_matrix` and sum consistency vs `summary`.
  - Empty date range produces valid header-only CSV.
  - 30-day synthetic dataset exports in `< 2 s`.
- Implement `ExportManager.kt` (SAF `CreateDocument` stream writer + `FileProvider` cache writer/share intent + stale cache cleanup).

**Exit Criteria:** All export & analytics unit tests pass; sample generated CSVs verified for exact schema compliance.

---

### Phase 3 — Retro-Cybernetic Telemetry Compose UI
**Goal:** Clean, stark, 100% monochrome telemetry UI across all 5 screens following `VISUAL_AESTHETICS_PROTOCOL.md`.

- Bundle `JetBrains Mono` (`Regular`, `Medium`, `Bold`) in `res/font/` and create `Typography.kt` with 3-tier hierarchy (uppercase tracked pre-headers, tabular primary values, muted metadata).
- Create locked monochrome `Theme.kt` (matte black `#000000`/`#08090B`, `#0D0F12`/`#13171F` surfaces, `#FFFFFF`/`#E4E7EC` ink, sharp `2dp–4dp` radii, no Material You dynamic colors, no gradients/neon).
- Build `TelemetryModifiers.kt`:
  - `Modifier.dotMatrixBackground()` (`24dp` orthogonal stipple grid at `8%` white opacity).
  - `Modifier.telemetryPanel()` (`1dp` border + `2dp` L-bracket corner accents `⌜ ⌝ ⌞ ⌟`).
  - Grayscale app icon `ColorFilter` (`saturation = 0f`).
- Build reusable `Timeline15mChart.kt` (Compose `Canvas` **96-slot 15-minute bar chart** with `00:00`, `06:00`, `12:00`, `18:00`, `24:00` axis ticks, peak-slot highlight, and touch-scrub hairline crosshair readout).
- Implement `PermissionUtils.kt` (status checks for Usage Access & Notification Access + settings deep-link intents).
- Build screens & lightweight `ViewModel`s:
  1. `OnboardingScreen` (2-step guided permission flow with 3-tier node cards).
  2. `DashboardScreen` (telemetry header strip, range selector, KPI row, 96-slot overall chart, sortable monochrome app list, permission warning banner, manual refresh).
  3. `AppDetailScreen` (per-app KPIs, metric toggle `TIME | OPENS | NOTIF`, 96-slot chart, daily breakdown).
  4. `ExportScreen` (preset/custom range picker, 4 CSV format checkboxes, include-excluded toggle, Save & Share actions).
  5. `SettingsScreen` (permissions, hide system apps, excluded apps picker, sync now, retention selector, delete all data, OEM battery tip, offline footer).
- Wire `NavGraph.kt` and monochrome bottom navigation bar.

**Exit Criteria:** All screens render cleanly with empty state, permission-missing state, and populated state; strictly monochrome telemetry aesthetic verified; debug APK compiles without errors.

---

### Phase 4 — Real-Device Verification & Battery Audit
**Goal:** Empirically validate tracking accuracy, export readability, and `< 1%` battery target on your actual Android phone.

- Install debug APK onto device and complete 2-step onboarding permissions.
- Check merged manifest confirms no `INTERNET` permission.
- Run for **24–48 hours** of normal phone use (plus at least 1 reboot test).
- Cross-check daily totals against **Android Digital Wellbeing** (target: within `±5%`).
- Inspect battery consumption in **Settings → Battery** and via `adb shell dumpsys batterystats --charged com.phonestats` (target: `< 1%` daily).
- Export **Day** and **Week (7d)** ZIP bundles:
  - Open all 4 CSVs in **Microsoft Excel** and **Google Sheets**.
  - Verify non-ASCII app names, timestamps, `peak_slot_15m`, and all 96 `t00_00`–`t23_45` matrix columns match dashboard chart values.
- Fix any OEM-specific quirks discovered during the trial (e.g., launcher package exclusion or notification dedup window tuning).
- Build signed release APK for long-term personal use.

**Exit Criteria:** All PRD Section 6 success criteria satisfied.

---

## 3. Risks & Mitigations

| Risk | Likelihood | Impact | Mitigation |
| --- | --- | --- | --- |
| OEM vendor battery saver kills `NotificationListenerService` | Medium | Missed notification counts | Guide user to set Battery → Unrestricted; detect unbound listener and show banner |
| Slight mismatch vs Digital Wellbeing | High | Confusing totals | Expected due to different launcher/system exclusions; document exclusion list clearly in Settings |
| High notification burst from one active group chat | Medium | Slightly inflated counts | Deduplicate identical `sbn.key` within 3 s and drop group summaries; easy to tune after Phase 4 |
| Local machine lacks JDK 17 / Android SDK | Current | Blocks local builds | Provide GitHub Actions APK build workflow or install JDK 17 + Android SDK before Phase 0 |

---

## 4. Immediate Next Step

Confirm:
1. Any changes you want in the [PRD](./PRD.md) (for example, adding phone **unlock count** or tweaking CSV columns).
2. Whether you want **Option A** (install JDK 17 + Android SDK locally), **Option B** (GitHub Actions APK builds), or both—then we can start **Phase 0**.
