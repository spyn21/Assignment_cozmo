# FieldCapture – Intelligent Property Inspection System

FieldCapture is an Android prototype for turning a property walk-through into a reviewable job record. It integrates Meta's Wearables Device Access Toolkit (DAT) and Mock Device Kit, gates still captures on local image-quality heuristics, extracts appliance text on-device, structures voice notes, drafts conservative estimate codes, and keeps job/evidence files locally until an optional sync receiver is reachable.

> **Verification status:** the Node receiver tests and clean-checkout backend health check pass. Android source has not yet been built in the current environment because the Android SDK is not installed; Meta DAT hardware integration has not been exercised. There are no authentic scene frames, real walk-through records, accuracy numbers, or demo video in this repository. See [the requirement checklist](docs/requirement-checklist.md) and [evaluation report](evaluation/README.md).

## What works in the implementation

- **DAT/Mock Device Kit:** enable and pair a simulated Ray-Ban Meta; use the phone's rear camera as its feed; start, observe, pause, resume, stop, and bounded-reconnect sessions.
- **Voice:** `capture nameplate`, `capture damage [room] [surface]`, `note: [free text]`, and `retake`. Real-glasses speech uses DAT's experimental Speech capability if enabled and permitted. In mock mode the app explains that the mock feed has no audio and offers the phone microphone as fallback. Phone recognizer behavior depends on Android's installed speech service and may not be offline.
- **Capture quality:** local mean luminance, clipped-highlight share, Laplacian variance, and edge coverage trigger retake prompts before an image is persisted. Measurements and flags travel with accepted evidence; thresholds remain provisional.
- **Extraction:** bundled ML Kit OCR proposes make/model/serial/date from nameplates; typed values include source and confidence and require verification. Room/surface comes from the explicit voice command. Damage type can be recorded from a technician note. Unknown physical size stays unknown until dimensions are stated.
- **Offline and sync:** each accepted JPEG and updated versioned job record is atomically saved in private app storage. A WorkManager job waits for connectivity and retries transient failures. The optional local receiver verifies evidence hashes and line-item codes and deduplicates on job ID.
- **Estimate drafts:** 12 user-defined codes. Unclassified damage creates a moisture-investigation item, not an unsupported demolition estimate; every draft requires human review.

The app does not call a hosted vision/LLM API. That avoids sending private indoor images to an unconfigured service and makes external inference cost **$0 per job** by design. Device latency and accuracy have not been measured.

## Architecture

```mermaid
flowchart LR
    Tech[Technician voice / controls] --> App[Android Compose app]
    Phone[Phone camera + mic in mock mode] --> Mock[DAT Mock Device Kit]
    Glasses[Meta glasses] --> DAT[DAT registration / session / camera / speech]
    Mock --> DAT
    DAT --> Capture[Capture coordinator]
    Capture --> Gate[On-device quality gate]
    Gate --> OCR[Bundled ML Kit OCR]
    Gate --> Evidence[Atomic local evidence store]
    OCR --> Record[Versioned job JSON + confidence]
    Tech --> Parse[Command and note parser]
    Parse --> Record
    Record --> Lines[12-code review-required drafts]
    Evidence --> Outbox[On-device pending outbox]
    Lines --> Outbox
    Outbox --> Worker[WorkManager: connected network only]
    Worker --> API[Optional authenticated Node receiver]
    API --> Disk[Atomic JSON and JPEG files]
```

### Data and lifecycle boundaries

- DAT owns registration, wearer permissions, device session states, camera stream, and (where enabled) glasses ASR.
- The app owns the local quality check, OCR post-processing, command parsing, typed job model, confidence provenance, and private durable queue.
- The sync receiver is an optional local development service, not a cloud deployment. It binds to loopback by default. A non-loopback bind requires a bearer token.
- The Android SDK's `STARTED` state is not camera readiness: the app waits for the stream to start. A terminal session stop creates a new session on reconnect.
- Confidence is a heuristic provenance score, **not calibrated probability**.

## Technology

