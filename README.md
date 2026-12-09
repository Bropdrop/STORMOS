# StormOS

![Pollen-OS Banner](./pollen-os-banner.png)

**Offline-first, trusted Android mesh coordination with explicit consent and fail-closed authority boundaries.**

POLLEN-OS is an experimental Android operating layer for local coordination when normal infrastructure is weak, unavailable, or intentionally avoided.

> Ordinary Android devices should be able to coordinate locally without pretending unproven capability is operational truth.

## Nova Scotia community-hall pilot

Open StormOS to ask for help, offer supplies or send a private family check-in. Storm Mode is opt-in. The resident screen works offline and the **Field console** opens the existing POLLEN-OS tools.

The pilot debug APK includes a local test gateway. A phone can carry an approved update to a connection, and a chosen contact can return a signed receipt. For the host tests, install Python 3 with the `cryptography` package, then run `./gradlew test` and `./gradlew assembleDebug`.

[One-page volunteer guide](docs/STORM_HALL_DRILL.md) · [Test gateway setup](tools/storm_gateway/README.md) · [Language review](docs/STORM_LANGUAGE.md)

## Version model

POLLEN-OS has two deliberately separate version lines:

| Line | Current / target | Meaning |
| --- | --- | --- |
| Public field-test release line | **Alpha 2.24-release-polish → Alpha 3.0 RC** | Stable packaging and public field-tester progression. |
| Internal engineering line | **Alpha 10.x** | Invariant hardening, Android lifecycle work, field-proof refinement, and bounded future-module development. |

**Alpha 10.x does not mean Alpha 3.0 has shipped.** Internal engineering milestones become public-release capability only after their implementation, tests, Android build, and required field behavior are validated.

The README previously mixed Alpha 2.x, 6.x, 7.x, 8.x, and 10.x notes into one apparent linear release history. Those numbers represented different phases of internal development and should not be interpreted as shipped public releases.

## Proven field core

The existing field-tested core includes:

- trusted encrypted Android mesh
- peer discovery and explicit peer trust
- consent-gated coordinate sharing
- NAV distance + bearing proof
- mission messages and ACK behavior
- tester/session logging and export
- relay foundation and multi-phone relay testing
- route/readiness diagnostics

These capabilities remain the protected regression base. Engineering branches should extend them additively rather than rewrite working transport, crypto, packet, ACK, consent, or NAV behavior without evidence that a change is required.

## Engineering status

Current internal work is split into reviewable layers:

### Android/core hardening — Alpha 10.25+

Focus areas include:

- executable task timeout and consent invariants
- Android transport/capability truth
- foreground-service lifecycle semantics
- explicit user activation instead of silent process/boot activation
- process-death restoration that fails closed
- conservative persistence boundaries
- Android backup/privacy hardening

### Future modules — Alpha 10.42+

Future modules are being moved from readiness cards into bounded contracts and adapters:

- **Spatial Mesh** — capability, permission, capture-consent, preview-session and independent share-consent boundaries
- **Local AI / Private Memory** — local-only model eligibility and inference contracts; cloud fallback blocked by default
- **Drone / Robotics Bridge** — trusted read-only telemetry first; autonomous motion blocked
- **Vehicle / Convoy** — advisory/read-only telemetry first; actuator control blocked
- **Tricorder** — Android sensor capability and bounded sampling-session contracts

A module is not described as live merely because an interface, readiness card, policy, or adapter seam exists.

## Authority model

POLLEN engineering follows a conservative progression:

```text
capability evidence
    → permission / trust
    → explicit human authority where required
    → bounded action
    → measured result
    → verification
    → accept or fail closed
```

Examples:

- Coordinate disclosure requires explicit approval.
- Remembered trust is not the same as a live route.
- A valid telemetry object is not automatically fresh evidence.
- Camera capture consent is not permission to share spatial observations.
- An inventoried model file is not automatically an executable local model.
- Robotics and vehicle telemetry authority does not imply actuator authority.
- Restored metadata after Android process death does not restore consent, ACK success, NAV provenance, or live trust.

## Field tester quick start

Use two Android phones first:

1. Install the same validated APK on both phones.
2. Open POLLEN-OS on both devices.
3. Start Brain explicitly on both phones.
4. Wait for peer discovery.
5. Approve trust on the receiving phone.
6. Send a basic task such as `PING` or `DEVICE_STATUS`.
7. Request coordinates.
8. Approve coordinate sharing on the receiving phone.
9. Confirm NAV distance + bearing.
10. Send a mission message and verify its ACK behavior.
11. Export tester logs.

For relay testing, add a third Android phone as the middle/relay device and preserve logs from all participating devices.

## Validation language

Use these terms precisely:

- **Implemented** — code exists.
- **Unit-proven** — relevant automated tests have executed successfully.
- **Build-proven** — the Android build has completed successfully for the relevant commit.
- **Field-proven** — the behavior has been demonstrated on physical devices under the stated test conditions.
- **Readiness-only / scaffolded** — structure exists, but the runtime capability is not claimed active.

A mergeable pull request is **not** equivalent to build or field proof.

## Safety and privacy

POLLEN-OS is alpha software and remains human-controlled and advisory.

- Location sharing requires explicit approval.
- Sensitive operations require appropriate trust/authority.
- Future memory capture requires explicit consent.
- Future spatial capture and spatial sharing are separate authorities.
- Autonomous drone/robot motion and vehicle actuator control are not enabled by the current future-module contracts.
- Do not treat current alpha builds as certified emergency dispatch, medical, rescue, life-safety, or production infrastructure.

## Roadmap

### Public release line

- **Alpha 2.24** — release/readme polish baseline
- **Alpha 3.0 RC** — public field tester release candidate, only after selected engineering work is validated and promoted

### Engineering line

- **10.25–10.41** — Android/core invariant, lifecycle, service, restoration, and privacy boundaries
- **10.42–10.54** — future-module authority, adapter, validation, freshness, and sharing contracts
- **10.55–10.63** — bounded runtime/session foundations for Spatial, Local AI, Tricorder, robotics, and vehicle telemetry
- **Next** — real Android adapters behind these contracts, followed by build proof and physical-device proof before promotion into the public release line

## Project direction

Long-term research and engineering areas include resilient relay routing, field-team coordination, local/private AI, private spatial awareness, robotics telemetry, vehicle/convoy advisory tooling, and privacy-preserving peer intelligence.

The rule is simple: **prove the primitive before promoting the claim.**
