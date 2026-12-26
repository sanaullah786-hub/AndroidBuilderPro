# Android Builder Pro

All-in-one Android & Web IDE for your phone. Native **Java** app, plain Android framework
(**no AndroidX, no third-party libraries**), Gradle Groovy build, XML layouts.

| | |
|---|---|
| minSdkVersion | **14** (Android 4.0) |
| targetSdkVersion / compileSdkVersion | **29** (Android 10) |
| Language level | Java 7 (no lambdas — keeps AIDE happy) |
| Build plugin | Android Gradle Plugin 3.5.4 (what AIDE / Android Studio read from `build.gradle`) |

## What's new in 1.1.0 (Pro)

- **Cloud Build inside the app** (Build APK → *Cloud Build (GitHub)*): uploads the current project to a fresh branch of
  *your* GitHub repository, waits for the GitHub Actions run, downloads the real APK and offers Install / Share.
  Needs a GitHub token (classic: `repo` + `workflow`; fine-grained: Contents + Workflows write, Actions read). The token
  is stored encrypted (Android Keystore on API 23+) and only ever sent to `api.github.com`. Failed runs show the failing
  step and a link to the log. The app can also create a private repository for you.
- **Editor:** Find in project (jump to line), insert snippets (Java, Kotlin, XML, HTML, CSS, JS, Gradle), toggle
  comment, duplicate line, auto-close brackets and quotes (can be disabled in Settings).
- TLS 1.2 is enabled on Android 4.1–4.4 so HTTPS (GitHub, AI APIs) works there.

Verification status: all sources compile against the real API 29 `android.jar` with zero errors; the GitHub client was
tested end-to-end against a local mock of the GitHub API. It has **not** yet been run on a device or against the live
GitHub API, so the first real run may need small fixes.

## Get the APK from GitHub (no PC needed)
1. Create an empty repository on GitHub and push this project to it (steps below).
2. Open the repo → **Actions** tab → **Build APK** runs automatically on every push (or press *Run workflow*).
3. When it turns green, open the run → **Artifacts** → download `AndroidBuilderPro-debug-apk` → unzip → install the `.apk`.
4. To publish a downloadable release: `git tag v1.1.0 && git push origin v1.1.0` — the APK is attached to a GitHub Release.

If the run is red, open the failed step; the first compiler error line is what needs fixing.

```bash
git remote add origin https://github.com/<your-user>/AndroidBuilderPro.git
git push -u origin main
```

## Open and run it

**In AIDE**
1. Copy the whole `AndroidBuilderPro` folder to `/sdcard/AppProjects/`.
2. AIDE → *Open Project* → choose the folder → press **Run**.
3. If AIDE says `requestLegacyExternalStorage` is unknown, delete that single attribute in
   `app/src/main/AndroidManifest.xml` (see the comment there).

**In Android Studio:** open the folder, let Gradle sync (needs API 29 platform), Run.
Command line: `gradle assembleDebug` → `app/build/outputs/apk/debug/`.

## What is real (and what is not)

| Area | Status |
|---|---|
| Editors: Java, Kotlin, XML, HTML, CSS, JS | Syntax highlighting, line numbers, auto-indent, undo/redo, find & replace, multiple tabs, format, bracket/XML check, save/open |
| HTML preview | Live split preview while typing + full-screen preview (refresh, desktop mode, share) |
| XML Designer | Live rendering of layout XML into real Android views (common widgets/attributes; unknown views shown as boxes) |
| Projects | Create / open / rename / duplicate / delete, folders, files, ZIP import & export (zip-slip protected), search |
| Templates | 11 templates that generate real, editable projects: Calculator, Login, YouTube-style UI demo, Notes, To-Do, Weather, WebView, Custom Android App, HTML Starter, Landing Page, Snake game |
| AI assistant | OpenAI-compatible and Anthropic endpoints, your URL / key / model; Generate, Explain, Fix, Improve, HTML-site modes; copy, save-to-project, HTML preview; attach project files |
| API key | AES-256-GCM in the Android Keystore (Android 6+); software AES key on Android 4–5; never logged; `http://` blocked except local servers |
| Settings | Dark / light theme, language (English, Español, اردو — main screens), editor options, AI, storage location, privacy |
| Install / share APK | Real: system installer through a built-in `ShareProvider` (no AndroidX) |

### Honest limitation: no on-device APK compiler
Android phones have no `javac`, `aapt2`, `d8` or Gradle, so **this app cannot compile an APK by itself**,
and it never shows a fake "build successful" message. The **Build APK** screen does what is possible:

* **Validate Project** – real checks: manifest (package, launcher activity, activity classes exist),
  Gradle SDK settings, every XML file, bracket balance in every Java/Kotlin file, toolchain detection.
* **Package Project (ZIP)** – export to open in AIDE or Android Studio.
* **Add Cloud Build** – writes `.github/workflows/build.yml` so GitHub Actions compiles a real APK
  (generated template, not tested against your repo).
* **Find / Open APK → Install / Share** – for any APK you already have.

## Testing status of this delivery
Checked here: all XML (layouts, drawables, strings, manifest, template XML) is well-formed; template
JavaScript parses; syntax highlighter, formatter, ZIP import (incl. path-traversal attack) and name validation
were run with test inputs.
**Not checked here:** compiling against the Android SDK (no `android.jar` was reachable from the build
sandbox), running on a device/emulator, AIDE's own build, live AI endpoints, the Weather template's network
calls, and the GitHub workflow. Expect to fix a few small compile errors on first build and tell me what the
compiler says.

## Project layout
```
app/src/main/java/com/androidbuilderpro/   all Java sources
  BaseActivity, MainActivity, SplashActivity, ProjectsActivity, TemplatesActivity,
  EditorActivity (+ CodeEditText, Highlighter, CodeFormatter, Lint, XmlPreview),
  HtmlPreviewActivity, AiActivity (+ AiClient, AiSettings), BuildActivity (+ BuildEnv),
  SettingsActivity, Storage, TemplateFactory, SecureStore, ShareProvider, Share, Prefs, FileUtil, Net ...
app/src/main/assets/templates/             project templates (copied into new projects)
app/src/main/res/                          layouts, drawables, icons, strings (en / es / ur)
tools/gen_icons.py                         regenerates the launcher icon and UI glyph PNGs (needs Pillow)
docs/ic_launcher_512.png                   512 px app icon
```
Workspace folder on the phone: app storage by default; optional `/sdcard/AndroidBuilder` (Settings → Storage).