- Android / Kotlin 2.2.21 / Jetpack Compose
- Gradle Wrapper 8.13; Android Gradle Plugin 8.11.1; JDK 17
- Meta Wearables DAT + Mock Device Kit 1.1.0 (Maven Central)
- Bundled on-device ML Kit Text Recognition 16.0.1
- AndroidX WorkManager 2.11.1; Kotlin serialization 1.9.0
- Optional sync receiver: Node.js built-in `http`, no runtime packages

## Setup

### Android app

Prerequisites: Android Studio (or JDK 17+, Android SDK command-line tools), Android SDK Platform 35, and an Android 10+ phone for device use. Meta's SDK requires Kotlin 2.2+; DAT dependencies are resolved from Maven Central. From the repository root, enter the project directory:

```powershell
Set-Location 'new projects\cozmo ai'
Copy-Item .\local.properties.example .\local.properties
```

`local.properties` is optional for the Developer Mode defaults. Set the DAT values from Meta's developer setup only when needed; never commit production credentials. Android Studio can open this project directory and use the checked-in wrapper. Build and test from PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

On macOS/Linux, use `bash ./gradlew :app:testDebugUnitTest :app:assembleDebug`. The wrapper downloads the pinned Gradle 8.13 distribution and verifies its SHA-256. Install Android SDK Platform 35 in Android Studio's SDK Manager first. The resulting debug APK is under `app/build/outputs/apk/debug/`.

To run on a phone, grant camera and Bluetooth permissions when pairing Mock Device Kit. **Pair mock glasses** selects the live rear phone-camera feed. Choose **Start walk** and grant DAT camera permission. In mock mode, select **Enable phone mic** and grant `RECORD_AUDIO`; mock glasses do not provide audio. Real-glasses Speech is experimental and may require a beta/development release channel and DAT microphone permission. DAT registration and device behavior require Meta's app/account and compatible hardware; CI does not verify them.

### Optional offline-to-local sync

The API persists jobs and JPEG evidence under `server/data/`. It has no database service or third-party dependency.

```powershell
cd server
npm test
$env:HOST = "127.0.0.1"
$env:PORT = "3000"
npm start
```

For Android Emulator, set `fieldcapture_sync_url=http://10.0.2.2:3000/api` in local `local.properties`. For a physical phone, bind to the PC's LAN interface and use the PC's LAN IP:

```powershell
$env:HOST = "0.0.0.0"
$env:SYNC_TOKEN = (node -e "console.log(require('node:crypto').randomBytes(32).toString('hex'))")
npm start
```

For `.env` setup, from the project directory run `Copy-Item .\.env.example .\server\.env` and set `HOST`, `PORT`, and a strong `SYNC_TOKEN` in `server/.env`. The receiver reads `.env` from its current working directory, so start it from `server/`. Set `fieldcapture_sync_url=http://<PC-LAN-IP>:3000/api` and the same `fieldcapture_sync_token` in `local.properties`. Rebuild/reinstall. Do not expose this prototype's plain-HTTP endpoint to the public internet. The mobile app retains local copies after sync.

### API reference

The receiver has no database and stores records as JSON and evidence JPEGs under `server/data/` (ignored by Git). The default bind is loopback-only at `127.0.0.1:3000`. If `SYNC_TOKEN` is configured, send `Authorization: Bearer <token>` on every `/api` route.

| Method and path | Purpose | Successful response |
|---|---|---|
| `GET /health` | Liveness/readiness check; no token required. | `200` JSON `{ "ok": true, "service": "fieldcapture-sync" }` |
| `POST /api/jobs` | Store a job record and its base64 evidence attachments. Requires `Content-Type: application/json` and `Idempotency-Key` equal to `job.jobId`. | `201` for first storage; `200` with `alreadyStored: true` for a duplicate job ID. |
| `GET /api/jobs` | List stored job records. | `200` JSON `{ "jobs": [...] }` |
| `GET /api/evidence/{jobId}/{fileName}` | Retrieve evidence belonging to a stored job. | `200` JPEG bytes. |

POST body shape: `{ "job": <job record>, "evidence": [{ "id", "fileName", "mimeType", "sha256", "base64" }] }`. The receiver checks schema version, IDs, line-item codes, attachment membership, and evidence hashes. It is a small development receiver, not a production API or a full JSON Schema validator. Invalid JSON/content type, authentication failures, and invalid records return 400/401/413/415/422 responses; transient server errors can be retried by the Android worker.

