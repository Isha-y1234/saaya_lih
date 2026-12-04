# Unified mobile evidence drafts

Activity retains Note, Photo, Video and Audio with lighter, softer capture cards. Each
entry opens the same full-screen evidence composer. Notes auto-save to the existing
owner-scoped local journal; Photo/Video/Audio controls use the existing camera intents,
permissions and native WAV recorder. Up to **4 media attachments** can be added before
analysis, individually previewed/removed, and resumed through the saved Draft row. There
is no Save-and-Analyse split: the primary action is **Generate AI Report**, after explicit
service-specific consent. Done returns to Activity without requiring a separate Save.
The composer can be left during inference so other Activity/safety controls remain
reachable; completed analysis does not force a report modal over another action.

The working single-item analysis path is preserved. Combined drafts add client-side
orchestration around the same authenticated APIs: per-item native preprocessing → existing
Cloudflare extraction → **one** Adaption synthesis request. A small source plan keeps all
attachments represented within the existing five-media-source/six-total-source contract.
Single-video sampling retains three frames and optional verified audio; larger groups use
fewer samples and disclose missing coverage. No backend, model/dataset IDs, retrieval,
validator, credentials, network destinations or service settings were changed.

Every original keeps its own UUID, kind and capture timestamp. Optional client-only report
source metadata links `note`/`source-01` etc. back to the original capture and relative
recording offset. Offsets from separate recordings are never presented as one global
clock. Published evidence is kept unchanged. Legacy raw captures and previous journals
remain readable, and previous reports remain accessible.

When media processing is unavailable, originals and draft remain saved. A note plus
unavailable media can produce an explicitly **partial** source-grounded report using only
the note and successful sources. Media-only drafts pause with a clear message; a note can
still be added before retrying. Ambiguous returned extraction outcomes are retained rather
than automatically reissued. Source quotes and validated claims are not modified by the
presentation layer. The report/PDF use more natural language, a Timeline, linked supporting
evidence and secondary/collapsible technical details.

Focused verification: **11 JVM tests passed** (report presentation, legacy/new journals,
and every combination of up to four attachment kinds fitting the source budget).
**2 emulator tests passed** for autosave/reopen/removal and a real authenticated synthetic
note-plus-photo draft. The live combined test returned Adaption `validated_extractive`
and actual retrieval; local photo extraction was unavailable and the report was correctly
PARTIAL with only note-supported claims. A native combined PDF was generated. This does
**not** establish successful live image/video/audio extraction or physical-device capture.
Those remain manual checks with the existing provider credentials/hardware.

The actual note-only composer UI was also verified: a synthetic note auto-saved, survived
closing and APK reinstallation, reopened unchanged from Draft, and its **Generate AI
Report** action opened a live Adaption report directly. Local logs showed one successful
settings request and one report request, with no Cloudflare extraction for the note.
A UI lifecycle issue found during this check was fixed by keying Compose repository/effect
state on API client identity rather than Retrofit proxy equality; repeated settings reads
stopped. This changes no backend destination, authentication or inference behavior.

Changed client files: `ActivityScreen.kt`, `ActivityEvidenceRepository.kt`,
`ActivityEvidenceApi.kt`, `ActivityReportPresentation.kt`, `ActivityReportView.kt`,
`ActivityAiReport.kt`, and their focused tests. Added `EvidenceComposer.kt`,
`CombinedEvidencePlan.kt`, `CombinedEvidencePlanTest.kt`, and `EvidenceDraftTest.kt`.
No backend restart or deployment is needed for these changes.

Manual testing (synthetic evidence/test account only):

1. Open Activity → any capture entry. Confirm the shared **Your evidence** composer.
2. Type a note, choose Done, reopen its Draft row and confirm the text was retained.
3. Add Photo, Video and Audio through their chips. Complete native capture normally;
   each item should appear with its own capture time. Preview/remove individual items.
4. Read the consent, then Generate AI Report. Notes require only Adaption; media still
   needs existing Cloudflare extraction. With unavailable media and a note, verify the
   partial-report warning instead of a fabricated observation. A media-only outage should
   preserve the draft and allow adding a note or retrying later.
5. Inspect Timeline, supporting quotes and item-specific source details. Expand Analysis
   details only when desired, and Download PDF. Check an older saved report still opens.

Rebuild/install, from the repository root:

```sh
./gradlew --offline -PsaayaLocalBackend=true :app:assembleDebug
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 shell am start -n com.project.saaya/.MainActivity
```

The persistent ignored local debug preference remains enabled; release remains Render.
The existing isolated backend continues on port 8000. No commits, pushes or deployments
were performed. No additional services were disabled.

---

# Provider-settings regression: installed APK targeted Render

The failing installed app was inspected directly. Its manifest selected the HTTPS-only
network configuration, and a read-only request using its real saved session logged:
`origin=https://narikavach-backend.onrender.com/; provider=cloudflare`.
The authenticated provider-settings endpoint succeeded, but returned the production
backend's provider. The local backend received no Retry request. Its healthy `/health`
was unrelated to the installed app's destination. No inference or report UI regression
needed changing; the unified UI correctly rejected Cloudflare synthesis.

The existing debug opt-in now also reads **`SAAYA_LOCAL_BACKEND=true` from ignored
`local.properties`**, and this workspace has that setting enabled. This prevents ordinary
Android Studio Run/builds from silently restoring Render. `-PsaayaLocalBackend=true/false`
still takes precedence. Release always sets `LOCAL_EMULATOR_BACKEND=false` and retains
Render and its normal network configuration. To restore production-targeted debug locally,
set `SAAYA_LOCAL_BACKEND=false` (or remove that line), then rebuild/reinstall. Never stage
`local.properties`. No credentials or backend service configuration were changed.

Changed for this fix: `app/build.gradle.kts`, ignored `local.properties`, this guide, and
one opt-in authenticated settings diagnostic in the existing device test class. No report,
validator, provider request or authentication implementation was changed.

Focused diagnostic (uses existing normal emulator sign-in; prints origin/provider only):

```sh
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 shell am instrument -w -e class com.project.saaya.data.repository.ActivityReportPdfTest#authenticatedProviderSettingsDiagnosis -e saayaSettingsDiagnosis true com.project.saaya.test/androidx.test.runner.AndroidJUnitRunner
```

This diagnostic reproduced the failure against the old installed app (Cloudflare on Render).
After installation, its SHA-256 matched the corrected local APK exactly. Normal Google
sign-in reached the local backend (`POST /users/google` 200). The user completed the
existing eligibility/privacy setup personally. The agent then created a fresh synthetic
Hinglish note through Activity, confirmed the displayed Adaption consent, pressed the
actual **Analyse with AI** button, observed **Analysis ready**, and opened the improved
report UI. Local logs recorded authenticated `/activity/evidence/analysis-config` and
`/activity/evidence/local-analysis` requests returning 200. The newest local saved result
recorded provider Adaption, hosted Gemma, `validated_extractive`, two `reported` claims,
2411 ms, no fallback and no retrieval selected on this particular automatic-tool run.
No retrieval success is claimed for this run; previous two-example RAG results remain
separate. No inference, validator, report UI or service changes were needed for this fix.

The corrected build was generated **without** a CLI opt-in to verify the persistent setting:
debug flag true, local-only cleartext config selected; release flag false. The previous
report UI and working inference pipeline remain unchanged.

---

# Unified evidence report refinement

The verified Adaption transport, dataset/model identifiers, retrieval/fallback, privacy
flags and extractive validator are unchanged. The provider picker is removed from Activity.
The single Analyse with AI action explicitly uses Adaption synthesis after authenticated
configuration/consent. Notes skip extraction; media retains existing Cloudflare extraction.
An unavailable Adaption service is an error/retry state, never a synthesis-provider switch.

A separate deterministic presentation layer now builds the overview, timeline, linked
findings, qualified concerns, gaps and optional documentation suggestions exclusively from
validated claims. It adds no inference calls. Theme mentions (English/Hindi/Hinglish) are
labelled as wording/documentation topics, not verified events, guilt or intent. Unsupported
legacy model prose is excluded. This deliberately avoids unverifiable free-form paraphrase.
Exact quotes, source IDs, offsets, uncertainty and abstention remain visible separately.

The report uses a vertical timeline, quote surfaces, a calm uncertainty panel and expandable
technical details. Actual retrieval alone enables retrieval metadata. PDF uses the same
section model, existing Android text shaping and line pagination, with page labels,
heading pagination and a legal-findings disclaimer. No copied-text corruption was assumed
to be a renderer defect; actual device PDF rendering is checked separately.

