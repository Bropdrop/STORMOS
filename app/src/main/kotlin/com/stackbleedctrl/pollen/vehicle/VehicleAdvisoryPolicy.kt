package com.stackbleedctrl.pollen.vehicle

enum class VehicleAction {
    READ_TELEMETRY,
    COMPUTE_SPACING_ADVICE,
    BROADCAST_CONVOY_STATUS,
    CONTROL_STEERING_OR_THROTTLE
}

enum class VehicleAuthorityDecision {
    ALLOWED_ADVISORY,
    TRUSTED_ROUTE_REQUIRED,
    BLOCKED_VEHICLE_CONTROL
}

/**
 * Vehicle/convoy mode is coordination and advisory only. POLLEN may reason over
 * telemetry and publish human-readable spacing/status guidance across a trusted
 * route, but it is not authorized to control steering, throttle, braking, or
 * other vehicle actuators.
 */
object VehicleAdvisoryPolicy {
    fun decide(
        action: VehicleAction,
        trustedRouteAvailable: Boolean
    ): VehicleAuthorityDecision {
        if (action == VehicleAction.CONTROL_STEERING_OR_THROTTLE) {
            return VehicleAuthorityDecision.BLOCKED_VEHICLE_CONTROL
        }
        if (!trustedRouteAvailable && action == VehicleAction.BROADCAST_CONVOY_STATUS) {
            return VehicleAuthorityDecision.TRUSTED_ROUTE_REQUIRED
        }
        return VehicleAuthorityDecision.ALLOWED_ADVISORY
    }
}
