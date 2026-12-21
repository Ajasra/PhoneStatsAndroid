# PhoneStats

Minimal, free, ad-free, **100% offline** Android screen-time & telemetry tracker built as a lightweight replacement for YourHour.

- Tracks **foreground app duration**, **app open counts**, and **notification counts**
- **15-minute resolution** (96 daily slots, `00:00`–`23:45`) in-app and in CSV exports
- **Zero internet permission** (`android.permission.INTERNET` is absent and enforced by CI)
- **Low battery**: uses Android's existing `UsageStatsManager.queryEvents()` via periodic `WorkManager` sync instead of polling services
- **Monochrome telemetry UI** following `VISUAL_AESTHETICS_PROTOCOL.md` (matte black `#000000`/`#08090B`, crisp white `#FFFFFF`, `JetBrains Mono`, dot-matrix grids, L-bracket corner accents)

## Documentation
- [Product Requirements Document (PRD)](docs/PRD.md)
- [Technical Specification (SPEC)](docs/SPEC.md)
- [Implementation Plan](docs/IMPLEMENTATION_PLAN.md)

## Getting the APK (GitHub Actions)
No local Android Studio setup is required:
1. Push commits to `main` (or trigger manually in **Actions → Build Android APK → Run workflow**).
2. Open the completed workflow run on GitHub.
3. Download the **`phonestats-debug-apk`** artifact, unzip `app-debug.apk`, and install it on your Android phone (Android 9.0+).
