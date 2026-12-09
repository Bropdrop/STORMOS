package com.stackbleedctrl.pollen.ui

import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.fieldrange.CodedRangeRadio
import com.stackbleedctrl.pollen.fieldrange.RangeEcho
import com.stackbleedctrl.pollen.fieldrange.RangeIssue
import com.stackbleedctrl.pollen.fieldrange.RangePhase
import com.stackbleedctrl.pollen.fieldrange.RangeRadioState

private enum class TrialRole { RECEIVER, SENDER }

/** The controller exists only while the resident/operator explicitly keeps this test screen open. */
@Composable
internal fun FieldCodedTrial(onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val dismiss by rememberUpdatedState(onDismiss)
    var snapshot by remember { mutableStateOf<RangeRadioState?>(null) }
    var role by remember { mutableStateOf<TrialRole?>(null) }
    var code by remember { mutableStateOf("") }
    var peerLabel by remember { mutableStateOf("") }
    val radio = remember(context) { CodedRangeRadio(context) { snapshot = it } }
    DisposableEffect(owner, radio) {
        val background = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                radio.stop()
                dismiss()
            }
        }
        owner.lifecycle.addObserver(background)
        onDispose {
            owner.lifecycle.removeObserver(background)
            radio.stop()
        }
    }
    val close: () -> Unit = { radio.stop(); dismiss() }
    val reset: () -> Unit = {
        radio.stop()
        snapshot = null
        code = ""
        peerLabel = ""
        role = null
    }
    val state = snapshot
    val phase = state?.phase ?: RangePhase.IDLE
    val selectable = phase == RangePhase.IDLE || phase == RangePhase.ENDED
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val dialogView = LocalView.current
        val active = role != null && phase != RangePhase.IDLE && phase != RangePhase.ENDED
        DisposableEffect(dialogView, active) {
            val previous = dialogView.keepScreenOn
            if (active) dialogView.keepScreenOn = true
            onDispose { if (active) dialogView.keepScreenOn = previous }
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = close, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.field_trial_close))
                    }
                }
                Column(
                    Modifier.fillMaxWidth().weight(1f).wrapContentWidth(Alignment.CenterHorizontally)
                        .widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(stringResource(R.string.field_trial_title), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineLarge)
                    Text(stringResource(R.string.field_trial_intro), style = MaterialTheme.typography.bodyLarge)
                    if (selectable) {
                        Text(stringResource(R.string.field_trial_roles), style = MaterialTheme.typography.bodyMedium)
                        TrialButton(R.string.field_trial_listen) {
                            code = ""
                            peerLabel = ""
                            role = TrialRole.RECEIVER
                            radio.listen()
                        }
                        TrialButton(R.string.field_trial_find) {
                            code = ""
                            peerLabel = ""
                            role = TrialRole.SENDER
                            radio.discover()
                        }
                    }
                    if (state != null) {
                        Text(stringResource(phaseLabel(phase)), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.titleMedium)
                        state.issue?.let { Text(stringResource(issueLabel(it))) }
                        if (role == TrialRole.RECEIVER && !selectable && state.receiverCode.isNotEmpty()) {
                            Text(stringResource(R.string.field_trial_share_code))
                            Text(state.receiverCode.chunked(4).joinToString(" "), style = MaterialTheme.typography.headlineLarge)
                        }
                        if (role == TrialRole.SENDER && phase == RangePhase.SCANNING) {
                            Text(stringResource(R.string.field_trial_choose))
                            OutlinedTextField(
                                value = code, onValueChange = { if (it.length <= 16) code = it },
                                modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.field_trial_code)) },
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrect = false, keyboardType = KeyboardType.Ascii),
                                singleLine = true
                            )
                            if (state.peers.isEmpty()) Text(stringResource(R.string.field_trial_no_peers))
                            state.peers.forEach { peer ->
                                OutlinedButton(
                                    onClick = { peerLabel = peer.label; radio.select(peer.id, code) },
                                    enabled = RangeEcho.isValidCode(code), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                ) { Text(stringResource(R.string.field_trial_connect, peer.label)) }
                            }
                        }
                        if (peerLabel.isNotBlank() && !selectable) Text(stringResource(R.string.field_trial_peer, peerLabel))
                        if (phase in setOf(RangePhase.CONNECTING, RangePhase.READY, RangePhase.AWAITING_ECHO, RangePhase.ENDED)
                            || state.txPhy != null || state.rxPhy != null) {
                            TrialReadings(state, role == TrialRole.SENDER)
                        }
                        if (role == TrialRole.SENDER && (phase == RangePhase.READY || phase == RangePhase.AWAITING_ECHO)) {
                            TrialButton(R.string.field_trial_send, enabled = phase == RangePhase.READY) { radio.sendProbe() }
                        }
                        if (phase != RangePhase.IDLE) {
                            OutlinedButton(onClick = reset, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                Text(stringResource(if (phase == RangePhase.ENDED) R.string.field_trial_reset else R.string.field_trial_stop))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun TrialReadings(state: RangeRadioState, sender: Boolean) {
    FieldPanel {
        Text(stringResource(R.string.field_trial_link), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.field_trial_tx, stringResource(phyLabel(state.txPhy))))
        Text(stringResource(R.string.field_trial_rx, stringResource(phyLabel(state.rxPhy))))
        if (sender) {
            Text(stringResource(R.string.field_trial_replies, state.replies, state.attempts))
            if (state.lastEchoCoded != null) {
                Text(stringResource(if (state.lastEchoCoded == true) R.string.field_trial_coded_echo else R.string.field_trial_other_echo))
            }
            state.lastRttMs?.let { Text(stringResource(R.string.field_trial_rtt, it)) }
        }
    }
}

@Composable private fun TrialButton(label: Int, enabled: Boolean = true, click: () -> Unit) {
    Button(onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(label))
    }
}

private fun phyLabel(phy: Int?) = when (phy) {
    BluetoothDevice.PHY_LE_CODED -> R.string.field_trial_phy_coded
    BluetoothDevice.PHY_LE_1M -> R.string.field_trial_phy_1m
    BluetoothDevice.PHY_LE_2M -> R.string.field_trial_phy_2m
    else -> R.string.field_trial_phy_unknown
}

private fun phaseLabel(phase: RangePhase) = when (phase) {
    RangePhase.IDLE -> R.string.field_trial_idle
    RangePhase.STARTING -> R.string.field_trial_starting
    RangePhase.LISTENING -> R.string.field_trial_listening
    RangePhase.SCANNING -> R.string.field_trial_scanning
    RangePhase.CONNECTING -> R.string.field_trial_connecting
    RangePhase.READY -> R.string.field_trial_ready
    RangePhase.AWAITING_ECHO -> R.string.field_trial_wait
    RangePhase.ENDED -> R.string.field_trial_ended
}

private fun issueLabel(issue: RangeIssue) = when (issue) {
    RangeIssue.UNSUPPORTED -> R.string.field_trial_unsupported
    RangeIssue.PERMISSION -> R.string.field_range_permission
    RangeIssue.BLUETOOTH_OFF -> R.string.field_range_off
    RangeIssue.LOCATION_OFF -> R.string.field_trial_location_off
    RangeIssue.BUSY -> R.string.field_trial_busy
    RangeIssue.FAILED -> R.string.field_trial_failed
    RangeIssue.TIMED_OUT -> R.string.field_trial_timeout
    RangeIssue.DISCONNECTED -> R.string.field_trial_disconnected
    RangeIssue.CODE_OR_ECHO -> R.string.field_trial_bad_echo
}
