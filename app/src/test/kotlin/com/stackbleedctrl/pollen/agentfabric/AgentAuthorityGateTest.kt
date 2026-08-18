package com.stackbleedctrl.pollen.agentfabric

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentAuthorityGateTest {
    private val gate = AgentAuthorityGate()
    private val now = 1_000_000L
    private val agent = AgentIdentity("test-provider", "agent-1", "session-1")

    @Test
    fun disabledFabricFailsClosed() {
        val decision = gate.evaluate(
            proposal(AgentCapability.PING),
            descriptor(AgentCapability.PING, approval = false),
            context(featureEnabled = false)
        )
        assertEquals(AuthorityDecisionType.DENY, decision.type)
    }

    @Test
    fun untrustedPeerFailsClosed() {
        val decision = gate.evaluate(
            proposal(AgentCapability.DEVICE_STATUS),
            descriptor(AgentCapability.DEVICE_STATUS, approval = false),
            context(peerTrusted = false)
        )
        assertEquals(AuthorityDecisionType.DENY, decision.type)
    }

    @Test
    fun sensitiveCapabilityRequiresExplicitApproval() {
        val decision = gate.evaluate(
            proposal(AgentCapability.LOCATION_REQUEST),
            descriptor(AgentCapability.LOCATION_REQUEST, approval = true),
            context(userApprovalGranted = false)
        )
        assertEquals(AuthorityDecisionType.REQUIRE_USER_APPROVAL, decision.type)
    }

    @Test
    fun approvedFreshTrustedProposalMayProceed() {
        val decision = gate.evaluate(
            proposal(AgentCapability.LOCATION_REQUEST),
            descriptor(AgentCapability.LOCATION_REQUEST, approval = true),
            context(userApprovalGranted = true)
        )
        assertEquals(AuthorityDecisionType.ALLOW, decision.type)
    }

    @Test
    fun staleProposalFailsClosed() {
        val decision = gate.evaluate(
            proposal(AgentCapability.PING, createdAt = now - 60_001L),
            descriptor(AgentCapability.PING, approval = false),
            context()
        )
        assertEquals(AuthorityDecisionType.DENY, decision.type)
    }

    private fun proposal(capability: AgentCapability, createdAt: Long = now) = AgentProposal(
        proposalId = "proposal-1",
        agent = agent,
        targetNodeId = "node-b",
        capability = capability,
        purpose = "test bounded capability",
        createdAtEpochMs = createdAt
    )

    private fun descriptor(capability: AgentCapability, approval: Boolean) = CapabilityDescriptor(
        capability = capability,
        sensitivity = if (approval) CapabilitySensitivity.SENSITIVE else CapabilitySensitivity.PASSIVE,
        available = true,
        requiresExplicitUserApproval = approval
    )

    private fun context(
        featureEnabled: Boolean = true,
        peerTrusted: Boolean = true,
        liveRouteAvailable: Boolean = true,
        userApprovalGranted: Boolean = false
    ) = AuthorityContext(
        featureEnabled = featureEnabled,
        peerTrusted = peerTrusted,
        liveRouteAvailable = liveRouteAvailable,
        userApprovalGranted = userApprovalGranted,
        nowEpochMs = now
    )
}
