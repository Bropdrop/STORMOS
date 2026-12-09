package com.stackbleedctrl.pollen.storm

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.storm.ui.*
import com.stackbleedctrl.pollen.swarm.NearbyMeshCoordinator
import com.stackbleedctrl.pollen.swarm.NearbyRadioStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@HiltViewModel
class StormViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mesh: NearbyMeshCoordinator
) : ViewModel(), StormNearbyLink.Listener {
    private val prefs = context.getSharedPreferences("storm_options", Context.MODE_PRIVATE)
    private val enabledAtLaunch = prefs.getBoolean("enabled", false)
    var state by mutableStateOf(StormUiState(enabled = enabledAtLaunch))
        private set
    private val serial = Mutex()
    private var sequence = 0L
    private var revision = 0

    init {
        if (enabledAtLaunch) task { refresh() }
        viewModelScope.launch {
            mesh.radioStatus.collectLatest { updateNearbyStatus(it) }
        }
        viewModelScope.launch {
            snapshotFlow { state.items.minOfOrNull { it.expiresAt } }.collectLatest { expiresAt ->
                if (expiresAt == null) return@collectLatest
                while (true) {
                    val remaining = expiresAt - System.currentTimeMillis()
                    if (remaining <= 0) break
                    delay(minOf(remaining, 30_000L))
                }
                state = state.copy(items = state.items.filter { it.expiresAt > System.currentTimeMillis() })
                task { refresh() }
            }
        }
    }

    private fun updateNearbyStatus(radio: NearbyRadioStatus) {
        if (!state.sharingRequested) return
        state = state.copy(nearbyStatus = radio.toStormNearbyStatus())
    }

    fun radioPermissionDenied() {
        if (!state.enabled) return
        if (state.sharingRequested) mesh.closeStormLink()
        state = state.copy(sharingRequested = false, nearbyStatus = StormNearbyStatus.PERMISSION_REQUIRED, peers = emptyList())
    }

    private fun tell(message: Int) {
        state = state.copy(feedback = StormFeedback(message, ++sequence))
    }

    private fun task(failure: Int = R.string.storm_error, action: suspend () -> Unit) {
        viewModelScope.launch {
            serial.withLock {
                try {
                    action()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    tell(failure)
                }
            }
        }
    }

    private suspend fun <T> disk(block: (StormStore) -> T): T = withContext(Dispatchers.IO) {
        block(StormStore.open(context))
    }

    fun act(action: StormAction) {
        when (action) {
            StormAction.Enable -> task {
                disk { it.card } // Surface key/storage failures before indicating opt-in.
                withContext(Dispatchers.IO) { check(prefs.edit().putBoolean("enabled", true).commit()) }
                state = state.copy(enabled = true)
                refresh()
            }
            StormAction.Disable -> {
                revision++
                mesh.closeStormLink()
                val recorded = prefs.edit().putBoolean("enabled", false).commit()
                state = StormUiState()
                if (!recorded) tell(R.string.storm_opt_out_failed)
            }
            StormAction.StartDiscovery -> {
                if (!state.enabled) return
                state = state.copy(sharingRequested = true, nearbyStatus = StormNearbyStatus.STARTING)
                mesh.openStormLink(this)
                // Joining Field may reuse two already-active roles without a new flow emission.
                updateNearbyStatus(mesh.radioStatus.value)
            }
            StormAction.StopDiscovery -> {
                mesh.closeStormLink()
                state = state.copy(sharingRequested = false, nearbyStatus = StormNearbyStatus.OFF, peers = emptyList())
            }
            else -> {
                if (!state.enabled) return
                val generation = revision
                val network = action is StormAction.Export || action == StormAction.ImportNotices || action == StormAction.FetchMailbox
                if (network && state.gatewayBusy) return
                if (network) state = state.copy(gatewayBusy = true)
                task(if (network) R.string.storm_gateway_failed else R.string.storm_error) {
                    if (!state.enabled || generation != revision) return@task
                    try {
                        perform(action)
                        refresh()
                    } finally {
                        if (network) state = state.copy(gatewayBusy = false)
                    }
                }
            }
        }
    }

    private suspend fun perform(action: StormAction) {
        when (action) {
            is StormAction.Approve -> mesh.stormLink.approve(action.peerId, action.code)
            is StormAction.Disconnect -> mesh.disconnectStormPeer(action.peerId)
            is StormAction.Forward -> {
                val bundle = disk { it.handoff(action.itemId) }
                check(state.enabled && state.sharingRequested)
                tell(R.string.storm_waiting_relay)
                bundle.forEach { mesh.stormLink.forward(action.peerId, action.code, it.id, it.wire) }
            }
            StormAction.ImportNotices, StormAction.FetchMailbox -> {
                val count = disk {
                    val gateway = StormGateway(it)
                    if (action == StormAction.ImportNotices) gateway.importNotices() else gateway.fetchMailbox()
                }
                tell(if (count == 0) R.string.storm_no_updates else R.string.storm_imported)
            }
            is StormAction.Export -> {
                disk { StormGateway(it).export(action.itemId) }
                tell(R.string.storm_gateway_stored)
            }
            is StormAction.Post -> {
                val generation = revision
                submitStormPost(action, { StormStore.open(context) }) { target, bundle ->
                    if (!state.enabled || revision != generation) return@submitStormPost
                    if (!state.sharingRequested) {
                        tell(R.string.storm_saved_send_failed)
                        return@submitStormPost
                    }
                    tell(R.string.storm_waiting_relay)
                    try {
                        mesh.stormLink.forward(target, bundle) { tell(R.string.storm_saved_send_failed) }
                    } catch (_: IllegalArgumentException) {
                        // Session or expiry changed during the write. Retry the saved row by ID.
                        tell(R.string.storm_saved_send_failed)
                    }
                }
                if (action.target == null && state.enabled && revision == generation) tell(R.string.storm_saved)
            }
            is StormAction.CheckIn -> {
                disk {
                    val ids = action.contactIds.toSet()
                    require(ids.isNotEmpty() && selected().containsAll(ids))
                    it.checkIns(ids, "I'm okay", 7 * 24 * 60, action.outward)
                }
                tell(R.string.storm_saved)
            }
            is StormAction.AddressBeacon -> {
                disk { it.addressBeacon(action.contactId, action.address, action.consent) }
                tell(R.string.storm_address_saved)
            }
            is StormAction.Confirm -> {
                disk { it.confirm(action.itemId, action.outward) }
                tell(R.string.storm_saved)
            }
            is StormAction.AddContact -> {
                disk { it.pair(action.card.trim(), action.label, action.role) }
                tell(R.string.storm_contact_saved)
            }
            is StormAction.RemoveContact -> {
                disk {
                    saveSelection(selected() - action.id)
                    it.removeContact(action.id)
                }
                tell(R.string.storm_contacts_updated)
            }
            is StormAction.SelectContact -> disk {
                require(it.contacts().any { c -> c.id == action.id })
                val selected = selected()
                saveSelection(if (action.selected) selected + action.id else selected - action.id)
            }
            StormAction.Enable, StormAction.Disable, StormAction.StartDiscovery, StormAction.StopDiscovery -> Unit
        }
    }

    private fun selected(): Set<String> = prefs.getStringSet("for_check_ins", emptySet()).orEmpty().toSet()
    private fun saveSelection(ids: Set<String>) = check(prefs.edit().putStringSet("for_check_ins", ids).commit())

    override fun peersChanged(peers: List<StormPeer>) {
        if (state.enabled && state.sharingRequested) state = state.copy(peers = peers)
    }

    override fun receive(wire: String, saved: (String?) -> Unit) {
        val generation = revision
        task {
            var id: String? = null
            try {
                if (!state.enabled || !state.sharingRequested || generation != revision) return@task
                id = disk { store ->
                    store.ingest(wire)
                    // Successful duplicate ingestion means the original is already on disk.
                    StormCodec.decode(wire).id
                }
            } finally {
                saved(id)
            }
            refresh()
        }
    }

    override fun relaySaved(id: String, peerName: String) {
        task {
            if (state.enabled) {
                disk { it.relayAccepted(id, peerName) }
                refresh()
            }
        }
    }

    override fun sendFailed() = tell(R.string.storm_send_failed)
    override fun radioFailed() = updateNearbyStatus(mesh.radioStatus.value)

    private suspend fun refresh() {
        if (!state.enabled) return
        val data = disk { store ->
            val selected = selected()
            val contacts = store.contacts().map { StormPerson(it.id, it.label, it.role, it.id in selected) }
            val exports = store.exportedIds()
            val paired = contacts.mapTo(hashSetOf()) { it.id }
            val items = store.items().map { item ->
                val r = item.envelope
                val self = r.issuer == store.self
                val closed = item.status == StormStatus.RESOLVED || item.status == StormStatus.WITHDRAWN
                val post = r.kind == StormKind.OFFER || r.kind == StormKind.REQUEST
                val status = when {
                    item.status == StormStatus.RECEIVED_BY_CONTACT -> StormDelivery.CONTACT_CONFIRMED
                    item.relayCount > 0 -> StormDelivery.RELAYED
                    else -> StormDelivery.LOCAL
                }
                StormRow(
                    r.id, r.kind, r.issuer, r.issuedAt, r.expiresAt, item.text, r.area,
                    r.parent, r.recipient, item.verifiedRole, status,
                    canReply = post && !closed, canResolve = post && !closed && self,
                    canCorrect = !closed && store.canCorrect(r.id),
                    canConfirm = r.kind.receiptKind != null && r.recipient == store.self &&
                        r.issuer in paired && status != StormDelivery.CONTACT_CONFIRMED,
                    canExport = r.outward && STORM_TEST_GATEWAY_ENABLED,
                    canForward = true, resolved = item.status == StormStatus.RESOLVED,
                    withdrawn = item.status == StormStatus.WITHDRAWN, exported = r.id in exports, relayCount = item.relayCount,
                    lastUpdatedAt = item.lastUpdatedAt, updateIssuer = item.latestUpdate?.issuer.orEmpty(),
                    receivedHere = r.recipient == store.self && r.issuer in paired,
                    unverifiedAmendment = item.status == StormStatus.PENDING_MODERATOR
                )
            }
            StormUiState(enabled = true, self = store.self, card = store.card, contacts = contacts, items = items)
        }
        if (state.enabled) state = state.copy(self = data.self, card = data.card, contacts = data.contacts, items = data.items)
    }

    override fun onCleared() {
        if (state.sharingRequested) mesh.closeStormLink()
        super.onCleared()
    }
}
