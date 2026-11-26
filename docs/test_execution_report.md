# FieldCapture test execution report

## Summary

- Fixture cases discovered: **37**, with no duplicate IDs.
- Image-path references: **14** (12 unique files); **0 exist** in this workspace.
- Automated test methods discovered: **18** (14 Kotlin/JUnit, 4 Node).
- Tests passed: **4** (Node receiver).
- Tests failed: **0 executed tests**.
- Tests blocked: **14 Kotlin/JUnit tests**; Android test execution could not start.
- Fixture cases executed: **0**. The JSON file is test data, not a runnable test harness.
- Python tests/source: **none**. This project has no Python sources or `requirements.txt`.
- AI field-level accuracy: **not measurable** without the labelled image files and an executable Android environment.

## Environment and commands

| Command/check | Result |
|---|---|
| `cd server; npm test` | **Passed**: 4 tests, 0 failures, 0 skipped. |
| `cd server; node --check src/server.js` | **Passed**. |
| `cd server; node --check test/server.test.js` | **Passed**. |
| Parse `fieldcapture_test_cases.json`, `schema/job-record.schema.json`, and `schema/line-item-catalog.json` as JSON | **Passed**. This confirms JSON syntax, not JSON Schema instance validation. |
| `git diff --check` | **Passed**; Git emitted only an existing line-ending warning for the already-modified `.gitignore`. |
| `.\gradlew.bat :app:testDebugUnitTest` | **Blocked**: no checked-in Gradle wrapper. System Gradle is also unavailable. |
| Android build / instrumentation tests | **Blocked**: no Android SDK, emulator, or connected device. Kotlin unit tests were not run. |
| Python syntax/import checks or pytest | **Not applicable**: no Python source, Python test suite, or `requirements.txt` in this project. |

The JDK 17 and Node.js 24 runtimes are present. The Node receiver requires Node 20+, which is satisfied. There is no `local.properties`, test image directory, or configured device/hosted AI credential in the project. DAT placeholders are documented in `local.properties.example`; the receiver's optional token is not needed for its local default configuration.

## Fixture inventory

The original fixture is `fieldcapture_test_cases.json`. All rows below were reviewed, but none were executed by a fixture runner. The app has no Python/backend test harness that consumes this file.

