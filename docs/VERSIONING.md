# POLLEN-OS Versioning and Evidence Policy

## Purpose

POLLEN-OS separates public field-test releases from internal engineering milestones so a high internal milestone number cannot be mistaken for a shipped or validated public release.

## Public release line

The public field-test line is the version a tester or external reviewer should use when discussing packaged releases.

Current baseline: `Alpha 2.24-release-polish`

Next target: `Alpha 3.0 RC`

Alpha 3.0 RC is a promotion target, not an automatic alias for the newest engineering branch.

## Internal engineering line

The Alpha 10.x line records incremental engineering milestones. It may include policies, tests, Android lifecycle hardening, adapter seams, readiness gates, and experimental modules that have not yet been promoted to a public build.

Internal milestone numbers communicate engineering sequence only. They do not imply public release maturity.

## Promotion gate

An internal capability may be promoted into the public release line only when the evidence required for that capability exists.

Minimum labels:

- `IMPLEMENTED`: code exists.
- `UNIT_PROVEN`: relevant automated tests executed successfully.
- `BUILD_PROVEN`: Android build executed successfully for the relevant commit.
- `FIELD_PROVEN`: physical-device behavior demonstrated under recorded conditions.
- `SCAFFOLDED`: interface/readiness/policy exists but runtime capability is not active.

Where a capability affects consent, trust, privacy, routing, coordinates, ACK/NAV provenance, hardware control, or persistent state, promotion should require explicit regression evidence for the protected invariant.

## Protected field core

The following areas should not be casually rewritten during roadmap work:

- Nearby mesh transport behavior
- peer crypto/key behavior
- packet/task compatibility
- explicit trust behavior
- coordinate consent
- mission ACK binding
- NAV provenance
- relay behavior already demonstrated in field tests

Changes to these areas require a concrete defect, migration requirement, or stronger invariant plus regression evidence.

## Future modules

Spatial Mesh, Local AI / Private Memory, Drone / Robotics, Vehicle / Convoy, and Tricorder capabilities must distinguish among:

1. readiness reporting,
2. policy/authority contract,
3. adapter implementation,
4. bounded runtime activation,
5. build proof,
6. physical-device proof.

Do not collapse these stages into a single `supported` or `active` claim.

## Release rule

**Engineering milestones accumulate evidence. Public releases promote evidence-backed capability.**