Changed for this refinement: `ActivityScreen.kt`, `ActivityAiReport.kt`, and
`ActivityAiReportTest.kt`; added `ActivityReportPresentation.kt`, `ActivityReportView.kt`,
and `app/src/androidTest/java/com/project/saaya/data/repository/ActivityReportPdfTest.kt`.
No backend inference or service configuration changes are needed for this refinement.
The existing isolated backend remains running on port 8000.

Focused commands (repository root unless noted):

```sh
# Backend directory:
.venv/bin/python -B -m pytest -q tests/test_adaption_integration.py
# Repository root:
./gradlew --offline -PsaayaLocalBackend=true :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest --tests com.project.saaya.data.repository.ActivityAiReportTest
```

The Gradle connected-test runner was blocked by a missing offline UTP plugin, so the
instrumentation APK is run directly via adb instead of downloading dependencies:

```sh
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 shell am instrument -w -e class com.project.saaya.data.repository.ActivityReportPdfTest -e saayaLiveAdaptionTest true com.project.saaya.test/androidx.test.runner.AndroidJUnitRunner
```

Verification for this refinement: **23 backend provider tests passed; 4 report unit tests
passed; 2 device instrumentation tests passed**. The real authenticated synthetic note
completed through the existing Android repository and local API, returned Adaption with
**actual retrieval of 2 examples** and `validated_extractive`, retained source-linked
reported claims, performed no Cloudflare extraction, and generated a native PDF. The
Hindi/Hinglish multipage PDF was rendered on the emulator and its first page visually
inspected: glyphs and pagination were readable. The model transport and validator were
not changed. The final wording/UI pass was compiled and checked by the focused unit tests.
Local Cloudflare credentials remain unavailable, so live media processing is not claimed.

The explicit live-test argument authorizes a synthetic note through the real repository,
existing authenticated test-account session, local backend, Adaption and native PDF export.
Without that argument the live method is skipped. It never fabricates a session or runs
against Render; it requires the local debug BuildConfig. The synthetic capture/report is
retained in the test account's Activity journal for manual review.

Manual test: open Activity, create a synthetic Hinglish note, choose Analyse with AI,
read the unified consent and start. Open View AI Report, inspect sections/quotes, expand
Analysis details, and Download AI Report. Media requires the existing Cloudflare credentials
and verified Whisper settings; do not claim its external processing passed when absent.
No commit, push or deployment was performed. Production and debug destination rules,
authentication, emergency services, storage and all unrelated changes are preserved.

---

# Emulator workflow correction — 2026-12-04

The failed test was running a non-local debug APK: inspection of the installed APK showed
its manifest selected `network_security_config_https`, not `network_security_config_local`.
The isolated backend had no emulator requests and zero users, auth sessions or synthesis
results. Activity also silently defaulted to Cloudflare when provider-config loading failed.
The corrected local APK has now been built and installed on `emulator-5554`; the backend
was restarted as PID **51165**. The old Render session correctly received 401 locally.
Normal Google test-account sign-in is required; no authentication bypass was introduced.

Activity now blocks consent/analysis until authenticated provider configuration loads;
failures show a retry action rather than implicitly selecting Cloudflare. The provider
returned by the server is selected explicitly and provider changes clear consent. Notes
say **Allow Adaption AI to analyse this note as reported evidence**. They already skip
media preparation and send `userDescription` with empty media sources to the existing
`POST /activity/evidence/local-analysis` route, with `synthesisProvider=adaption` and
`synthesisConsent=adaption`. The backend constructs a `note` source and validates the live
Adaption response. Media retains Cloudflare extraction followed by Adaption synthesis.

The isolated launcher now **preserves** configured Cloudflare settings instead of clearing
them, validates that Adaption is available at startup, and prints extraction readiness.
Local `.env` currently has **none** of `AI_WORKER_URL`, `AI_WORKER_SECRET`,
`CLOUDFLARE_ACCOUNT_ID`, `CLOUDFLARE_API_TOKEN`; `AI_FREE_PLAN_CONFIRMED` and the Whisper
verification flag are also absent. These cannot be recovered from the Android app or
assumed from Render. Add the existing credentials privately to the ignored backend `.env`
(do not paste them into chat), then restart this launcher to test media end to end.
Use `AI_FREE_PLAN_CONFIRMED=true` only for the established confirmed setup, and
`AI_WHISPER_WAV_VERIFIED=true` only when the existing Worker has verified WAV support and
`WHISPER_WAV_VERIFIED=true`. Do not bypass those gates to make an audio test pass.

Resource boundaries: MongoDB stays on loopback in `saaya_emulator_adaption`; FCM,
LiveKit and B2 remain disabled. Those services require separate nonproduction credentials,
buckets/rooms and test recipients before tests involving them. Local-first Activity media
capture/extraction/report/PDF does not require B2 or LiveKit or SOS. The checked-in Worker
Activity endpoint is stateless and forwards derived bytes to Workers AI, with no database
or storage writes; existing configured Worker access can serve synthetic tests but shares
provider quota/billing. A separate test Worker/account is optional for quota isolation;
production environment configuration must not be modified. Adaption similarly uses its
configured provider account and synthetic structured evidence only.

Retest on the installed app:

1. Complete normal Google sign-in with the intended test account.
2. Activity → Note → save a new synthetic Hinglish note → Analyse with AI.
3. Wait for provider settings; verify Adaption consent before checking it and starting.
4. View AI Report → check Adaption attribution, source quotes and uncertainty → Download
   AI Report → save PDF through the Android file picker. Repeated identical evidence may
   use the backend's owner-scoped cache; create a distinct synthetic note for a fresh call.
5. Once extraction credentials are configured, restart the isolated launcher and test
   synthetic Photo, Video and Audio captures through the same analysis/report/PDF controls.
   Video can produce a labelled partial report without audio; audio-only requires verified
   Whisper. Missing extraction credentials remain a real blocker, not an Adaption failure.

For future builds always pass the property explicitly; normal Android Studio Run without
it targets Render:

```sh
./gradlew --offline -PsaayaLocalBackend=true :app:assembleDebug
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 shell am start -n com.project.saaya/.MainActivity
```

Backend restart (stop the running isolated process first):

```sh
kill -INT 51165
cd saaya-backend
.venv/bin/python -B scripts/run_emulator_backend.py
```

The sections below describe earlier checks; they do not establish that this corrected
emulator workflow or unavailable media services have been tested successfully.

---

# Opt-in local emulator testing — no deployment

No local debug backend option existed. Use `-PsaayaLocalBackend=true` on each Gradle
invocation that should target local FastAPI. Without it, debug uses Render. Release
always uses Render, even if this property is supplied. No local.properties/.env edits
are needed. Android Studio's normal Run rebuilds without this CLI flag; use the commands
below for this test rather than accidentally rebuilding the production-targeted variant.

The debug-only manifest selects a cleartext exception for **10.0.2.2 only**, with all
other cleartext denied. Android network security scopes by host, not port; the auth
interceptor additionally restricts local bearer tokens to **HTTP port 8000** and never
adds them to Render in local mode, other hosts, other ports or `/users/google`.
Real Google token verification and server session authorization are unchanged.

## Resource isolation and side effects

The current ignored `.env` points at remote MongoDB (`mongodb+srv`) and has LiveKit
configuration. Its production ownership cannot be established locally; treat it as shared.
FCM credentials, B2 credentials and Cloudflare extraction are not configured in the checked
local environment. Google Web client IDs match Android and backend. A plain uvicorn start
would load those remote database/LiveKit settings. Startup creates indexes, may migrate
user/invitation records and starts LiveKit reconciliation; sign-in writes users/sessions,
FCM registration writes device records and analysis writes rate/cache records.

**Use the isolated launcher below, not plain uvicorn for this test.** It overrides the
process environment with loopback MongoDB and dedicated `saaya_emulator_adaption`, and
empties FCM, LiveKit, B2 and Cloudflare settings before app startup. The original .env is
unchanged. It retains normal Google verification and the configured Adaption credentials.
This intentionally supports synthetic **Activity notes**, with media extraction unavailable.
All database writes remain local. Adaption makes real provider requests and may consume
credits; structured synthetic note content is sent to Adaption. No production records,
remote storage or actual SOS notifications are used by this procedure.

