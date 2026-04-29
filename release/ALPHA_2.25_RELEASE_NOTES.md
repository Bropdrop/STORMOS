# POLLEN-OS Alpha 2.25

Alpha 2.25 is the field-tester APK release candidate before Alpha 3.0.

## What is included

- Trusted encrypted Android mesh
- Peer discovery / trust / peer key flow
- Consent-gated coordinate sharing
- Navigation summary with distance + bearing
- Mission messages and ACK
- Mission message history panel
- Field test session start/end/export
- One-button field test checklist
- Tester readiness checklist
- In-app field test guide
- Tester log PASS / PARTIAL / FAIL verdict
- Relay foundation hardening
- Relay test action
- 3-phone relay checklist foundation

## How to test

Use two Android phones first.

1. Install the APK on both phones.
2. Open POLLEN-OS.
3. Start Brain on both phones.
4. Wait for peer discovery.
5. Approve trust on the receiving phone.
6. Send PING or DEVICE_STATUS.
7. Request coordinates.
8. Approve coordinate sharing.
9. Confirm NAV distance + bearing appears.
10. Send mission message.
11. Send ACK.
12. Export tester log.

For relay testing, use three phones and run the relay test action.

## Important warning

This is alpha software. Do not use for emergency response, medical response, life safety, or production operations.

Tester logs may include device/session diagnostics. Share logs only with people you trust.
