package com.stackbleedctrl.pollen.storm.ui

import com.stackbleedctrl.pollen.swarm.NearbyRadioStatus
import com.stackbleedctrl.pollen.storm.StormKind
import com.stackbleedctrl.pollen.storm.StormRole

/** View data contains only records the engine allows this resident to read. Times are epoch milliseconds. */
data class StormUiState(
    val enabled: Boolean = false,
    val self: String = "",
    val card: String = "",
    val contacts: List<StormPerson> = emptyList(),
    val items: List<StormRow> = emptyList(),
    val sharingRequested: Boolean = false,
    val nearbyStatus: StormNearbyStatus = StormNearbyStatus.OFF,
    val peers: List<StormPeer> = emptyList(),
    val gatewayBusy: Boolean = false,
    val feedback: StormFeedback? = null
)

data class StormPerson(val id: String, val label: String, val role: StormRole, val selected: Boolean)
data class StormPeer(val id: String, val name: String, val stage: PeerStage, val code: String = "", val sessionId: String = "")
enum class StormNearbyStatus {
    OFF, STARTING, READY, FAILED, PERMISSION_REQUIRED;

    val retryable: Boolean get() = this == FAILED || this == PERMISSION_REQUIRED
}

/** Map SDK callbacks for an owner that has requested Nearby. */
fun NearbyRadioStatus.toStormNearbyStatus(): StormNearbyStatus = when {
    failureReason != null -> StormNearbyStatus.FAILED
    ready -> StormNearbyStatus.READY
    else -> StormNearbyStatus.STARTING
}

enum class PeerStage { CONNECTING, COMPARE, WAITING, TRUSTED }

data class StormRow(
    val id: String,
    val kind: StormKind,
    val issuer: String,
    val issuedAt: Long,
    val expiresAt: Long,
    val text: String,
    val area: String = "",
    val parent: String = "",
    val recipient: String = "",
    val role: StormRole = StormRole.NEIGHBOR,
    val delivery: StormDelivery = StormDelivery.NONE,
    val canReply: Boolean = false,
    val canResolve: Boolean = false,
    val canCorrect: Boolean = false,
    val canConfirm: Boolean = false,
    val canExport: Boolean = false,
    val canForward: Boolean = false,
    val resolved: Boolean = false,
    val withdrawn: Boolean = false,
    val exported: Boolean = false,
    val relayCount: Int = 0,
    val lastUpdatedAt: Long = issuedAt,
    val updateIssuer: String = "",
    val receivedHere: Boolean = false,
    val unverifiedAmendment: Boolean = false
)
enum class StormDelivery { NONE, LOCAL, RELAYED, CONTACT_CONFIRMED }
data class StormFeedback(val messageRes: Int, val sequence: Long = 0)

sealed interface StormAction {
    object Enable : StormAction
    object Disable : StormAction
    data class Post(val kind: StormKind, val body: String, val area: String, val ttlMinutes: Int, val outward: Boolean,
                    val parent: String = "", val target: StormPeer? = null) : StormAction
    data class CheckIn(val contactIds: List<String>, val outward: Boolean = false) : StormAction
    data class AddressBeacon(val contactId: String, val address: String, val consent: Boolean) : StormAction
    data class AddContact(val card: String, val label: String, val role: StormRole) : StormAction
    data class SelectContact(val id: String, val selected: Boolean) : StormAction
    data class RemoveContact(val id: String) : StormAction
    object StartDiscovery : StormAction
    object StopDiscovery : StormAction
    data class Approve(val peerId: String, val code: String) : StormAction
    data class Disconnect(val peerId: String) : StormAction
    data class Forward(val itemId: String, val peerId: String, val code: String) : StormAction
    data class Confirm(val itemId: String, val outward: Boolean = false) : StormAction
    data class Export(val itemId: String) : StormAction
    object ImportNotices : StormAction
    object FetchMailbox : StormAction
}
