# POLLEN-OS Codex Guardrails

You are working on POLLEN-OS, a private Android-native coordination layer.

CRITICAL RULES:
- Do not break the existing two-phone core.
- Do not rewrite MainViewModel transport, NearbyMeshCoordinator crypto/route logic, MeshCrypto, or existing tested task behavior unless explicitly required.
- All Alpha 7/8/9 future features must be scaffolded behind feature flags and default OFF unless they are passive UI/export/model additions.
- No autonomous drone, robot, location, camera, or relay execution.
- No sensitive actions without explicit user approval.
- New code must be additive, isolated, and buildable.
- Preserve existing task types and packet behavior.
- Keep current two-phone tests valid: Start Brain, trust peer, send message, request coordinates, approve, NAV appears, export tester log.
- Always run ./gradlew assembleDebug before final response.
- Summarize changed files and what was intentionally not touched.

Project architecture:
Core engine = identity, trust, peer-key encrypted MeshPacket, TASK_REQUEST/TASK_RESULT, mission ACK, coordinate consent, NAV, tester logs.
Future layers should plug into this substrate without affecting live core routing.
