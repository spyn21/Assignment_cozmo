# Interview preparation grounded in this prototype

## Architecture and technology choices

**Why Android?** The workspace is Windows-only and has no Xcode environment; the official DAT Android SDK and Mock Device Kit are available as Maven artifacts. The app is Kotlin/Compose with a versioned JSON model, private-file evidence storage, WorkManager for connectivity-constrained retries, and a small Node built-in HTTP receiver.

**Why not a vision API?** Interior photos can be sensitive; no API credential or upload consent was supplied. Bundled ML Kit OCR keeps nameplate processing local. Its output is a proposal, not a verified fact; values carry source and confidence and require review.

**How does the mock integration work?** `WearablesSessionController` initializes through the app, enables the mock kit, pairs and readies a simulated Ray-Ban Meta, and sets the phone back camera as its feed. On session `STARTED`, it attaches camera/speech capabilities and observes stream/session state. Mock mode explains that voice comes from the phone mic.

**Why are size values sometimes unknown?** A 2-D pixel region has no metric scale without known distance, calibration, a reference object, or depth. The prototype only stores area when the technician states dimensions; a spoken `2 by 3 feet` is marked lower-confidence. It does not pretend the uncalibrated image yields square feet.

**What does offline-first mean here?** JPEG evidence and each updated job JSON are written atomically into app-private storage. WorkManager waits for connectivity; the receiver validates the schema inputs, line-item codes, evidence hashes, and idempotency key before persisting. A retry sends the same job ID; the server's job file makes duplicate delivery safe.

## Likely senior-engineer questions

1. **What is your hardest unverified assumption?** The quality heuristic thresholds. They are initial signal-processing gates, not thresholds fitted to 40 field captures. The first experiment would measure false accepts/rejects by scene class, then tune thresholds on a calibration split and lock a held-out test split.
2. **Why are there no accuracy numbers?** There are no permitted source frames in the workspace or capture-capable Android runtime. Reporting a percentage without ground truth would be misleading. `evaluation/README.md` specifies a reproducible collection and split protocol.
3. **What breaks on real glasses?** Registration, permission grants, hardware/firmware, Bluetooth loss, release-channel availability, and the experimental Speech capability. The app handles session state but still needs a device run for API behavior verification.
4. **How do confidence scores avoid false precision?** They encode provenance and rule strength (voice context, OCR label, OCR pattern, technician note, or unknown), not calibrated probability. Calibration is explicitly outstanding.
5. **How would you add a fourth command?** Add a sealed command variant and parser case; define its schema representation; add a handler in the view model and any line-item mapping; add parser/handler tests; verify persistence and sync serialization; demonstrate the new command on a mock capture.
6. **How would you diagnose a bad frame?** Compare the stored brightness mean, Laplacian variance, and edge coverage against the raw frame, label the failure by light/motion/framing, reproduce it on a scene-specific capture, and add the miss to a calibration set rather than adjusting by anecdote.
7. **What security boundary does the receiver have?** Loopback-only by default. Binding to a LAN interface is refused unless a bearer token is supplied. TLS and user/device authentication are not implemented; do not expose this prototype endpoint to the public internet.
8. **What would you cut or change in two weeks?** Add real-device integration tests, capture/annotate the 40-frame evaluation set, calibrate quality and field confidence, improve a non-AI damage measurement workflow with a physical scale marker, and add authenticated encrypted transport and a back-office review UI.

## Live change checklist

For a new command such as `capture moisture reading [value] [location]`: extend the parser and sealed command, add a typed observation/schema field with provenance/confidence, implement range/unit/location validation, map only conservative line items, persist it in the same outbox transaction, test parse/invalid input/retry/idempotency, and update the live demo. Do not add a bare UI button without a complete record path.
