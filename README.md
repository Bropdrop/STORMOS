# StormOS

When the power goes out and a well pump stops, a resident can use StormOS to ask for drinking water. A neighbour can carry the request to the community hall on their phone and bring back a pickup time. Both handoffs work with Bluetooth and Wi-Fi while the phones are offline.

Storm Mode is an opt-in Android pilot for Nova Scotia residents, hall volunteers and volunteer fire departments. Pilot testers have a standalone **StormOS Test** APK for the connection drill below. You can also build it from this branch. [One-page hall drill (PDF)][drill-pdf] · [Pilot source and review][pr]

![The coastal community hall illustration from the StormOS welcome screen][hall]

## Try it with two phones

1. **Update both phones.** Install the same **StormOS Test 5.1.4-alpha (55)** APK on both phones. It updates the shared build 54 test APK in place. Open **StormOS Test** on each device. Android 7 or later and Google Play services are required. The original StormOS and the test app use separate channels and keep separate saved items.
2. **Approve the phones.** Choose **Turn on Storm Mode** if this is the first use and allow Nearby permissions. Discovery starts automatically on opening the app after opt-in. Keep Bluetooth and Wi-Fi on with internet off. Compare the code shown on the home screen and approve it on both phones. Each phone shows when approval is still needed on the other. Use **Retry nearby sharing** if startup reports an error.
3. **Ask for water.** On A, tap **I need help → Water → Send to [B’s phone name]**. This saves the request before sending it. If B is offline, choose **Save request**; when B returns, approve the new connection and use **Pass to [B’s phone name]** on the saved Water card.
4. **Reply directly.** On B, find Water in **Requests and offers**, tap **Reply**, type the practice pickup time and tap **Send reply to [A’s phone name]**. A should read the pickup time on its board. If the transfer fails, the saved reply remains available to pass again. A can then **Mark resolved** and pass that update to B.

For the full hall drill, add a third phone. The volunteer walks out of range, restarts the app and carries the saved request onward. The guide also covers a family contact away from the outage and a corrected road closure on the return trip. [Volunteer setup and drill][drill]

## During an outage

| On the resident’s phone | What it does |
| --- | --- |
| **I need help** / **I can offer help** | Post water, heat, a ride or power for medical equipment. Neighbours can read the item, see its expiry and reply. The author can mark it resolved. |
| **I’m okay** | Save a dated, encrypted check-in for each chosen family contact. Before the storm, exchange public cards under **My contacts** and compare fingerprints with each other. A volunteer can carry the sealed message. |
| **Warming centres and roads** | Read notices already saved on this phone. Each shows its source, last update and expiry. The phone identifies neighbour reports and checks hall or government notices against the issuer cards you verified. Authorized corrections and withdrawals travel on later handoffs. |

**Saved on this phone** means the item is stored locally. **Saved by a nearby phone** means the next phone has a copy. **Received by your contact** appears when the chosen family contact confirms the private check-in and their signed receipt gets back to you. Delivery can take as long as the next volunteer trip.

A gateway volunteer can import notices or share an individually approved item outward when connectivity returns. The gateway has a separate control for each action. The debug pilot uses a local test mailbox. A live municipal or provincial feed still needs an authorized partner. [Test gateway setup][gateway]

Storm Mode includes English and French. The offline Mi’kmaw option displays an English fallback while emergency wording awaits community review. [Language review guide][language]

## Emergency help and address beacons

Open **Emergency help · 911** on the welcome screen or resident board, or **SOS · 911** in the field console. **Open 911 dialler** puts 911 on the phone’s dial pad. You place the call. A call needs an available phone network. You can enter the civic number, road and community in StormOS to read aloud. During a drill, use a made-up address and leave the call button alone. [Nova Scotia’s 911 guidance][emergency]

To share that address offline, choose one verified contact in Storm Mode, review the address and recipient, then approve and save the encrypted beacon. **Pass saved beacon** lets you choose an approved nearby phone to carry it. Only the intended recipient can open it and confirm receipt. It expires after one hour. The address stays within this handoff route. Calling 911 is how you reach dispatch.

## Field console and range testing

