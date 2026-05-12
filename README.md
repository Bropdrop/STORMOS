# POLLEN-OS

**POLLEN-OS is an experimental off-grid Android mesh system for trusted field communication, consent-gated location sharing, mission messages, acknowledgements, and relay testing.**

Current build: **Alpha 2.24-release-polish**  
Roadmap target: **Alpha 3.0 public field tester RC**

---

## What works now

- Trusted encrypted Android mesh
- Peer discovery, peer trust, and peer key flow
- Consent-gated coordinate sharing
- Navigation summary with distance + bearing
- Mission messages and ACK
- Mission message history panel
- Field test session start/end/export
- One-button field test checklist
- Tester readiness checklist in app
- In-app field test guide
- Relay foundation hardening
- Relay test action
- 3-phone relay checklist foundation
- Tester log with PASS / PARTIAL / FAIL verdict

---

## Field tester quick start

Use **two Android phones** first.

1. Install the debug APK on both phones.
2. Open POLLEN-OS on both devices.
3. Start Brain on both phones.
4. Wait for peer discovery.
5. Approve trust on the receiving phone.
6. Send `PING` or `DEVICE_STATUS`.
7. Request coordinates from the peer.
8. Approve coordinate sharing on the receiving phone.
9. Confirm `NAV:` distance + bearing appears.
10. Send a mission message.
11. Send an ACK.
12. Export tester log.

For relay testing, use **three Android phones**:

1. Phone A = sender
2. Phone B = relay/middle device
3. Phone C = receiver
4. Start Brain on all three.
5. Establish trusted routes.
6. Run relay test action.
7. Export tester logs from all devices.

---

## Tester verdict meaning

The exported tester log includes a clear verdict:

- **PASS** — core field test path is ready.
- **PARTIAL** — mesh is working, but one or more checks still need confirmation.
- **FAIL** — no peer contact or core route failure.
- **WAIT / NOT TESTED** — tester has not run that action yet.

---

## Safety and privacy model

POLLEN-OS is designed around explicit user consent.

- Location sharing requires approval.
- Trust must be confirmed before trusted task routing.
- Tester logs are intended for debugging and may include device/session diagnostics.
- Do not use this alpha build for emergency operations, medical response, life safety, or production deployment.

---

## Alpha warning

This is alpha software.

POLLEN-OS is being actively developed and field tested. Expect bugs, UI changes, battery impact, connection drops, and incomplete relay behavior. The current purpose is structured testing, feedback, and rapid iteration toward **Alpha 3.0 public field tester RC**.

---

## Current roadmap

- **Alpha 2.24** — README / release polish
- **Alpha 2.25** — APK GitHub release
- **Alpha 3.0** — public field tester release candidate

---

## Project vision

The goal of POLLEN-OS is to build a fully functional off-grid Android coordination layer for situations where normal infrastructure is weak, unavailable, or intentionally avoided.

Long-term direction:

- stronger autonomous relay routing
- field team coordination
- disaster / rural / underground communication support
- drone and robotics integration
- AI-assisted mission layer
- privacy-preserving peer intelligence


---

![Pollen-OS Banner](./pollen-os-banner.png)

🌼 POLLEN-OS

**Offline-first mesh coordination for Android devices.**

POLLEN-OS is an experimental Android alpha that turns nearby phones into local mesh nodes capable of discovering peers, exchanging task packets, recording results, and using an onboard AI-style decision layer to assess mesh health.

The goal is simple:

> Ordinary phones should be able to coordinate locally when cloud, Wi-Fi, or cellular infrastructure is unavailable.

POLLEN-OS is currently in active alpha development.

---

## What is POLLEN-OS

POLLEN-OS is a mobile mesh coordination layer for Android.

It is designed for field testing, resilience research, offline coordination experiments, and future use cases such as:

- search and rescue coordination
- underground / low-connectivity teams
- disaster response testing
- rural/off-grid communication experiments
- industrial field teams
- local device-to-device task routing
- AI-assisted mesh health monitoring