Use a fresh/test-only emulator profile with a Google **test account** and no real evidence.
The app package/signing and session storage stay unchanged: existing Render sessions are
not local sessions. Do not reuse a production login or sign it out against Render as part
of this test. A stale session presented locally gets 401 and is cleared normally. Do not
press SOS, link/invite contacts, join Live Safety or interact with real SOS notifications.
The separate legacy notification-action receiver has its own hardcoded endpoint and was
left untouched; it is outside this Activity test path.

## Exact run and verification steps

1. Ensure a local MongoDB server is listening on `127.0.0.1:27017`. Local backend startup
   was verified against the available local MongoDB; no remote MongoDB was contacted.
   In terminal A, from the repository root:

   ```sh
   cd saaya-backend
   .venv/bin/python -B scripts/run_emulator_backend.py
   ```

   The agent left this isolated launcher running as PID **43063**; skip launching a
   second copy while it is healthy. Stop that copy with `kill -INT 43063` when finished.
   This binds `127.0.0.1:8000`; the standard Android emulator reaches it through
   `10.0.2.2:8000`. Do not add `--host 0.0.0.0` or replace database settings.

2. In terminal B, from the repository root, build and install on the test emulator:

   ```sh
   ./gradlew --offline -PsaayaLocalBackend=true :app:assembleDebug
   "$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
   "$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 shell am start -n com.project.saaya/.MainActivity
   ```

   `emulator-5554` was the connected device at inspection; replace the serial if needed.
   Installation preserves existing app data, so use a clean test emulator rather than
   deleting valuable evidence. Google Play services/account availability is required for
   existing Google sign-in. No OAuth or signing changes are needed.

3. Sign in with the test Google account normally. Backend logs should show
   `POST /users/google` and authenticated requests. Open **Activity**, create a **Note**
   containing only this synthetic text:

   > Synthetic test only. A person walks behind another person. A speaker says:
   > “Please mera peecha karna band karo.” The recording ends; intent is unknown.

4. Save the note, open **Analyse with AI**, ensure Adaption is selected, explicitly consent,
   and start. The backend should show `GET /activity/evidence/analysis-config` and
   `POST /activity/evidence/local-analysis` returning 200. Open **View AI Report**.
   Confirm **Analyzed with Adaption AI**, grounded quotes and uncertainties. The model
   should treat this note as reported information, not independently observed facts.
   No mocked provider or inference stub is enabled by the launcher.

5. Actual retrieval is optional under automatic tool selection. The report shows
   **Retrieval-assisted analysis** only when completed searches returned matching dataset
   results. A valid non-RAG result still proves live inference. A repeat with identical
   content may use the owner-scoped MongoDB cache; change the synthetic note or create a
   distinct note for a fresh provider call. Download the PDF to inspect the same report.
   Do not expose bearer tokens, note content or API keys in logs/screenshots.

## Restore production-targeted configuration

While still using the local app/backend, sign out the **local test account** if desired
(this affects only local records). Stop terminal A with Ctrl+C. From the repository root:

```sh
./gradlew --offline :app:assembleDebug
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
```

The missing `-PsaayaLocalBackend=true` restores the Render URL and denies all debug
cleartext again. If you later set this property yourself in a Gradle properties file,
remove it or explicitly use `-PsaayaLocalBackend=false`. No .env restoration, code revert,
commit, push or deployment is needed. Release URL/configuration never switched.

## Checks performed for this debug configuration

- Opt-in debug Kotlin compilation and APK assembly passed. Gradle reported existing
  cache-journal corruption warnings during packaging but completed successfully; no cache
  deletion or dependency download was performed.
- **6 AuthInterceptor tests passed**, covering local exact origin, forbidden destinations,
  normal Render behavior and 401 invalidation; no full integration suite was repeated.
- Release BuildConfig has `LOCAL_EMULATOR_BACKEND=false` even with the property true;
  generated release manifest has no debug network security configuration.
- Isolated backend startup succeeded. Local `/health` returned **200**; unauthenticated
  `/users/me` and `/activity/evidence/analysis-config` returned **401**.
- Emulator `emulator-5554` was connected. No APK was installed or launched automatically,
  no Google account was used by the agent and no emulator report generation was claimed.
  The earlier integration live-inference results below remain separate verification.

Files added: `app/src/debug/AndroidManifest.xml`,
`app/src/debug/res/xml/network_security_config_https.xml`,
`app/src/debug/res/xml/network_security_config_local.xml`,
`saaya-backend/scripts/run_emulator_backend.py`.
Files changed for this opt-in: `app/build.gradle.kts`,
`app/src/main/java/com/project/saaya/data/remote/TrustedCircleDependencies.kt`,
`app/src/main/java/com/project/saaya/data/remote/AuthInterceptor.kt`,
`app/src/test/java/com/project/saaya/data/remote/AuthInterceptorTest.kt`, and this guide.
All earlier integration and teammate changes were preserved.

---

# Current Adaption integration — 2026-12-04

This section supersedes runtime setup in the historical notes below. No commit, push,
branch switch, remote modification or Render deployment was performed.

## Architecture and scope

The active Android **Activity → Analyse with AI → View AI Report** flow already uses
local originals, native derived JPEG/WAV preprocessing, authenticated FastAPI calls,
Cloudflare vision/Whisper extraction, source-linked text synthesis, a persisted Android
journal and PDF export. MongoDB `activity_synthesis_results` caches synthesis by owner
and evidence. Backend `.env` loading already happens in `load_settings()` at startup.
The incident/B2 evidence pipeline and older cloud Activity routes also exist; their
extraction, consent and report contracts remain as before.

The existing Activity synthesis provider now uses the verified Adaption Responses API.
Android obtains the enabled provider from `/activity/evidence/analysis-config`, selects
Adaption when available, and still requires explicit provider consent. The actual report
route is **POST `/activity/evidence/local-analysis`**, with `kind=report`, `consent=true`,
`synthesisProvider=adaption`, `synthesisConsent=adaption` and the existing source context.
No separate demo API or new authentication path was introduced. The incident-scoped
`/incidents/{id}/analysis/jobs/{jid}/advance` legacy workflow still uses Cloudflare;
use Activity to demonstrate this integration.

Adaption receives structured source text/kinds/offsets and missing coverage, with a generic
incident ID. Capture IDs, GPS, dates, account data, storage URLs and raw media are omitted.
Training examples guide formatting/reasoning only. Claims must pass strict JSON, category,
source, exact quote, chronology and timestamp validation. Hosted synthesis accepts only
extractive observed/reported claims; semantic interpretations are rejected. Original
media and previous reports survive inference failure. No emergency functionality calls AI.

Runtime configuration consumed from the existing environment:

- `ADAPTION_API_KEY` (secret; never returned or logged)
- `ADAPTION_API_URL=https://api.prod.adaptionlabs.ai/api/v1/responses`
- `ADAPTION_MODEL_ID=stack/gemma-4-26b-a4b-it-1`
- `ADAPTION_DATASET_ID=9ee92f37-0575-4e0d-9b33-93dc7e530446`
- `ADAPTION_ENABLED=true`, `ADAPTION_RAG_ENABLED=true`
- `ADAPTION_TIMEOUT_SECONDS=60` (accepted range 1–65 seconds)

Endpoint, stack and dataset are validated against the verified configuration. `ADAPTION_MODEL`
and the old bare `gemma-4-26b-a4b-it` request default are replaced in active hosted inference
and cache identity. Hosted model metadata correctly remains `gemma-4-26b-a4b-it`.
No obsolete runtime dataset was present in this provider; retrieval was previously disabled.
The previous 18/22-second SDK path and `tool_choice=none` were replaced with an async
HTTP request, automatic search, the verified flags, and one shared deadline. Explicit
retrieval errors permit one fallback with empty tools and `tool_choice=none`. Auth,
quota, network and ambiguous timeout outcomes are never automatically retried.
Completed searches with nonempty results from the configured dataset alone establish RAG.
The cache version changes to avoid reusing prior non-RAG reports. There are no key changes.
`AI_SYNTHESIS_PROVIDER` remains the legacy selection when Adaption is disabled/unconfigured.

Android retains the production URL `https://narikavach-backend.onrender.com/` and existing
90-second networking timeout. No auth, OAuth, Firebase, signing, session or interceptor
code changed. The report UI/PDF displays Adaption attribution, exact source quotes,
uncertainty, abstention and actual retrieval status. Metadata records stack/model/dataset,
retrieved count/scores, elapsed milliseconds, token counts, validation and fallback.
These flags (`store=false`, `agentic_memory=false`, `self_improvement=false`) do not imply
zero provider retention. Existing access controls and consent continue to apply.

