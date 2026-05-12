# POLLEN-OS Alpha 3.0 — Field Tester RC

Public testing phase for the trusted offline Android mesh layer.

POLLEN-OS is experimental alpha software. The goal is to collect real-world feedback on peer discovery, trusted connection flow, encrypted payload exchange, consent-gated coordinates, mission messages, ACKs, and basic relay behavior.

## Download

Latest release: Alpha 2.25.1
APK: POLLEN-OS-Alpha-2.25.1-debug.apk

## Tester Requirements

- Minimum 2 Android devices
- 3 Android devices recommended for relay testing
- Android 10+ recommended
- Bluetooth enabled
- Location services enabled when testing coordinates
- APK downloaded from official GitHub Releases
- Willing to run alpha software and share logs/screenshots

## Core Two-Device Test

1. Install the APK on both phones.
2. Open POLLEN-OS on both phones.
3. Tap Start Brain on both phones.
4. Wait for peer discovery.
5. Approve trust/connection when prompted.
6. Send PING or DEVICE_STATUS.
7. Request coordinates from the peer.
8. Approve coordinate sharing on the other device.
9. Confirm NAV distance + bearing appears.
10. Send a mission message.
11. Send an ACK.
12. Export and share the tester log.

## Three-Device Relay Test

1. Install the APK on all three phones.
2. Start Brain on all three devices.
3. Verify each phone sees at least one peer.
4. Put Phone B between Phone A and Phone C.
5. Establish trusted routes.
6. Run relay test actions.
7. Export tester logs from all devices.
8. Compare relay events, relay forwards, relay candidates, and skipped relay counts.

## Feedback We Need

- Phone models
- Android versions
- Indoor/outdoor environment
- Approximate distance between devices
- Time to first peer discovery
- Trust confirmation result
- PING / DEVICE_STATUS result
- Coordinate request result
- NAV distance/bearing result
- Mission message and ACK result
- Relay test result, if using three phones
- Battery impact after 15–30 minutes
- Crashes, freezes, or confusing UI
- Screenshots if possible
- Exported tester logs

## Important Alpha Limitations

- This is early alpha software.
- Expect bugs, connection drops, and UI changes.
- Battery usage may be high during active mesh testing.
- Relay functionality is still foundation-level.
- Debug APK installs may trigger Android warnings.
- Do not use for emergency response, medical response, life safety, or production operations.

## How to Participate

1. Download the latest APK from GitHub Releases.
2. Run the two-device test.
3. Export the tester log.
4. Open a GitHub Issue with your results, screenshots, and tester log.

Suggested issue title:

Alpha 3 field test — [phone models] — [two-device or relay]

Thank you for helping test the future of private, offline coordination on Android.

## Alpha 6.5+ Roadmap: Alpha 8 and Spatial Mesh Readiness

Alpha 6.4b remains the tested proof-audit base for POLLEN-OS field testing. It added coordinate proof audit, ACK proof binding, peer role audit, and honest relay wording.

Alpha 6.5 through Alpha 8 are staged to add proof dashboard polish, Mission Assistant summaries, Android capability readiness, and an investor/demo operating layer.

POLLEN-OS Spatial Mesh is planned as a future additive layer above trusted routes, coordinate consent, mission ACK, and relay proof. It is not active in this build. The future goal is to allow trusted devices to contribute local sensor observations into a private mission map without cloud infrastructure.

Future camera, depth, ARCore, and sensor features will be capability-checked before activation. Depth support will depend on the specific Android device and supported APIs.

Safety: POLLEN-OS alpha builds are not for emergency, medical, life-safety, or production operations.

## Alpha 10.2 Local Spatial Scan Readiness Test

Alpha 10.2 adds Local Spatial Scan readiness to the main HUD and tester export. This is preview/readiness only. It does not activate camera capture, ARCore, lidar, maps, live sensor fusion, autonomous actions, drone control, robotics control, or new runtime permissions.

Recommended test flow:

1. Install the latest Alpha 10.2 APK on two Android phones.
2. Tap Start Brain on both phones.
3. Confirm Compact Proof Cards show Tricorder / Scan.
4. Trust the phone you recognize.
5. Request peer location only when safe and approved.
6. Confirm NAV proof appears with distance and bearing when available.
7. Review LOCAL SPATIAL SCAN:
   - Status
   - Reason
   - Camera
   - Depth
   - ARCore
   - Motion sensors
   - Local scan mode
   - Shared mesh map
   - Safety policy
8. Review Peer Radar Preview and Tricorder Readiness.
9. Tap Export Tester Log.
10. Confirm exported log includes LOCAL SPATIAL SCAN.

Expected export proof:

- TESTER LOG includes LOCAL SPATIAL SCAN.
- Export includes Local Spatial Scan status and reason.
- Export confirms camera is not enabled.
- Export confirms depth is device-dependent / not checked.
- Export confirms ARCore is planned / not active.
- Export confirms motion sensors are planned / readiness only.
- Export confirms local scan mode is preview only.
- Export confirms shared mesh map is planned / not active.
- Export includes the safety policy: no camera, AR, lidar, or sensor activation in this build.

Safety: Do not use Alpha 10.2 for emergency response, rescue, medical response, life safety, autonomous command execution, drone/robotics operations, or production deployment.

## Alpha 10.6 Search / Rescue Preset Test

Alpha 10.6 adds Search / Rescue message presets and tester export proof.

This is human-approved field coordination only. It is not emergency dispatch, medical advice, life-safety certified, or production rescue infrastructure.

Recommended test flow:

1. Install the latest Alpha 10.6 APK on two Android phones.
2. Tap Start Brain on both phones.
3. Confirm trusted peer route is active.
4. Confirm peer-to-peer encryption is active.
5. Open SEARCH / RESCUE PRESETS.
6. Send one preset, such as:
   - I AM OK
   - NEED HELP
   - INJURED
   - NEED MEDIC
   - CANNOT WALK
   - LOW BATTERY
   - LOST / DISORIENTED
   - NEED WATER
7. On the receiving phone, confirm the message appears as a mission message.
8. Send ACK from the receiving phone.
9. Export tester logs from both phones.
10. Confirm exported log includes SEARCH / RESCUE MESSAGE PROOF.

Expected export proof:

- Last preset is captured.
- Priority is captured.
- Message sent proof is captured.
- Message received proof is captured when the receiving phone saw the preset.
- ACK received proof is captured when the sender receives matching ACK.
- Safety policy is included.

Credible result rules:

- No ACK means the preset is not full two-phone proof yet.
- Message sent + received but no ACK is partial proof.
- Message sent + received + matching ACK is full two-phone preset proof.
- Relay proof still requires a three-phone test.
