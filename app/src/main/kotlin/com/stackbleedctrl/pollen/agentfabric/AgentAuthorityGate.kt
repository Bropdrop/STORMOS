package com.stackbleedctrl.pollen.agentfabric

/**
 * Pure, fail-closed authority gate for AI-originated proposals.
 * It never executes a capability. It only decides whether execution may be considered.
 */
class AgentAuthorityGate {

    fun evaluate(
        proposal: AgentProposal,
        descriptor: CapabilityDescriptor?,
        context: AuthorityContext
    ): AuthorityDecision {
        if (!context.featureEnabled) {
            return deny("agent fabric disabled")
        }
        if (descriptor == null || descriptor.capability != proposal.capability) {
            return deny("capability not declared")
        }
        if (!descriptor.available) {
            return deny("capability unavailable on target node")
        }
        if (proposal.purpose.isBlank()) {
            return deny("purpose required")
        }
        val ageMs = context.nowEpochMs - proposal.createdAtEpochMs
        if (ageMs < 0L || ageMs > context.maxProposalAgeMs) {
            return deny("proposal stale or timestamp invalid")
        }
        if (!context.peerTrusted) {
            return deny("target peer not trusted")
        }
        if (!context.liveRouteAvailable) {
            return deny("no live route to target peer")
        }
        if (descriptor.requiresExplicitUserApproval && !context.userApprovalGranted) {
            return AuthorityDecision(
                type = AuthorityDecisionType.REQUIRE_USER_APPROVAL,
                reason = "explicit user approval required"
            )
        }
        return AuthorityDecision(
            type = AuthorityDecisionType.ALLOW,
            reason = "bounded proposal satisfies current authority gates"
        )
    }

    private fun deny(reason: String) = AuthorityDecision(
        type = AuthorityDecisionType.DENY,
        reason = reason
    )
}