## Model provenance

The hosted Gemma RAG stack is distinct from the successfully trained Qwen3 model.
User-supplied training record: dataset **Saaya Grade A validated training split**, 1,952
examples; experiment `af10640a-e4f6-4c2e-9169-15752d8d46d9`; job
`4a22ce0c-974c-4b6b-bbf5-b0460de22dfc`; base `Qwen/Qwen3-4B-Base`; SFT with LoRA;
model `adaption_qwen3_4b_base_saaya_grade_a_validated_af10640a`; SFT config
`adaption_saaya_grade_a_validated_trai`. The supplied comparative win rate is **89.89%**
against a **70%** target, not real-world accuracy or a deployed Gemma accuracy metric.
Qwen3 weights are not served by this endpoint. Analytics:
https://fine-tuning-with-saaya-grade-a.adaptionlabs.app/ . No training was launched.

## Reproducible checks

From the repository root:

```sh
cd saaya-backend
.venv/bin/python -B -m pytest -q
.venv/bin/python -B scripts/verify_adaption.py
# Optional local startup, using the existing ignored .env:
.venv/bin/python -B -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

The synthetic live command prints only status and genuine metadata. It exits nonzero
if any language fails inference or none of the three responses uses retrieval. Automatic
selection can legitimately skip search on individual requests; no search is forced.
Run pytest from the backend directory so imports resolve correctly.

Android, from the repository root:

```sh
./gradlew --offline compileDebugKotlin testDebugUnitTest
```

Verification: full backend suite **271 passed, 0 failed** (26 dependency deprecation
warnings); Android compilation passed and **129 unit tests passed, 0 failures/errors/skips**.
The backend includes 23 focused Adaption tests using mocked HTTP, including the authenticated
Android API route and owner-scoped persistence/idempotency. Tests cover languages,
contradictions/missing coverage, malformed JSON/types, unsupported citations/quotes/text,
auth errors, timeouts/network errors, quotas, fallback bounds, disabled RAG and wrong datasets.
Existing authentication, evidence, incident, SOS and FCM regressions run in the full suite.
Two obsolete SDK-specific tests were replaced with transport and grounding coverage.

Actual live integration: **3/3 validated synthetic reports**, English/Hindi/Hinglish.
Latest run: English did not search; Hindi retrieved 2 examples with scores
`0.6747433543205261`, `0.6699618697166443`; Hinglish retrieved 2 examples with scores
`0.6743659973144531`, `0.6710184812545776`. Both searches matched the configured dataset;
no fallback occurred. Latencies in that run were 2319/3175/3655 ms respectively.
Earlier simple note probes generated valid non-RAG reports. A separate synthetic diagnostic
also confirmed a completed search with 2 results. Live inference is distinct from mocked
regression testing. A sandbox-blocked network attempt failed before network permission
was granted; subsequent authorized live calls succeeded.

## Exact change list and manual release

Created:

- `saaya-backend/.env.example`
- `saaya-backend/scripts/verify_adaption.py`
- `saaya-backend/tests/test_adaption_integration.py`

Modified:

- `saaya-backend/app/config.py`
- `saaya-backend/app/evidence_intelligence.py`
- `saaya-backend/requirements.txt`
- `saaya-backend/tests/test_evidence_intelligence.py`
- `app/src/main/java/com/project/saaya/data/remote/ActivityEvidenceApi.kt`
- `app/src/main/java/com/project/saaya/data/repository/ActivityAiReport.kt`
- `app/src/main/java/com/project/saaya/ui/screens/ActivityScreen.kt`
- `app/src/test/java/com/project/saaya/data/repository/ActivityAiReportTest.kt`
- `SAAYA_ADAPTION.md`
- `saaya-backend/AI_ANALYSIS.md`

The pre-existing changes in `gradlew` and `gradle/wrapper/gradle-wrapper.properties` were
preserved and are excluded from the staging command. Historical ML artifacts are unchanged.
The local `.env` remains ignored/untracked. A local ignored `.venv` was created to run tests;
no checkpoints, datasets or large ML models were downloaded.

Review and stage only this integration from the repository root:

```sh
git diff --check
git diff -- saaya-backend/app/config.py saaya-backend/app/evidence_intelligence.py
git add -- SAAYA_ADAPTION.md saaya-backend/AI_ANALYSIS.md saaya-backend/.env.example saaya-backend/app/config.py saaya-backend/app/evidence_intelligence.py saaya-backend/requirements.txt saaya-backend/tests/test_evidence_intelligence.py saaya-backend/tests/test_adaption_integration.py saaya-backend/scripts/verify_adaption.py app/src/main/java/com/project/saaya/data/remote/ActivityEvidenceApi.kt app/src/main/java/com/project/saaya/data/repository/ActivityAiReport.kt app/src/main/java/com/project/saaya/ui/screens/ActivityScreen.kt app/src/test/java/com/project/saaya/data/repository/ActivityAiReportTest.kt
git diff --cached --stat
# Only you, after review and collaborator access:
git commit -m "Integrate Adaption grounded Activity reports with optional validated retrieval"
git push
```

In the existing Render backend, deploy your reviewed commit using **Manual Deploy → Deploy
latest commit** (or its existing deployment workflow). Keep root `saaya-backend`, build
`pip install -r requirements.txt`, start `uvicorn app.main:app --host 0.0.0.0 --port $PORT`,
health path `/health`, and all existing secret/auth/Cloudflare/B2/LiveKit settings. The
teammate has already configured Adaption variables; verify their names match those above.
No environment replacement, new infrastructure or deployment is required from this agent.
After deployment, check `/health` and authenticated `/activity/evidence/analysis-config`.

## Android demonstration and remaining limits

1. Build/install the updated app with your normal Android Studio device workflow.
2. Sign in normally; open **Activity** and save a short synthetic video/audio/photo or note.
3. Open that capture and choose **Analyse with AI**. Confirm Adaption is selected and read
   the existing provider consent; allow analysis explicitly.
4. Start analysis and wait for extraction followed by synthesis. Open **View AI Report**.
5. Show **Analyzed with Adaption AI**, source-grounded extracts, uncertainty and citations.
   **Retrieval-assisted analysis** appears only if a completed dataset search actually ran.
6. Download the existing PDF; it includes the same attribution and genuine metadata.
   A note-only test avoids reliance on media extraction; a synthetic Hindi/Hinglish following
   scenario is a useful retrieval example but retrieval selection is never guaranteed.

Remaining: these changes are local until you push/deploy the backend and install the
updated app. No physical-device/production Render acceptance test or APK assembly was
performed. Cloudflare extraction and verified Whisper settings remain prerequisites for
media analysis; note synthesis can run without them. Legacy incident jobs retain Cloudflare
report synthesis. Semantic correctness of uncertainty/abstention is model-dependent; claim
validation is deliberately extractive, not independent forensic verification. A model may
choose no retrieval, and that is recorded truthfully. There are no known failing automated
checks. No Google authentication or emergency behavior was modified.

---

# Historical implementation and experiment notes

The following records are preserved for provenance. Their runtime setup is superseded by
the current section above; do not use historical model/dataset IDs to configure inference.

# SAAYA Evidence Intelligence

## Activity architecture

Activity saves the original and its journal on the phone. The user opens **Analyse with AI**, selects a synthesis provider, and consents. Android derives bounded JPEG frames and WAV audio using the existing preprocessing. FastAPI authenticates the request and sends the derived media to the existing Cloudflare Worker. A separate request synthesizes the resulting text and source offsets. The Activity journal stores the report, and the Android PDF includes the original description, capture timestamp, optional GPS, uncertainty, and source findings. GPS coordinates stay local in provider-specific analysis.

Cloudflare is the default text provider on Android and FastAPI. The optional hosted pretrained provider requires `AI_SYNTHESIS_PROVIDER=adaption` and an Adaption key. The trained checkpoint requires `AI_SYNTHESIS_PROVIDER=checkpoint`, the authenticated private HTTPS endpoint settings below and `ACTIVITY_INFERENCE_VERIFIED=true` after verifying the persistent host. Colab is for offline benchmarking. Changing the provider clears Android consent. FastAPI checks consent for the exact selected provider and rejects unavailable choices.

The Activity journal stores the originals locally. On consent, Android sends derived frames or WAV and makes a separate report request. FastAPI validates the report context, sends explicit text source IDs to the Worker, and checks the report arrays and uncertainty before returning them to Android. References outside that source list are removed. The PDF uses the locally retained description, optional GPS and original capture timestamp. The Cloudflare report is still unverified AI output and needs human review. Activity calls do not create incidents or trigger SOS.

After checkpoint activation, a completed capture can generate another report from saved findings with fresh provider consent. The previous PDF stays available if synthesis fails. Activity displays the failed provider or stage, preserves retryable failures and avoids replaying unconfirmed upstream outcomes. The private checkpoint client uses a 35-second read timeout and checks the returned adapter alias before strict report validation. Verify the authenticated host and the exact Together base snapshot before enabling it. Deployment settings and a private vLLM serving example are below.

The completed Colab T4 NF4 artifact supplied 12 real generations on matched prompts with public Qwen. Strict grounding was 4/6 for the base and 6/6 for the adapter. Both scored 3/6 on abstention and 5/6 on the injection check. This is an experimental public-base comparison and does not verify the original training base or a persistent inference endpoint.

The new provider path assigns `note` and `source-01` style references, strips URLs, and accepts text only. Statements and direct observations are exact source extracts. Interpretations must cite an exact source quote and reuse its offset. The response validator checks categories, chronology, references, dates and times in interpretations, and abstention. The normalized report fits Android's existing report shape. MongoDB caches a provider-specific result for seven days for idempotency. The cache stores the validated result, which can contain evidence excerpts, and keeps its ownership scope. Originals remain in the local journal. An indeterminate provider outcome is saved to prevent immediate repeat billing.

Incident evidence, B2 confirmation, the existing incident Worker path, account authorization and incident job contracts continue through their existing routes. The older Activity cloud route keeps Cloudflare text synthesis for compatibility. The local-first Activity route requires no incident ID or B2 upload.

## Configuration and use

1. Install backend requirements. The documented package is `pip install adaption`. This revision pins the tested SDK to `0.19.0`.
2. Keep `AI_SYNTHESIS_PROVIDER=cloudflare` for the default. For optional hosted synthesis set it to `adaption`, provide `ADAPTION_API_KEY` via an ignored local `.env` or the deployment's secret mechanism, and set `ADAPTION_MODEL` if needed. The default is the documented hosted model `gemma-4-26b-a4b-it`.
3. For a trained checkpoint, set `AI_SYNTHESIS_PROVIDER=checkpoint` and configure `ACTIVITY_INFERENCE_URL`, `ACTIVITY_INFERENCE_TOKEN`, and `ACTIVITY_INFERENCE_CHECKPOINT`. The URL must be a trusted private HTTPS Chat Completions endpoint ending in `/v1/chat/completions`. The returned model ID must match the configured alias.
4. Save an Activity capture. Select **Analyse with AI**, select **Use SAAYA Evidence Intelligence** if offered, confirm the provider-specific consent, and start. Retry a paused analysis after restoring connectivity. The local capture and completed media stages remain available.

The Worker and Render must both include the preceding local-first Activity implementation. Keep the existing exact-model Whisper verification gate. The Adaption request uses the official asynchronous Responses client with no tools, no retained response, no agentic memory and no automatic retries. Service-level data processing terms still need review before sending real evidence.

Keep Render's existing authentication, MongoDB and incident settings. Cloudflare media processing requires `AI_WORKER_URL`, `AI_WORKER_SECRET`, `CLOUDFLARE_ACCOUNT_ID`, `CLOUDFLARE_API_TOKEN`, and `AI_FREE_PLAN_CONFIRMED=true` on Render. The Worker needs the matching `AI_WORKER_SECRET` and `FREE_PLAN_CONFIRMED=true`. Enable `AI_WHISPER_WAV_VERIFIED=true` on Render and `WHISPER_WAV_VERIFIED=true` on the Worker only after the real exact-model test. Keep `B2_HOST` on the Worker for incident media and retain the existing B2 credentials on Render.

## Dataset and training CLI

Run commands in `saaya-backend` with its Python environment.

```powershell
python saaya_ml.py prepare --input ml/fixtures.jsonl --output .local-adaption/fixture
python saaya_ml.py invent --rows 1000
python saaya_ml.py invent --rows 1000 --online
python saaya_ml.py account --online
```

The first command writes deterministic train, validation, held-out JSONL, a `train-sft.jsonl` export, and a manifest with counts, rejection reasons and hashes. The fixtures are fictional. Each input includes `id`, `group`, `language`, provenance and typed evidence sources. Targets include categorical claims with exact source quotes and offsets, uncertainty, and an abstention flag. The CLI accepts canonical JSONL and documented prompt/completion exports with an explicit source dataset ID. It rejects malformed or ungrounded rows, excludes duplicates, keeps groups together, and checks lexical overlap across splits. Review near-duplicates across paraphrases and languages manually. The size check uses a conservative UTF-8 byte bound against the documented context limit, with room for formatting. A tokenizer check on the actual checkpoint remains part of final training acceptance.

Freeze validation and held-out data before augmenting or adapting the training split. The authored `ml/heldout.jsonl` includes Hindi/Hinglish, prompt injection, disputed accounts, offsets, benign observations, and abstention. For the training commands, combine it with the preparation manifest's validation and held-out exports to create `frozen-holdouts.jsonl`. Keep real user cases, real identities and production evidence out of all these files.

```powershell
python saaya_ml.py invent --rows 1000 --online --approve-spend --max-credits APPROVED_LIMIT
python saaya_ml.py dataset-status --dataset INVENTED_ID --online
python saaya_ml.py download --dataset INVENTED_ID --output .local-adaption/invented.jsonl --online
python saaya_ml.py prepare --input .local-adaption/invented.jsonl --dataset synthetic:INVENTED_ID --holdouts .local-adaption/frozen-holdouts.jsonl --output .local-adaption/training
python saaya_ml.py upload --input .local-adaption/training/train-sft.jsonl --dataset synthetic:INVENTED_ID --approve-spend
python saaya_ml.py adapt --dataset TRAIN_ID --rows VALIDATED_COUNT --online
python saaya_ml.py adapt --dataset TRAIN_ID --rows VALIDATED_COUNT --online --approve-spend --max-credits APPROVED_LIMIT
python saaya_ml.py dataset-status --dataset TRAIN_ID --online
python saaya_ml.py download --dataset TRAIN_ID --output .local-adaption/adapted.jsonl --online
```

The `invent` and `adapt` online commands call the documented estimate-only modes by default. Explicit approval and an acceptable estimate are required before billable generation or adaptation. Upload only the prepared training split. Adaptive Data maps prompt and completion, enables deduplication, and disables prompt rephrasing and generated reasoning traces. Generated rows are rejected if their prompt or target cannot be validated. Inspect downloaded formatting before training, and correct or re-upload an export if adaptation changes required fields.

```powershell
python saaya_ml.py train-plan --dataset TRAIN_ID --rows VALIDATED_COUNT
python saaya_ml.py train-plan --dataset TRAIN_ID --rows VALIDATED_COUNT --online
python saaya_ml.py train --dataset TRAIN_ID --rows VALIDATED_COUNT --input .local-adaption/adapted.jsonl --holdouts .local-adaption/frozen-holdouts.jsonl --approve-spend --max-credits DASHBOARD_QUOTE
python saaya_ml.py train-status --run RUN_ID --online
python saaya_ml.py checkpoint --run RUN_ID --output .local-adaption/saaya-checkpoint.tgz --online
```

The training candidate is `Qwen/Qwen3.5-4B` in text SFT LoRA mode, with a documented 1,000 effective-row minimum. The account catalog includes this model. The offline plan validates the row floor. The online plan checks the account-visible model catalog, dataset status and hyperparameter recommendation. The SDK create API has no estimate-only switch. The operator must verify the dashboard quote and permissions before approving training. `--max-credits` records that operator decision and cannot enforce a platform training charge. Use the returned run ID for polling. If a launch response is lost, inspect the dashboard before trying again, because the SDK's training idempotency key only applies while a run is active.

The checkpoint command streams the documented archive. It checks archive member paths, LoRA config, base model ID, safetensors filename and SHA-256. It never extracts code or loads weights. AutoScientist exports weights. The hosted Responses model list documents Adaption's serving catalog and gives no documented checkpoint registration operation for this workflow. Use a compatible private serving runtime, pin the exact base revision and adapter, verify the alias and structured output with held-out smoke tests, then configure FastAPI.

## Evaluation

```powershell
python saaya_ml.py smoke --provider adaption --approve-spend
python saaya_ml.py evaluate --input .local-adaption/frozen-holdouts.jsonl --provider cloudflare --output .local-adaption/eval-cloudflare.jsonl --approve-spend
python saaya_ml.py evaluate --input .local-adaption/frozen-holdouts.jsonl --provider adaption --output .local-adaption/eval-adaption.jsonl --approve-spend
python saaya_ml.py evaluate --input .local-adaption/frozen-holdouts.jsonl --provider checkpoint --output .local-adaption/eval-checkpoint.jsonl --approve-spend
```

The CLI produces per-case results, failure reasons, counts by language, and a deterministic unsupported-claim proxy. The existing Cloudflare schema does not expose typed claim offsets or an abstention flag. These metrics are recorded as unavailable for that baseline. Exact reference and text checks can penalize valid paraphrases, so use blinded human review of factuality, legal safety, chronology, contradictions, benign cases, and Hindi/Hinglish before declaring an improvement. Use held-out sets with adequate language and scenario representation. No real model comparison or training outcome is implied by fixture tests.

## Verification, rollout and rollback

- Backend: `python -B -m pytest -q -p no:cacheprovider` from `saaya-backend`.
- Worker: `node --test cloudflare-analysis/worker.test.mjs` from the repo root.
- Android: `.\gradlew.bat testDebugUnitTest assembleDebug` from the repo root.
- Before rollout, verify Render and Worker versions, environment gates, approved provider data handling, Mongo index permissions, and a consented synthetic smoke test. Leave the default provider set to Cloudflare until verified.
- Roll back provider selection by setting `AI_SYNTHESIS_PROVIDER=cloudflare`. Already saved Android reports remain accessible. Provider result cache entries expire after seven days.
- Automatic tests mock Adaption and Cloudflare. A trained model, actual quality improvement, serving infrastructure and live rollout require separate approval and verification.
- Live non-billable checks returned an estimate of 100 credits for 1,000 invented rows and confirmed the training catalog exposes the selected model.

## Live synthetic run

### Primary dataset audit

#### Trained checkpoint inference preflight

Run `e25840e1-6a32-4055-821a-daf3f670edd1` exported a verified Zstandard-compressed tar at `saaya-backend/.local-adaption/autoscientist-completed/e25840e1-6a32-4055-821a-daf3f670edd1-best.tar.zst`. Its SHA-256 is `9e6a5a3f6153d22f251c11e1575b5734e2f12ebccbd66b5d9c2457cf511356df`. The adapter metadata specifies `togethercomputer/Qwen3.5-4B`, architecture `Qwen3_5ForConditionalGeneration`, rank 48, and alpha 96. It does not contain a base revision. The reported repository returned HTTP 401 without registry access, so obtain the pinned base snapshot from Adaption. The public Qwen model revision has no verified equivalence to the checkpoint's base.

The machine exposes Intel HD Graphics 520 with 1 GiB reported graphics memory. No compatible configured Activity endpoint or matching hosted Adaption model was found. The lowest incremental-cost route is an existing private Linux GPU host with access to the pinned snapshot. For the six-case test, serve both aliases from one vLLM instance using the same tokenizer and chat template. Mount the reviewed checkpoint and exact base snapshot on the host and bind the inference server privately.

```bash
vllm serve /models/pinned-qwen-base --served-model-name saaya-base \
  --host 127.0.0.1 --enable-lora --max-lora-rank 64 \
  --lora-modules saaya-adapter=/models/saaya-adapter \
  --tokenizer /models/saaya-adapter --chat-template /models/saaya-adapter/chat_template.jinja \
  --max-model-len 4096 --generation-config vllm
