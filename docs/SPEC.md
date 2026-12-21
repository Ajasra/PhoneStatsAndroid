# PhoneStats — Technical Specification

**Version:** 1.0  
**Date:** 2026-12-21  
**Companion Docs:** [PRD.md](./PRD.md) · [IMPLEMENTATION_PLAN.md](./IMPLEMENTATION_PLAN.md)

---

## 1. Architecture & Tech Stack

PhoneStats uses a clean, dependency-light native Android architecture with no heavy frameworks or network libraries.

| Layer | Choice | Rationale |
| --- | --- | --- |
| **Language** | Kotlin | Official Android language, coroutines, null safety |
| **SDK Targets** | `minSdk = 28` (Android 9), `targetSdk = 35`, `compileSdk = 35` | Covers modern Android devices and `UsageEvents` APIs cleanly |
| **UI** | Jetpack Compose + Material 3 (locked monochrome telemetry theme) | Minimal boilerplate, reactive state, strict `VISUAL_AESTHETICS_PROTOCOL.md` compliance |
| **Typography** | Bundled `JetBrains Mono` (`res/font/jetbrains_mono_*.ttf`) | Crisp uppercase monospace labels & tabular telemetry numerals |
| **Charts** | Custom Compose `Canvas` | Zero extra chart-library bloat; crisp 96-slot (15-min) bar rendering + dot-matrix grid + crosshair |
| **Database** | Room (SQLite) | Type-safe queries, indexed aggregations, small footprint |
| **Background Sync** | WorkManager (`PeriodicWorkRequest`) | Battery-friendly OS scheduling, survives reboots |
| **Async / State** | Kotlin Coroutines + `Flow` / `StateFlow` | Clean reactive pipeline from Room → ViewModel → Compose |
| **DI** | Manual `AppContainer` on `Application` | Simple and fast for a small app (no Hilt/Dagger compile overhead) |
| **Export** | Storage Access Framework (`CreateDocument`) + `FileProvider` + `ZipOutputStream` | No broad storage permissions needed (`WRITE_EXTERNAL_STORAGE` not required) |
| **Networking** | **None** | `android.permission.INTERNET` is intentionally omitted |

### Package Layout
```text
com.phonestats/
├── PhoneStatsApp.kt              # Application + manual AppContainer + WorkManager init
├── data/
│   ├── db/
│   │   ├── PhoneStatsDatabase.kt
│   │   ├── Entities.kt           # AppSession, NotificationEvent, AppMetadata, SyncState
│   │   └── Daos.kt               # SessionDao, NotificationDao, AppMetadataDao, SyncStateDao
│   ├── collector/
│   │   ├── SessionReconstructor.kt   # Pure Kotlin state machine (unit-testable, no Android deps)
│   │   ├── UsageSyncWorker.kt        # Periodic + on-demand UsageStatsManager sync
│   │   └── NotificationTrackerService.kt  # Event-driven NotificationListenerService
│   ├── repository/
│   │   ├── UsageRepository.kt    # Sync orchestration, app metadata resolution, retention
│   │   └── AnalyticsRepository.kt # Day/Week/Month/Custom & 24h queries
│   └── export/
│       ├── CsvExporter.kt        # Pure Kotlin RFC 4180 + UTF-8 BOM generator + ZIP bundler
│       └── ExportManager.kt      # SAF write & FileProvider share helpers
├── ui/
│   ├── navigation/NavGraph.kt
│   ├── components/
│   │   ├── TelemetryModifiers.kt  # Dot-matrix canvas backdrop & L-bracket corner accents
│   │   └── Timeline15mChart.kt    # Reusable 96-slot (15-min) Canvas chart w/ touch scrub
│   ├── onboarding/OnboardingScreen.kt
│   ├── dashboard/DashboardScreen.kt
│   ├── detail/AppDetailScreen.kt
│   ├── export/ExportScreen.kt
│   ├── settings/SettingsScreen.kt
│   └── theme/
│       ├── Theme.kt               # Locked matte-black monochrome telemetry palette
│       └── Typography.kt          # JetBrains Mono font family & 3-tier hierarchy
└── util/
    ├── PermissionUtils.kt        # Usage Access & Notification Access checks + intents
    └── TimeUtils.kt              # Local date_ymd, slot_15m (0..95), duration formatting
```

---

## 2. Low-Battery Data Collection Architecture

