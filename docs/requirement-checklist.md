# FieldCapture requirement checklist

Status reflects this workspace, not a claim that the app has run on a handset.

| Requirement | Implementation | Status / verification |
|---|---|---|
| Android app on DAT 1.0+ | Kotlin/Compose app uses DAT 1.1.0 from Maven Central | Implemented; Android build blocked by missing JDK/SDK |
| Registration and Mock Device Kit | Mock Kit enable/pair; rear phone camera feed; real app registration action | Implemented in code; not exercised |
| Full session lifecycle | Start, pause, resume, stop; session-state collector; bounded reconnect | Implemented in code; not hardware-verified |
| Three voice commands | Nameplate, damage room/surface, free-text note; retake extension | Parser tests added; phone speech fallback requires one explicit start |
| Device-side capture quality gate | Local luminance, clipped-highlight, Laplacian-variance, edge-density heuristics; retake prompt | Implemented; thresholds are provisional, not calibrated on real captures |
| Nameplate extraction | Bundled on-device ML Kit text OCR and labeled/pattern parsing | Implemented; field accuracy unavailable |
| Damage fields and confidence | Voice context; technician-note classification; size only from spoken dimensions | Partial: no validated visual damage classifier or physical-size estimate |
| One job JSON schema | Versioned Kotlin model and JSON Schema | Implemented; serializer/build not executed |
| 10–15 line-item codes | 12 codes; conservative investigation default; all require review | Implemented; unit tests added |
| Durable offline capture and sync | Atomic local evidence/job files; constrained WorkManager; idempotent Node receiver | Implemented; no network device test |
| 40-frame evaluation | Header-only manifest and collection protocol; no fabricated data | Blocked: authentic scene capture unavailable here |
| Five worst failures / field accuracy | Evaluation report protocol | Blocked until genuine annotated dataset exists |
| Three real sample records | Instructions supplied, no sample records fabricated | Blocked until real walk-throughs are captured |
| Demo video | Reproducible script supplied, video not fabricated | Manual recording required on built app |
| Research memo | Official-doc findings, limitations, hardware proposal | Written; bench prototype not available |
| Stretch goal | No stretch claimed; avoided unsupported dimensional estimates | Not implemented |
