# POLLEN Decision Pipeline

## Alpha 10.25 status

Alpha 10.25 introduces a side-effect-free decision pipeline foundation for route selection.

The pipeline is intentionally **shadow only**. Existing route and mission behavior remains authoritative. The new path may observe, hydrate, filter, score, and explain a candidate, but it may not send packets, mutate trust, authorize coordinate sharing, or execute mission effects.

## Engineering loop

`EVENT -> EVIDENCE -> POLICY -> SELECTION -> AUTHORITY -> ACTION -> VERIFICATION -> MEMORY/AUDIT`

Alpha 10.25 implements only the left side of that loop:

`ROUTE CANDIDATE -> EVIDENCE -> HARD POLICY -> SCORE -> SHADOW DECISION TRACE`

## Invariants

1. Hard policy is evaluated before scoring.
2. Trust is a gate, never a score weight.
3. A missing live send channel fails closed for route selection.
4. Stale or unknown peer freshness fails closed.
5. Transport readiness must be proven before scoring.
6. Failed hard policy produces no score.
7. Shadow mode cannot authorize side effects.
8. Existing field-proven routing remains authoritative until equivalence is demonstrated.

## Failure classes

Evidence can be tagged as:

- `OPTIONAL`
- `DEGRADABLE`
- `REQUIRED`
- `AUTHORITY_CRITICAL`

This gives later pipeline stages a typed way to distinguish harmless missing context from evidence whose absence must fail closed.

## Why this exists

POLLEN already has trusted-peer state, live-channel state, route freshness, transport readiness, consent handling, ACK evidence, and mission audit behavior. Alpha 10.25 does not replace those systems. It creates a deterministic, inspectable structure that can consume their evidence without hiding authority inside UI or scoring code.

## Next proof

Alpha 10.26 should run this evaluator from live route-state transitions and record the shadow trace beside the existing route decision. The acceptance criterion is equivalence on known field cases before any authority migrates into the new pipeline.