| ID | Input | Expected output and fixture assertions | Execution |
|---|---|---|---|
| VC-001 | Voice: `Capture nameplate` | `CAPTURE_NAMEPLATE`, `READY_FOR_CAPTURE`. | Not run; Android tests blocked. |
| VC-002 | Voice: `capture damage kitchen wall` | `CAPTURE_DAMAGE`, room `Kitchen`, surface `Wall`, ready to capture. | Not run; Android tests blocked. |
| VC-003 | Voice: `capture damage bedroom ceiling` | Damage command with room `Bedroom`, surface `Ceiling`, ready to capture. | Not run; Android tests blocked. |
| VC-004 | Voice: `note: soft subfloor near the bathroom entrance` | `ADD_NOTE`; preserve note text after prefix; `SAVED`. | Not run; Android tests blocked. |
| VC-005 | Voice: `hello assistant` | `UNKNOWN`, `UNSUPPORTED_COMMAND`, prescribed help message. | Not run; Android tests blocked. |
| VC-006 | Voice: `capture damage` | `CAPTURE_DAMAGE`, `NEEDS_DETAILS`; missing fields `room` and `surface`. | Not run; Android tests blocked. |
| VC-007 | Voice: empty text | `UNKNOWN`, `EMPTY_INPUT`, “Please repeat the command.” | Not run; Android tests blocked. |
| VC-008 | Voice: `capture damage living room floor` | Damage command with room `Living Room`, surface `Floor`, ready to capture. | Not run; Android tests blocked. |
| IQ-001 | `test_data/nameplates/lg_clear.jpg` | Accept; blur, lighting, framing pass; no retake. | Blocked: image absent. |
| IQ-002 | `test_data/nameplates/nameplate_blurry.jpg` | Retake; blur fails; prescribed blur guidance. | Blocked: image absent. |
| IQ-003 | `test_data/low_light/dark_nameplate.jpg` | Retake; lighting fails; prescribed dark-image guidance. | Blocked: image absent. |
| IQ-004 | `test_data/quality/overexposed.jpg` | Retake; exposure fails. | Blocked: image absent. |
| IQ-005 | `test_data/quality/subject_too_far.jpg` | Retake; framing fails; subject-too-small guidance. | Blocked: image absent. |
| IQ-006 | `test_data/damage/kitchen_water_damage.jpg` | Accept clear damage image; no retake. | Blocked: image absent. |
| NP-001 | `test_data/nameplates/lg_clear.jpg` | LG / WMX1234 / SN987654 / 2023-06; confidence minima 0.8, 0.8, 0.8, 0.75; success. | Blocked: image absent; no measured extraction. |
| NP-002 | `test_data/nameplates/date_missing.jpg` | Samsung / WF80 / SS112233; date and its confidence null; success with missing fields. | Blocked: image absent; no measured extraction. |
| NP-003 | `test_data/nameplates/serial_obscured.jpg` | Whirlpool; serial null or explicitly uncertain/review-required; do not fabricate it. | Blocked: image absent; no measured extraction. |
| NP-004 | `test_data/nameplates/rotated_readable.jpg` | LG / A100; success. | Blocked: image absent; no measured extraction. |
| DM-001 | `test_data/damage/kitchen_water_damage.jpg`; Kitchen / Wall context | Water Damage with visible-water-stain description; success. | Blocked: image absent; no visual damage classifier is implemented. |
| DM-002 | `test_data/damage/bedroom_ceiling_crack.jpg`; Bedroom / Ceiling | Damage type Crack; success. | Blocked: image absent; no visual damage classifier is implemented. |
| DM-003 | `test_data/damage/bathroom_mold.jpg`; Bathroom / Wall | Damage type Mold; success. | Blocked: image absent; no visual damage classifier is implemented. |
| DM-004 | `test_data/damage/no_damage.jpg`; Living Room / Wall | Damage type NONE; success. | Blocked: image absent; no visual damage classifier is implemented. |
| NT-001 | Voice: `note: leaking sink in kitchen` | `ADD_NOTE`; preserve `leaking sink in kitchen`. | Not run; Android tests blocked. |
| NT-002 | Voice: `note: possible water damage, needs inspection` | Preserve “possible”; do not add a confirmed diagnosis. | Not run; Android tests blocked. |
| CF-001 | Model fields LG (0.98), WMX1234 (0.91) | Every non-null confidence is in [0, 1]. | Not run; Android tests blocked. |
| CF-002 | Manufacture date value/confidence null | Preserve both as null; do not guess. | Not run; Android tests blocked. |
| JB-001 | Job ID `JOB-TEST-001`, nameplate, damage, note | Preserve inputs; expected `COMPLETED`, all three content groups, `PENDING`; validate against project schema. | Not run; fixture shape conflicts with project schema (details below). |
| JB-002 | Unclassified structural issue; catalogue `WTR-001`, `FLR-001` | No estimate codes; require manual review. | Not run; conflicts with the documented and unit-tested WTR-MAP investigation fallback. |
| OF-001 | Offline save for `JOB-TEST-002` | Local save succeeds; sync `PENDING`; retry count 0. | Not run; Android storage not executable here. |
| OF-002 | Online, `JOB-TEST-002`, HTTP 200 | Sync status `SYNCED`. | Not run; Android worker not executable here. |
| OF-003 | Online, `JOB-TEST-003`, HTTP 500 | Remain `PENDING`; retry scheduled. | Not run; Android worker not executable here. |
| OF-004 | `JOB-TEST-004`, two uploads, matching idempotency key | One server job; no duplicate. | Related receiver idempotency is covered by a passing Node test; fixture row itself was not run. |
| SDK-001 | Initialized, registered, permissions granted; start | Session `ACTIVE`. | Blocked: no Android runtime or DAT device test. |
| SDK-002 | Initialized/registered, permission denied; start | `NOT_STARTED`, `PERMISSION_DENIED`. | Blocked: no Android runtime or DAT device test. |
| SDK-003 | Active session; pause | Session `PAUSED`. | Blocked: no Android runtime or DAT device test. |
| SDK-004 | Paused session; resume | Session `ACTIVE`. | Blocked: no Android runtime or DAT device test. |
| SDK-005 | Active session, device disconnected | Disconnected; recovery required; no data loss. | Blocked: no Android runtime or DAT device test. |

