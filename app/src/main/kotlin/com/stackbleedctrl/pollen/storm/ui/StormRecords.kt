package com.stackbleedctrl.pollen.storm.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.storm.STORM_TEST_GATEWAY_ENABLED
import com.stackbleedctrl.pollen.storm.StormKind
import com.stackbleedctrl.pollen.storm.StormRole

internal val beaconKinds = setOf(StormKind.ADDRESS_BEACON, StormKind.ADDRESS_RECEIPT)
internal val privateKinds = setOf(StormKind.CHECK_IN, StormKind.RECEIPT) + beaconKinds

private enum class RecordAction { REPLY, CORRECT, RESOLVE, WITHDRAW, CONFIRM, FORWARD, EXPORT }

@Composable
internal fun RecordCard(row: StormRow, state: StormUiState, gateway: Boolean,
                        act: (StormAction) -> Unit, openNearby: () -> Unit) {
    var open by remember(row.id) { mutableStateOf<RecordAction?>(null) }
    val addressForMe = row.kind == StormKind.ADDRESS_BEACON && row.recipient == state.self &&
        row.receivedHere && state.contacts.any { it.id == row.issuer }
    val isSealed = row.kind in privateKinds && row.issuer != state.self &&
        (row.recipient != state.self || (row.kind == StormKind.CHECK_IN && !row.receivedHere) ||
            (row.kind == StormKind.ADDRESS_BEACON && !addressForMe))
    val receiptLabel = if (row.kind == StormKind.ADDRESS_BEACON) R.string.storm_beacon_confirm_receipt else R.string.storm_confirm
    val strings = LocalStormStrings.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val kind = when {
                isSealed -> R.string.storm_sealed
                row.kind == StormKind.NOTICE && row.role != StormRole.CLOSURE_AUTHORITY -> R.string.storm_local_notice
                else -> kindLabel(row.kind)
            }
            Heading(words(kind))
            if (row.unverifiedAmendment) Text(words(R.string.storm_proposal))
            if (row.parent.isNotBlank() && row.kind in boardKinds + placeKinds) {
                val parent = state.items.firstOrNull { it.id == row.parent }
                Text(words(R.string.storm_related, parent?.takeIf { !it.withdrawn && it.kind in boardKinds + placeKinds }?.text?.takeIf { it.isNotBlank() } ?: row.parent))
            }
            if (row.withdrawn) Text(words(R.string.storm_withdrawn))
            if (row.resolved) Text(words(R.string.storm_resolved))
            if (row.updateIssuer.isNotBlank() && !row.withdrawn && !row.resolved) Text(words(R.string.storm_corrected))
            if (!row.withdrawn && !isSealed && row.text.isNotBlank() && row.kind !in privateKinds) {
                Text(row.text, style = MaterialTheme.typography.titleMedium)
            }
            if (!isSealed && row.kind == StormKind.CHECK_IN) {
                val body = if (row.issuer == state.self || row.text == "I'm okay") words(R.string.storm_okay) else row.text
                Text(body)
            }
            if (addressForMe) Text(row.text, style = MaterialTheme.typography.headlineSmall)
            if (row.kind == StormKind.ADDRESS_BEACON && row.issuer == state.self) Text(words(R.string.storm_beacon_sealed))
            if (row.area.isNotBlank() && row.kind !in privateKinds) Text(row.area)
            Text(words(R.string.storm_source, displayPerson(row.issuer, state)))
            if (row.kind in placeKinds) {
                val verified = when (row.kind) {
                    StormKind.CENTRE -> row.role == StormRole.CENTRE || row.role == StormRole.CLOSURE_AUTHORITY
                    StormKind.CLOSURE, StormKind.NOTICE -> row.role == StormRole.CLOSURE_AUTHORITY
                    else -> row.role != StormRole.NEIGHBOR
                }
                Text(when {
                    row.issuer == state.self -> words(R.string.storm_issued_locally)
                    verified -> words(R.string.storm_verified_source, words(roleLabel(row.role)))
                    row.kind == StormKind.CLOSURE && row.role == StormRole.CENTRE -> words(R.string.storm_centre_observation)
                    else -> words(R.string.storm_neighbor_report)
                })
            }
            if (row.recipient.isNotBlank() && !isSealed) Text(words(R.string.storm_recipient, displayPerson(row.recipient, state)))
            if (row.lastUpdatedAt != row.issuedAt) Text(words(R.string.storm_created, strings.date(row.issuedAt)))
            Text(words(R.string.storm_updated, strings.date(row.lastUpdatedAt)))
            if (row.updateIssuer.isNotBlank()) Text(words(R.string.storm_updated_by, displayPerson(row.updateIssuer, state)))
            Text(words(R.string.storm_expires, strings.date(row.expiresAt)))
            val delivery = when (row.delivery) {
                StormDelivery.LOCAL -> if (row.receivedHere) R.string.storm_delivery_received else R.string.storm_delivery_local
                StormDelivery.RELAYED -> R.string.storm_delivery_relay
                StormDelivery.CONTACT_CONFIRMED -> when {
                    row.issuer == state.self -> R.string.storm_delivery_confirmed
                    row.recipient == state.self -> R.string.storm_receipt_sent
                    else -> R.string.storm_recipient_receipt
                }
                StormDelivery.NONE -> null
            }
            delivery?.let { Text(words(it)) }
            if (row.exported) Text(words(R.string.storm_exported))
            val subject = row.text.take(80).takeIf { !row.withdrawn && !isSealed && row.kind in boardKinds + placeKinds && it.isNotBlank() } ?: words(kind)
            val correctionLabel = words(if (row.issuer == state.self) R.string.storm_correct else R.string.storm_propose_correction)
            val withdrawalLabel = words(if (row.issuer == state.self) R.string.storm_withdraw else R.string.storm_propose_withdrawal)
            if (gateway) {
                if (row.canExport && row.kind !in beaconKinds) BigButton(words(R.string.storm_export), enabled = !state.gatewayBusy, accessibleSubject = subject) { open = RecordAction.EXPORT }
            } else {
                if (row.canReply) BigButton(words(R.string.storm_reply), accessibleSubject = subject) { open = RecordAction.REPLY }
                if (row.canResolve) BigButton(words(R.string.storm_resolve), accessibleSubject = subject) { open = RecordAction.RESOLVE }
                if (row.canCorrect) {
                    BigButton(correctionLabel, accessibleSubject = subject) { open = RecordAction.CORRECT }
                    BigButton(withdrawalLabel, accessibleSubject = subject) { open = RecordAction.WITHDRAW }
                }
                if (row.canConfirm && (row.kind != StormKind.ADDRESS_BEACON || addressForMe)) BigButton(words(receiptLabel)) { open = RecordAction.CONFIRM }
                if (row.canForward) {
                    val ready = state.peers.filter { it.stage == PeerStage.TRUSTED && it.code.isNotBlank() }
                    val single = ready.singleOrNull()?.takeIf { row.kind !in privateKinds }
                    if (single != null) BigButton(words(R.string.storm_forward_to, single.name), accessibleSubject = subject) {
                        act(StormAction.Forward(row.id, single.id, single.code))
                    } else BigButton(words(R.string.storm_forward), accessibleSubject = subject) { open = RecordAction.FORWARD }
                }
            }

            when (open) {
                RecordAction.REPLY, RecordAction.CORRECT -> key(open) {
                    val operation = if (open == RecordAction.REPLY) StormKind.REPLY else StormKind.CORRECTION
                    var draft by remember { mutableStateOf("") }
                    var outward by remember { mutableStateOf(false) }
                    if (operation == StormKind.CORRECTION && row.issuer != state.self) Text(words(R.string.storm_proposal_hint))
                    Input(draft, { draft = it }, R.string.storm_write, 2048)
                    if (STORM_TEST_GATEWAY_ENABLED) Choice(words(R.string.storm_allow_public), outward) { outward = it }
                    if (operation == StormKind.REPLY) {
                        PostDeliveryActions(operation, R.string.storm_save_reply, state.peers, act, draft.isNotBlank()) { target ->
                            act(StormAction.Post(operation, draft.trim(), row.area, 360, outward, row.id, target))
                            open = null
                        }
                    } else {
                        BigButton(words(R.string.storm_save_correction), primary = true, enabled = draft.isNotBlank()) {
                            act(StormAction.Post(operation, draft.trim(), row.area, 360, outward, row.id))
                            open = null
                        }
                    }
                    BigButton(words(R.string.storm_cancel)) { open = null }
                }
                RecordAction.RESOLVE, RecordAction.WITHDRAW -> {
                    val resolve = open == RecordAction.RESOLVE
                    val title = if (resolve) words(R.string.storm_resolve) else withdrawalLabel
                    var outward by remember(open) { mutableStateOf(false) }
                    Text(words(if (resolve) R.string.storm_resolve_hint else R.string.storm_withdraw_hint))
                    if (!resolve && row.issuer != state.self) Text(words(R.string.storm_proposal_hint))
                    if (STORM_TEST_GATEWAY_ENABLED) Choice(words(R.string.storm_allow_public), outward) { outward = it }
                    BigButton(title, primary = true) {
                        val operation = if (resolve) StormKind.RESOLVED else StormKind.WITHDRAWAL
                        act(StormAction.Post(operation, title, row.area, 360, outward, row.id))
                        open = null
                    }
                    BigButton(words(R.string.storm_cancel)) { open = null }
                }
                RecordAction.CONFIRM -> {
                    var outward by remember { mutableStateOf(false) }
                    Text(words(if (row.kind == StormKind.ADDRESS_BEACON) R.string.storm_beacon_receipt_hint else R.string.storm_confirm_hint))
                    if (STORM_TEST_GATEWAY_ENABLED && row.kind !in beaconKinds) Choice(words(R.string.storm_allow_receipt), outward) { outward = it }
                    BigButton(words(receiptLabel), primary = true) { act(StormAction.Confirm(row.id, outward && row.kind !in beaconKinds)); open = null }
                    BigButton(words(R.string.storm_cancel)) { open = null }
                }
                RecordAction.FORWARD -> ForwardChoices(row, state.peers, act, openNearby) { open = null }
                RecordAction.EXPORT -> ConfirmDialog(words(R.string.storm_export), words(R.string.storm_export_hint), { open = null }) {
                    act(StormAction.Export(row.id)); open = null
                }
                null -> Unit
            }
        }
    }
}

