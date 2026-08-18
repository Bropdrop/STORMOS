# Architecture

Pollen is a **private AI operating layer for Android**.

## Product identity

The primary identity is not mesh or agents. Those are implementation features.

The product is:

> The private AI layer that turns Android phones into autonomous assistants.

## Product-level core loop

`Phone event -> brain decision -> action -> memory update`

That remains the product abstraction. Internally, decisions are being decomposed into an auditable engineering loop:

`EVENT -> EVIDENCE -> POLICY -> SELECTION -> AUTHORITY -> ACTION -> VERIFICATION -> MEMORY/AUDIT`

The decomposition is deliberate: observations are not authority, scores cannot bypass policy, and effects remain separate from decision logic.

## Decision pipeline foundation

The shadow route-decision branch is a **candidate Alpha 10.64** milestone following the established Alpha 10.25–10.63 engineering line.

Its initial flow is:

`ROUTE CANDIDATE -> EVIDENCE HYDRATION -> HARD POLICY -> DETERMINISTIC SCORE -> SHADOW TRACE`

The pipeline is non-authoritative. Existing field-proven route behavior remains in control while the new path is tested for equivalence. See `docs/DECISION_PIPELINE.md`.

## Main subsystems

### 1. OS layer
- foreground brain service
- notification listener
- call-screening scaffold
- explicit user activation boundary
- intent routing

### 2. Brain
- local LLM manager
- Gemini Nano adapter hook
- deterministic fallback model for offline testing
- decision normalization

### 3. Memory
- local-first memory direction
- event bus / state pipeline
- room for CRDT-style sync later if retained

### 4. Action layer
- app intents
- notification actions
- future SMS/call/calendar/camera hooks

### 5. Nearby cooperation
- peer discovery
- routing by capability
- trust-aware delegation
- optional transport abstraction

### 6. Decision pipeline
- typed evidence with provenance
- explicit failure classes
- hard-policy gating before scoring
- deterministic scoring only for eligible candidates
- side-effect-free decision traces
- shadow-mode migration path for proven systems

## Current status

This repo is intended for:
- local testing
- UX validation
- architecture feedback
- early privacy/security review

It is not yet a privileged Android system component or custom ROM.
