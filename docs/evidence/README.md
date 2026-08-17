# POLLEN Evidence Artifacts

This directory is for evidence records, not narrative claims.

Create one Markdown record per executed scenario using a stable name such as:

`YYYY-MM-DD_<commit-short-sha>_<scenario>.md`

## Required record

```text
Capability:
Capability state before test:
Commit SHA:
Build/APK identity:
Device(s):
Android version(s):
Topology:
Scenario:
Invariant under test:
Expected result:
Observed result:
Result: PASS | FAIL
Raw evidence reference:
Notes:
```

## Rules

- A PASS without a commit SHA is not promotion evidence.
- A device test without device/Android identity is incomplete evidence.
- A screenshot may support evidence but does not replace logs or reproducible scenario detail.
- Failed tests remain in the evidence history; do not delete inconvenient results.
- Retesting after a fix creates a new record rather than rewriting the failed record.
- Capability-map state changes must point to the evidence that earned them.
