# POLLEN Distributed Agent Fabric

Status: **research foundation / default-off / no runtime execution claim**

## Product thesis

Single-device AI control is becoming a commodity capability. POLLEN should not compete on making an LLM tap one Android screen. Its stronger opportunity is to provide a trusted, offline-first substrate in which heterogeneous AI agents can propose bounded work across multiple Android nodes while POLLEN retains authority over identity, trust, consent, routing, execution, evidence, and failure.

The agent is a proposer, never the root of authority.

```text
external/local agent
    -> provider adapter
    -> AgentProposal
    -> capability declaration
    -> trust + live-route check
    -> explicit human approval where required
    -> bounded execution seam
    -> measured result
    -> EvidenceEnvelope
    -> verification
    -> result returned to agent or fail closed
```

## Engineering invariants

1. **Agents propose; POLLEN authorizes.** Model confidence, provider identity, or natural-language insistence never grants device authority.
2. **Provider-neutral core.** ChatGPT, Grok, Gemini, local models, Android AppFunctions/MCP, or future providers must terminate at the same typed proposal boundary.
3. **No hidden privilege escalation.** A provider adapter may translate intent into a proposal but may not bypass trust, consent, capability, freshness, or route checks.
4. **Capability truth before action.** A capability must be declared available on the target node before it can be considered.
5. **Remembered trust is not a live route.** Both trust and current route evidence are required.
6. **Sensitive capabilities require explicit authority.** LOCATION_REQUEST remains user-approved; future camera, microphone, messages, robotics, and vehicle capabilities must receive separately defined policy.
7. **Fresh proposals only.** Stale, future-dated, malformed, unknown, or mismatched proposals fail closed.
8. **Evidence is distinct from execution.** Execution success is not accepted until its evidence contract is satisfied.
9. **No transport rewrite.** The existing field-tested TASK_REQUEST/TASK_RESULT, crypto, ACK, consent, NAV, and relay primitives remain the regression base.
10. **No capability promotion by documentation.** Scaffolded, unit-proven, build-proven, and field-proven remain distinct claim levels.

## Alpha AF-0 foundation

The first bounded capability vocabulary is intentionally tiny:

- `PING` — passive
- `DEVICE_STATUS` — passive
- `LOCATION_REQUEST` — sensitive; explicit user approval required

The foundation introduces:

- `AgentIdentity`
- `AgentProposal`
- `AgentCapability`
- `CapabilityDescriptor`
- `AuthorityContext`
- `AgentAuthorityGate`
- `AuthorityDecision`
- `EvidenceEnvelope`
- `AgentFabricGateway`

No class in AF-0 calls Nearby transport, Android device APIs, camera, location services, SMS, phone, robotics, vehicle controls, or the existing ActionExecutor.

## Proof ladder

### AF-0 — authority foundation

Hypothesis: an AI-originated request can be represented without granting the AI execution authority.

Proof target: pure unit tests demonstrate default-off behavior, trust gating, live-route gating, freshness rejection, and explicit approval for sensitive capabilities.

### AF-1 — local dry-run adapter

Translate a synthetic provider request into `AgentProposal`, evaluate it, and emit an audit record. Still no mesh execution.

### AF-2 — existing-core bridge

Map only `PING` and `DEVICE_STATUS` proposals into the existing tested task path after authorization. Do not add a new transport packet type until evidence shows the existing path is insufficient.

### AF-3 — consent-bound remote location

Bridge `LOCATION_REQUEST` to the existing coordinate consent workflow. The external agent must never be able to approve the request itself.

### AF-4 — evidence binding

Return an `EvidenceEnvelope` tied to proposal ID, source node, capability, measurement time, and verification status. Define replay and duplicate-result behavior.

### AF-5 — heterogeneous provider adapters

Add provider adapters one at a time. Adapters must remain unprivileged translators into the same proposal interface.

### AF-6 — multi-hop agent delegation research

Only after AF-0 through AF-5 are proven, explore capability discovery and delegation across more than one trusted route. Delegation must preserve original requester identity, purpose, authority scope, and evidence lineage.

## Explicitly out of scope for the foundation

- autonomous screen tapping
- AccessibilityService-based unrestricted control
- agent-approved consent
- autonomous camera or microphone capture
- autonomous SMS/calling
- autonomous drone/robot movement
- vehicle actuator control
- unconstrained ReAct loops with device authority
- cloud fallback that silently changes privacy guarantees
- claims that ChatGPT, Grok, Gemini, or any external provider is currently integrated

## Success criterion

The first meaningful demonstration is deliberately modest:

> An external agent proposes `DEVICE_STATUS` for trusted Phone B. POLLEN verifies the feature is enabled, capability is declared, proposal is fresh, peer is trusted, and a live route exists. POLLEN then uses the existing task path, receives a result, binds it to the originating proposal, verifies the evidence contract, and returns the bounded result to the agent.

If any authority or evidence condition cannot be established, the request fails closed.
