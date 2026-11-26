# FieldCapture GitHub and deployment readiness report

**Audit date:** 2026-11-26  
**Overall readiness: NOT READY for a verified Android release.** The Node backend is reproducible and passes its tests. The Android build and unit tests are configured for local use and CI, but a build cannot be verified in this environment because the Android SDK is absent. No GitHub Actions run or real Meta DAT device test has been performed.

## Project structure and architecture

- **Android frontend:** Kotlin 2.2.21 and Jetpack Compose, under `app/`.
- **Device SDK:** Meta Wearables DAT and Mock Device Kit 1.1.0; camera, speech, permissions, session lifecycle, and recovery are implemented in app code. No compatible glasses/device was available, so integration is not certified.
- **Local AI/OCR:** bundled ML Kit Text Recognition; there is no hosted model/API, model-weight file, or AI credential.
- **Backend:** optional Node.js 20+ HTTP receiver in `server/`; it uses Node built-ins and has no package dependencies.
- **Persistence:** Android private files for offline jobs/evidence; the receiver stores JSON/JPEG files in ignored `server/data/`. There is no database service or migration system.
- **Contracts:** JSON Schema and the line-item catalog are under `schema/`.
- **Python:** no Python source, backend, `requirements.txt`, or pytest suite exists.
- **Tests:** 4 Node tests pass; 14 Kotlin/JUnit tests are present but were not executed here. The JSON fixture has 37 cases but is not connected to a fixture runner.

## Reproducibility and installation results

| Area | Result |
|---|---|
| Clean checkout simulation | Archived committed `HEAD` into a temporary directory, with no `.env` or `local.properties`; backend tests passed and `/health` returned HTTP 200. This is the committed baseline, before this audit's uncommitted changes. |
| Node dependencies | None to install. `npm test` passed 4/4. Node 24 was used; project requires Node >=20. |
| Python | No Python source/dependency manifest exists; Python compile step reports zero source files. |
| JSON | All 6 JSON files currently present parse successfully. The CI check validates JSON syntax, not instances against JSON Schema. |
| Gradle wrapper | Added Gradle 8.13 wrapper files and SHA-256 pin. Wrapper fetched and verified the official distribution successfully. |
| Android build/tests | Attempted `.\gradlew.bat --no-daemon :app:testDebugUnitTest :app:assembleDebug`. Gradle failed during task dependency configuration: **“SDK location not found. Define a valid SDK location with an ANDROID_HOME environment variable or by setting the sdk.dir path in your project's local properties file.”** No Kotlin compilation, Android build, or JUnit test ran. |
| API startup/config | In the clean archive with no config, the local receiver health endpoint returned `200 {"ok":true,"service":"fieldcapture-sync"}`. Server defaults to loopback; non-loopback binding requires `SYNC_TOKEN`. |
| Meta DAT / hardware | Not tested. Requires Meta account/setup, permissions, compatible Android device, and/or glasses. |
| GitHub Actions | Workflow authored, but it has not run on GitHub. |

### Commands executed

- `npm test` from `new projects/cozmo ai/server` - **4 passed, 0 failed**.
- `node --check src/server.js` and `node --check test/server.test.js` - **passed**.
- `git archive HEAD ...` followed by `npm test` in the temporary archive - **4 passed, 0 failed**.
- Clean-archive health request - **HTTP 200**.
- PowerShell JSON parsing of every `.json` file currently present - **6 valid**.
- CI-equivalent JSON/Python check - **6 valid JSON files, 0 Python sources**; no Python compile/import test could exercise project code.
- `.\gradlew.bat --version` - **passed**, Gradle 8.13 on JDK 17.
- `.\gradlew.bat --no-daemon :app:testDebugUnitTest :app:assembleDebug` - **blocked at Android SDK discovery** as quoted above.
- Local Markdown link scan - **10 Markdown files checked, no missing local links**.
- `git diff --check` - **passed**; Git printed line-ending conversion notices, but no whitespace errors.
- Targeted secret-pattern scan - **no matches** in project files. `.env` and `local.properties` are absent; examples contain placeholders only.

## GitHub readiness and security

- FieldCapture source/build files are tracked by the repository. The project is nested at `new projects/cozmo ai/` in the multi-project `spyn21/vscode` repository; a repository-root README now points developers to the project README.
- Added root `.github/workflows/ci.yml`, scoped to FieldCapture changes, with read-only `contents` permission and no secrets. It validates JSON and Python syntax, runs Node tests, and configures JDK 17 / Android SDK 35 / Gradle-wrapper Android unit tests and debug assembly.
- Expanded the project `.gitignore` for Gradle/Kotlin build caches, Python caches/virtual environments, logs, local env files, APK/AAB outputs, local properties, server data, and temporary test-run data. `.env.example` remains trackable.
- Added `.gitattributes` to keep wrapper shell scripts LF and Windows batch scripts CRLF.
- `.env.example` contains only `HOST`, `PORT`, and an empty `SYNC_TOKEN`. `local.properties.example` documents DAT placeholders and optional sync settings; no real token/client secret was found.
- No large tracked project assets (>5 MiB) were found, so Git LFS is not currently needed. Git LFS is installed locally, but no LFS filters are configured.
- The receiver is intentionally a local development service: no TLS, production identity, or full JSON Schema validation. Do not expose it to the public internet.
- The working tree has pre-existing uncommitted changes, including files from the earlier test task and an existing `.gitignore` change. This audit did not stage, commit, or push anything. All intended changes must be reviewed and committed before another clone or GitHub Actions can see them.
- `fieldcapture_test_cases.json`, the earlier `ConfidenceValueTest.kt`, and the earlier test execution report are untracked in the current worktree. They will not appear in a clone or trigger CI unless included in a commit.

## Configuration and known limitations

- Android compilation requires an installed Android SDK Platform 35. This host has JDK 17 but no Android SDK; install the platform through Android Studio SDK Manager or the Android command-line tools.
- `local.properties` is optional for defaults; the Android build uses `0` DAT Developer Mode placeholders and blank sync values when it is absent. Supply only valid developer configuration locally; keep it untracked.
- The optional server requires no database or npm install. `HOST`, `PORT`, and `SYNC_TOKEN` are its only environment variables. A non-loopback bind without a token is rejected.
- The test fixture references 14 image paths (12 unique files); none are present. Nameplate accuracy, damage-classifier accuracy (no image classifier is implemented), and real-scene quality metrics cannot be evaluated.
- Fixture expectations JB-001 and JB-002 conflict with the current project schema/catalog behavior; see `docs/test_execution_report.md`.
- The app has no Python backend, no database, no migrations, no production deployment target, and no certified hardware integration.
- Since the CI workflow is new and has not run on GitHub, hosted dependency resolution and the Android build remain unverified. A passing hosted workflow is required before claiming a verified clone-to-build experience.

## Files created or modified for this audit

- Repository root `README.md` - landing page linking to the nested FieldCapture project.
- Repository root `.github/workflows/ci.yml` - scoped CI workflow.
- Project `.gitattributes` - cross-platform line-ending policy.
- Project `.gitignore` - added cache/temp/env exclusions while retaining pre-existing entries.
- `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`, `gradlew`, `gradlew.bat` - Gradle 8.13 wrapper; SHA-256 pinned.
- Project `README.md` - accurate setup, API, prerequisites, and verification instructions.
- `docs/github_readiness_report.md` - this report.

Earlier QA task changes are also still present in the worktree and are detailed in `docs/test_execution_report.md`; they were not created by this GitHub-readiness audit.
