# StormOS

When the power goes out and a well pump stops, a resident can use StormOS to ask for drinking water. A neighbour can carry the request to the community hall on their phone and bring back a pickup time. Both handoffs work with Bluetooth and Wi-Fi while the phones are offline.

Storm Mode is an opt-in Android pilot for Nova Scotia residents, hall volunteers and volunteer fire departments. The pilot build is available for practice. [Download the pilot APK (ZIP)][apk] · [One-page hall drill (PDF)][drill-pdf] · [Pilot source and review][pr]

![The coastal community hall illustration from the StormOS welcome screen][hall]

## Try it with two phones

1. **Get ready.** Sign in to GitHub to download the APK archive above. Unzip it and install the same `app-debug.apk` on two Android phones with Google Play services (Android 7 or later). Open both apps and tap **Turn on Storm Mode**. Disconnect both from the internet and leave Bluetooth and Wi-Fi on.
2. **Connect the phones.** On both, open **Nearby phones → Find nearby phones** and grant the requested permissions. Compare the displayed code in person, approve the match on both phones and return to the home screen.
3. **Ask for water.** On phone A, tap **I need help → Water → Save request**. On the saved Water card, tap **Pass to a nearby phone** and choose B.
4. **Send the pickup time back.** On B, open **Requests and offers**, find Water and tap **Reply**. Enter a practice pickup time and tap **Save reply**. On the new **Reply** card, tap **Pass to a nearby phone** and choose A. The drill passes when A can read the pickup time. A can then **Mark resolved** and pass that update to B.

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

Open **Field console** from the welcome screen or resident board. The header reads **StormOS field console** and the mission panel reads **Mission status**. **Field actions** brings together Start Brain, peer approval, coordinate requests, mission messages and tester-log export. **Resident board** takes you back to community help. [See the field console][field-preview]

With two phones, open **Jump to section → Range check** to measure the current Nearby connection. The optional **Coded Bluetooth trial** uses a separate Bluetooth LE link to exchange practice echoes on supported phones. Compare matched replies at the same measured distances and record the radio modes Android reports. One kilometre is a field-test target. [Two-phone range drill][field-test]

## Build and verification

The resident pilot is on `pilot/storm-mode`. The build uses JDK 17 and Android SDK 34. The gateway tests also need Python 3 with the `cryptography` package installed.

```sh
git clone --branch pilot/storm-mode https://github.com/Bropdrop/STORMOS.git
cd STORMOS
./gradlew test
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The automated hall drill covered a restarted carrier, a pickup reply, duplicate deliveries, a signed family receipt through the test gateway and a corrected closure. The Android 14 emulator passed the resident and field navigation, address beacon, dialler-intent and Android Keystore checks. Physical phones still need to verify the hall drill, TalkBack and the one-kilometre goal. [Pilot build and test results][ci]

StormOS grew out of POLLEN-OS. The capability map and version history document the field console’s original tools and test evidence. [Capability map][capabilities] · [Earlier version history](docs/VERSIONING.md)

[apk]: https://github.com/Bropdrop/STORMOS/actions/runs/48229626004/artifacts/16250060650
[drill]: https://github.com/Bropdrop/STORMOS/blob/0d8dc95914a98851328e1a990ae377f78c4fe2e8/docs/STORM_HALL_DRILL.md
[pr]: https://github.com/Bropdrop/STORMOS/pull/9
[hall]: https://github.com/Bropdrop/STORMOS/raw/0d8dc95914a98851328e1a990ae377f78c4fe2e8/app/src/main/res/drawable-nodpi/storm_hall.webp
[gateway]: https://github.com/Bropdrop/STORMOS/blob/0d8dc95914a98851328e1a990ae377f78c4fe2e8/tools/storm_gateway/README.md
[language]: https://github.com/Bropdrop/STORMOS/blob/0d8dc95914a98851328e1a990ae377f78c4fe2e8/docs/STORM_LANGUAGE.md
[capabilities]: https://github.com/Bropdrop/STORMOS/blob/0d8dc95914a98851328e1a990ae377f78c4fe2e8/docs/CAPABILITY_MAP.md
[ci]: https://github.com/Bropdrop/STORMOS/actions/runs/48229626012

[field-test]: https://github.com/Bropdrop/STORMOS/blob/0d8dc95914a98851328e1a990ae377f78c4fe2e8/TESTING.md#measure-the-two-phone-range
[emergency]: https://www.novascotia.ca/911-emergency-when-call
[drill-pdf]: https://github.com/Bropdrop/STORMOS/raw/pilot/storm-mode/docs/STORM_HALL_DRILL.pdf
[field-preview]: https://github.com/Bropdrop/STORMOS/blob/pilot/storm-mode/docs/images/stormos-field-console.png