## Commands and output

- `capture nameplate`
- `capture damage kitchen, north wall` (room and surface separated by comma; the final surface can also be spoken without a comma)
- `note: subfloor soft by the cabinet`
- `retake`

Each job follows [the versioned schema](schema/job-record.schema.json). Line-item definitions are in [the catalog](schema/line-item-catalog.json). A note can supply dimensions such as “2 by 3 feet”; without an explicit scale or spoken measurement, the app does not claim square footage.

## Verification

The Node receiver requires Node.js 20+ and has no third-party runtime dependencies. From the project directory, run:

```powershell
Set-Location .\server
npm test
```

Kotlin unit tests cover command parsing, line-item conservatism, and synthetic quality-gate fixtures:

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

From the project directory, validate the fixture, schemas, and server package manifest with Node:

```powershell
node -e "for (const f of ['fieldcapture_test_cases.json','schema/job-record.schema.json','schema/line-item-catalog.json','server/package.json']) JSON.parse(require('node:fs').readFileSync(f,'utf8')); console.log('JSON valid')"
```

These are not a substitute for the assignment's real-frame evaluation. The evaluation manifest is intentionally header-only until actual owner-permitted captures and ground truth exist. See [collection instructions](evaluation/README.md). The repository-root GitHub Actions workflow is configured to run JSON/Python checks, the Node tests, and Android unit/build tasks on changes to this project. A GitHub-hosted workflow run has not yet been observed.

## Project layout

```text
app/                  Android app, DAT integration, capture, local outbox, tests
docs/                 demo script, research memo, interview notes, checklist
evaluation/           real-frame manifest and evaluation protocol
schema/               job JSON Schema and 12-code catalog
samples/              instructions for real walk-through JSON exports
server/               optional idempotent local sync receiver and Node tests
gradle/               version catalog
```

## Research, assumptions, and limitations

- DAT is documented for Android 10+; the current official Android sample uses DAT 1.1.0. Mock Device Kit simulates registration, permissions, device states, and a camera feed, but mock-phone audio is not glasses audio.
- Quality thresholds (`mean luminance 45`, clipped-pixel share `0.5`, Laplacian variance `90`, edge coverage `0.012`, center-edge share `0.12`) are provisional engineering heuristics, not tuned/measured on real scenes. A blank but valid wall can be rejected; a false accept is possible.
- Text recognition is OCR plus conservative regex extraction, not manufacturer-specific label understanding. OCR candidates can be wrong and must be checked.
- Damage type is not inferred by a trained visual model. It is unknown until described in a note. Metric size is not inferable from a monocular image without scale/depth; technician-stated dimensions are not independently validated.
- No line-item price book, tax, scope approval, cloud identity, TLS, or production back-office service is included.
- DAT speech is experimental and release-channel dependent. Phone speech services may need network even though offline preference is requested.
- Android build, hardware session, real capture evaluation, sync on a phone, demo recording, and three real sample jobs remain manual verification tasks here.

## Demo and review deliverables

- [Walk-through script](docs/demo_script.md) — a procedure only; no demo has been recorded.
- [Research memo](docs/research_memo.md)
- [Interview questions](docs/interview_questions.md)
- [Evaluation report and capture protocol](evaluation/README.md)
- [Requirement checklist](docs/requirement-checklist.md)
- [GitHub and deployment readiness report](docs/github_readiness_report.md)
- [Real sample JSON status](samples/README.md)

## AI tool disclosure

GitHub Copilot in VS Code was used to inspect the official DAT Android documentation/sample repository, implement the app and receiver, and draft tests and technical documentation. SDK signatures and behavior were cross-checked against Meta's public Android repository and developer documentation linked in the research memo. No private customer data or API secrets were provided.

## Two-week improvements

Capture and annotate the genuine 40+ frame dataset first; calibrate per-field confidence and image-quality thresholds on a scene-separated split; run instrumented Mock Device Kit lifecycle tests on an Android phone; test disconnect/reconnect and offline sync under airplane-mode toggles; then evaluate an opt-in, consented damage classifier and a calibrated physical scale reference. Add TLS/authenticated back-office sync before anything beyond a trusted development LAN.
