# POLLEN-OS Roadmap

## Current Position

POLLEN-OS is validating an Android-native private coordination layer for trusted off-grid device communication.

Current validated capabilities:

- Trusted two-phone peer routing
- Peer-to-peer encrypted mesh task packets
- Consent-gated coordinate sharing
- NAV distance + bearing from approved peer coordinates
- Direct trusted-peer mission message flow
- Mission ACK policy and pending/confirmed states
- Tester Quick Start flow
- Structured tester log export
- GitHub Actions APK build pipeline

## Alpha 5.x — Two-Phone Field Proof

### Alpha 5.4d — Quick Actions + Build Label Polish

Status: pushed.

- Tester Quick Start surfaced near top of UI
- Trust Selected Peer moved into obvious tester flow
- Send Message to Trusted Peer surfaced near top
- Build label updated to Alpha 5.4d

### Alpha 5.5 — Mission Message Encryption Fix

Status: pushed.

- Fixed mission message payload/encryption order
- Prevented FIELD_NOTE decrypt failure on receiving device
- Direct message button sends encrypted mission-message payload correctly

### Alpha 5.5b — Direct Message Verdict Polish

Status: pushed.

- Counts outgoing direct message proof
- Shows message sent / ACK pending clearly
- Updates tester action wording for Send Message to Trusted Peer

## Alpha 5.6 — Product-Grade Message History

Goal:
Make direct messages easier to understand for testers and demos.

Planned:

- Show IN / OUT message direction
- Show sent / received / ACK pending / delivered / failed states
- Rename developer-facing FIELD_NOTE surfaces to Message / Mission Message where appropriate
- Keep internal task types stable while improving UI wording
- Add clearer timestamps and peer labels

## Alpha 5.7 — Trust-First Public Tester UX

Goal:
Make the first-run tester path obvious.

Planned:

- Start Brain
- Peer visible
- Trust Selected Peer
- Send Message
- Request Coordinates
- Export Proof

Move advanced controls lower under Advanced / Developer Tools.

## Alpha 5.8 — Route Stability + Stale-Peer Cleanup

Goal:
Reduce noisy route-state logs and make reconnection understandable.

Planned:

- Deduplicate SEND_CHANNEL_STALE_TRUSTED_PEER spam
- Show Trusted peer remembered, reconnecting...
- Show Route restored when channel becomes active
- Gate coordinate approval until route is ready
- Improve stale-route tester wording

## Alpha 5.9 — One-Button Two-Phone Field Proof

Goal:
Add one button that runs a clean two-phone proof sequence.

Flow:

- Device status
- Direct message
- Mission ACK
- Coordinate request/share
- NAV check
- Export-ready verdict

Expected output:

Overall: PASS — FIELD READY

## Alpha 6.0 — Three-Phone Relay Proof

Goal:
Validate safe relay behavior across three Android devices.

Test flow:

- Phone A sends safe packet
- Phone B acts as relay candidate
- Phone C receives or route behavior is proven

Policy:

- Safe packets may relay
- Sensitive payloads remain blocked unless policy explicitly allows

Proof lines:

- Relay candidate seen
- Relay forwarded packet
- Relay skipped sensitive payload
- Relay trust surface updated

## Alpha 6.x — NFC Mission Tag Layer

Goal:
Use Android NFC for legitimate POLLEN-controlled mission tags that connect physical field assets to the POLLEN mission layer.

Use cases:

- Checkpoint tags
- Field kit tags
- Vehicle tags
- Base station tags
- Supply cache tags
- Device enrollment tags
- Proof-of-presence logs

MVP:

- Read NFC tag payloads
- Detect POLLEN_TAG format
- Parse tag type/id/label/mission
- Log tag scan in event log
- Show last scanned tag in UI
- Include NFC scans in tester export

Example tag payload:

POLLEN_TAG|type=CHECKPOINT|id=CP-A1|label=Trailhead North|mission=FIELD-TEST

Expected tester log:

NFC tag: CHECKPOINT · CP-A1 · Trailhead North
Mission: FIELD-TEST
Scanned at: timestamp
Node: Android device identity

Safety:

POLLEN-OS reads and writes its own mission tags only. It does not clone, crack, or emulate third-party access cards.

## Alpha 7.0 — Local AI Assistant Layer

Goal:
Add local AI recommendations and field summaries.

Rules:

- AI recommends first
- Sensitive actions require explicit approval
- Safe probes are clearly labeled
- All actions are logged

## Alpha 8.0 — Offline Tool Runtime

Goal:
Prototype a local/offline tool layer for Android nodes.

Possible skills:

- Summarize logs
- Check route
- Check battery
- Explain failures
- Plan relay
- Parse field events
- Read POLLEN NFC mission tags

## Alpha 9.0 — Drone / Robot / Sensor Bridge

Goal:
Allow approved external nodes to participate in the POLLEN mission layer.

Node types:

- Drone relay
- Robot scout
- BLE sensor
- Vehicle node
- Base station

## Alpha 10.0 — Public Alpha Release Candidate

Goal:
Package POLLEN-OS for public alpha testers.

Needed:

- Clean README
- APK release
- Tester guide
- Issue template
- Safety disclaimer
- Demo video/GIF
- Validated two-phone and three-phone test flows
