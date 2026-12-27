# ActionPulse

Native Android app built with **Kotlin**, **Jetpack Compose**, and **Material 3** for monitoring real **GitHub Actions** CI/CD workflows, inspecting full job logs, triggering builds, and downloading/installing APK artifacts directly from GitHub.

## Features

- **Real GitHub Authentication (Zero Mock Data)**
  - **Personal Access Token (PAT):** Classic (`repo`, `workflow`, `read:user`) or Fine-grained tokens validated live against `GET /user` with scope reporting.
  - **GitHub OAuth Device Flow (RFC 8628):** Uses your own GitHub OAuth App Client ID with Device Flow enabled (`POST /login/device/code` and token polling).
  - **Android Keystore Encryption:** Tokens are encrypted using hardware-backed `AES/GCM/NoPadding` (256-bit key in `AndroidKeyStore`) and excluded from Android cloud backups.
- **Live & Recent Workflow Runs**
  - Searchable repository picker with pinning across owned, collaborator, and organization repositories.
  - Status filters (`All`, `Active`, `Failed`, `Passed`), live run metrics (active, passed, failed, average duration), and pull-to-refresh.
  - **15-second auto-polling** with live countdown whenever queued or in-progress builds exist (toggleable in Settings).
  - Room database caching for fast startup and offline viewing of synced repositories and runs.
- **Run Detail, Job Steps & Real Controls**
  - Expandable job cards showing runner name, step-by-step statuses, and live durations.
  - **Re-run failed jobs**, **Re-run all jobs**, and **Cancel active runs** with confirmation dialogs.
  - **Manual `workflow_dispatch` trigger** with branch picker and dynamic input fields parsed directly from the workflow YAML (`string`, `boolean`, `choice`).
- **Full Job Logs Viewer**
  - Downloads raw job logs via GitHub's 302 redirect without leaking `Authorization` headers to pre-signed blob hosts.
  - Strips ANSI escape sequences, highlights errors/warnings/commands/success lines, supports collapsible `##[group]` sections, optional timestamps, live search with match navigation, **Next Error** jump, clipboard copy, and `.txt` file sharing via `FileProvider`.
- **1-Tap APK Artifact & Release Download**
  - Lists GitHub Actions artifacts and GitHub Releases with sizes, branches, release notes, and expiry status.
  - Downloads Actions artifact ZIPs (automatically extracting the `.apk`) or direct Release `.apk` assets (supporting both public and private repositories).
  - Launches Android Package Installer after checking unknown-sources permission (`REQUEST_INSTALL_PACKAGES`), with Share support.
- **OLED-Black & Midnight Sapphire Design**
  - True OLED-Black (`#000000`) & Midnight Sapphire dark mode plus matched Sapphire light mode and System theme option.
  - Uses Android Vector Drawable icons (`res/drawable/ic_*.xml`) with zero Unicode emojis as UI icons.
  - Live GitHub API rate-limit readout (`X-RateLimit-Remaining`, `X-RateLimit-Limit`, reset time) in Settings.

## Tech Stack

- **Language:** Kotlin 2.0.21
- **UI:** Jetpack Compose (BOM `2024.12.01`), Material 3, Edge-to-Edge insets, Navigation Compose `2.8.5`
- **Architecture:** MVVM with manual DI (`AppContainer`) and StateFlow
- **Networking:** Retrofit `2.11.0`, OkHttp `4.12.0`, Kotlinx Serialization JSON `1.7.3`
- **Persistence:** Room `2.6.1` (KSP), DataStore Preferences `1.1.1`, `AndroidKeyStore` (`AES/GCM/NoPadding`)
- **Build & SDK:** AGP `8.7.3`, Gradle `8.11.1`, JDK 17, `minSdk 26`, `targetSdk 35`, `compileSdk 35`

## Project Structure

```text
app/src/main/java/com/actionpulse/app/
├── ActionPulseApp.kt                 # Application + AppContainer DI
├── MainActivity.kt                   # Edge-to-edge host + Navigation Compose graph
├── core/
│   ├── network/                      # OkHttp clients, safe redirect handler, rate limit tracker
│   ├── security/                     # AndroidKeyStore AES-256-GCM token storage
│   ├── storage/                      # DataStore preferences
│   └── util/                         # TimeFormatter, AnsiLogParser, WorkflowYamlParser, ZipApkExtractor, ApkDownloader
├── data/
│   ├── local/                        # Room entities, DAO, database
│   ├── model/                        # Kotlinx Serialization GitHub REST API DTOs
│   ├── remote/                       # Retrofit GitHub API & OAuth Device Flow services
│   └── repository/                   # GitHubRepository
└── ui/
    ├── AppViewModel.kt               # Session, repos, runs, 15s polling, dispatch, downloads
    ├── components/                   # Status pills, pulsing dots, banners, bottom sheets
    ├── theme/                        # OLED-Black & Midnight Sapphire dark/light themes
    └── screens/
        ├── auth/                     # PAT & OAuth Device Flow screen
        ├── runs/                     # Live & recent workflow runs dashboard
        ├── rundetail/                # Job steps, re-run/cancel controls, run artifacts
        ├── logs/                     # Full job logs viewer
        ├── downloads/                # Actions artifacts & GitHub Releases screen
        └── settings/                 # Account, theme, polling, rate limit, cache
```

## Build, Test & CI

GitHub Actions workflow `.github/workflows/build.yml` runs on pushes to `main`, pull requests, and manual `workflow_dispatch`:

```bash
gradle testDebugUnitTest assembleDebug --no-daemon --stacktrace
```

Artifacts uploaded by CI:
- `ActionPulse-debug-apk` (`app/build/outputs/apk/debug/*.apk`)
- `unit-test-results` (`app/build/reports/tests/testDebugUnitTest/`)

## Unit Tests

- `AnsiLogParserTest` — ANSI escape stripping, timestamp extraction, group folding, and error/warning classification
- `TimeFormatterTest` — durations, active/completed elapsed time, byte sizes, and relative timestamps
- `WorkflowYamlParserTest` — `workflow_dispatch` detection and typed input parsing
- `ZipApkExtractorTest` — APK extraction from Actions artifact ZIP archives

## Security Notes

- No tokens, secrets, or hardcoded OAuth client secrets are committed to this repository.
- Encrypted token SharedPreferences and DataStore files are excluded from Android cloud backup and device transfer (`backup_rules.xml`, `data_extraction_rules.xml`).
- `Authorization: Bearer` headers are stripped on cross-host HTTP redirects (e.g., GitHub Actions logs and artifact ZIP downloads hosted on pre-signed object storage).