### 2.1 App Usage & Opens (No Polling Service!)
Android already records foreground/background app transitions in the system usage log (`UsageStatsManager.queryEvents(startMs, endMs)`). Running a continuous foreground polling service would waste battery unnecessarily.

Instead:
- **`UsageSyncWorker`** (via `WorkManager`) runs **every 4 hours** with default low-impact constraints, plus **on-demand** whenever the user opens PhoneStats, taps **Sync Now**, or runs a **CSV Export**.
- On first launch, the worker backfills from `now - 7 days` (or whatever the OS still retains).
- On subsequent runs, it reads `last_usage_sync_ms` from `sync_state`, queries events from `(last_usage_sync_ms - 5 min)` up to `now` (with idempotent overlap handling), runs `SessionReconstructor`, writes new segments into Room inside a single transaction, and advances `last_usage_sync_ms`.
- *Why 4 hours?* Frequent enough that `WorkManager` coalesces cleanly with normal wakeups while guaranteeing zero data loss well before OEMs purge raw `UsageEvents` (typically 7–10 days).

### 2.2 `SessionReconstructor` State Machine
Implemented as a **pure Kotlin class** taking a sorted list of lightweight `UsageEventRecord(packageName, className, eventType, timestampMs)` so it can be thoroughly unit-tested on JVM without an emulator.

#### Event Handling Rules
1. **Tracked events:**
   - `ACTIVITY_RESUMED` (fallback `MOVE_TO_FOREGROUND` on API 28): Marks `packageName` as active foreground app.
   - `ACTIVITY_PAUSED` / `ACTIVITY_STOPPED` (fallback `MOVE_TO_BACKGROUND` on API 28): Closes active session if it matches the currently active `packageName` (and class/instance matches or no newer resume superseded it).
   - `SCREEN_NON_INTERACTIVE` / `KEYGUARD_SHOWN` / `DEVICE_SHUTDOWN`: Immediately closes any currently open foreground session at that timestamp (prevents phantom overnight sessions).
2. **Open-count accuracy (avoiding double counting):**
   - Internal activity switches inside the same app (`pkgA/Act1` → `pkgA/Act2`) are collapsed into one continuous session with **1** launch (`is_launch = true` only on the first segment).
   - If the screen turns off and back on to the same app, that starts a new session and counts as a new open.
3. **Overlay / flicker debounce:**
   - Transient system/overlay switches shorter than `1000 ms` are ignored if the previous app immediately resumes (avoids inflating opens from permission dialogs, volume panels, or gesture flickers).
   - Sessions with total duration `< 1000 ms` are discarded unless explicitly meaningful (configurable constant `MIN_SESSION_MS = 1_000L`).
