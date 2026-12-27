# Changelog

All notable changes. Status words are literal: **verified** = compiled and covered by tests that ran in GitHub Actions;
**unverified on device** = compiles, not yet run on a phone or emulator.

## develop (unreleased, after 1.1.0)

### Phase 1 — stabilization and security (verified in CI)
- Gradle wrapper (5.6.4) committed; CI uses it, runs unit tests, then builds the APK. CI also runs on `develop`.
- Cleartext HTTP restricted to `localhost`, `127.0.0.1`, `10.0.2.2` (network security config; Android 7.0+).
- `SecretScanner`: Cloud Build refuses to upload when source files contain tokens/keys/passwords and never uploads keystores,
  `.env`, `local.properties` and similar files.
- Redacting file logger and crash reporter, with a Diagnostics screen (Settings) to view, share or clear.
- Fixes: storage-switch revert hack replaced by a proper dialog, invisible chevron in the light theme.

### Phase 2 — task management and structure (verified in CI)
- `tasks.TaskRunner`: bounded shared executor, key de-duplication, cancellation, per-screen scope cancelled in `onDestroy`.
  Raw threads replaced; the Cloud Build *Cancel* button now cancels the task.
- Editor engine moved to the `com.androidbuilderpro.editor` package; new `security`, `logging`, `tasks` packages.
- Debug-only StrictMode logging of main-thread network access.

### Phase 3 — project import (core verified in CI; UI unverified on device)
- Detects Android Gradle, Android sources, HTML/CSS/JS, Kotlin, Java and XML-resource projects; finds the real root inside
  wrapper folders; reads package, SDK levels, Android Gradle Plugin version and dependencies.
- Validation report (errors, warnings, hints) shown before anything is imported.
- Safe ZIP staging: zip-slip and absolute-path blocking, junk (`__MACOSX`, `.DS_Store`) skipped, size/entry limits, progress,
  cancellation, staging folder cleaned on failure. Existing projects are never overwritten (`Name (2)`).
- *Fix & import*: creates a missing `settings.gradle`, top-level `build.gradle`, module `build.gradle` and `gradle.properties`
  (never overwrites existing files).
- Import individual files (multi-select) with SHA-256 duplicate detection and Keep both / Skip / Replace.
- Import a whole folder via the system folder picker (Android 5.0+).
- 45 unit tests in total.
