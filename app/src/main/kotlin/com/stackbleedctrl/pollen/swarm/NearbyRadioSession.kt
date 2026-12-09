package com.stackbleedctrl.pollen.swarm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class NearbyRoleStatus {
    object Idle : NearbyRoleStatus()
    object Starting : NearbyRoleStatus()
    object Active : NearbyRoleStatus()
    data class Failed(val reason: String) : NearbyRoleStatus()

    internal fun description() = when (this) {
        Idle -> "idle"
        Starting -> "starting"
        Active -> "active"
        is Failed -> "failed ($reason)"
    }
}

data class NearbyRadioStatus(
    val advertising: NearbyRoleStatus = NearbyRoleStatus.Idle,
    val discovery: NearbyRoleStatus = NearbyRoleStatus.Idle,
    val sightings: Int = 0,
    val lastConnectionEvent: String? = null,
    val fieldServiceError: String? = null
) {
    val ready: Boolean get() = advertising == NearbyRoleStatus.Active && discovery == NearbyRoleStatus.Active
    val failureReason: String? get() =
        (advertising as? NearbyRoleStatus.Failed)?.reason ?: (discovery as? NearbyRoleStatus.Failed)?.reason

    fun description() = "Nearby advertising: ${advertising.description()} · discovery: ${discovery.description()}"
}

internal enum class NearbyRole { ADVERTISING, DISCOVERY }
internal enum class NearbyOwner { FIELD, RESIDENT }

/** Mutated on the main thread, including the SDK's default Task and endpoint callbacks. */
internal class NearbyRadioSession {
    class Attempt(val role: NearbyRole)

    private val owners = mutableSetOf<NearbyOwner>()
    private val attempts = mutableMapOf<NearbyRole, Attempt>()
    private val mutableStatus = MutableStateFlow(NearbyRadioStatus())
    val status = mutableStatus.asStateFlow()

    fun hasOwner(owner: NearbyOwner) = owner in owners

    fun acquire(owner: NearbyOwner): List<Attempt> {
        owners.add(owner)
        if (owner == NearbyOwner.FIELD) fieldServiceFailed(null)
        return NearbyRole.values().filter { it !in attempts }.map { role ->
            Attempt(role).also { attempt ->
                attempts[role] = attempt
                setRole(role, NearbyRoleStatus.Starting)
            }
        }
    }

    fun isCurrent(attempt: Attempt) = attempts[attempt.role] === attempt

    fun fieldServiceFailed(reason: String?) {
        mutableStatus.value = mutableStatus.value.copy(fieldServiceError = reason)
    }

    fun recordSighting() {
        val previous = mutableStatus.value
        val count = if (previous.sightings == Int.MAX_VALUE) Int.MAX_VALUE else previous.sightings + 1
        mutableStatus.value = previous.copy(sightings = count, lastConnectionEvent = "Endpoint found")
    }

    fun recordConnectionEvent(event: String) {
        mutableStatus.value = mutableStatus.value.copy(lastConnectionEvent = event)
    }

    fun complete(attempt: Attempt, failure: String?): Boolean {
        if (!isCurrent(attempt)) return false
        if (failure == null) {
            setRole(attempt.role, NearbyRoleStatus.Active)
        } else {
            attempts.remove(attempt.role)
            setRole(attempt.role, NearbyRoleStatus.Failed(failure))
        }
        return true
    }

    /** Returns true only when the final owner releases the radios. */
    fun release(owner: NearbyOwner): Boolean {
        if (!owners.remove(owner) || owners.isNotEmpty()) return false
        attempts.clear()
        mutableStatus.value = NearbyRadioStatus(fieldServiceError = mutableStatus.value.fieldServiceError)
        return true
    }

    private fun setRole(role: NearbyRole, state: NearbyRoleStatus) {
        val previous = mutableStatus.value
        mutableStatus.value = when (role) {
            NearbyRole.ADVERTISING -> previous.copy(advertising = state)
            NearbyRole.DISCOVERY -> previous.copy(discovery = state)
        }
    }
}
