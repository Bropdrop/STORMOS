# POLLEN-OS Alpha 4.9 — Signed Release APK Prep

## Release identity

- App ID: `com.stackbleedctrl.pollen`
- Version code: `49`
- Version name: `4.9.0-alpha`
- Build label: `Alpha 4.9-signed-release-apk-prep`

## Scope

Alpha 4.9 prepares POLLEN-OS for a cleaner signed APK release flow and public field-beta transition.

This release consolidates the Alpha 3.7–4.8 reliability/security layer:

- Tester-visible route decision history
- Controlled mission ACK retry
- Controlled ACK retry hardening
- Relay candidate scoring
- Relay abuse / loop hardening
- Path attestation planning
- Session-scoped key rotation instrumentation
- Path attestation receipts
- Trusted mission re-route after ACK timeout
- Battery / connection stability sampling
- Field tester analytics export v2

## Safety notes

POLLEN-OS Alpha 4.9 is experimental field-test software.

It is not emergency-certified.
It is not a replacement for 911, emergency services, official search-and-rescue systems, medical systems, or life-safety infrastructure.

Coordinate sharing remains explicit-consent gated.

Coordinate payloads require `SENSITIVE_TRUSTED` routing.

Trusted re-route behavior is mission-only and remains guarded by ACK timeout, route policy, path receipt, relay score, session key, and retry limits.

## Recommended tester scenarios

1. Two-phone trusted mission ACK test
2. Controlled ACK retry test
3. Three-phone relay candidate scoring test
4. Coordinate consent / denial test
5. Session key rotation test
6. Path receipt export test
7. Battery / connection stability sample
8. Analytics export v2 generation

## Known limitations

- Experimental alpha reliability layer
- Not production-certified cryptography
- Nearby/BLE behavior can vary by Android device and OS version
- Background execution can vary by manufacturer battery policies
- Field relay behavior requires multiple Android devices
- Signed release flow must be tested before wider beta distribution

## Next milestone

Alpha 5.0 — public field beta.
