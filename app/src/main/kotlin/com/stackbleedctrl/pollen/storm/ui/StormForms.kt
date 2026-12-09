package com.stackbleedctrl.pollen.storm.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.storm.StormCodec
import com.stackbleedctrl.pollen.storm.StormKind
import com.stackbleedctrl.pollen.storm.StormRole
import com.stackbleedctrl.pollen.storm.STORM_TEST_GATEWAY_ENABLED

@Composable
internal fun PostForm(kind: StormKind, peers: List<StormPeer> = emptyList(),
                      onPeerAction: (StormAction) -> Unit = {}, submit: (StormAction.Post) -> Unit) {
    val isHelp = kind == StormKind.REQUEST || kind == StormKind.OFFER
    var optionsExpanded by remember(kind) { mutableStateOf(false) }
    var category by remember(kind) { mutableIntStateOf(0) }
    var details by remember(kind) { mutableStateOf("") }
    var area by remember(kind) { mutableStateOf("") }
    var ttl by remember(kind) { mutableIntStateOf(6) }
    var outward by remember(kind) { mutableStateOf(false) }
    val categories = listOf(R.string.storm_water, R.string.storm_heat, R.string.storm_ride, R.string.storm_power)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (isHelp) {
            Text(words(if (kind == StormKind.REQUEST) R.string.storm_category else R.string.storm_offer_category))
            Column(Modifier.selectableGroup()) {
                categories.forEach { id -> RadioChoice(words(id), category == id) { category = id } }
            }
        }
        if (!isHelp || optionsExpanded) {
            Text(words(R.string.storm_public_hint))
            Input(details, { details = it }, if (isHelp) R.string.storm_details else R.string.storm_write, 1536)
            Input(area, { area = it }, if (isHelp) R.string.storm_area else R.string.storm_area_required, 192)
            ExpiryMenu(ttl) { ttl = it }
            if (STORM_TEST_GATEWAY_ENABLED) Choice(words(R.string.storm_allow_public), outward) { outward = it }
        } else {
            Text(words(R.string.storm_default_expiry, hoursLabel(ttl)))
        }
        val categoryText = if (category in categories) words(category) else ""
        val body = listOf(categoryText, details.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
        val valid = if (isHelp) category in categories else details.isNotBlank() && area.isNotBlank()
        val saveLabel = when (kind) {
            StormKind.REQUEST -> R.string.storm_save_request
            StormKind.OFFER -> R.string.storm_save_offer
            else -> R.string.storm_save_report
        }
        if (isHelp) {
            PostDeliveryActions(kind, saveLabel, peers, onPeerAction, valid) { target ->
                submit(StormAction.Post(kind, body, area.trim(), ttl * 60, outward, target = target))
            }
        } else {
            BigButton(words(saveLabel), primary = true, enabled = valid) {
                submit(StormAction.Post(kind, body, area.trim(), ttl * 60, outward))
            }
        }
        if (isHelp && !optionsExpanded) BigButton(words(R.string.storm_post_options)) {
            optionsExpanded = true
        }
    }
}

/** The named Send button is the resident's explicit choice of this session and this item. */
@Composable
internal fun PostDeliveryActions(kind: StormKind, @StringRes saveLabel: Int, peers: List<StormPeer>,
                                 act: (StormAction) -> Unit, enabled: Boolean, submit: (StormPeer?) -> Unit) {
    val ready = peers.filter { it.stage == PeerStage.TRUSTED && it.code.isNotBlank() && it.sessionId.isNotBlank() }
    if (ready.isEmpty()) {
        Text(words(R.string.storm_offline_post_hint))
        peers.filter { it.stage != PeerStage.TRUSTED }.forEach { peer ->
            NearbyPhone(peer, act, showDisconnect = false)
        }
    }
    ready.forEach { peer ->
        BigButton(words(if (kind == StormKind.REPLY) R.string.storm_send_reply_to else R.string.storm_send_to, peer.name),
            primary = true, enabled = enabled) { submit(peer) }
    }
    BigButton(words(if (ready.isEmpty()) saveLabel else R.string.storm_save_for_later),
        primary = ready.isEmpty(), enabled = enabled) { submit(null) }
}

@Composable internal fun Input(value: String, update: (String) -> Unit, @StringRes label: Int, maxBytes: Int) {
    OutlinedTextField(
        value, { text ->
            if (text.toByteArray().size <= maxBytes && text.none { it.isISOControl() || it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }) update(text)
        },
        modifier = Modifier.fillMaxWidth(), label = { Text(words(label)) }, singleLine = true
    )
}

@Composable private fun RadioChoice(label: String, selected: Boolean, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(selected, role = Role.RadioButton, onClick = click),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RadioButton(selected, onClick = null)
        Text(label)
    }
}

@Composable internal fun ExpiryMenu(hours: Int, change: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        BigButton("${words(R.string.storm_expires_in)} · ${hoursLabel(hours)}") { expanded = true }
        DropdownMenu(expanded, { expanded = false }) {
            listOf(1, 6, 24).forEach { n ->
                DropdownMenuItem(text = { Text(hoursLabel(n)) }, onClick = { change(n); expanded = false })
            }
        }
    }
}

@Composable private fun hoursLabel(n: Int) = if (n == 1) words(R.string.storm_one_hour) else words(R.string.storm_hours, n)

