# FieldCapture demo script (record only after running the submitted build)

**Recording status: not performed.** No Android SDK/emulator/device is available in the authoring environment. Do not present this as completed demo footage.

1. Install the debug build on an Android phone. Grant Bluetooth and camera permissions. Ensure the phone has the Meta AI app and Developer Mode only if exercising real glasses.
2. Tap **Pair mock glasses**. The app enables Mock Device Kit, pairs Ray-Ban Meta, powers/unfolds/dons it, and selects the phone rear camera as the mock camera feed.
3. Tap **Start walk**. Approve the DAT camera permission if prompted. For mock mode, tap **Enable phone mic** once and allow microphone access; explain that the simulated glasses feed has no audio path.
4. Point the phone at an appliance nameplate and say “capture nameplate.” Show the local quality gate, the saved evidence, OCR fields/confidence, and the draft JSON. If quality fails, demonstrate the prompt and say “retake.”
5. Say “capture damage kitchen, north wall,” then add “note: brown water stain about 2 by 3 feet.” Show the unknown-size abstention before the note, the note-derived classification and area after it, and review-required line item.
6. Say “note: subfloor soft by the cabinet.” Show the structured note and draft material investigation/removal item; stress that quantities and estimates are not approved prices.
7. Demonstrate lifecycle controls: pause, wait for the state message, resume, and stop.
8. Failure drill: disable network connectivity during a capture; show the saved evidence/outbox count. Restore connectivity with the local receiver configured; show that WorkManager retries and the server receives the job once. If no receiver is configured, explain that the local record remains durable and no upload is attempted.
9. End by showing the JSON Schema, 12-code catalog, and evaluation report. Report field metrics only after collecting and annotating at least 40 genuine frames; never narrate invented accuracy.

Suggested architecture explanation: DAT/Mock Device Kit own device registration/session/camera; the app owns local frame quality, on-device OCR, note/command parsing, confidence, JSON/job mapping, and atomic evidence persistence; a constrained idempotent worker sends the outbox to the optional authenticated local Node receiver.
