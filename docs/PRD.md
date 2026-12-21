# PhoneStats — Product Requirements Document (PRD)

**Version:** 1.0  
**Date:** 2026-12-21  
**Platform:** Android 9.0+ (`minSdk = 28`, `targetSdk = 35`, `compileSdk = 35`)  
**Status:** Draft for Review

---

## 1. Vision & Problem Statement

Commercial screen-time trackers like **YourHour** solve a simple problem—understanding how you spend time on your phone—but come with paid tiers, heavy advertising, cloud bloat, and limited or locked data export.

**PhoneStats** is a minimal, free, ad-free, 100% offline Android app built for personal data ownership. It runs quietly in the background with negligible battery impact, tracks three core signals (**app foreground time**, **app open counts**, and **notification counts**), visualizes **15-minute time-of-day usage patterns** in a stark monochrome telemetry UI, and exports clean **CSV** files for any day, week, month, or custom date range.

### Product Principles
- **Zero ads, zero paywalls, zero accounts.**
- **100% offline by design.** No `INTERNET` permission—your usage data never leaves your phone unless you explicitly export or share it.
- **Battery-first architecture.** Leverage Android's existing usage event log and event-driven notification callbacks instead of polling services.
- **Spreadsheet-ready data.** Every export opens cleanly in Excel, Google Sheets, pandas, or R.

---

## 2. Target User & Primary Use Cases

**Primary User:** Individual Android user moving off YourHour who wants raw, honest usage metrics and full export control without battery drain.

### Core Use Cases
1. **Daily check-in:** Open PhoneStats to see today's total screen time, open count, notification count, and top apps at a glance.
2. **Time-of-day diagnosis:** Inspect a 96-slot **15-minute resolution chart** (`00:00`–`23:45`, both overall and per app) over a day, week, or month to answer questions like *"Which exact 15-minute windows of the day do I actually open Instagram or YouTube most?"*
3. **Periodic CSV export:** Export a Day, Week (7 days), Month (30 days), or Custom Range as CSV—either a concise per-app summary, a detailed 15-minute time-of-day breakdown, raw session timestamps, or all of them bundled as a ZIP.

---

## 3. Functional Requirements

### FR-1: App Usage Duration Tracking
- Record foreground usage sessions per app using Android's `UsageStatsManager` event stream.
- Split sessions that cross **15-minute boundaries** (`:00`, `:15`, `:30`, `:45` — e.g., `14:50` → `15:10` becomes `14:50–15:00` and `15:00–15:10`) and **midnight boundaries** (e.g., `23:55` → `00:12`) into clean segments so 15-minute slot totals and daily totals are exact.
- Persist reconstructed sessions permanently in a local SQLite database so history survives Android's rolling purge of raw system usage events (~7–10 days on many OEMs).

### FR-2: App Open Counts
- Count how many times each app is opened (distinct foreground launches).
- Do **not** inflate open counts when navigating between internal screens/activities of the same app.
- Do **not** double-count an open when a single continuous session is split across a 15-minute or midnight boundary.
- Ignore brief transient overlays (`< 1 s`) where the user did not intentionally switch apps.

### FR-3: Notification Counts
- Count incoming notifications per app using Android's `NotificationListenerService`.
- Filter out noisy non-alert notifications: ongoing notifications (`FLAG_ONGOING_EVENT`), foreground-service notifications (`FLAG_FOREGROUND_SERVICE`), and Android group summaries (`FLAG_GROUP_SUMMARY`).
- Deduplicate rapid updates to the same notification key within a short window so updating a progress bar or active chat banner does not falsely spike counts.
- **Privacy rule:** Store only package name and timestamp. Never read or store notification titles, message bodies, icons, or actions.

### FR-4: Time-of-Day Analytics (15-Minute Precision)
- Provide a **96-slot 15-minute distribution** (`00:00`–`23:45`, slots `0..95`) for both **overall phone usage** and **each individual app**.
- Support date-range selectors: **Today**, **Last 7 Days**, **Last 30 Days**, and **Custom Range**.
- For each 15-minute bucket, track usage duration, open count, and notification count.
- Support interactive **touch-scrub crosshair** on the 96-slot telemetry chart to inspect the exact `[ HH:MM–HH:MM ]` slot values.
- Highlight each app's **peak 15-minute slot** (slot with the highest foreground duration in the selected range, e.g., `21:30–21:45`).

