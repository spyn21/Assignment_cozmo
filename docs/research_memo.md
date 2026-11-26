# FieldCapture research memo

## Findings from the current Android DAT documentation

As checked on 2026-11-23, Meta's Android Wearables Device Access Toolkit repository documents version 1.1.0 on Maven Central, Android 10+, and Kotlin 2.2+. The official Mock Device Kit can simulate registration and permissions, pair simulated glasses, change device state, provide either a phone-camera feed or a media file, and supply a captured still. A phone-camera mock feed requires the host Android `CAMERA` grant, separately from DAT's glasses-camera permission. Android video mock assets must be HEVC/H.265; the documented Android mock does not transcode H.264. The documented session state is asynchronous; `start`, `pause`, `resume`, and `stop` are requests, and a terminal `STOPPED` session must be recreated rather than restarted.

The SDK's on-device Speech capability is currently marked experimental/beta in the official documentation and is limited to development/beta release channels. It requires the DAT microphone permission, and the transcript confidence can be `-1` when unavailable. The app uses that capability on real glasses when permitted. The mock feed does not carry wearable audio, so the prototype explicitly falls back to Android's phone speech-recognition service and tells the operator; `EXTRA_PREFER_OFFLINE` is a preference, not a guarantee of offline recognition.

## Practical gaps not obvious from a happy-path demo

- Registration and device permission grants are separate Meta AI app flows; registration must finish before session creation.
- A session reporting `STARTED` is not proof that its camera stream is streaming. Attach the camera only after session start and observe stream state/errors independently.
- Pause/resume are not synchronous confirmations. Wait for state transitions; do not treat a request as success.
- A lost link can terminate the session; the replacement must be a new session. This app retries a bounded number of times and preserves the local outbox.
- Mock camera feed selection is blocked until the phone's own camera grant is present.
- Speech is experimental and may not be enabled for a production release channel or every device. The mock camera itself has no audio.
- A photo/voice pipeline alone cannot yield trustworthy real-world dimensions: monocular pixels do not reveal metric scale without a known reference, camera calibration, or depth.

Sources: [DAT Android repository](https://github.com/meta/meta-wearables-dat-android), [Getting started](https://wearables.developer.meta.com/docs/develop/dat/), [Mock Device Kit](https://wearables.developer.meta.com/docs/develop/dat/mock-device-kit/), [Android Mock testing](https://wearables.developer.meta.com/docs/develop/dat/testing-mdk-android/), [Session lifecycle](https://wearables.developer.meta.com/docs/develop/dat/lifecycle-events/), [Permissions](https://wearables.developer.meta.com/docs/develop/dat/permissions-requests/), [Speech](https://wearables.developer.meta.com/docs/develop/dat/speech/).

## First hardware change

Add a calibrated, forward-facing time-of-flight range sensor with a known camera-to-sensor baseline and timestamped range readings. Pairing distance with camera intrinsics and a visible damage boundary would permit a defensible pixels-to-centimeters estimate on approximately planar surfaces. The prototype should first characterize range error on matte, glossy, angled, and dark targets across attic-scale working distances. A work light is cheaper and improves quality-gate pass rate, but it does not resolve metric scale. Thermal or moisture sensing would improve source diagnosis, not wall-area measurement. No parts or budget were available for a bench prototype in this environment.

## Product decision

No hosted vision model is called: no key or consent was provided, uploads of indoor imagery are unnecessary for this prototype, and per-job cost/latency would be unverified. OCR runs on-device; every result remains a draft with field confidence and human-review flag. Cost of external model inference is therefore $0/job by design; capture-to-record latency is not measured on a device and is not reported as a number.
