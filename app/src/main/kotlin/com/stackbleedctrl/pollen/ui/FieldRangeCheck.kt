package com.stackbleedctrl.pollen.ui

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.stackbleedctrl.pollen.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

internal sealed interface RadioReport {
    data class Features(val coded: Boolean, val extendedAdvertising: Boolean) : RadioReport
    data class Unavailable(@StringRes val reason: Int) : RadioReport
}

/** One local snapshot. Querying support does not start a scan, change PHY or turn on Bluetooth. */
private fun readRadioReport(context: Context): RadioReport {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return RadioReport.Unavailable(R.string.field_range_old_android)
    return try {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            return RadioReport.Unavailable(R.string.field_range_no_ble)
        }
        val required = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT
            else Manifest.permission.BLUETOOTH
        if (ContextCompat.checkSelfPermission(context, required) != PackageManager.PERMISSION_GRANTED) {
            return RadioReport.Unavailable(R.string.field_range_permission)
        }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return RadioReport.Unavailable(R.string.field_range_unavailable)
        if (!adapter.isEnabled) return RadioReport.Unavailable(R.string.field_range_off)
        val features = RadioReport.Features(adapter.isLeCodedPhySupported, adapter.isLeExtendedAdvertisingSupported)
        if (adapter.isEnabled) features else RadioReport.Unavailable(R.string.field_range_off)
    } catch (_: SecurityException) {
        RadioReport.Unavailable(R.string.field_range_permission)
    } catch (_: RuntimeException) {
        RadioReport.Unavailable(R.string.field_range_read_error)
    }
}

@Composable
internal fun FieldRangeCheck(
    running: Boolean, attempts: Int, total: Int, submitted: Int, returned: Int,
    onRunProbe: () -> Unit, modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCodedTrial by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<RadioReport?>(null) }
    var checkedAt by remember { mutableLongStateOf(0L) }

    FieldPanel(modifier) {
        Text(stringResource(R.string.field_range_title), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.field_range_hardware), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.field_range_hardware_hint), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(
            onClick = {
                checking = true
                result = null
                scope.launch {
                    try {
                        result = withContext(Dispatchers.IO) { readRadioReport(context) }
                        checkedAt = System.currentTimeMillis()
                    } finally { checking = false }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !checking
        ) { Text(stringResource(R.string.field_range_check_phone)) }
        val reading = result
        if (reading == null) {
            Text(stringResource(if (checking) R.string.field_range_checking else R.string.field_range_not_checked),
                style = MaterialTheme.typography.bodyMedium)
        } else {
            FieldHardwareResult(reading, checkedAt)
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text(stringResource(R.string.field_range_two_phones), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.field_range_probe_hint), style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onRunProbe, enabled = !running, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.field_range_probe))
        }
        if (running || attempts > 0) {
            Text(stringResource(if (running) R.string.field_range_running else R.string.field_range_finished, attempts, total),
                style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.field_range_submissions, submitted), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.field_range_replies, returned, attempts), style = MaterialTheme.typography.titleMedium)
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
        OutlinedButton(onClick = { showCodedTrial = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.field_trial_title))
        }
    }
    if (showCodedTrial) FieldCodedTrial { showCodedTrial = false }
}

@Composable
internal fun FieldHardwareResult(reading: RadioReport, checkedAt: Long) {
    val context = LocalContext.current
    Column(Modifier.testTag("field_radio_result").semantics { liveRegion = LiveRegionMode.Polite }) {
        val locale = context.resources.configuration.locales[0]
        val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(Date(checkedAt))
        Text(stringResource(R.string.field_range_checked_at, time), style = MaterialTheme.typography.labelLarge)
        when (reading) {
            is RadioReport.Unavailable -> Text(stringResource(reading.reason))
            is RadioReport.Features -> {
                Text(stringResource(R.string.field_range_coded, supportText(reading.coded)))
                Text(stringResource(R.string.field_range_advertising, supportText(reading.extendedAdvertising)))
            }
        }
    }
}

@Composable private fun supportText(supported: Boolean): String = stringResource(
    if (supported) R.string.field_range_supported else R.string.field_range_unsupported
)
