# POLLEN-OS Alpha 5.0 — Public Field Beta Checklist

## Build verification

- [ ] `./gradlew assembleDebug` succeeds
- [ ] `versionCode = 50`
- [ ] `versionName = "5.0.0-beta-rc"`
- [ ] Build label is `Alpha 5.0-public-field-beta-rc`
- [ ] APK installs on at least two Android devices
- [ ] Foreground Brain service starts
- [ ] Peer discovery works
- [ ] Trust confirmation works
- [ ] Mission message works
- [ ] Mission ACK works
- [ ] Tester log export works

## Safety verification

- [ ] README includes experimental/non-emergency disclaimer
- [ ] TESTING.md includes experimental/non-emergency disclaimer
- [ ] Coordinate sharing is explicit-consent gated
- [ ] Coordinate denial path works
- [ ] Coordinate payload requires sensitive-trusted route
- [ ] Mission ACK retry is manual and retry-limited
- [ ] Trusted re-route is mission-only
- [ ] Relay scoring does not bypass sensitive payload restrictions
- [ ] Tester logs clearly show route decisions

## Tester funnel

- [ ] GitHub release has APK attached
- [ ] GitHub release links README
- [ ] GitHub release links TESTING.md
- [ ] GitHub release links issue template
- [ ] Release notes include known limitations
- [ ] Release notes include recommended test scenarios
- [ ] Release notes include what testers should submit

## Suggested GitHub release title

`POLLEN-OS Alpha 5.0 — Public Field Beta RC`

## Suggested short release description

POLLEN-OS Alpha 5.0 is the first public field beta release candidate for the off-grid Android mission mesh. It includes trust-gated mission routing, route decision history, controlled ACK retry, relay scoring, path receipts, session-key instrumentation, stability sampling, and analytics export v2.

Experimental field-test software only. Not emergency-certified. Do not rely on it as your only communications, rescue, medical, or life-safety system.

## Tester issue title format

`Alpha 5.0 Field Test — [Device 1] + [Device 2] — [Distance]`

## Tester report checklist

- [ ] Device models
- [ ] Android versions
- [ ] Number of devices
- [ ] Distance tested
- [ ] Indoor/outdoor environment
- [ ] Peer discovery result
- [ ] Trust confirmation result
- [ ] Mission message result
- [ ] Mission ACK result
- [ ] Relay scoring result, if tested
- [ ] Coordinate consent result, if tested
- [ ] Stability sample result
- [ ] Exported tester log
- [ ] Screenshots
