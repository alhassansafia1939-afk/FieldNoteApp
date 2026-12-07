# Decision log

Short records of the choices behind Fieldnote: what was decided, why, and what else was considered.
Each entry is written so that it can be explained to a judge in a minute.

## 1. One shared survey engine, written in plain Kotlin

**Decision.** The survey model, the expression language, the interview state machine
(`SurveySession`), the quality checks, CSV export, the sync protocol and the AI drafting logic all
live in `:engine`, a Kotlin Multiplatform module with no UI and no platform code. It compiles for
JVM, Android, iOS and Wasm.

**Why.** The central promise (catching mistakes during the interview) only works if the phone, the
laptop preview, the browser and the laptop's own re-check all apply exactly the same rules. One
implementation guarantees that; it also makes the most important code the easiest to test.

**Alternatives.** Re-implementing validation per platform (drift and bugs), or validating only on
the laptop after sync (too late: the respondent is gone).

## 2. A small, safe expression language instead of `eval` or a scripting engine

**Decision.** A hand-written tokenizer, a recursive-descent parser producing an AST, an evaluator,
and a design-time checker. It supports numbers, text, booleans, comparisons, `&& || !`,
arithmetic, `in [...]`, `count_selected(q)`, `is_answered(q)`, `selected(q, "code")` and `.` for
"this answer" in constraints.

**Why.** Expressions come from researchers and from an AI. A tiny language cannot do anything
harmful, behaves identically on every platform, and gives precise error positions for live feedback
in the builder. Evaluation never throws: a missing answer makes a comparison false, so a rule does
not fire on incomplete data.

**Alternatives.** JavaScript or Kotlin scripting (not available on every target, unsafe, slow to
start); ODK's XPath (large, unfamiliar to students).

## 3. `SurveySession` is immutable

**Decision.** Every action (`answer`, `next`, `back`, `goTo`, `confirm`, `complete`) returns a new
session. Time is passed in; the engine never reads a clock.

**Why.** Unidirectional data flow for free (`StateFlow<SurveySession>` in a ViewModel), trivial
draft saving (`snapshot()`), and deterministic tests that simulate a whole interview in
milliseconds, including timing checks.

## 4. Flags are attached to the question that triggers them

**Decision.** A rule's flag appears on the screen of the last answered question it involves, and
blocks "Next" until the enumerator corrects an answer or confirms the answers with a note. Changing
an involved answer withdraws the confirmation. Self-fill respondents never see flags; the laptop
recomputes them on submission.

**Why.** This is when the respondent is still there to clarify. Requiring a note makes confirmed
contradictions explainable during analysis instead of silently accepted.

## 5. Module layout

`:engine` (pure Kotlin) → `:data` (SQLDelight, Ktor client, hub logic) → `:ui` (Compose
Multiplatform: theme, every screen, every ViewModel) → thin app shells: `:androidApp`,
`:desktopApp`, `:webApp`, plus `:server` (JVM Ktor).

**Why.** Researcher screens, the dashboard statistics, the hub's API logic (`HubService`) and the
self-fill page live in common code, so they count as shared and are unit-testable. Platform modules
only create dependencies and supply what truly needs the platform: the camera (Android), the HTTP
server, files and the keychain (desktop), `localStorage` (web). Measured share of shared code: see
the README.

The Android app is a separate module because Android Gradle Plugin 9 requires the
`com.android.kotlin.multiplatform.library` plugin for shared libraries and a separate
`com.android.application` module for the app.

## 6. SQLDelight rather than Room

**Decision.** SQLDelight 2.4 for both the phone database and the laptop database, defined in
`:data/commonMain`.

**Why.** SQLDelight supports Android, iOS and JVM with plain SQL and no annotation processor (no
KSP step, which must match the Kotlin version exactly). Writing SQL by hand also makes the
append-only rules visible: responses are only ever `INSERT`ed (`INSERT OR IGNORE` on the laptop,
which is what makes uploads idempotent).

**Alternatives.** Room KMP (needs KSP; less direct control over SQL), a JSON file store (no
transactions).

## 7. Sync protocol: idempotent batches over plain HTTP on the LAN

**Decision.** The laptop runs an embedded Ktor server. Phones pair once with a one-time token from a
QR code (`http://<lan-ip>:<port>/pair?token=…`), receive a device token, and send it as
`Authorization: Bearer …` on every request. Uploads go in batches of at most 50; the laptop replies
with the ids it accepted (including ones it already had), and the phone marks exactly those as
synced. Records are immutable and edits create a new revision, so there are no conflicts to
resolve: all versions are kept and the latest is shown.

**Why.** No server, no internet, no accounts: a laptop's Wi-Fi or hotspot is enough. Re-sending is
always safe, so an interrupted sync simply resumes.

**Trade-off.** LAN traffic is unencrypted HTTP. A self-signed certificate would make every phone and
browser show security warnings and would need certificate pinning. The README tells researchers to
use a network they control, such as the laptop's own hotspot. Android needs
`cleartextTrafficPermitted` for this; its network security config cannot restrict cleartext to
private IP ranges, and the app only ever connects to the address it paired with.

