# Alpha 3.0 RC Evidence Plan

This plan converts the current capability map into executable promotion work. It does not change capability state by itself.

## Promotion rule

A capability moves only when new evidence is recorded:

`HYPOTHESIS -> IMPLEMENTED -> ADVERSARIAL_TESTED -> PROVEN -> PROMOTED`

No state transition is granted for code volume, PR mergeability, or documentation alone.

## Gate A — Android/core hardening (Alpha 10.25–10.41)

Target capability: **Android lifecycle/service hardening**

Required automated evidence:
- JVM policy tests execute successfully.
- `assembleDebug` executes successfully.
- APK artifact is retained with commit SHA.

Required adversarial/device evidence:
- explicit Start Brain activates the service from a dormant install/process.
- duplicate service start does not intentionally tear down a healthy mesh.
- process recreation does not imply coordinate consent, ACK success, NAV provenance, or peer trust.
- Android 12+ Bluetooth permission denial fails readiness truthfully.
- Android 13+ notification denial is surfaced as degraded readiness.
- application data is excluded from Android backup.

Promotion ceiling after this gate: **ADVERSARIAL_TESTED** until physical-device lifecycle evidence is attached.

## Gate B — protected field core regression

Targets:
- Nearby trusted mesh core
- Consent-gated coordinate exchange
- Mission ACK/NAV proof path

Required evidence:
- two-device connect/trust pass.
- mission send/receive pass.
- ACK identity pass and timeout path pass.
- coordinate request approve path pass.
- coordinate deny/no-response path discloses nothing.
- NAV proof is derived only from approved/current coordinate evidence.
- three-device relay regression pass.

Any regression blocks Alpha 3.0 RC promotion regardless of new-module status.

## Gate C — future modules

Future modules are **not required** for Alpha 3.0 RC unless explicitly selected for the RC scope.

### Spatial Mesh
Evidence before a user-facing capability claim:
- real Android capability probe evidence.
- bounded local preview session.
- capture consent loss stops the session.
- mesh-share consent remains independent from capture consent.
- no image persistence unless separately designed and authorized.

### Local AI / Private Memory
Evidence before a user-facing capability claim:
- real on-device inference engine executes an eligible model.
- result provenance identifies the exact local model.
- malformed/wrong-model/non-local results fail closed.
- no network/cloud fallback exists in the execution path.

### Drone / Robotics
Evidence before any hardware-control claim:
- trusted read-only telemetry source validation.
- stale/malformed telemetry rejection.
- hardware-in-loop evidence for any future command path.
- explicit human approval immediately precedes each bounded command.

### Vehicle / Convoy
Evidence before any vehicle integration claim:
- read-only telemetry source validation and freshness evidence.
- advisory output is separated from actuator authority.
- no actuator API exists in the RC path.

## Evidence artifact format

Every executed gate should record:
- repository commit SHA
- APK/build artifact identity where applicable
- device model + Android version
- test topology (1/2/3 devices)
- scenario
- expected invariant
- observed result
- PASS/FAIL
- raw log/artifact reference

## Alpha 3.0 RC promotion condition

Alpha 3.0 RC may be cut only when:
1. Gate A has real automated build evidence and required device lifecycle evidence.
2. Gate B passes on the candidate APK without protected-core regression.
3. the capability map is updated to exactly match the resulting evidence.
4. README/release notes make no claims beyond that map.

Future-module Gate C work may continue independently without blocking the RC unless a future module is intentionally included in the release claim.
