package com.stackbleedctrl.pollen.agentfabric

/**
 * Provider-neutral ingress seam for future ChatGPT, Grok, Gemini, local-model,
 * or Android AppFunctions/MCP adapters.
 *
 * This foundation intentionally does not call mesh transport or device APIs.
 */
class AgentFabricGateway(
    private val authorityGate: AgentAuthorityGate = AgentAuthorityGate()
) {
    fun reviewProposal(
        proposal: AgentProposal,
        localCapabilities: Collection<CapabilityDescriptor>,
        context: AuthorityContext
    ): AuthorityDecision {
        val descriptor = localCapabilities.firstOrNull { it.capability == proposal.capability }
        return authorityGate.evaluate(proposal, descriptor, context)
    }

    companion object {
        fun foundationCapabilities(): List<CapabilityDescriptor> = listOf(
            CapabilityDescriptor(
                capability = AgentCapability.PING,
                sensitivity = CapabilitySensitivity.PASSIVE,
                available = true,
                requiresExplicitUserApproval = false
            ),
            CapabilityDescriptor(
                capability = AgentCapability.DEVICE_STATUS,
                sensitivity = CapabilitySensitivity.PASSIVE,
                available = true,
                requiresExplicitUserApproval = false
            ),
            CapabilityDescriptor(
                capability = AgentCapability.LOCATION_REQUEST,
                sensitivity = CapabilitySensitivity.SENSITIVE,
                available = true,
                requiresExplicitUserApproval = true
            )
        )
    }
}
