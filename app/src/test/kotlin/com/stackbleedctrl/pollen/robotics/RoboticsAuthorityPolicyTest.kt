package com.stackbleedctrl.pollen.robotics

import org.junit.Assert.assertEquals
import org.junit.Test

class RoboticsAuthorityPolicyTest {
    @Test fun `untrusted link blocks all robotics actions`() {
        RoboticsActionClass.entries.forEach { action ->
            assertEquals(
                RoboticsAuthorityDecision.BLOCKED_NO_TRUSTED_LINK,
                RoboticsAuthorityPolicy.decide(action, trustedControlLink = false)
            )
        }
    }

    @Test fun `trusted telemetry is read only allowed`() {
        assertEquals(
            RoboticsAuthorityDecision.ALLOWED_READ_ONLY,
            RoboticsAuthorityPolicy.decide(RoboticsActionClass.REQUEST_TELEMETRY, true)
        )
    }

    @Test fun `command proposal requires human approval`() {
        assertEquals(
            RoboticsAuthorityDecision.HUMAN_APPROVAL_REQUIRED,
            RoboticsAuthorityPolicy.decide(RoboticsActionClass.PROPOSE_COMMAND, true)
        )
    }

    @Test fun `autonomous motion execution remains blocked`() {
        assertEquals(
            RoboticsAuthorityDecision.BLOCKED_AUTONOMOUS_EXECUTION,
            RoboticsAuthorityPolicy.decide(RoboticsActionClass.EXECUTE_MOTION, true)
        )
    }
}
