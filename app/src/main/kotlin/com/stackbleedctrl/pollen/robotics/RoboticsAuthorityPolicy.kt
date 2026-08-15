package com.stackbleedctrl.pollen.robotics

enum class RoboticsActionClass {
    OBSERVE,
    REQUEST_TELEMETRY,
    PROPOSE_COMMAND,
    EXECUTE_MOTION
}

enum class RoboticsAuthorityDecision {
    ALLOWED_READ_ONLY,
    HUMAN_APPROVAL_REQUIRED,
    BLOCKED_NO_TRUSTED_LINK,
    BLOCKED_AUTONOMOUS_EXECUTION
}

/**
 * POLLEN remains advisory around physical systems. Read-only observation may
 * proceed over a trusted link. Commands may be proposed but require an explicit
 * human approval path in a future adapter. Autonomous motion execution is not
 * authorized by this layer.
 */
object RoboticsAuthorityPolicy {
    fun decide(
        action: RoboticsActionClass,
        trustedControlLink: Boolean
    ): RoboticsAuthorityDecision {
        if (!trustedControlLink) return RoboticsAuthorityDecision.BLOCKED_NO_TRUSTED_LINK

        return when (action) {
            RoboticsActionClass.OBSERVE,
            RoboticsActionClass.REQUEST_TELEMETRY -> RoboticsAuthorityDecision.ALLOWED_READ_ONLY
            RoboticsActionClass.PROPOSE_COMMAND -> RoboticsAuthorityDecision.HUMAN_APPROVAL_REQUIRED
            RoboticsActionClass.EXECUTE_MOTION -> RoboticsAuthorityDecision.BLOCKED_AUTONOMOUS_EXECUTION
        }
    }
}