### FR-5: CSV Export
- Support exporting data for **Day**, **Week (7d)**, **Month (30d)**, or **Custom Range**.
- Offer four export views (individually or bundled into a single `.zip`):
  1. **Summary CSV (`summary`)**: One row per app with total duration, open count, notification count, average session length, and `peak_slot_15m` (e.g., `21:30`).
  2. **15-Minute Long CSV (`slots_15m_long`)**: Normalized rows (`date, slot_15m, time_label, app_name, package_name, duration_sec, opens, notifications`) ideal for pivot tables, pandas, or BI tools.
  3. **15-Minute Matrix CSV (`slots_15m_matrix`)**: 96-column time-of-day matrix (`app_name, package_name, total_min, t00_00..t23_45`) so opening a Day, Week, or Month export in Excel/Sheets immediately reveals exact 15-minute usage windows per app.
  4. **Raw Sessions CSV (`sessions`)**: Every reconstructed foreground segment with `start_time`, `end_time`, `duration_sec`, `slot_15m`, `is_launch`, and app identifier.
- Encode CSVs as **UTF-8 with BOM** (`\uFEFF`) and follow **RFC 4180** quoting so Microsoft Excel displays non-ASCII app names properly.
- Export via Android's **Storage Access Framework** (`CreateDocument` — save directly to Downloads/Drive/etc.) and **Share Sheet** (`FileProvider`).

### FR-6: Onboarding & Settings
- **Guided 2-step permission setup** with clear explanations and direct deep links:
  1. Usage Access (`Settings.ACTION_USAGE_ACCESS_SETTINGS`)
  2. Notification Access (`Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`)
- Live permission status indicators (missing permission shows a gentle banner on Dashboard instead of crashing).
- Ability to **hide/exclude** system apps, launchers, and specific packages from charts and exports (with an option to include excluded apps in exports if desired).
- **Manual "Sync Now"** button to pull the latest OS usage events immediately.
- **Data retention & reset** controls (e.g., Keep Forever / 90 days / 180 days / 365 days, plus "Delete All Data" with confirmation).
- Optional OEM battery-optimization tip card linking to app battery settings so aggressive vendor killers do not disconnect `NotificationListenerService`.

---

## 4. Non-Functional Requirements

| ID | Category | Target | Verification Method |
| --- | --- | --- | --- |
| NFR-1 | **Battery Usage** | `< 1%` of total daily battery drain | `adb shell dumpsys batterystats` after 24–48 h normal use |
| NFR-2 | **Privacy & Security** | 100% offline; `android.permission.INTERNET` absent | Inspect merged `AndroidManifest.xml` |
| NFR-3 | **Storage Footprint** | `< 20 MB/year` for typical usage | Check app DB size on device after seeding 1 year of synthetic rows |
| NFR-4 | **UI Responsiveness** | Dashboard loads in `< 300 ms` on mid-range Android | Manual profiling / Jetpack Compose frame checks |
| NFR-5 | **Export Speed** | 30-day multi-file CSV/ZIP export completes in `< 2 s` | Unit/instrumented timing test with 30 days of data |
| NFR-6 | **Reliability** | Zero lost usage history between syncs; handles reboots & timezone/DST shifts | Unit tests on `SessionReconstructor` + reboot test on device |
| NFR-7 | **Visual Aesthetic Identity** | Strict compliance with `VISUAL_AESTHETICS_PROTOCOL.md` (*Retro-Cybernetic & Non-Euclidean Telemetry*): 100% monochrome, matte black `#000000`/`#08090B` (saves AMOLED power), crisp `#FFFFFF`/`#E4E7EC` foreground, `JetBrains Mono` monospace, `24dp` dot-matrix grids, L-bracket corner accents, grayscale app icons, zero neon/pastel/corporate slop | Visual inspection across all 5 screens |

---

## 5. Non-Goals (Out of Scope for v1)

To keep the app fast, minimal, and rock-solid, v1 explicitly excludes:
- Cloud sync, accounts, login, or remote backups.
- Ads, analytics SDKs, or telemetry.
- App blocking, daily timers, focus modes, or gamification/streaks.
- Reading, archiving, or searching notification text/content.
- Home-screen widgets (candidate for v1.1).
- Automated scheduled export to cloud folders (candidate for v1.1).

---

## 6. Success Criteria (v1 Release)

1. App runs continuously for 7 days on a real Android phone with `< 1%` daily battery share.
2. Daily foreground duration totals match Android Digital Wellbeing within `±5%` (accounting for Digital Wellbeing's minor OEM exclusions).
3. Exporting a **Week (7d)** or **Month (30d)** range produces clean UTF-8 BOM CSV files that open directly in Excel and Google Sheets with accurate per-app totals and 96-slot 15-minute time-of-day breakdowns (`t00_00`–`t23_45`).
4. No `INTERNET` permission exists in the built APK.
5. UI strictly adheres to `VISUAL_AESTHETICS_PROTOCOL.md` (100% monochrome matte-black telemetry aesthetic).

---

## 7. Open Questions & Future Ideas (v1.1+)

- **Automatic weekly reminder** (local notification only) nudging you to export.
- **Home-screen widget** showing today's total screen time and unlocks/opens.
- **Unlock count tracking** (if desired alongside per-app opens).
- **App category grouping** (local user-defined tags like Social, Work, Video).
