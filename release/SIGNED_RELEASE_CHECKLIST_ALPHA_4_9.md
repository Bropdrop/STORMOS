# POLLEN-OS Alpha 4.9 — Signed Release Checklist

## Pre-build

- [ ] Confirm `./gradlew assembleDebug` succeeds
- [ ] Confirm `versionCode = 49`
- [ ] Confirm `versionName = "4.9.0-alpha"`
- [ ] Confirm build label is `Alpha 4.9-signed-release-apk-prep`
- [ ] Confirm README and TESTING.md still point testers to the latest APK/release
- [ ] Confirm no emergency/life-safety claims are introduced
- [ ] Confirm coordinate consent language remains visible
- [ ] Confirm tester export includes Alpha 4.x analytics

## Signing preparation

- [ ] Confirm release keystore location
- [ ] Confirm keystore password is not committed
- [ ] Confirm signing config uses local/private Gradle properties
- [ ] Confirm release APK builds locally
- [ ] Confirm APK installs on test device
- [ ] Confirm launcher icon and app label render correctly
- [ ] Confirm foreground service starts
- [ ] Confirm two-device peer discovery
- [ ] Confirm tester log export works

## GitHub release preparation

- [ ] Draft GitHub release title:
  `POLLEN-OS Alpha 4.9 — Signed Release APK Prep`

- [ ] Attach APK artifact
- [ ] Include release notes
- [ ] Include safety disclaimer
- [ ] Link README
- [ ] Link TESTING.md
- [ ] Link issue template for field reports

## Release safety disclaimer

POLLEN-OS is experimental alpha software for field testing and research. It is not emergency-certified and must not be relied on as the only communications, rescue, medical, or life-safety system.

## Post-release tester request

Ask testers to submit:

- Android model
- Android version
- Number of devices tested
- Distance tested
- Whether peer discovery worked
- Whether mission ACK worked
- Whether relay scoring appeared
- Whether coordinate consent behaved correctly
- Exported tester log
