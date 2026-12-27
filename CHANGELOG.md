# Changelog

All notable changes. Status words are literal: **verified** = compiled and covered by tests that ran in GitHub Actions;
**unverified on device** = compiles, not yet run on a phone or emulator.

## Preview hub (develop)
- New **Preview hub** screen: project summary (type, files, package, SDKs, entry file) plus a device-frame preview of any layout XML or HTML page in the project.
- Device sizes (small phone, phone, large phone, tablet), portrait/landscape, light/dark screen, scrollable screen list, "Open in editor".
- Entry points: Projects > row menu > "Preview / overview"; Templates > Preview button (expands the template into the app cache, nothing is added to your projects).
- XML layouts are an approximation drawn by the built-in renderer (not the real Android engine); unsupported/custom views show as labelled placeholders (e.g. the Snake game's custom view). Java/Kotlin code is not previewed.
- HTML pages run with JavaScript OFF by default; the "Scripts" toggle turns it on. File-URL cross-access is disabled on API 16+.
- Tests: `ScreenFinderTest` (64 JUnit tests total). The activity itself is compile-checked only and has not been run on a device.

## Phase 4 - Advanced editor (develop)
- Languages: Python, C, C++ and JSON highlighting; `.h` is treated as C++. JSON now has its own grammar and a validator that reports `Line L, column C`.
- Bracket matching: the bracket at the caret and its partner are highlighted (strings and comments ignored).
- Word completion strip above the symbol bar (words from the open file plus language keywords; this is NOT a language server).
- Encoding: files are decoded with BOM/UTF-8/UTF-16/windows-1252 detection and saved back in the same encoding and line endings; the status bar shows it. Binary files are refused. If windows-1252 cannot hold the text it is saved as UTF-8 with a notice.
- Large files: above 80,000 characters only the visible window is highlighted and refreshed on scroll (a block comment starting above the window may be coloured wrongly until scrolled into view).
- Comment toggle for Python (`#`); snippets for Python, C, C++, JSON.
- Not done: code folding (not implemented; no fake button added).
- Tests: 62 JUnit tests total (17 new in `EditorToolsTest`). Not verified on a device.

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