Open **Field console** from the welcome screen or resident board. It now starts with one nearby-phone card, code approval, a message box and location requests. Compare the code and approve on both phones. Type a message or use **Ask for a check-in**; the receiving person can type back and separately **Confirm received**. **Request Location** prompts the other person to share or decline. NAV appears after a matched location reply. **Show diagnostics and tests** opens the full field tools, while **Export Tester Log** remains on the main screen.

Field discovery starts on first entry and resumes on later app opens. **Pause Field discovery** stays in effect until **Resume Field discovery** is selected. A remembered phone and an active connection are shown separately. Each new connection needs its current code approved; self-advertised phone names do not establish a persistent identity. **Resident board** returns to community help.

With two phones, open **Jump to section → Range check** to measure the current Nearby connection. The optional **Coded Bluetooth trial** uses a separate Bluetooth LE link to exchange practice echoes on supported phones. Normal Nearby sharing works independently of Coded Bluetooth support. Compare matched replies at the same measured distances and record the radio modes Android reports. One kilometre is a field-test target. [Two-phone range drill][field-test]

## Build and verification

The resident pilot is on `pilot/storm-mode`. The build uses JDK 17 and Android SDK 34. The gateway tests also need Python 3 with the `cryptography` package installed.

```sh
git clone --branch pilot/storm-mode https://github.com/Bropdrop/STORMOS.git
cd STORMOS
./gradlew test
./gradlew assembleDebug
```

To build **StormOS Test**, run `./gradlew assembleDebug -PstormConnectionTest=true`. Both commands write to `app/build/outputs/apk/debug/app-debug.apk`. Copy the desired APK before running the other command. The default package is `com.stackbleedctrl.pollen`. The test package adds `.connectiontest` and keeps its own contacts, permissions and saved items. The earlier pilot’s signing key is unavailable, so the connection test uses a separate install to preserve that pilot and its data.

Build 55 passed all 34 debug and 33 release JVM tests and `assembleDebug`. Its new checks cover request/reply routing, current-session approval, failed transfers and the simpler screens. The earlier automatic-startup repair also passed 16 Android 14 emulator checks. The supplied Motorola build 54 log then showed an active connection to the Samsung SM-A115W; that log did not yet establish approved message or location delivery. [Build and test history][ci]

The automated hall drill covers a restarted carrier, a pickup reply, duplicate deliveries, a signed family receipt through the test gateway and a corrected closure. Physical phones still need to verify the repaired return path, the full hall drill, TalkBack and the one-kilometre goal. [Current change and verification record][pr]

StormOS grew out of POLLEN-OS. The capability map and version history document the field console’s original tools and test evidence. [Capability map][capabilities] · [Earlier version history](docs/VERSIONING.md)

[drill]: https://github.com/Bropdrop/STORMOS/blob/pilot/storm-mode/docs/STORM_HALL_DRILL.md
[pr]: https://github.com/Bropdrop/STORMOS/pull/9
[hall]: https://github.com/Bropdrop/STORMOS/raw/0d8dc95914a98851328e1a990ae377f78c4fe2e8/app/src/main/res/drawable-nodpi/storm_hall.webp
[gateway]: https://github.com/Bropdrop/STORMOS/blob/0d8dc95914a98851328e1a990ae377f78c4fe2e8/tools/storm_gateway/README.md
[language]: https://github.com/Bropdrop/STORMOS/blob/0d8dc95914a98851328e1a990ae377f78c4fe2e8/docs/STORM_LANGUAGE.md
[capabilities]: https://github.com/Bropdrop/STORMOS/blob/pilot/storm-mode/docs/CAPABILITY_MAP.md
[ci]: https://github.com/Bropdrop/STORMOS/actions/runs/48423507560

[field-test]: https://github.com/Bropdrop/STORMOS/blob/pilot/storm-mode/TESTING.md#measure-the-two-phone-range
[emergency]: https://www.novascotia.ca/911-emergency-when-call
[drill-pdf]: https://github.com/Bropdrop/STORMOS/raw/pilot/storm-mode/docs/STORM_HALL_DRILL.pdf
