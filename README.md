# Fieldnote

[![CI](https://github.com/OWNER/fieldnote/actions/workflows/ci.yml/badge.svg)](https://github.com/OWNER/fieldnote/actions/workflows/ci.yml)

**Offline survey data collection that catches data mistakes while the enumerator is still with the
respondent, not weeks later during analysis.**

Fieldnote is for student researchers and small research teams collecting data where there is often
no internet: theses, final-year projects, public-health surveys and NGO fieldwork. The lead
researcher designs a survey on a laptop, enumerators collect it offline on Android phones for days,
respondents with smartphones can fill it in themselves in a browser, and everything syncs back to
the laptop over its Wi-Fi or hotspot. No server, no cloud account, no internet.

Built with Kotlin Multiplatform and Compose Multiplatform for the
Kotlin Multiplatform Contest. About **91 % of the production
code is shared** across desktop, Android, web and iOS (see [Code sharing](#code-sharing)).

<p align="center">
  <img src="docs/screenshots/android-flag.png" width="260" alt="A contradiction flag during an interview">
  <img src="docs/screenshots/desktop-dashboard.png" width="560" alt="The researcher's dashboard">
</p>

## The problem

Survey data is usually checked after collection. By then the enumerator has moved on and the
respondent cannot be found, so a 15-year-old "married for 20 years", a household of 9 living on
almost nothing, or an interview finished in 70 seconds becomes a guess during analysis or a
deleted row. Students lose weeks cleaning data they cannot fix.

## What Fieldnote does differently

[ODK](https://getodk.org) and [KoboToolbox](https://www.kobotoolbox.org) already do offline
collection very well. Fieldnote takes a different angle on four points:

1. **No server.** Phones sync directly with the researcher's laptop over local Wi-Fi or the laptop's
   hotspot. Nothing to host, no accounts, no internet, no data leaving the team.
2. **Quality checks during the interview.** Contradictions, impossible values, rushed interviews,
   duplicate respondent IDs and straight-lining are flagged on the spot. The enumerator corrects
   the answer or confirms it with a note, which travels with the data.
3. **AI-drafted surveys.** Describe the study in plain language and get a validated draft survey,
   with every AI item labelled until the researcher accepts it. A local model (Ollama) keeps
   everything on the laptop; a cloud key is optional; templates work with no AI at all.
4. **Browser self-fill served from the laptop.** Respondents scan a QR code and answer in their
   own phone's browser, still without internet.

## Screenshots

Captured on an Android emulator during an end-to-end run (offline interview, confirmed flag, sync):

| Android: contradiction flag | Android: offline, waiting to sync | Android: laptop unreachable | Android: synced |
|---|---|---|---|
| ![](docs/screenshots/android-flag.png) | ![](docs/screenshots/android-home.png) | ![](docs/screenshots/android-offline.png) | ![](docs/screenshots/android-sync.png) |

Rendered from the shared composables:

| Consent | Question | Validation | Pairing |
|---|---|---|---|
| ![](docs/screenshots/phone-consent.png) | ![](docs/screenshots/phone-choice.png) | ![](docs/screenshots/phone-validation.png) | ![](docs/screenshots/phone-pair.png) |

| Laptop: survey builder with live preview |
|---|
| ![](docs/screenshots/desktop-builder.png) |

| Laptop: dashboard | Laptop: team and self-fill |
|---|---|
| ![](docs/screenshots/desktop-dashboard.png) | ![](docs/screenshots/desktop-team.png) |

The rendered screenshots are produced by the test suite from the real composables
(`./gradlew :desktopApp:test -Pscreenshots=docs/screenshots`), so they always match the code.

## Architecture

```mermaid
flowchart LR
    subgraph shared["Shared Kotlin (commonMain)"]
        engine[":engine<br/>survey model · expression language<br/>SurveySession · quality checks<br/>CSV export · sync protocol · AI drafting"]
        data[":data<br/>SQLDelight stores · Ktor sync client<br/>hub service · dashboard statistics"]
        ui[":ui<br/>FieldnoteTheme · interview screens<br/>enumerator, researcher and self-fill<br/>screens and ViewModels"]
        engine --> data --> ui
    end

    subgraph laptop["Researcher's laptop (desktop JVM)"]
        desktop[":desktopApp<br/>Compose window · Koog AI"]
        server[":server<br/>embedded Ktor · SQLite"]
        webbundle["web app bundle<br/>(served offline)"]
        desktop --> server
        server --- webbundle
    end

    phone[":androidApp<br/>enumerator phones<br/>SQLite · camera QR"]
    browser[":webApp (Kotlin/Wasm)<br/>respondents' browsers"]

    ui --> desktop
    ui --> phone
    ui --> browser
    phone <-- "pair · download surveys · upload batches<br/>(local Wi-Fi / hotspot, HTTP)" --> server
    browser <-- "load page · submit answers" --> server
```

The laptop is the hub: it designs and publishes surveys, accepts uploads from paired phones, serves
the web self-fill page, and keeps every response version in a local SQLite file. See
[docs/decisions.md](docs/decisions.md) for why each piece is the way it is.

## Code sharing

Generated by [`scripts/shared-code-stats.main.kts`](scripts/shared-code-stats.main.kts)
(`kotlin scripts/shared-code-stats.main.kts`). Non-blank, non-comment Kotlin lines; tests excluded.

<!-- stats:start -->
| Module | Source set | Kotlin lines | Shared |
|---|---|---:|:---:|
| `:androidApp` | `main` | 179 | no |
| `:data` | `iosMain` | 7 | no |
| `:data` | `commonMain` | 877 | yes |
| `:data` | `jvmMain` | 16 | no |
| `:data` | `androidMain` | 8 | no |
| `:desktopApp` | `main` | 376 | no |
| `:engine` | `commonMain` | 2677 | yes |
| `:server` | `main` | 221 | no |
| `:ui` | `commonMain` | 5063 | yes |
| `:webApp` | `wasmJsMain` | 33 | no |
| **Total production code** | | **9457** | |

**Shared across all platforms: 91.1 %** (8617 of 9457 lines in `commonMain`).
Tests: 2661 more lines, most of them in `commonTest`.
<!-- stats:end -->

Everything with behaviour is shared: the engine, persistence, sync, the hub's API logic, dashboard
statistics, every screen and every ViewModel. Platform code is limited to entry points and what
truly needs the platform: the camera on Android; the HTTP server, files and the keychain on the
desktop; `localStorage` in the browser.

## Try it in 5 minutes

You need the desktop app running (see below). An Android phone is optional for the first steps.

1. **Start the desktop app**: `./gradlew :desktopApp:run`. If your system asks whether Fieldnote may
   accept incoming network connections, choose **Allow** (phones and browsers connect to it).
2. **Create the sample survey**: on *Surveys*, click **Use** next to *Household survey*. The builder
   opens. Its quality rule `age_vs_marriage` flags `age < 30 && marital_status == "married_20y"`.
3. **See a flag in action without a phone**: in the builder's *Live preview*, tap **Agree and
   start**, enter any respondent ID, age **15**, any gender, then choose **Married, 20 years or
   more**. The contradiction card appears and **Next** stays blocked until you choose
   **Correct answer** or **Confirm as correct** with a note.
4. **Publish**: click **Publish** in the builder.
5. **Pair a phone** (optional): connect the phone to the laptop's Wi-Fi or hotspot, open the
   Fieldnote app, enter your name and scan the QR code on *Team*. The survey downloads.
6. **Interview offline**: put the phone in airplane mode and complete two interviews; in one, enter
   age 15 and "married 20 years or more", then confirm the flag with a note.
7. **Sync**: turn airplane mode off, rejoin the laptop's Wi-Fi, open *Sync* and tap **Sync now**.
8. **Self-fill**: on *Team*, switch on **Open to respondents** and scan the second QR code with any
   phone on the same Wi-Fi. Fill in the form in the browser.
9. **Review and export**: on *Dashboard*, see all responses, the flag with the enumerator's note,
   accept it or mark it for follow-up, then **Export CSV**. Open `data.csv` in a spreadsheet:
   one row per interview, one column per variable, multiple choice as 0/1 columns, plus
   `codebook.csv` and `flags.csv`.

## Running each target

Requirements: JDK 17 or newer, and for Android the Android SDK with the API 37 platform
(`local.properties` with `sdk.dir`, or `ANDROID_HOME`). Gradle downloads everything else.

| Target | Command | Notes |
|---|---|---|
| Desktop (researcher, hosts sync) | `./gradlew :desktopApp:run` | Allow incoming connections when the firewall asks (macOS: *Allow*; Windows: tick *Private networks*). Data lives in `~/Library/Application Support/Fieldnote`, `%APPDATA%\Fieldnote` or `~/.local/share/fieldnote`. |
| Desktop installer | `./gradlew :desktopApp:packageDistributionForCurrentOS` | DMG, MSI or DEB in `desktopApp/build/compose/binaries`. |
| Android (enumerators) | `./gradlew :androidApp:installDebug` | Android 8.0 (API 26) or newer. The phone must be on the laptop's Wi-Fi or hotspot to pair and sync. |
| Web self-fill | Served by the desktop app at `http://<laptop-ip>:8080/` | Built automatically into the desktop app. To build alone: `./gradlew :webApp:wasmJsBrowserDistribution`. Needs a browser with WebAssembly GC (Chrome 119+, Firefox 120+, Safari 18.2+). |
| iOS | Not built (see *Future work*) | The shared modules compile for iOS in CI: `./gradlew :ui:compileKotlinIosSimulatorArm64` on an Apple-silicon Mac. |

The server uses port 8080, or the next free port. If the laptop has several network addresses
(Wi-Fi plus Ethernet, or a VPN), pick the one phones can reach in *Settings*.

### Tests and lint

```bash
./gradlew detekt
```

```bash
./gradlew :engine:jvmTest :engine:testAndroidHostTest :engine:wasmJsNodeTest :data:jvmTest :server:test :desktopApp:test
```

<!-- tests:start -->
| Suite | Where it runs | Tests |
|---|---|---:|
| `:engine` (`commonTest`): expression language, `SurveySession`, quality checks, CSV, JSON, validator, AI drafting | JVM, Android host and Wasm (Node), plus the iOS simulator in CI | 147 on each target |
| `:data`: phone and hub stores, hub service, sync with batching and resume, dashboard statistics | JVM | 27 |
| `:server`: pairing, token rejection, download, idempotent upload, self-fill, `application/wasm` | Ktor `testApplication` | 11 |
| `:desktopApp`: real-network end-to-end round trip, AI fallback with the Koog clients, and headless rendering of every main screen | JVM | 10 |
<!-- tests:end -->

## AI setup

AI is optional. In *Settings → AI survey drafting*:

- **Local (recommended, private)**: install [Ollama](https://ollama.com), then `ollama pull llama3.2`.
  Fieldnote detects it at `localhost:11434`. Nothing leaves the laptop.
- **Cloud**: choose Anthropic (Claude Sonnet 5.5) or OpenAI (GPT-5 mini) and paste your API key, or
  set `ANTHROPIC_API_KEY` / `OPENAI_API_KEY`. The key is stored in the macOS Keychain, the Linux
  Secret Service, or an owner-only file on Windows; never in the project, the database or logs.
  The study description and the survey are sent to the provider.
- **None**: start from the household, customer or health-screening template, or a blank survey.

Every AI draft is parsed, repaired where safe (ids, duplicate choices, unknown types, missing
consent, invalid expressions) and validated with the same engine the phones use; if it is still
invalid, Fieldnote asks the model again with the list of problems. Each request has a time limit
(20 s by default) and can be cancelled. AI items carry an *AI draft* label until edited or accepted.

## Tech stack

Kotlin 2.5.0 · Compose Multiplatform 1.12.2 (Material 3) · Ktor 3.6.2 (client on every platform,
server on the JVM) · kotlinx.serialization 1.13.0 · kotlinx.coroutines 1.11.0 · kotlinx-datetime
0.8.0 · SQLDelight 2.4.1 · Koog 1.4.0 · AndroidX Lifecycle ViewModel 2.11.0 · CameraX 1.7.0 and
ZXing 3.5.4 · qrose 1.3.1 · Inter font · detekt 1.23.8 with ktlint formatting rules · Gradle 9.9.3 ·
AGP 9.5.3.

## Privacy and ethics

- **Consent first.** Templates and AI drafts start with a consent question. Declining ends the
  interview and stores only the refusal.
- **Minimal personal data.** Respondent IDs are codes from the researcher's list, not names. The
  dashboard and exports show codes only.
- **Data stays with the team.** Responses live on the phones and the researcher's laptop. Nothing is
  sent to any server unless the researcher chooses cloud AI, which receives only the study
  description and the survey design, never responses.
- **Local traffic is unencrypted HTTP.** Sync and self-fill use plain HTTP on the local network.
  Use a network you control, ideally the laptop's own hotspot with a password. Paired phones
  authenticate with a per-device token that the researcher can revoke.
- **Quality flags are not accusations.** Enumerators confirm unusual but true answers with a note,
  and the researcher reviews each flag before deciding.

## Future work

- An iOS app (`:iosApp`). The shared code already compiles for iOS; it needs a SwiftUI host and a
  camera scanner.
- GPS and photo questions.
- AI theme analysis of open-text answers.
- Encrypted transport on the LAN (self-signed certificate with pinning).
- Translations of the app and of surveys.
- Import of XLSForm surveys from ODK and KoboToolbox.

## License

Fieldnote is released under the [MIT License](LICENSE). The bundled Inter font is licensed under the
[SIL Open Font License 1.1](licenses/Inter-OFL.txt).
