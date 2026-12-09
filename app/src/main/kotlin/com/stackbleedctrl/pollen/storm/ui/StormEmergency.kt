package com.stackbleedctrl.pollen.storm.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.storm.StormCodec

@Composable internal fun EmergencyEntry(onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8C3029), contentColor = Color.White),
        shape = RoundedCornerShape(12.dp)) {
        Icon(Icons.Outlined.Call, null)
        Spacer(Modifier.width(10.dp))
        Text(words(R.string.storm_emergency_help), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable internal fun EmergencyForm(
    state: StormUiState, onAction: (StormAction) -> Unit, onDial911: () -> Unit,
    onContacts: () -> Unit, onSaved: () -> Unit
) {
    // Do not put addresses, recipients or approvals into a saved-state bundle or preferences.
    var address by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var review by remember { mutableStateOf(false) }
    var approved by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var submittedAfter by remember { mutableStateOf<Long?>(null) }
    val recipient = state.contacts.firstOrNull { it.id == selectedId }
    val revoke: () -> Unit = {
        selectedId = null
        approved = false
        review = false
    }
    val clear: () -> Unit = {
        revoke()
        address = ""
        submittedAfter = null
        saved = false
    }
    LaunchedEffect(selectedId, recipient?.id, state.enabled) {
        if (selectedId != null && (recipient == null || !state.enabled)) revoke()
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                approved = false
                review = false
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state.feedback?.sequence) {
        val after = submittedAfter
        val result = state.feedback
        if (after != null && result != null && result.sequence > after) {
            if (result.messageRes == R.string.storm_address_saved) {
                saved = true
                submittedAfter = null
                revoke()
            } else if (result.messageRes == R.string.storm_error) {
                submittedAfter = null
                approved = false
                review = false
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onDial911, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8C3029), contentColor = Color.White)) {
            Icon(Icons.Outlined.Call, null)
            Spacer(Modifier.width(10.dp))
            Text(words(R.string.storm_dial_911), style = MaterialTheme.typography.titleMedium)
        }
        Text(words(R.string.storm_dial_hint))
        Heading(words(R.string.storm_read_address))
        Text(words(R.string.storm_address_hint))
        OutlinedTextField(value = address, onValueChange = {
            val line = it.replace('\r', ' ').replace('\n', ' ')
            if (line.toByteArray(Charsets.UTF_8).size <= StormCodec.MAX_ADDRESS_BYTES &&
                line.none { ch -> ch.isISOControl() || ch in '\u202a'..'\u202e' || ch in '\u2066'..'\u2069' }) {
                address = line
                review = false
                approved = false
            }
        }, readOnly = saved, enabled = submittedAfter == null, modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.headlineSmall, label = { Text(words(R.string.storm_address_label)) },
            minLines = 2, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, autoCorrect = false))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Heading(words(R.string.storm_beacon_title))
        Text(words(R.string.storm_beacon_hint))
        if (saved) {
            Text(words(R.string.storm_address_saved), style = MaterialTheme.typography.titleMedium)
            BigButton(words(R.string.storm_beacon_pass), primary = true) {
                clear()
                onSaved()
            }
        } else if (!state.enabled) {
            Text(words(R.string.storm_nearby_opt_in))
            BigButton(words(R.string.storm_enable)) { onAction(StormAction.Enable) }
        } else if (state.contacts.isEmpty()) {
            Text(words(R.string.storm_beacon_pair_hint))
            BigButton(words(R.string.storm_people), onClick = onContacts)
        } else {
            Text(words(R.string.storm_beacon_choose))
            Column(Modifier.selectableGroup()) {
                state.contacts.forEach { person ->
                    val selected = person.id == selectedId
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(selected = selected,
                        enabled = submittedAfter == null, role = Role.RadioButton, onClick = {
                            if (selectedId != person.id) {
                                review = false
                                approved = false
                                selectedId = person.id
                            }
                        }), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RadioButton(selected, onClick = null)
                        Text(beaconContactLabel(person, state.contacts))
                    }
                }
            }
            BigButton(words(R.string.storm_beacon_review), enabled = recipient != null && address.isNotBlank() && submittedAfter == null) {
                approved = false
                review = true
            }
        }
        if (address.isNotEmpty() && submittedAfter == null) BigButton(words(R.string.storm_clear_address), onClick = clear)
    }

    if (review && recipient != null && state.enabled) {
        val label = beaconContactLabel(recipient, state.contacts)
        AlertDialog(onDismissRequest = revoke, title = { Text(words(R.string.storm_beacon_review)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(words(R.string.storm_recipient, label), style = MaterialTheme.typography.titleMedium)
                    Text(address.trim(), style = MaterialTheme.typography.headlineSmall)
                    Text(words(R.string.storm_beacon_confirm_hint))
                    Choice(words(R.string.storm_beacon_approve, label), approved) { approved = it }
                }
            },
            confirmButton = {
                TextButton(enabled = approved && submittedAfter == null, onClick = {
                    if (approved && submittedAfter == null) {
                        submittedAfter = state.feedback?.sequence ?: 0L
                        approved = false
                        review = false
                        onAction(StormAction.AddressBeacon(recipient.id, address.trim(), consent = true))
                    }
                }) { Text(words(R.string.storm_beacon_send)) }
            },
            dismissButton = { TextButton(onClick = revoke) { Text(words(R.string.storm_cancel)) } })
    }
}

@Composable private fun beaconContactLabel(person: StormPerson, contacts: List<StormPerson>): String =
    if (contacts.count { it.label == person.label } > 1) {
        words(R.string.storm_beacon_card_label, person.label, person.id.take(12))
    } else person.label
