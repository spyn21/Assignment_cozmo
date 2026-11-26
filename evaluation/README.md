# Capture evaluation (not yet run)

No scene images were supplied with the assignment, and this machine has no Android SDK, emulator, or camera available. Therefore this repository intentionally contains **zero evaluation frames and zero accuracy claims**. The CSV is a header-only manifest, not a test set. Synthetic bitmaps in JVM unit tests verify code paths only; they are not evidence of field accuracy.

## Required collection before reporting

With permission, capture at least 40 distinct frames using the submitted app and a phone-camera Mock Device Kit feed:

- At least 10 appliance nameplates with independently transcribed make, model, serial, and manufacture date.
- At least 10 low-light frames, labeled before seeing the app's quality decision.
- Remaining frames: damage scenes, notes, motion blur, and deliberately poor framing.
- Keep original frames, SHA-256, capture conditions, and human-verified ground truth. Do not include people or property without permission.
- Split by physical scene/appliance, not by near-identical frame, to avoid leakage.
- Redact serials from any published report unless the owner explicitly agrees.

Fill `field_frames.csv` only from actual captures. Run the evaluation tooling once an annotated dataset exists, then report per-field exact-match accuracy, extraction coverage, calibration, quality-gate false accepts/rejects, and five worst failures. A missing field counts as incorrect for exact match; confidence calibration must include abstentions.

The current extraction implementation is deliberately conservative: bundled on-device ML Kit OCR proposes nameplate text; notes and room/surface voice context are structured with explicit source/confidence; unsupported physical size remains unknown until a technician provides tape-measured dimensions. No image-classification accuracy is claimed.