@Composable private fun ForwardChoices(row: StormRow, peers: List<StormPeer>, act: (StormAction) -> Unit, nearby: () -> Unit, close: () -> Unit) {
    val trusted = peers.filter { it.stage == PeerStage.TRUSTED && it.code.isNotBlank() }
    if (trusted.isNotEmpty()) Text(words(when (row.kind) {
        StormKind.ADDRESS_BEACON -> R.string.storm_beacon_forward_hint
        StormKind.ADDRESS_RECEIPT -> R.string.storm_beacon_receipt_forward
        else -> R.string.storm_forward_context
    }))
    if (trusted.isEmpty()) {
        Text(words(R.string.storm_need_peer))
        BigButton(words(R.string.storm_nearby), onClick = nearby)
    }
    trusted.forEach { peer ->
        val phone = listOf(peer.name, peer.code).filter { it.isNotBlank() }.joinToString(" · ")
        BigButton(words(R.string.storm_forward_to, phone)) {
            act(StormAction.Forward(row.id, peer.id, peer.code))
            close()
        }
    }
    BigButton(words(R.string.storm_cancel), onClick = close)
}

@Composable private fun displayPerson(id: String, state: StormUiState): String =
    if (id == state.self) words(R.string.storm_you)
    else state.contacts.firstOrNull { it.id == id }?.label ?: words(R.string.storm_unpaired_phone, id.take(8))

private fun kindLabel(kind: StormKind) = when (kind) {
    StormKind.REQUEST -> R.string.storm_request
    StormKind.OFFER -> R.string.storm_offer_type
    StormKind.REPLY -> R.string.storm_reply_type
    StormKind.RESOLVED -> R.string.storm_resolved
    StormKind.CENTRE -> R.string.storm_centre
    StormKind.CLOSURE -> R.string.storm_road
    StormKind.NOTICE -> R.string.storm_notice
    StormKind.CORRECTION -> R.string.storm_correction
    StormKind.WITHDRAWAL -> R.string.storm_withdrawn
    StormKind.CHECK_IN -> R.string.storm_checkin
    StormKind.ADDRESS_BEACON -> R.string.storm_beacon_type
    StormKind.ADDRESS_RECEIPT -> R.string.storm_beacon_receipt
    StormKind.RECEIPT -> R.string.storm_receipt
}
