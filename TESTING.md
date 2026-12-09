# StormOS Field console testing

Use the Field console to check peer approval, encrypted mission messages, coordinate consent, NAV and tester-log export. For the resident water-request and family check-in exercise, follow the [community hall drill](docs/STORM_HALL_DRILL.md).

For this drill, install the same **StormOS Test** APK (5.1.4-alpha, build 55) on both phones. It updates the shared build 54 test app in place, keeping its saved items. Open **StormOS Test** on each device. The original StormOS and the test app search different Nearby channels. [Connection-test build instructions](README.md#build-and-verification)

## Tester Requirements

- Minimum 2 Android devices
- 3 Android devices recommended for relay testing
- Android 10+ recommended
- Bluetooth and Wi-Fi enabled on both phones, with Google Play services available
- Location services enabled when testing coordinates
- Same StormOS pilot APK on all participating phones
- Willing to run alpha software and share logs/screenshots

## Core Two-Device Test

1. Place both phones side by side. Open **StormOS Test → Field console** on each and grant Nearby permissions.
2. Discovery starts automatically. Each phone’s first card shows the other phone and a comparison code. Compare that code in person and tap **Approve [phone]** on both. Reconnecting with a new code requires a fresh approval.
3. If startup or permissions fail, record the status, check Bluetooth, Wi-Fi and permissions, then tap **Retry nearby sharing**. If a send reports that the other phone needs approval, approve the current code there and send again.
4. On A, type “Water test from A” and tap **Send message**. On B, verify the sender and text, then tap **Confirm received**. Check A shows the matched acknowledgement. Repeat in the opposite direction.
5. On A, tap **Request Location**. On B, first **Decline** and check A shows the denial. Ask again, choose **Share my location** on B, and check A receives either a matched unavailable response or NAV with distance and bearing from a usable fix.
6. Repeat with the roles reversed. During one reply attempt, interrupt the connection. Check the screen shows a failure or the need for a new request instead of a success. A request from an old connection must not authorize a new one.
7. Tap **Pause Field discovery**, close and reopen the app, and confirm the pause remains. Resume, approve the current codes and repeat one message/acknowledgement exchange.
8. Use **Export Tester Log** on both phones immediately after the exchange. Compare the same message/request IDs and each phone’s send, receive and ACK evidence.

The **Resident board** button returns to Storm Mode. **Show diagnostics and tests** opens the original tools, including PING and DEVICE_STATUS. **Jump to section** opens the selected diagnostic section. A transport completion means Nearby completed the hop; the separate matched acknowledgement records the receiving person’s confirmation. For durable replies across a carrier’s restart, use the resident [community hall drill](docs/STORM_HALL_DRILL.md).

## Measure the two-phone range

1. Use two phones with the same pilot APK. Choose a route with known distances. Keep the phones at roughly the same height and note any walls, trees, or buildings. Leave other mesh phones out of the test so a relay cannot account for a reply.
2. Start close together. Confirm peer approval, then open **Jump to section → Range check**. Use **Check this phone** on both devices to see whether each Bluetooth controller reports LE Coded PHY and extended advertising support. These flags apply to the optional Coded trial. Continue the normal Nearby test even if either phone reports Coded PHY or extended advertising unavailable.
3. After a close-range check, try 450 m (about 1,500 ft), 600 m, 800 m and 1,000 m. At each measured separation, keep both phones still and run one range probe. Record the number of matching replies out of the attempts and the measured distance. Repeat with the phones’ roles reversed. A visible peer or a queued send alone does not establish two-way delivery.
4. Carry one short mission message and its matching ACK at the farthest repeatable distance. Export both tester logs. For a separately labelled relay trial, put a third volunteer between the endpoints or have them carry a saved Storm Mode item.

### Compare the Coded Bluetooth trial

Open **Coded Bluetooth trial** on both phones. On B choose **Listen on this phone**. On A choose **Find a practice phone**, enter B’s eight-character session code and select B. Tap **Send one test echo**. Record the matched replies and round-trip time. Android 8 or later and compatible Bluetooth LE hardware are required on both phones. At least the listening phone must support extended advertising.

First compare the phones side by side. Then repeat at the same markers as the Nearby baseline. Keep the trial visible on both screens. Record whether the link stayed connected as you walked or was first established at that distance. Use the **last echo** result to see whether Android reported LE Coded for transmission and reception before and after the exchange. The hardware-support screen and the initial connection alone cannot establish that. Record the result before ending/resetting the trial. A useful target is ten matched replies out of ten attempts in each direction at 1 km, repeated on another walk.

| Measured separation | Nearby replies / attempts | Coded trial replies / attempts | Last echo used LE Coded both ways? |
| --- | --- | --- | --- |
| Side by side | | | |
| 450 m (about 1,500 ft) | | | |
| 600 m | | | |
| 800 m | | | |
| 1,000 m | | | |

Google Nearby manages radio selection for the normal mesh. The separate Bluetooth GATT trial requests LE Coded with an S=8 preference. It requests high advertising power for discovery. Android controls the effective settings. This trial exchanges synthetic test packets only. Resident messages, coordinates and family check-ins continue to use their existing paths. [Nearby strategies](https://developers.google.com/nearby/connections/strategies) · [Android Bluetooth PHY preferences](https://developer.android.com/reference/android/bluetooth/BluetoothGatt#setPreferredPhy(int,int,int))

## Three-Device Relay Test

1. Install the APK on all three phones.
2. Open **Field console** on all three devices and confirm Nearby sharing is on.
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

1. Install **StormOS Test** on both phones as described in the [StormOS README](README.md#try-it-with-two-phones).
2. Run the two-device test.
3. Export the tester log.
4. Open a GitHub Issue with your results, screenshots, and tester log.

Suggested issue title:

StormOS Field console — [phone models] — [two-device or relay]

## Alpha 6.5+ Roadmap: Alpha 8 and Spatial Mesh Readiness

Alpha 6.4b remains the tested proof-audit base for earlier field testing. It added coordinate proof audit, ACK proof binding, peer role audit, and honest relay wording.

Alpha 6.5 through Alpha 8 are staged to add proof dashboard polish, Mission Assistant summaries, Android capability readiness, and an investor/demo operating layer.

Spatial Mesh is planned as a future additive layer above trusted routes, coordinate consent, mission ACK, and relay proof. It is not active in this build. The future goal is to allow trusted devices to contribute local sensor observations into a private mission map without cloud infrastructure.

Future camera, depth, ARCore, and sensor features will be capability-checked before activation. Depth support will depend on the specific Android device and supported APIs.

Safety: StormOS pilot builds are not for emergency, medical, life-safety, or production operations.

## Alpha 10.2 Local Spatial Scan Readiness Test

Alpha 10.2 adds Local Spatial Scan readiness to the main HUD and tester export. This is preview/readiness only. It does not activate camera capture, ARCore, lidar, maps, live sensor fusion, autonomous actions, drone control, robotics control, or new runtime permissions.

Recommended test flow:

1. Install the same pilot APK on two phones and open **Field console** on each.
2. Confirm Nearby sharing is on in **Field actions** on both phones.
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

1. Install the same pilot APK on two phones and open **Field console** on each.
2. Confirm Nearby sharing is on in **Field actions** on both phones.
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
