# StormOS

When the power goes out and a well pump stops, a resident can use StormOS to ask for drinking water. A neighbour can carry the request to the community hall on their phone and bring back a pickup time. Both handoffs work with Bluetooth and Wi-Fi while the phones are offline.

Storm Mode is an opt-in Android pilot for Nova Scotia residents, hall volunteers and volunteer fire departments. The pilot build is available for practice. [Download the pilot APK (ZIP)][apk] · [One-page hall drill][drill] · [Pilot source and review][pr]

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

**Saved on this phone** means the item is stored locally. **Saved by a nearby phone** means the next phone has a copy. **Received by your contact** appears when the chosen family contact confirms the private check-in and their signed receipt gets back to you. Delivery can take as long as the next volunteer trip. For emergencies, use your usual emergency services channel.

A gateway volunteer can import notices or send an individually approved item outward when a connection returns. These are separate actions. The debug pilot uses a local test mailbox. A live municipal or provincial feed still needs an authorized partner. [Test gateway setup][gateway]

Storm Mode includes English and French. The offline Mi’kmaw option displays an English fallback while emergency wording awaits community review. [Language review guide][language]

## Build and verification

The resident pilot is on `pilot/storm-mode`. The build uses JDK 17 and Android SDK 34. The gateway tests also need Python 3 with the `cryptography` package installed.

```sh
git clone --branch pilot/storm-mode https://github.com/Bropdrop/STORMOS.git
cd STORMOS
./gradlew test
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The automated hall drill covered a restarted carrier, a pickup reply, duplicate deliveries, a signed family receipt through the test gateway and a corrected closure. Six Android 14 emulator tests also passed. The physical-phone hall drill and TalkBack walkthrough are still pending. [Pilot build and test results][ci]

StormOS grew out of POLLEN-OS. **Field console** opens the original tools for peer approval, mission messages and acknowledgements, consent to share coordinates, NAV and tester-log export. [Field console testing](TESTING.md) · [Capability map][capabilities] · [Earlier version history](docs/VERSIONING.md)

[apk]: https://github.com/Bropdrop/STORMOS/actions/runs/48224202067/artifacts/16247780080
[drill]: https://github.com/Bropdrop/STORMOS/blob/925dbe24f3cd80e78dbff10e2401de099c6cdce2/docs/STORM_HALL_DRILL.md
[pr]: https://github.com/Bropdrop/STORMOS/pull/9
[hall]: https://github.com/Bropdrop/STORMOS/raw/925dbe24f3cd80e78dbff10e2401de099c6cdce2/app/src/main/res/drawable-nodpi/storm_hall.webp
[gateway]: https://github.com/Bropdrop/STORMOS/blob/925dbe24f3cd80e78dbff10e2401de099c6cdce2/tools/storm_gateway/README.md
[language]: https://github.com/Bropdrop/STORMOS/blob/925dbe24f3cd80e78dbff10e2401de099c6cdce2/docs/STORM_LANGUAGE.md
[capabilities]: https://github.com/Bropdrop/STORMOS/blob/925dbe24f3cd80e78dbff10e2401de099c6cdce2/docs/CAPABILITY_MAP.md
[ci]: https://github.com/Bropdrop/STORMOS/actions/runs/48224202067
