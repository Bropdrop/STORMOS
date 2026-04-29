# POLLEN-OS Alpha 5.0 — Public Field Beta RC

## Release identity

- App ID: `com.stackbleedctrl.pollen`
- Version code: `50`
- Version name: `5.0.0-beta-rc`
- Build label: `Alpha 5.0-public-field-beta-rc`

## What Alpha 5.0 is

POLLEN-OS Alpha 5.0 is the first public field beta release candidate for the off-grid Android mission mesh.

This release focuses on tester readiness, safety visibility, route-policy transparency, and structured field feedback.

## Core field-test capabilities

- Android-to-Android off-grid peer discovery
- Trusted peer route handling
- Tester-visible route decision history
- Mission message and mission ACK flow
- Controlled mission ACK retry
- Trusted mission re-route after ACK timeout
- Relay candidate scoring
- Relay abuse / loop hardening
- Path attestation receipts for tester logs
- Session-scoped key rotation instrumentation
- Battery / connection stability sampling
- Field tester analytics export v2
- Coordinate request flow with explicit consent

## Safety boundaries

POLLEN-OS Alpha 5.0 is experimental field-test software.

It is not emergency-certified.

It is not a replacement for:

- 911
- emergency services
- official search-and-rescue systems
- medical systems
- life-safety infrastructure
- satellite communicators
- certified radio equipment

Do not rely on POLLEN-OS as your only communication or rescue system.

## Route safety policy

Current routing policy:

- Health / discovery may use provisional, trusted, or sensitive-trusted peers.
- Mission, task, and relay-control payloads require trusted or sensitive-trusted routes.
- Coordinate payloads require sensitive-trusted routes.
- Coordinate sharing remains explicit-consent gated.
- Coordinate denial path remains separate and safe.
- Controlled ACK retry is mission-only, manual, trust-policy gated, and retry-limited.
- Trusted re-route is mission-only and requires ACK timeout, trusted route, path receipt, session key, relay score, and retry limit checks.
- Coordinate payloads are never included in trusted mission re-route.

## Recommended public beta tests

### Two-phone baseline test

1. Install the APK on two Android devices.
2. Start Brain on both devices.
3. Confirm peer discovery.
4. Trust the selected peer.
5. Send a mission message.
6. Send a mission ACK.
7. Export tester logs.

### Controlled ACK retry test

1. Establish a trusted route.
2. Send a mission message.
3. Evaluate ACK retry path.
4. Run controlled ACK retry.
5. Confirm route decision history and export logs.

### Three-phone relay scoring test

1. Install on three Android devices.
2. Establish trusted route behavior.
3. Trigger relay candidate flow.
4. Confirm `RELAY_CANDIDATE_SCORE`.
5. Confirm relay band: `STRONG`, `GOOD`, `WEAK`, or `BLOCKED_OR_POOR`.

### Coordinate consent test

1. Request peer coordinates.
2. Confirm the receiving device shows consent UI.
3. Approve or deny explicitly.
4. Confirm exported logs show consent behavior.
5. Confirm blocked coordinate routes stay blocked unless sensitive-trusted.

### Stability test

1. Start a field session.
2. Run devices for 20–30 minutes.
3. Sample battery / connection stability.
4. Export analytics v2.
5. Submit tester report.

## What testers should submit

Please include:

- Android device model
- Android version
- Number of devices tested
- Approximate distance tested
- Whether peer discovery worked
- Whether trust confirmation worked
- Whether mission message worked
- Whether mission ACK worked
- Whether controlled retry worked
- Whether relay scoring appeared
- Whether coordinate consent worked correctly
- Exported tester log
- Screenshots if possible

## Known limitations

- Experimental alpha/beta software
- Not emergency-certified
- Not production-certified cryptography
- Nearby/BLE behavior varies by device and Android version
- Manufacturer battery restrictions may affect background behavior
- Relay testing requires three or more Android devices
- Signed release flow must still be validated on tester devices
- UI panels are intentionally verbose for field testers

## Next milestone

After public beta RC validation:

- Alpha 5.1 — beta feedback fixes
- Alpha 5.2 — tester UX simplification
- Alpha 5.3 — signed release hardening
- Alpha 5.5 — larger public field test