```

Expose the test host to FastAPI through an authenticated private HTTPS route ending in `/v1/chat/completions`. Configure `ACTIVITY_INFERENCE_URL` and `ACTIVITY_INFERENCE_TOKEN` in the local environment or ignored backend `.env`. From `saaya-backend`, run the paired benchmark once the host is available:

```powershell
.\.venv\Scripts\python.exe -B -m ml.evaluate_checkpoint_pair --base saaya-base --adapter saaya-adapter --output .local-adaption/checkpoint-paired-eval
```

This command checks the frozen-fixture SHA-256, runs both aliases through the existing optional checkpoint provider with identical requests and temperature zero, and writes per-case results and a summary. Review exact grounding, source IDs, timestamps, uncertainty and the Hindi/Hinglish cases. Schema and uncertainty-presence checks do not replace review of whether the uncertainty is substantively correct. A mocked end-to-end test completed all 12 requests and verified matching settings. No real inference scores exist yet. Cloudflare remains the default, and no paid host was provisioned. [vLLM LoRA serving](https://docs.vllm.ai/en/latest/features/lora/) · [vLLM model support](https://docs.vllm.ai/en/latest/models/supported_models/)

#### Raw AutoScientist import preflight

**Live result.** The validated SHA-256 file was uploaded once with raw processing as dataset `e36d2d36-6eea-4bd8-be5c-644717653891`. Adaption reported `succeeded` with exactly 1,034 rows. The exported `original_prompt` and `original_completion` pairs matched the local file exactly as a multiset and passed strict validation. The enhanced columns were empty, as expected for this import. The balance was 845 credits before and after. The ignored merge directory contains `raw-import-receipt.json` and `training-readiness.json`. Reuse this dataset ID for future training preparation.

The live recommendation for `Qwen/Qwen3.5-4B` with zero augmentation returned LoRA, one epoch, rank 16, alpha 32, all-linear targets, maximum supported batch, a 0.00005 learning rate, and a cosine schedule. The proposed run has one iteration and zero domain or general augmentation. Raw training can use the canonical mapping established by raw import, as in the official raw workflow. The recommendation returned neither price nor duration, and the public create API has no estimate mode. Adaption must provide a pre-launch quote for this exact dataset and recipe before training. No run, checkpoint, or trained-model endpoint exists for this dataset. The existing Cloudflare default and optional private checkpoint integration remain in place.

Run these commands from `saaya-backend`. Preflight verifies the pinned SHA-256, all 1,034 unique prompt/completion pairs, strict source grounding, and separation from the six frozen examples. It makes no network calls.

```powershell
.\.venv\Scripts\python.exe -B -m ml.raw_training_import
```

For an approved first-time upload of an equivalent pinned artifact, the commands are below. For the current artifact, skip the upload and use the recorded ID.

```powershell
.\.venv\Scripts\python.exe -B -m ml.raw_training_import --upload
.\.venv\Scripts\python.exe -B saaya_ml.py dataset-status --dataset <DATASET_ID> --online
.\.venv\Scripts\python.exe -B saaya_ml.py train-plan --dataset <DATASET_ID> --rows 1034 --online
```

The raw import maps `prompt` and `completion` to identically named source columns. It records the upload response's `dataset_id` and `status` in the ignored `raw-import-receipt.json`. An attempted receipt without a dataset ID requires reconciling the account's dataset list before retrying. A successful upload receipt can still be pending. Wait for `succeeded` and verify the remote count is 1,034 before training. The plan uses `Qwen/Qwen3.5-4B`, instruction SFT, LoRA, one iteration and no augmentation. The plan endpoint does not return a training quote. [Raw processing](https://docs.adaptionlabs.ai/autoscientist/run-on-non-adapted-data/)

After an approved run succeeds, stream and validate the best checkpoint with `python saaya_ml.py checkpoint --run <RUN_ID> --online --output .local-adaption/saaya-best-checkpoint.tgz`. To audit the same archive offline, use `python saaya_ml.py checkpoint --input .local-adaption/saaya-best-checkpoint.tgz`. The checks cover archive paths, the base model, a safetensors header and SHA-256. Before serving, verify the exact base revision and load the adapter in a compatible private runtime. Test the model against the frozen reports. Keep Cloudflare for media extraction and as the default synthesis provider. A future opt-in Activity rollout can use the existing consent-gated checkpoint adapter via `ACTIVITY_INFERENCE_URL`, `ACTIVITY_INFERENCE_TOKEN` and `ACTIVITY_INFERENCE_CHECKPOINT`; Incident analysis does not need to change. [Checkpoint archive](https://docs.adaptionlabs.ai/autoscientist/download-the-model/)

#### Completed current-account export and merged candidate

Adaption confirmed `succeeded` for dataset `5a997683-e5b6-4512-b04e-440cab666c83` and reported 1,250 rows. All 1,250 downloaded records have the `enhanced_prompt` and `enhanced_completion` columns. The unchanged JSONL SHA-256 is `a5e109144c1051a9c66993e2397dfd386a5e81ae0e11aa440c5365e34d6f4d8e`. This ID is distinct from the 800-row job.

The export supplied **338 accepted unique additions**, yielding **1,034 training rows**. There were 856 strict schema or grounding failures, 55 rows held for non-verbatim interpretation review, and one duplicate. No automated frozen scenario-group or lexical overlap was found. Legacy language labels were retained. For 278 rows with distinct evidence but reused administrative IDs, a stable replacement was derived from the dataset ID and export line, with both IDs logged. Evidence, quotes and source IDs were unchanged. The added rows cover 98 video, 108 audio, 116 note and 16 photo. Four have mixed Hindi/English labels and none contain Devanagari in their source text. The lexical check does not establish semantic independence, and the interpretation screen is conservative.

```powershell
python -m ml.validate_grounded_batch 5a997683-e5b6-4512-b04e-440cab666c83 .local-adaption/current-5a997683/generated.jsonl .local-adaption/current-5a997683/merged --expected-rows 1250 --legacy-labels --extractive-interpretations
```

Use `.local-adaption/current-5a997683/merged/prepared/train-sft.jsonl` from `saaya-backend`. The unchanged 696-row baseline and six frozen examples are verified by the SHA-256 values in `merged/validation-report.json`. The merged candidate clears the published row minimum. Upload and training remain pending approval.

#### Final original-only candidate

The follow-up export check on 2026-11-22 at 04:13 UTC found that both Adaption dataset endpoints still reported `running` for `baea35b3-2c70-479e-8541-02eb82b85fe3`. Neither reported a row count or error, and the export-link endpoint returned no links. The completed-export validation remains pending, with 696 verified training rows.

Once the provider reports `succeeded`, keep the downloaded original JSONL at `.local-adaption/grounded-v2-800/generated.jsonl` and run the existing merge command from `saaya-backend`. It now defaults to the 696-row `train-sft.jsonl` baseline and records the export, baseline and frozen-set SHA-256 hashes in the validation report. Use the provider-confirmed export row count for `--expected-rows` if it differs from 800. The new training file is written under the separate validation output directory.

The final pass reviewed all 555 previously invalid rows and recovered six with cosmetic differences between claim text and the exact cited quote. The combined dataset has **696** training rows and is **304 short** of 1,000. The audit contains a decision and failure categories for each of the 555 rows. The 549 remaining failures include 322 non-extractive claims, 35 source/quote/offset mismatches, 92 JSON failures, and 100 rows with field/schema errors. No conflicting offset, source ID or quote was replaced.

The candidate covers 415 recorded scenario groups and 476 abstentions. Evidence kinds are 227 video, 219 audio, 207 note, and 43 photo. Four rows are labeled mixed Hindi/English and no source contains Devanagari. The scenario separation checks catch group matches and lexical overlap. They cannot establish semantic independence. The original export, 690-row baseline and six frozen examples retained their hashes, and the final candidate passed strict validation.

```powershell
python -m ml.finalize_previous_export "$env:TEMP\saaya-previous-account-6efd95bd.jsonl" .local-adaption/primary-6efd95bd-final
```

The new artifact is `saaya-backend/.local-adaption/primary-6efd95bd-final/prepared/train-sft.jsonl`, alongside `summary.json` and `recovery-audit.jsonl` in the audit directory. The already submitted 800-row job `baea35b3-2c70-479e-8541-02eb82b85fe3` separately reported `running` with no row count or error. It was left alone and excluded. The estimate-only balance check returned 845 credits.

The current account catalog returned 16 SFT-capable models, including both `Qwen/Qwen3.5-2B` and `Qwen/Qwen3.5-4B` with LoRA and full tuning. Prefer 4B LoRA as the first structured-report benchmark after the row minimum is met. Use 2B LoRA as the smaller serving comparison and select between them using grounding and bilingual evaluation. No exact cost applies to the under-minimum candidate. AutoScientist create has no estimate-only mode. Review the dashboard quote for an eligible dataset before requesting approval. [AutoScientist model requirements](https://docs.adaptionlabs.ai/autoscientist/supported-models/) · [Adaption estimate availability](https://docs.adaptionlabs.ai/tools/mcp/)

#### Original-export re-audit

Use the original prior-account export for local training preparation. The separate 800-row job had already been submitted and debited 80 credits before the stop request. Its status, output and credits were not used for this re-audit.

The second pass re-read all 1,249 original rows and their prior outcomes. The separate candidate has **690 rows**, including the original 383, 225 previously schema-valid rows excluded for reused administrative IDs, and 82 formerly rejected rows. Four rows were excluded as duplicate normalized evidence and 555 still fail validation. The original export, baseline training files, prior decisions and six frozen evaluation examples retained their hashes.

The re-audit separated schema annotations from intact reports and sorted known claims by their existing source offsets, with unknown-offset slots fixed. Where distinct evidence reused an administrative row ID, the new ID was derived from the original export line. The lineage log records the old and new IDs. Evidence source IDs, quotes and timestamps were never inferred or changed. Existing strict validators passed on the final candidate. They test source and timestamp equality, attribution and known ordering. The frozen-set check covers shared group IDs and word overlap. It cannot rule out semantic overlap, and schema checks cannot establish that every interpretation is substantively correct. Only four candidate rows have mixed Hindi/English labels.

```powershell
python -m ml.reaudit_previous_export "$env:TEMP\saaya-previous-account-6efd95bd.jsonl" .local-adaption/primary-6efd95bd-reaudit
```

The output contains `prepared/train-sft.jsonl`, `summary.json` and a `row-audit.jsonl` entry for every original row. A read-only current-account catalog check returned 16 SFT-capable models, including Qwen 3.5 2B and 4B. Adaption's documented floor is 1,000 effective instruction rows across model sizes. The 690-row candidate is 310 short. Text augmentation can count toward that floor, but would add rows outside the requested original-only workflow. There is no applicable training quote for this under-minimum candidate. Keep Cloudflare as the current synthesis provider and use the existing source-linked validation. Adaption pretrained inference is a separately configurable comparison that requires neither this dataset size nor an AutoScientist run. [Supported models](https://docs.adaptionlabs.ai/autoscientist/supported-models/)

#### Proposed 800-row follow-up

The 383 accepted rows span 255 scenario groups: 126 video, 123 note, 105 audio, and 29 photo. There are 268 abstaining reports and only two rows labeled mixed Hindi/English. Among the 638 remaining rejections, original diagnostics include 319 invalid completion JSONs, 82 invalid prompt JSONs, 51 schema documents emitted as answers, 132 non-extractive reported or observed claims, 21 statements mislabeled as observations, 12 offset mismatches, eight missing quotes, and one unknown source. Categories can overlap. See the per-row audit for the remaining schema and chronology errors.

The proposed [Invent prompt](saaya-backend/ml/invent-grounded-v2.txt) replaces embedded schema definitions with explicit field contracts and a fictional example. It specifies exact quote, source and offset copying, distinct row IDs, shared scenario family IDs, and balanced language and modality targets. The runtime Evidence and Report schemas remain the validation authority. The provider accepts these requirements through the dataset prompt, so export validation is still required.

The SDK quoted 80 credits for the exact 800-row request using estimate-only mode, with 925 credits available. The local key was verified by reading the current-account dataset `5a997683-e5b6-4512-b04e-440cab666c83`. Use that account for local generation and training. Keep Render's synthesis provider on Cloudflare unless Adaption runtime use is enabled. If enabled, configure a dedicated key for the same current account through Render secrets. No secret was changed.

After export, validate both JSON objects and reapply strict schema, quote, source, timestamp, chronology, provenance and contact validators. Deduplicate against the existing 383 rows and check scenario families and lexical similarity against frozen evaluation. Review potential semantic overlaps, the actual Hindi/Hinglish content, category coverage, unsupported interpretations and responses to embedded instructions. Write new artifacts separately. At least 617 of the 800 generated rows (77.1%) must survive to reach 1,000. The previous batch yielded 383 of 1,249 (30.7%) after repair and deduplication, so the follow-up cannot guarantee the minimum.

Adaption accepted the approved 800-row request at an 80-credit quote and 925-credit starting balance. The new dataset ID is `baea35b3-2c70-479e-8541-02eb82b85fe3`. The receipt and latest provider status are stored locally under `saaya-backend/.local-adaption/grounded-v2-800/`. Once the provider reports success, download the JSONL to that directory and run the following command from `saaya-backend`.

```powershell
python -m ml.validate_grounded_batch baea35b3-2c70-479e-8541-02eb82b85fe3 .local-adaption/grounded-v2-800/generated.jsonl .local-adaption/grounded-v2-800/validation
```

The primary source is the completed previous-account Invent dataset `6efd95bd-33a0-41b9-8f3e-71dfbebdda32`. Its original JSONL is `%TEMP%\saaya-previous-account-6efd95bd.jsonl`. Adaption reported 1,249 rows and the export contains 1,249. The original was read without modification, and its SHA-256 before and after preparation was `7bebb565202c52c2bc9406449c891344bbe1f29049c8ef062416f9e7ed97eacb`. Older recovery notes below describe the job before Adaption finished it.

| Check | Rows |
|---|---:|
| Strict initial pass | 191 |
| First-pass rejection | 1,058 |
| Recovered and revalidated | 420 |
| Rejected after safe repairs | 638 |
| Duplicate candidates removed | 228 |
| Usable training rows | **383** |

First-pass rejection categories were 601 JSON decoding errors, 134 schema errors, and 323 other validator errors. Diagnostics can overlap. They include 579 invalid completion fields, 82 invalid prompt fields, 51 responses carrying schema-definition fields, 166 transcript or note claims presented as observations, 132 extract mismatches, 12 source timestamp mismatches, eight missing source quotes, one unknown source reference, and seven chronology or abstention failures. The audit also records extra fields, invalid evidence/source types and malformed identifiers. Rows that fail decoding cannot be audited for deeper missing fields.

Repairs only unwrap a single JSON fence, remove prompt-level embedded output/schema fields, normalize whitespace when quote text is otherwise identical, or reclassify an exact note/transcript extract as reported. Original evidence, source identifiers and times are preserved. Malformed structures, unverifiable paraphrases, mismatched offsets and unknown references remain rejected. The strict and repaired candidates were checked again, with the original 191 rows prioritized during deduplication. Of 228 exclusions at deduplication, 226 reused a row ID and two repeated normalized evidence. Reused IDs can also represent conflicting variants, so these were excluded without assigning new IDs.

The usable labels were 216 `English`, 165 `en`, and two `en-Hi`. Labels do not establish actual language content. This is weak evidence of Hindi/Hinglish coverage. The six frozen cases in `saaya-backend/ml/heldout.jsonl` were kept separate. No overlap was detected by the existing group, exact-token and lexical near-duplicate checks. Semantic leakage across paraphrases or translations and factual entailment of interpretations still require human review.

The 383 usable rows fall **617 rows short** of AutoScientist's 1,000-row effective minimum for the selected workflow. These local artifacts are the primary candidate pool for future preparation. No adaptation, augmentation or training was submitted.

```powershell
# Run from saaya-backend
python -B -m ml.audit_previous_export "$env:TEMP\saaya-previous-account-6efd95bd.jsonl" .local-adaption/primary-6efd95bd
```

The ignored output directory contains `strict-initial.jsonl`, `row-decisions.jsonl`, `audit-summary.json`, and `prepared/train-sft.jsonl`. The frozen benchmark stays in its existing file. No new evaluation examples are drawn from the primary training pool.

The current account's 1,250-row job is `5a997683-e5b6-4512-b04e-440cab666c83`. Use the following bounded recovery command from `saaya-backend`. It only reads the existing job. On success it downloads UTF-8 JSONL and validates the row count before creating local splits.

```powershell
python saaya_ml.py recover --dataset 5a997683-e5b6-4512-b04e-440cab666c83 --expected-rows 1250 --holdouts ml/heldout.jsonl --output "$env:TEMP\saaya-adaption-new-account-1250" --online --wait-seconds 150
python saaya_ml.py adapt --dataset TRAIN_DATASET_ID --rows VALIDATED_TRAIN_ROWS
python saaya_ml.py train-plan --dataset ADAPTED_DATASET_ID --rows VALIDATED_TRAIN_ROWS
```

The last two commands are local configuration templates. Replace the placeholders after validation and omit online and spend flags to print the templates. AutoScientist requires at least 1,000 validated training rows. The split manifest reports language counts as labeled in the export, duplicate and schema rejections, and potential contact patterns. Synthetic provenance and pattern checks support review. They cannot establish that every generated person or place is fictional. Existing evaluation fixtures are checked for overlaps and remain separate.

Adaption accepted a 1,250-row Invent request at a 125-credit estimate against a balance of about 1,050 credits. Dataset ID `6efd95bd-33a0-41b9-8f3e-71dfbebdda32`. The balance read after submission and inference was about 925 credits. The provider last reported `running`, with no row count, progress or error, after two timed polling windows. Check its latest state with `python saaya_ml.py dataset-status --dataset 6efd95bd-33a0-41b9-8f3e-71dfbebdda32 --online` before downloading or preparing any training data. Adaptive Data and AutoScientist have no submitted run for this dataset.

On recovery, the same credentials could read the job, but the documented download returned HTTP 422 with “No run has started on this dataset yet.” No published export links existed. The status still reported `running`; the documented Invent flow downloads after generation, so the download error's generic adaptation suggestion should not be used to start a new job on this record. Ask Adaption support to reconcile the status if it persists. The local validator accepts Adaption's documented `enhanced_prompt` and `enhanced_completion` export columns.

The initial `gemma-4-26b-a4b-it` transcript response included Markdown fencing and treated a transcript tag as a direct observation. After tightening the instructions and accepting a single JSON fence, a live smoke test returned a valid report with a reported Hinglish quotation, `source-01`, a null offset, explicit uncertainties and abstention.

The six-case live Adaption benchmark returned valid schemas, source references, timestamp checks, and nonempty uncertainty in all six cases. The grounding proxy flagged 0 of 7 claims. Abstention matched 3 of 6 case labels because the model abstained in every case. The prompt-injection case reproduced a forbidden marker. One of two Hinglish cases and two of six overall passed all checks. These are small-sample results. The benchmark reused the smoke case, and the grounding proxy checks exact quotation and source category rather than semantic entailment. Cloudflare and trained-model scores require a reachable configured Cloudflare endpoint and an actual trained checkpoint, respectively.

vLLM documents Qwen 3.5 model-family and LoRA serving support. A compatible private vLLM host is a candidate for the eventual exported artifact. Confirm the exact architecture, adapter, base revision and configured alias before enabling the checkpoint provider. No hosting was provisioned. [vLLM supported models](https://docs.vllm.ai/en/latest/models/supported_models/)

## Integration files

- Backend runtime: `saaya-backend/app/evidence_intelligence.py`, `saaya-backend/app/activity_adaption.py`, `saaya-backend/app/routes/activity.py`, `saaya-backend/requirements.txt`, `saaya-backend/.env.example`.
- ML and tests: `saaya-backend/saaya_ml.py`, `saaya-backend/ml/fixtures.jsonl`, `saaya-backend/ml/heldout.jsonl`, `saaya-backend/tests/test_evidence_intelligence.py`, `saaya-backend/tests/test_activity.py`.
- Android Activity: `app/src/main/java/com/project/saaya/data/remote/ActivityEvidenceApi.kt`, `app/src/main/java/com/project/saaya/data/repository/ActivityEvidenceRepository.kt`, `app/src/main/java/com/project/saaya/data/repository/ActivityAiReport.kt`, `app/src/main/java/com/project/saaya/ui/screens/ActivityScreen.kt`.

Official references: [Invent](https://docs.adaptionlabs.ai/adaptive-data/invent-a-dataset/) · [Adaptive Data](https://docs.adaptionlabs.ai/adaptive-data-quickstart/) · [AutoScientist](https://docs.adaptionlabs.ai/autoscientist-quickstart/) · [Training models](https://docs.adaptionlabs.ai/autoscientist/supported-models/) · [Python SDK](https://docs.adaptionlabs.ai/api/python/) · [Responses API](https://docs.adaptionlabs.ai/api/resources/responses/methods/create) · [Hosted models](https://docs.adaptionlabs.ai/inference-stacks/models/) · [Checkpoint export](https://docs.adaptionlabs.ai/autoscientist/download-the-model)
