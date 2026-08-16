package com.stackbleedctrl.pollen.agentfabric

/**
 * Provider-neutral identity for an external or local AI agent.
 * The provider name is descriptive only and never grants authority.
 */
data class AgentIdentity(
    val provider: String,
    val agentId: String,
    val sessionId: String
)

enum class AgentCapability {
    PING,
    DEVICE_STATUS,
    LOCATION_REQUEST
}

enum class CapabilitySensitivity {
    PASSIVE,
    SENSITIVE
}

data class CapabilityDescriptor(
    val capability: AgentCapability,
    val sensitivity: CapabilitySensitivity,
    val available: Boolean,
    val requiresExplicitUserApproval: Boolean
)

data class AgentProposal(
    val proposalId: String,
    val agent: AgentIdentity,
    val targetNodeId: String,
    val capability: AgentCapability,
    val purpose: String,
    val createdAtEpochMs: Long
)

data class AuthorityContext(
    val featureEnabled: Boolean,
    val peerTrusted: Boolean,
    val liveRouteAvailable: Boolean,
    val userApprovalGranted: Boolean,
    val nowEpochMs: Long,
    val maxProposalAgeMs: Long = DEFAULT_MAX_PROPOSAL_AGE_MS
) {
    companion object {
        const val DEFAULT_MAX_PROPOSAL_AGE_MS: Long = 60_000L
    }
}

enum class AuthorityDecisionType {
    ALLOW,
    REQUIRE_USER_APPROVAL,
    DENY
}

data class AuthorityDecision(
    val type: AuthorityDecisionType,
    val reason: String
)

data class EvidenceEnvelope(
    val proposalId: String,
    val sourceNodeId: String,
    val capability: AgentCapability,
    val measuredAtEpochMs: Long,
    val payload: String,
    val verified: Boolean,
    val verificationNote: String
)