This is **not** an emergency replacement system yet. It is an alpha research prototype focused on proving the core primitives.

---

## Current Alpha Capabilities

Current alpha builds include:

- Android peer discovery
- nearby mesh status tracking
- task packet creation
- task result history
- ACK-style result handling
- latency recording
- debug/event logging
- tester log export
- AI mesh health scoring
- AI recommended action state
- field/range probe testing tools
- basic task compatibility fallback
- sensitive task blocking for untrusted peers
- polished alpha dashboard UI

---

## Core Primitive

The main primitive POLLEN-OS is proving:

```text
Phone A detects Phone B
Phone A creates a task packet
Phone A sends the task through the local mesh
Phone B receives the task
Phone B executes/responds
Phone A receives ACK/result
Phone A records latency, status, and result
AI layer evaluates mesh health

## Alpha 6.5+ Roadmap: Alpha 8 and Spatial Mesh Readiness

Alpha 6.4b remains the tested proof-audit base for POLLEN-OS field testing. It added coordinate proof audit, ACK proof binding, peer role audit, and honest relay wording.

Alpha 6.5 through Alpha 8 are staged to add proof dashboard polish, Mission Assistant summaries, Android capability readiness, and an investor/demo operating layer.

POLLEN-OS Spatial Mesh is planned as a future additive layer above trusted routes, coordinate consent, mission ACK, and relay proof. It is not active in this build. The future goal is to allow trusted devices to contribute local sensor observations into a private mission map without cloud infrastructure.

Future camera, depth, ARCore, and sensor features will be capability-checked before activation. Depth support will depend on the specific Android device and supported APIs.

Safety: POLLEN-OS alpha builds are not for emergency, medical, life-safety, or production operations.

### Alpha 7.1 — Android Capability Readiness

Alpha 7.1 adds Android Capability Readiness reporting for background service state, Nearby mesh, location consent, notification access, call screening, local model, private memory, NFC mission tags, Spatial Mesh, and Drone / Robotics Bridge.

This is readiness/reporting only. It does not enable new permissions, services, local model runtime, call screening, notification listener access, camera, ARCore, drone control, robotics control, or autonomous command execution.

### Alpha 7.2 — Local AI / Private Memory Readiness

Alpha 7.2 adds readiness reporting for local AI and private memory as future POLLEN-OS operating-layer capabilities.

This is readiness/reporting only. It does not add a model runtime, model files, vector database, cloud services, new permissions, or personal data capture. Future memory features require explicit user consent before any memory capture.

### Alpha 7.3 — Operating Layer Dashboard

Alpha 7.3 adds an Operating Layer Dashboard that unifies the POLLEN-OS layers into one top-level readiness view: core mesh, proof dashboard, Mission Assistant, Android Capability Readiness, Local AI / Private Memory readiness, Spatial Mesh, Drone / Robotics Bridge, and Alpha 8 investor/demo readiness.

This is dashboard/readiness only. It does not add new permissions, runtime dependencies, autonomous control, Spatial Mesh activation, or robot/drone control.

### Alpha 7.4 — Investor Demo Mode Readiness

Alpha 7.4 adds Investor Demo Mode readiness. It describes the safest demo flow and frames POLLEN-OS as a private AI operating layer for Android.

This is readiness/reporting only. It does not add new runtime capabilities, permissions, autonomous control, Spatial Mesh activation, or robot/drone control.

### Alpha 7.5 — Alpha 8 Launch Checklist

Alpha 7.5 adds the Alpha 8 Launch Checklist and recommended demo script. It defines the pre-Alpha-8 proof gates: trusted route, coordinate request/approval, coordinate decrypt proof, NAV distance + bearing, mission message, ACK, honest relay wording, Mission Assistant, Operating Layer Dashboard, Android Capability Readiness, Local AI / Private Memory readiness, Spatial Mesh readiness, Drone / Robotics Bridge readiness, and Investor Demo Mode.

This is readiness/reporting only. It does not add runtime dependencies, new permissions, autonomous control, Spatial Mesh activation, or robot/drone control.

### Alpha 8.0 — Investor Demo Operating Layer

Alpha 8.0 packages POLLEN-OS as an investor/demo operating-layer build.

This build frames POLLEN-OS as a private AI operating layer for Android, with the current proof base focused on trusted Android mesh coordination, peer-to-peer encryption, consent-gated coordinates, NAV proof, mission messages, ACK proof, relay audit wording, Mission Assistant advisory summaries, Android Capability Readiness, Local AI / Private Memory readiness, Spatial Mesh readiness, and Drone / Robotics Bridge readiness.

Alpha 8.0 is packaging and demo-readiness work. It does not add new permissions, runtime dependencies, local model runtime, camera/ARCore activation, Spatial Mesh capture, autonomous command execution, or robot/drone control.

Safety: POLLEN-OS remains alpha software. It is advisory only, human-controlled, and not for emergency, medical, life-safety, or production operations.

### Alpha 8.1 — Stale Route Recovery Guidance

Alpha 8.1 adds live route recovery guidance to tester exports.

This clarifies the difference between a remembered trusted peer and an active trusted route. A device may remember a trusted peer and key, but task sending still requires an active Nearby send channel.

The export now gives recovery steps when peer count is zero, route ready is false, or the trusted peer send channel is stale:
start Brain on both phones, keep devices nearby, confirm Bluetooth/Location/permissions, wait for peer count and fresh route readiness, then retry coordinate/message tests.

This is diagnostic/export guidance only. It does not change mesh transport, crypto, packet formats, Nearby behavior, coordinate consent, ACK logic, relay logic, permissions, Spatial Mesh activation, or robot/drone control.

## Alpha 10.2: Local Spatial Scan Readiness

Alpha 10.2 begins the Local Spatial Scan readiness layer for POLLEN-OS.

This is readiness/reporting only. It does not activate camera capture, ARCore, lidar, maps, live sensor fusion, autonomous command execution, drone control, robotics control, or new runtime permissions.

Visible HUD additions:

- LOCAL SPATIAL SCAN card
- Local scan status and reason
- Camera shown as not enabled
- Depth shown as device-dependent / not checked
- ARCore shown as planned / not active
- Motion sensors shown as planned / readiness only
- Local scan mode shown as preview only
- Shared mesh map shown as planned / not active
- Compact proof card updated to Tricorder / Scan

Tester export additions:

- LOCAL SPATIAL SCAN section
- Spatial scan status and reason
- Camera / depth / ARCore / motion sensor readiness wording
- Local scan mode preview-only wording
- Shared mesh map planned / inactive wording
- Safety policy confirming no camera, AR, lidar, or sensor activation

Safety: Alpha 10.2 is for testing, readiness reporting, and product demonstration only. It is not for emergency, medical, rescue, life-safety, autonomous operations, or production deployment.

## Alpha 10.6: Search / Rescue Message Presets

Alpha 10.6 adds Search / Rescue message presets to the POLLEN-OS mission layer.

These presets use the existing trusted mission-message path and ACK proof chain. They are lightweight field coordination packets, not a separate chat system and not an emergency dispatch system.

Preset examples:

- I AM OK
- NEED HELP
- INJURED
- NEED MEDIC
- CANNOT WALK
- LOW BATTERY
- LOST / DISORIENTED
- NEED WATER
- DISTRESS
- RESCUE FLAG

Tester export additions:

- SEARCH / RESCUE MESSAGE PROOF section
- Last preset body
- Priority
- Message sent yes/no
- Message received yes/no
- ACK received yes/no
- Sent / received / ACK proof lines
- Human-approved field coordination policy
- Safety wording: not emergency dispatch, not medical advice, not life-safety certified

Safety: Alpha 10.6 is for testing, readiness reporting, and product demonstration only. Search / Rescue presets are human-approved field coordination messages. They are not emergency dispatch, medical advice, rescue certification, life-safety certification, or production emergency infrastructure.