## 8. The web app is served by the laptop

**Decision.** `:webApp` (Kotlin/Wasm) is built with `wasmJsBrowserDistribution` and bundled into
the server's resources through a Gradle configuration (`webDistribution`), so building the desktop
app always includes the current web app. The server serves `.wasm` as `application/wasm` (tested).

**Why.** Respondents with smartphones can self-fill without installing anything and without
internet. The page keeps its draft in `localStorage`, and a finished response stays there until
the laptop accepts it.

## 9. Constructor injection, no DI framework

**Decision.** Each platform's entry point (`FieldnoteApplication`, desktop `main`, web `main`)
creates its dependencies once and passes them down as plain classes (`EnumeratorDependencies`,
`ResearcherDependencies`, `SelfFillDependencies`). ViewModels receive what they need in their
constructors.

**Why.** Three small composition roots are easy to read and impossible to misconfigure at runtime.
There are no global mutable singletons. Koin would add a dependency and a service locator for very
little gain at this size.

## 10. Navigation without a navigation library

**Decision.** A small back stack of sealed routes in each app, with `BackHandler` on Android.

**Why.** The enumerator app has four screens and the researcher app uses a navigation rail; a
library would add more concepts than it removes.

## 11. AI with Koog, behind shared interfaces

**Decision.** `:engine` defines `LanguageModel`, `SurveyDrafter` and `RuleSuggester`, and implements
drafting entirely in common code: prompt, JSON extraction, tolerant decoding, automatic repairs
(ids, duplicate choices, unknown types, missing consent, invalid expressions), validation with the
engine, and regeneration with the list of problems. The desktop adapts Koog's Ollama, Anthropic and
OpenAI clients to `LanguageModel`. The order is local Ollama, then the researcher's cloud key, then
no AI. Without AI the builder starts from three templates.

**Why.** The valuable logic (never accepting an invalid survey) is tested with a fake model in
`commonTest`, while Koog handles providers. Only Koog's client modules are used, not the full agent
framework, to keep dependencies small.

**Model choice.** Local: the first suitable Ollama model (Llama 3, Qwen, Mistral, Gemma, Phi).
Cloud: Claude Sonnet 5.5 (`claude-sonnet-5-5`) or OpenAI GPT-5 mini.

**Timeout.** About 20 seconds per request, as specified, adjustable in Settings because a local
model on a laptop CPU can be slower.

**API key.** Read from `ANTHROPIC_API_KEY` / `OPENAI_API_KEY`, or stored in the macOS Keychain, the
Linux Secret Service, or an owner-only file on Windows. It is never logged, never in the database and
never in the repository.

## 12. QR scanning with CameraX and ZXing

**Decision.** CameraX for the camera and ZXing core for decoding on Android; `qrose` to draw QR codes
in common Compose code.

**Why.** Works fully offline and without Google Play Services, which many low-cost field phones do
not have. ML Kit was the alternative.

## 13. Design system

**Decision.** `FieldnoteTheme`: Material 3 with a deep green primary (#1F6F5C), amber warnings
(#B7791F), red errors (#B3261E), warm greys, Inter bundled as Compose resources, a `Field` density
(18 sp body text, 56 dp buttons) for phones and browsers and a `Desk` density for the laptop. Light
is the default. Icons and text always accompany colour.

**Why.** Enumerators work in bright sun, often in a hurry; respondents may be unfamiliar with apps.

## 14. Tooling

**Decision.** `kotlin.code.style=official`, explicit API mode in `:engine`, `:data` and `:server`,
and a single `./gradlew detekt` task running detekt and its ktlint-based formatting rules with zero
allowed issues. GitHub Actions builds and tests JVM, Android and Wasm on Linux and compiles the
shared code for iOS on macOS.

## 15. iOS

**Decision.** No iOS app was built. All shared modules declare `iosArm64` and `iosSimulatorArm64`
and contain no JVM-only APIs; `:data` has an iOS SQLite driver. CI compiles them on macOS.

**Why.** The development machine is an Intel Mac, and Kotlin/Native 2.5 no longer runs on Intel
macOS hosts, so iOS could not be compiled or run locally. The brief ranks iOS last.

## 16. Kotlin 2.5.0 and Compose Multiplatform 1.12.2

**Decision.** The latest stable versions at the time of writing, verified on Maven Central:
Kotlin 2.5.0, AGP 9.5.3, Gradle 9.9.3, Ktor 3.6.2,
kotlinx.serialization 1.13.0, kotlinx.coroutines 1.11.0, kotlinx-datetime 0.8.0, SQLDelight 2.4.1,
Koog 1.4.0.

Compose Multiplatform is pinned to **1.12.2** (Material 3 1.9.0) rather than the newest 1.13.0,
and `compileSdk` is 37. Compose 1.13's Android libraries require compileSdk 37.1, while 1.12.2
needs only 37.0, the newest Android platform installed on the development machine. Nothing in the
app depends on a 1.13-only API, so moving up later is a one-line change in the version catalog.

**Note.** `kotlin.time.Instant` and `kotlin.uuid.Uuid` are stable in this Kotlin version, so the
engine uses the standard library for timestamps and ids.