All 14 image references (12 distinct paths) are missing. Consequently, the fixture's image quality, nameplate extraction, and damage-classification outcomes cannot be measured. Synthetic bitmap tests exercise heuristics only and are not represented as fixture-image or field-accuracy results.

## Bugs fixed and tests added

1. **Empty and incomplete voice input were indistinguishable from unsupported commands.** The parser now returns explicit empty and damage-needs-details results; the view model gives fixture-aligned prompts, and unsupported commands use the fixture help message. Room/surface labels are normalized to title case, matching the fixture's expected values. Focused Kotlin parser cases were added.
2. **Exposure was not checked.** The quality analyzer now rejects frames when more than half of sampled pixels are clipped highlights (grayscale >= 250), and emits an `overexposed` flag. Synthetic overexposure and small-subject framing tests were added. This is a provisional threshold, not calibrated against real frames.
3. **Unobserved fields were represented with confidence `0.0`.** `ConfidenceValue` now defaults to null confidence, observed confidence remains range-checked, OCR adjustment preserves null, and the JSON Schema allows null confidence for missing fields. Focused Kotlin tests were added.

### Fixture and implementation conflicts left explicit

- JB-001 expects `job_id`, `COMPLETED`, `nameplates`, `damages`, `notes`, and `sync_status`; the checked-in schema instead requires `schemaVersion`, UUID `jobId`, `createdAt`, draft/reviewed status, `observations`, `evidence`, and `draftLineItems`. The fixture's expected object cannot validate against that schema as written.
- JB-002 expects no code for an unclassified issue. The current documented product behavior and `LineItemCatalogTest` deliberately create review-required `WTR-MAP` investigation work for unclassified damage. I kept that existing behavior rather than silently changing the product contract.
- DM-001 through DM-004 expect visual classification. The implementation explicitly has no trained visual damage classifier; it leaves visual damage unclassified until a technician describes it. These fixture expectations are not supported by the current feature set.
- The optional Node receiver validates key payload components, line-item codes, and evidence hashes, but this run did not perform full JSON Schema validation of an Android-generated record.

## Files changed for this task

- `README.md`
- `app/src/main/java/com/fieldcapture/FieldCaptureViewModel.kt`
- `app/src/main/java/com/fieldcapture/capture/CaptureQualityAnalyzer.kt`
- `app/src/main/java/com/fieldcapture/data/InspectionExtractor.kt`
- `app/src/main/java/com/fieldcapture/data/JobRecord.kt`
- `app/src/main/java/com/fieldcapture/domain/VoiceCommandParser.kt`
- `app/src/test/java/com/fieldcapture/capture/CaptureQualityAnalyzerTest.kt`
- `app/src/test/java/com/fieldcapture/data/ConfidenceValueTest.kt` (new)
- `app/src/test/java/com/fieldcapture/domain/VoiceCommandParserTest.kt`
- `docs/requirement-checklist.md`
- `schema/job-record.schema.json`
- `docs/test_execution_report.md` (this report)

## Remaining verification

- Run all 14 Kotlin tests and an Android debug build once a Gradle wrapper/system Gradle and Android SDK are available.
- Supply owner-permitted labelled images before reporting nameplate accuracy, damage-classification accuracy, or real-scene quality-gate rates.
- Decide whether JB-001/JB-002 or the current schema/catalog behavior is the source of truth before writing fixture assertions for those cases.
- Exercise offline persistence, WorkManager retry, and DAT lifecycle/recovery on an Android emulator or device. The current Node tests verify receiver idempotency only, not Android upload scheduling or wearable SDK lifecycle.
