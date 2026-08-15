# Alpha 3.0 RC Promotion Plan

## Purpose

Alpha 3.0 RC is a public field-test release candidate, not an alias for the newest engineering branch. Engineering work is promoted only when its required evidence exists.

## Promotion order

### Gate A — Android/core foundation (Alpha 10.25–10.41)

Required before any runtime promotion:

1. `./gradlew test` passes on the exact branch head.
2. `./gradlew assembleDebug` passes on the exact branch head.
3. APK artifact is retained for device testing.
4. Two-phone regression confirms:
   - explicit Start Brain activation
   - peer discovery
   - trust confirmation
   - basic task send/result
   - coordinate request and explicit approval
   - NAV distance + bearing
   - mission message + ACK
   - tester log export
5. Android lifecycle regression confirms no silent mesh activation on ordinary app process creation or boot.
6. Permission denial/degradation remains visible and fail-closed.

If any protected-core behavior regresses, Alpha 3.0 promotion stops.

### Gate B — Future-module foundation (Alpha 10.42–10.63)

This gate may be merged as architecture/scaffolding after build proof, but individual modules must remain described precisely:

- Spatial: capability/policy/session boundary only until camera runtime is proven.
- Local AI: local-only contract/orchestrator only until a concrete on-device engine executes successfully.
- Robotics: read-only telemetry authority only; no autonomous motion.
- Vehicle: advisory/read-only telemetry only; no actuator control.
- Tricorder: capability/sampling policy only until real bounded SensorManager sampling is proven.

No scaffold is promoted to a public `live` claim merely because the app builds.

### Gate C — Candidate Alpha 10.64 shadow route-decision pipeline

This remains experimental until:

1. unit tests pass,
2. Android build passes,
3. shadow evaluation is wired without side effects,
4. existing route decisions and shadow decisions are recorded side-by-side,
5. known field cases demonstrate expected equivalence,
6. failures remain fail-closed,
7. no authority migration occurs before equivalence evidence exists.

## Public Alpha 3.0 RC contents

The first RC should prioritize the proven coordination core and conservative Android hardening. Future modules may appear as explicitly labelled readiness/preview surfaces only when their claim level matches the evidence.

## Evidence labels

- `IMPLEMENTED` — code exists.
- `UNIT_PROVEN` — relevant automated tests executed successfully.
- `BUILD_PROVEN` — Android build completed successfully for the exact commit.
- `FIELD_PROVEN` — physical-device behavior demonstrated under recorded conditions.
- `SCAFFOLDED` — policy/interface/readiness exists but runtime capability is not claimed active.

## Release stop conditions

Do not promote if any of the following occurs:

- build/test failure
- silent permission or consent bypass
- silent mesh activation
- route/trust regression
- coordinate disclosure without explicit approval
- ACK/NAV provenance regression
- plaintext persistence of sensitive or linkable mission state
- future module represented as active beyond its evidence

## Field evidence package

For an Alpha 3.0 RC candidate, preserve:

- exact commit SHA
- APK artifact
- test/build run reference
- device models and Android versions
- two-phone tester logs
- three-phone relay logs when relay is in scope
- known limitations
- explicit list of scaffolded/unproven modules

The release rule is simple: **promote evidence, not branch numbers.**
