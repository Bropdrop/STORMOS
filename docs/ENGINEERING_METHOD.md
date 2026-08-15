# POLLEN-OS Engineering Method

POLLEN-OS is developed through three linked layers:

1. **Product thesis** — why a capability should exist and what user problem it addresses.
2. **Engineering invariants** — properties the implementation must preserve even under failure, lifecycle disruption, malformed input, stale evidence, or denied authority.
3. **Evidence-backed capability map** — what the repository may truthfully claim today and the evidence supporting that claim.

## Capability lifecycle

Every capability moves through the same state machine:

`HYPOTHESIS -> IMPLEMENTED -> ADVERSARIAL_TESTED -> PROVEN -> PROMOTED`

- **HYPOTHESIS**: desired behavior; no implementation claim.
- **IMPLEMENTED**: code exists. This is not proof.
- **ADVERSARIAL_TESTED**: defined failure/edge cases have executed against the implementation.
- **PROVEN**: required automated and/or field evidence passed under documented conditions.
- **PROMOTED**: the proven capability is intentionally included in a release/public claim.

A capability may move backward when evidence is invalidated by a regression, architecture change, Android platform change, or newly discovered failure mode.

## Claim rule

**Claims point backward to evidence. Roadmaps point forward to hypotheses.**

A roadmap entry must never be described as live merely because scaffolding, an adapter, UI, or policy contract exists.

## Milestone contract

Each engineering milestone should identify:

- product thesis served;
- invariants affected;
- capability state before and after;
- implementation boundary;
- adversarial cases;
- evidence required for proof;
- protected systems intentionally not changed;
- remaining unproven claims.

## POLLEN proof hierarchy

Evidence may include JVM/unit tests, Android build evidence, emulator/device tests, multi-phone field tests, exported tester logs, and reproducible failure-path tests. Evidence must state its conditions; a two-phone proof does not automatically prove arbitrary topology, range, Android versions, or life-safety suitability.

## Promotion discipline

Engineering Alpha 10.x work accumulates evidence. Public Alpha 3.0 RC promotion selects only capabilities whose required evidence is complete. Mergeability, code volume, UI presence, or agent confidence are never substitutes for proof.