4. **15-minute & midnight boundary splitting:**
   - Every closed session `[startMs, endMs]` is split at local **15-minute boundaries** (`:00`, `:15`, `:30`, `:45` using the device's `ZoneId.systemDefault()`, which naturally crosses midnight `00:00` and handles DST transitions cleanly).
   - Only the **first** split segment gets `is_launch = true`; subsequent 15-minute continuation segments get `is_launch = false`.
   - `duration_ms = segmentEnd - segmentStart`, `date_ymd = YYYYMMDD`, `slot_15m = hour * 4 + (minute / 15)` (`0..95`, where `0 = 00:00–00:15` and `95 = 23:45–00:00`).
5. **Unclosed session at end of batch:**
   - If an app is still foreground when the query window ends (e.g., PhoneStats itself during an on-demand sync), do **not** permanently close it with a fake end time; leave the cursor just before the open session start (or track pending open state) so the next sync closes it accurately.
6. **Overlap / idempotency:**
   - When re-syncing with a 5-minute lookback window, replace any existing `app_sessions` rows with `start_time_ms >= windowStartMs` inside a transaction to prevent duplicate rows.

### 2.3 Notification Tracking (`NotificationTrackerService`)
Extends Android's `NotificationListenerService`—purely event-driven, woken by the OS only when a notification posts.

On `onNotificationPosted(sbn: StatusBarNotification)`:
1. **Filter noise:** Ignore if any of the following hold:
   - `sbn.notification.flags and Notification.FLAG_ONGOING_EVENT != 0`
   - `sbn.notification.flags and Notification.FLAG_FOREGROUND_SERVICE != 0`
   - `sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0`
   - `sbn.isOngoing == true`
   - `sbn.packageName == context.packageName` (ignore own notifications, if any)
2. **Deduplicate rapid updates:**
   - Maintain a small bounded in-memory `LinkedHashMap<String, Long>` (e.g., max 200 entries) mapping `sbn.key` → last counted `postTime`.
   - Ignore duplicate callbacks with the exact same `sbn.key` within `3_000 ms` (or identical `(sbn.key, sbn.postTime)`).
3. **Privacy-strict persistence:**
   - **Never** access `extras.getCharSequence(EXTRA_TITLE)` or `EXTRA_TEXT`.
   - Extract only `packageName = sbn.packageName` and `postedTimeMs = sbn.postTime`, compute `dateYmd` and `slot_15m` (`0..95`), and insert into `notification_events` on a background IO dispatcher.

### 2.4 Battery & OEM Reliability
- Do **not** hold wake locks.
- Do **not** start a persistent foreground service.
- `NotificationListenerService` is bound by the Android OS; if a vendor ROM (Xiaomi/MIUI, Samsung, Huawei, OnePlus) aggressively kills background services, show an optional tip in Settings pointing users to disable battery optimization for PhoneStats.
- Handle `BOOT_COMPLETED` indirectly via `WorkManager` persistence; `NotificationListenerService` is automatically rebound by the system after reboot.

---

## 3. Room Database Schema

Database file: `phonestats.db` (version 1).

### 3.1 `app_sessions`
Stores 15-minute-aligned foreground usage segments.

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `Long` PK auto | Row ID |
| `package_name` | `String` NOT NULL | e.g., `com.instagram.android` |
| `start_time_ms` | `Long` NOT NULL | Segment start (epoch ms) |
| `end_time_ms` | `Long` NOT NULL | Segment end (epoch ms) |
| `duration_ms` | `Long` NOT NULL | `end_time_ms - start_time_ms` |
| `date_ymd` | `Int` NOT NULL | Local calendar date, e.g., `20261221` |
| `slot_15m` | `Int` NOT NULL | Local 15-min bucket `0..95` (`hour * 4 + minute / 15`) |
| `is_launch` | `Boolean` NOT NULL | `true` only for the first segment of a launch |

**Indexes:**
- `idx_sessions_date_pkg` on `(date_ymd, package_name)`
- `idx_sessions_start` on `(start_time_ms)`

### 3.2 `notification_events`
Stores privacy-minimal notification arrival timestamps.

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `Long` PK auto | Row ID |
| `package_name` | `String` NOT NULL | Posting app package name |
| `posted_time_ms` | `Long` NOT NULL | Epoch ms from `sbn.postTime` |
| `date_ymd` | `Int` NOT NULL | Local calendar date `YYYYMMDD` |
| `slot_15m` | `Int` NOT NULL | Local 15-min bucket `0..95` |

**Indexes:**
- `idx_notif_date_pkg` on `(date_ymd, package_name)`
- `idx_notif_time` on `(posted_time_ms)`

### 3.3 `app_metadata`
Caches resolved display names and exclusion flags so queries/exports stay fast and consistent even if an app is later uninstalled.

| Column | Type | Notes |
| --- | --- | --- |
| `package_name` | `String` PK | Unique package ID |
| `app_name` | `String` NOT NULL | Human-readable label from `PackageManager` |
| `is_system_app` | `Boolean` NOT NULL | `true` for preinstalled non-launcher/system packages |
| `is_excluded` | `Boolean` NOT NULL | User-toggled exclusion (launchers default to `true`) |
| `last_updated_ms` | `Long` NOT NULL | Last metadata refresh timestamp |

### 3.4 `sync_state`
Key-value state table for cursors and lightweight settings.

| Column | Type | Notes |
| --- | --- | --- |
| `key` | `String` PK | e.g., `last_usage_sync_ms`, `retention_days`, `hide_system_apps` |
| `value_long` | `Long` NOT NULL | Integer/timestamp value |

### 3.5 Key Aggregation Queries
- **Per-app summary for range `[fromYmd, toYmd]`:**
  - `SUM(duration_ms)` and `SUM(CASE WHEN is_launch THEN 1 ELSE 0 END)` from `app_sessions` grouped by `package_name`.
  - `COUNT(*)` from `notification_events` grouped by `package_name`.
  - Combined in repository (full outer join semantics so apps with notifications but 0 opens are still included).
- **96-slot 15-minute distribution (overall or per app):**
  - Grouped by `slot_15m` (`0..95`), filled with zeros for empty slots so charts and CSV matrices always contain 96 complete buckets (`00:00` through `23:45`).
- **Retention cleanup:**
  - `DELETE FROM app_sessions WHERE date_ymd < :cutoffYmd`
  - `DELETE FROM notification_events WHERE date_ymd < :cutoffYmd`

---

## 4. CSV Export Specification

### 4.1 General Formatting Rules
- **Encoding:** UTF-8 with BOM (`\uFEFF`) so Windows Excel detects UTF-8 automatically.
- **Line endings:** CRLF (`\r\n`) per RFC 4180.
- **Quoting:** Quote any field containing `,`, `"`, `\r`, or `\n`; escape internal `"` as `""`.
- **Filenames:**
  - Single file: `phonestats_<range>_<type>.csv` (e.g., `phonestats_2026-12-15_to_2026-12-21_summary.csv`).
  - ZIP bundle: `phonestats_<range>.zip` containing all four CSVs.
- **Numbers:** Unquoted numeric values (`duration_sec` integer, `total_min` rounded to 1 decimal place, `avg_session_sec` integer).

### 4.2 Summary CSV (`summary`)
One row per app for the selected range, ordered by `total_duration_sec` descending.

```csv
app_name,package_name,total_duration_sec,total_duration_formatted,open_count,notification_count,avg_session_sec,peak_slot_15m
YouTube,com.google.android.youtube,14520,4h 02m,38,14,382,21:30
Instagram,com.instagram.android,9180,2h 33m,64,42,143,22:15
```

### 4.3 15-Minute Long CSV (`slots_15m_long`)
One row per `(date, slot_15m, app)` where at least one metric (`duration_sec`, `opens`, or `notifications`) is non-zero. Ideal for pivot tables, pandas, or Looker/Sheets charts.

```csv
date,slot_15m,time_label,app_name,package_name,duration_sec,opens,notifications
2026-12-21,33,08:15,Instagram,com.instagram.android,420,4,6
2026-12-21,86,21:30,YouTube,com.google.android.youtube,900,1,2
```

### 4.4 15-Minute Matrix CSV (`slots_15m_matrix`)
One row per app with total minutes across the selected range plus **96 fifteen-minute columns** (`t00_00`, `t00_15`, `t00_30`, `t00_45`, …, `t23_45`) showing **minutes used in each 15-minute slot of the day**. Instantly visualizes fine-grained time-of-day habits inside Excel/Google Sheets with conditional formatting.

```csv
app_name,package_name,total_min,t00_00,t00_15,t00_30,t00_45,...,t21_15,t21_30,t21_45,...,t23_45
YouTube,com.google.android.youtube,242.0,6.0,6.0,0.0,0.0,...,12.5,15.0,10.0,...,2.0
Instagram,com.instagram.android,153.0,4.0,0.0,0.0,0.0,...,3.5,8.0,5.0,...,0.5
```

### 4.5 Raw Sessions CSV (`sessions`)
Every persisted foreground segment in the selected range, ordered chronologically.

```csv
start_time,end_time,duration_sec,slot_15m,is_launch,app_name,package_name
2026-12-21T08:12:04,2026-12-21T08:15:00,176,32,1,Instagram,com.instagram.android
2026-12-21T08:15:00,2026-12-21T08:16:30,90,33,0,Instagram,com.instagram.android
2026-12-21T20:55:10,2026-12-21T21:00:00,290,83,1,YouTube,com.google.android.youtube
2026-12-21T21:00:00,2026-12-21T21:15:00,900,84,0,YouTube,com.google.android.youtube
```

---

## 5. UI Screens & Navigation

Bottom navigation bar with 3 primary tabs (`DASHBOARD`, `EXPORT`, `SETTINGS`), plus `Onboarding` (shown until skipped or granted) and `AppDetail` (pushed when tapping an app row).

1. **`OnboardingScreen`**
   - Brief offline/privacy telemetry card (`[ OFFLINE // ZERO_ADS // <1%_BATTERY ]`).
   - Step 1 3-tier node card: **Usage Access** status tag + button opening system settings.
   - Step 2 3-tier node card: **Notification Access** status tag + button opening system settings.
   - "CONTINUE" button (enabled once Usage Access is granted; Notification Access can be granted later).
2. **`DashboardScreen`**
   - Top telemetry strip (`● PHONESTATS // TELEMETRY_15M` + live sync timestamp).
   - Segmented date-range selector: `TODAY` | `7D` | `30D` | `CUSTOM`.
   - Compact permission warning banner if either access is revoked.
   - Summary KPI row (3-tier node cards): **TOTAL TIME**, **TOTAL OPENS**, **NOTIFICATIONS**.
   - **96-Slot (15-Minute) Time-of-Day Chart** (`Timeline15mChart`: overall phone usage by 15-min bucket, dot-matrix grid, L-bracket frame, interactive touch-scrub crosshair readout).
   - App usage list sorted by duration (with sort toggle: `TIME` / `OPENS` / `NOTIF`). Each 3-tier row shows **grayscale** app icon, display name, total duration, open count, notification count, and peak 15-minute slot tag (e.g., `[ 21:30 ]`).
   - Pull-to-refresh or top-bar refresh icon triggers `UsageSyncWorker` immediately.
3. **`AppDetailScreen`**
   - App header with grayscale icon, package name, total time, open count, notification count, avg session length, and `peak_slot_15m`.
   - Metric toggle (`TIME` | `OPENS` | `NOTIF`) switching the **96-Slot 15-Minute Bar Chart**.
   - Daily breakdown list showing date, duration, opens, and notifications across the selected range.
   - Quick "EXPORT APP CSV" action (optional convenience).
4. **`ExportScreen`**
   - Range picker: `DAY` | `WEEK (7D)` | `MONTH (30D)` | `CUSTOM` (with Material 3 `DatePicker` / `DateRangePicker`).
   - Checkbox options: `SUMMARY`, `SLOTS_15M_LONG`, `SLOTS_15M_MATRIX`, `RAW_SESSIONS`, plus toggle `INCLUDE EXCLUDED/SYSTEM`.
   - Preview telemetry line showing estimated row count, column count, and date span.
   - Two action buttons: **SAVE CSV / ZIP** (SAF `CreateDocument`) and **SHARE** (`FileProvider`).
5. **`SettingsScreen`**
   - Permission status rows (Usage Access, Notification Access) with quick links.
   - Toggle: **HIDE SYSTEM APPS** (default ON).
   - **Excluded Apps** manager (searchable list with checkboxes; launcher apps default excluded).
   - **SYNC NOW** + last sync timestamp display.
   - **Data Retention** selector (`FOREVER`, `90 DAYS`, `180 DAYS`, `365 DAYS`).
   - **DELETE ALL DATA** (two-step confirmation dialog).
   - **Battery Optimization Tip** card with button to open Android App Info / Battery settings.
   - Privacy footer: `OFFLINE // NO INTERNET PERMISSION // LOCAL SQLITE ONLY`.

---

## 5A. Visual Design System (`VISUAL_AESTHETICS_PROTOCOL.md`)

PhoneStats strictly adopts the **Retro-Cybernetic & Non-Euclidean Telemetry** visual language (`d:\07_RESEARCH\SCAR\.agents\protocols\VISUAL_AESTHETICS_PROTOCOL.md`). It is **100% monochrome** and locked to pure matte black—which eliminates visual clutter, avoids corporate/AI slop, and reduces AMOLED screen power consumption.

### Color Tokens (No Neon, No Pastel, No Material You Dynamic Color)

| Token | Hex / Value | Usage |
| --- | --- | --- |
| `BgVoid` | `#000000` / `#08090B` | Root screen background |
| `SurfaceNode` | `#0D0F12` | Standard telemetry node / row card |
| `SurfaceActive` | `#13171F` | Selected / active / emphasized card |
| `InkPrimary` | `#FFFFFF` / `#E4E7EC` | Primary values, active bars, active borders |
| `InkSecondary` | `#9AA2B1` | Tier 3 telemetry metadata (italic/tabular) |
| `InkMuted` | `#8A909E` | Tier 1 category pre-headers |
| `InkHairline` | `#717684` | Header tags, axis labels, subtle dividers |
| `BorderStandard` | `rgba(255,255,255,0.15)`–`0.25` | `1dp` card & panel outlines |
| `BorderBracket` | `rgba(255,255,255,0.40)` | `2dp` L-bracket corner accents (`⌜ ⌝ ⌞ ⌟`) |
| `BorderActive` | `#FFFFFF` | `1.5dp` selected toggle/node outline |
| `DotGrid` | `rgba(255,255,255,0.08)` | `24dp × 24dp` orthogonal dot-matrix field |

### Typography (`JetBrains Mono`)
- Bundle `JetBrains Mono` (`Regular`, `Medium`, `Bold`) directly in `res/font/` so rendering is identical offline.
- **Tier 1 (Pre-header / Tag):** `9–10sp`, uppercase, `letter-spacing: 1.2sp`, `#8A909E` (e.g., `TOTAL SCREEN TIME`, `[ PEAK 21:30 ]`).
- **Tier 2 (Primary Value):** `14–20sp`, `Bold`/`SemiBold`, tabular numerals, `#FFFFFF` (e.g., `4h 02m`, `YouTube`).
- **Tier 3 (Telemetry Metadata):** `10–11sp`, italic/regular, `#9AA2B1` (e.g., `38 OPENS • 14 NOTIF • AVG 6m 22s`).

### Structural Grammar & Anti-Slop Rules
- **Sharp telemetry geometry:** `2dp–4dp` corner radius (no bubbly pills or oversized rounded cards).
- **L-bracket corner accents:** Custom `Modifier.telemetryPanel()` draws subtle `10dp` L-brackets (`⌜ ⌝ ⌞ ⌟`) at corners of primary chart and KPI containers.
- **Dot-matrix backdrop:** Custom `Modifier.dotMatrixBackground()` renders a faint `24dp` stipple grid behind chart frames and onboarding/dashboard surfaces.
- **Monochrome app icons:** All launcher icons rendered grayscale via `ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })` with slight contrast boost so no rainbow icons break the monochrome aesthetic.
- **Explicit rejections:** No gradients, no neon cyan/magenta/purple glows, no corporate pastel accents, no drop-shadow bloat, no decorative fake HUD widgets or random sci-fi numbers. Every visible marker carries real data.

### `Timeline15mChart` Spec (96-Slot Canvas)
- Renders 96 vertical hairline/bar columns (`slot_15m = 0..95`) over a `24dp` dot-matrix grid with horizontal baseline and dashed `max` reference line.
- Axis ticks strictly at `00:00`, `06:00`, `12:00`, `18:00`, `24:00` (with minor quarter-hour tick marks).
- Normal non-zero bars: `#E4E7EC` (`70%` alpha); peak slot bar: solid `#FFFFFF` with top crosshair cap tick; zero slots: faint baseline pip.
- Touch/drag interaction draws a vertical `1dp` white hairline crosshair snapping to the nearest 15-minute slot and updates a crisp inline readout strip: `[ 21:30–21:45 ]  12m 40s • 2 OPENS • 1 NOTIF`.

---

## 6. Permissions & Manifest Configuration

```xml
<!-- Read OS usage event log -->
<uses-permission
    android:name="android.permission.PACKAGE_USAGE_STATS"
    tools:ignore="ProtectedPermissions" />

<!-- WorkManager reboot rescheduling -->
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />

<!-- Explicitly DO NOT declare android.permission.INTERNET -->

<!-- Resolve names & icons of installed launcher apps on Android 11+ -->
<queries>
    <intent>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent>
</queries>
```

Components declared inside `<application>`:
- `<service android:name=".data.collector.NotificationTrackerService" android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE" android:exported="true">` with intent filter `android.service.notification.NotificationListenerService`.
- `<provider android:name="androidx.core.content.FileProvider" android:authorities="${applicationId}.fileprovider" android:exported="false" android:grantUriPermissions="true">` referencing `@xml/file_paths` scoped strictly to `cache/exports/`.

---

## 7. Key Edge Cases & Mitigations

| Edge Case | Mitigation |
| --- | --- |
| Raw `UsageEvents` purged by OEM after ~7–10 days | `UsageSyncWorker` syncs every 4 hours into permanent Room DB |
| Session spans midnight (`23:50` → `00:15`) | Split at `00:00` local boundary; `is_launch = true` only on `23:50` segment |
| Screen turns off while app is open | Handle `SCREEN_NON_INTERACTIVE` / `KEYGUARD_SHOWN` as session terminator |
| Same app fires multiple internal `ACTIVITY_RESUMED` events | Collapse consecutive same-package resumes into one open |
| Uninstalled apps in historical data | Keep last resolved `app_name` in `app_metadata`; fallback to `package_name` |
| Notification listener silently unbound after OEM kill | Detect via `NotificationManagerCompat.getEnabledListenerPackages()`; surface warning & battery tip |
| DST spring-forward / fall-back | Split using `ZonedDateTime` / `ZoneId.systemDefault()` instead of fixed `3_600_000 ms` addition |
| Non-ASCII app names in Excel | UTF-8 with BOM (`\uFEFF`) + RFC 4180 quoting |
