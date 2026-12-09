# POLLEN-OS Evidence-Backed Capability Map

This document is the claim ledger. It records capability state; it is not a wishlist.

| Capability | State | Invariant / authority boundary | Required evidence before PROVEN | Current evidence note |
|---|---|---|---|---|
| Nearby trusted mesh core | ADVERSARIAL_TESTED | trusted-peer and packet/crypto behavior preserved | clean Android build + multi-device regression | historical field evidence exists; current integration branch must be revalidated before promotion |
| Consent-gated coordinate exchange | ADVERSARIAL_TESTED | no coordinate disclosure without explicit approval | timeout/deny/stale/process-recreation tests + two-device field pass | field history exists; new Android lifecycle work awaits build/device regression |
| Mission ACK/NAV proof path | ADVERSARIAL_TESTED | ACK identity and NAV provenance cannot be inferred from unrelated/stale evidence | automated invariant tests + field regression | historical field evidence exists; promotion evidence pending consolidation |
| Android lifecycle/service hardening | IMPLEMENTED | explicit activation; fail-closed restoration; truthful foreground-service readiness | JVM tests + `assembleDebug` + device lifecycle regression | implemented on isolated Alpha 10.25–10.41 branch; not build-proven yet |
| Spatial Mesh | IMPLEMENTED | capture and sharing are separate explicit authorities | Android capability tests + bounded preview + privacy/adversarial tests + device evidence | contracts/adapters/session boundaries only; no live spatial mapping claim |
| Local AI / Private Memory | IMPLEMENTED | local-only inference; explicit memory authority; no silent cloud fallback | real on-device engine test + provenance tests + privacy tests | engine/orchestration contracts exist; no production inference claim |
| Drone / Robotics | IMPLEMENTED | telemetry observation does not grant motion authority | adapter tests + trusted-source tests + hardware-in-loop evidence before any control claim | read-only contracts only; autonomous motion blocked |
| Vehicle / Convoy | IMPLEMENTED | advisory telemetry does not grant actuator authority | adapter/freshness tests + device/vehicle evidence | read-only/advisory contracts only; actuator control blocked |
| Resident Storm Mode | IMPLEMENTED | Opt-in, durable writes, explicit Nearby handoff, recipient-only check-ins and locally pinned notice issuers | Multi-phone hall drill, verified feeds and language review | The JVM drill restarts the carrier, returns a pickup reply and a corrected closure. The debug HTTP drill tests a chosen contact’s signed receipt and duplicate suppression. [Volunteer guide](STORM_HALL_DRILL.md) · [Gateway protocol and checks](../tools/storm_gateway/README.md) |
| Direct Bluetooth range trial | IMPLEMENTED | Operator starts both roles. The separate GATT service exchanges practice challenges only. A coded result needs a matching reply and observed TX and RX modes. | Two-phone walk test comparing Nearby and LE Coded at the same measured separations | Native hardware capability and a sighting alone do not establish distance. The 1 km target needs a physical round trip. [Range drill](../TESTING.md#measure-the-two-phone-range) |
| Emergency help and address beacons | IMPLEMENTED | The resident places the call in the phone dialler. A separate one-hour address beacon is encrypted for one verified contact after explicit review and is forwarded over approved Nearby links. | Check dialler handoff without calling 911 and verify local beacon exchange on two physical phones | The gateway rejects address beacons and their receipts. A relay or contact acknowledgement does not establish emergency dispatch. |

## Updating this map

A milestone may update a row only when its evidence changes. New code normally moves a capability to **IMPLEMENTED**, not **PROVEN**. The PR or evidence artifact that justifies a state transition should be referenced in the corresponding evidence note.