@Composable
internal fun CheckInForm(people: List<StormPerson>, act: (StormAction) -> Unit, contacts: () -> Unit, submit: (StormAction.CheckIn) -> Unit) {
    var outward by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(words(R.string.storm_private_hint))
        if (people.isEmpty()) {
            Text(words(R.string.storm_no_contacts))
            BigButton(words(R.string.storm_people), onClick = contacts)
        } else {
            Text(words(R.string.storm_choose_contacts))
            people.forEach { person ->
                Choice(words(R.string.storm_selected, person.label), person.selected) {
                    act(StormAction.SelectContact(person.id, it))
                }
            }
            if (STORM_TEST_GATEWAY_ENABLED) Choice(words(R.string.storm_allow_private), outward) { outward = it }
            val selected = people.filter { it.selected }.map { it.id }
            BigButton(words(R.string.storm_send_checkin), primary = true, enabled = selected.isNotEmpty()) {
                submit(StormAction.CheckIn(selected, outward))
            }
        }
    }
}

@Composable internal fun MyCard(self: String, card: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(words(R.string.storm_card_intro))
        SelectionContainer { Text(words(R.string.storm_fingerprint, self)) }
        BigButton(words(R.string.storm_copy_card), enabled = card.isNotBlank()) { clipboard.setText(AnnotatedString(card)); copied = true }
        BigButton(words(R.string.storm_copy_id), enabled = self.isNotBlank()) { clipboard.setText(AnnotatedString(self)); copied = true }
        if (copied) Text(words(R.string.storm_copied), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

@Composable internal fun PairForm(submit: (StormAction.AddContact) -> Unit) {
    var card by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(StormRole.NEIGHBOR) }
    var checked by remember(card, role) { mutableStateOf(false) }
    val fingerprint = remember(card) { if (card.isBlank()) null else runCatching { StormCodec.cardFingerprint(card.trim()) }.getOrNull() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(words(R.string.storm_pair_hint))
        Input(name, { name = it }, R.string.storm_contact_name, 64)
        Input(card, { card = it }, R.string.storm_paste_card, 1200)
        if (fingerprint != null) SelectionContainer { Text(words(R.string.storm_fingerprint, fingerprint)) }
        else if (card.isNotBlank()) Text(words(R.string.storm_invalid_card))
        Text(words(R.string.storm_trusted_role))
        Column(Modifier.selectableGroup()) {
            StormRole.values().forEach { item -> RadioChoice(words(roleLabel(item)), role == item) { role = item } }
        }
        if (role != StormRole.NEIGHBOR) Text(words(R.string.storm_role_hint))
        Choice(words(R.string.storm_verified_card), checked) { checked = it }
        BigButton(words(R.string.storm_save_contact), primary = true, enabled = checked && name.isNotBlank() && fingerprint != null) {
            submit(StormAction.AddContact(card.trim(), name.trim(), role))
        }
    }
}

internal fun roleLabel(role: StormRole) = when (role) {
    StormRole.CENTRE -> R.string.storm_role_centre
    StormRole.CLOSURE_AUTHORITY -> R.string.storm_role_authority
    StormRole.NEIGHBOR -> R.string.storm_role_neighbor
}

@Composable internal fun ContactRow(person: StormPerson, act: (StormAction) -> Unit) {
    var remove by remember(person.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider()
        Heading(person.label)
        Text(words(roleLabel(person.role)))
        SelectionContainer { Text(words(R.string.storm_fingerprint, person.id)) }
        Choice(words(R.string.storm_selected, person.label), person.selected) { act(StormAction.SelectContact(person.id, it)) }
        BigButton(words(R.string.storm_remove, person.label)) { remove = true }
        if (remove) ConfirmDialog(words(R.string.storm_remove, person.label), words(R.string.storm_remove_hint, person.label), { remove = false }) {
            remove = false
            act(StormAction.RemoveContact(person.id))
        }
    }
}

@Composable internal fun NearbyPhone(peer: StormPeer, act: (StormAction) -> Unit, showDisconnect: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider()
        Heading(peer.name)
        if (peer.code.isNotBlank() && peer.stage in setOf(PeerStage.COMPARE, PeerStage.WAITING)) {
            Text(words(R.string.storm_compare, peer.code), style = MaterialTheme.typography.titleLarge)
        }
        when (peer.stage) {
            PeerStage.CONNECTING -> Text(words(R.string.storm_connecting, peer.name))
            PeerStage.COMPARE -> BigButton(words(R.string.storm_approve, peer.name), enabled = peer.code.isNotBlank()) { act(StormAction.Approve(peer.id, peer.code)) }
            PeerStage.WAITING -> Text(words(R.string.storm_waiting_approval), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            PeerStage.TRUSTED -> Text(words(R.string.storm_trusted))
        }
        if (showDisconnect) BigButton(words(R.string.storm_disconnect, peer.name)) { act(StormAction.Disconnect(peer.id)) }
    }
}

@Composable internal fun GatewayControls(busy: Boolean, act: (StormAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(words(R.string.storm_gateway_hint))
        BigButton(words(R.string.storm_import), enabled = !busy) { act(StormAction.ImportNotices) }
        BigButton(words(R.string.storm_fetch), enabled = !busy) { act(StormAction.FetchMailbox) }
        if (busy) Text(words(R.string.storm_busy), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Heading(words(R.string.storm_export_items))
    }
}
