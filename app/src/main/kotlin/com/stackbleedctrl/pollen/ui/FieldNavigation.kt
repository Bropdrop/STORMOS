package com.stackbleedctrl.pollen.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.stackbleedctrl.pollen.R
import kotlin.math.roundToInt

internal enum class FieldSection(@StringRes val label: Int) {
    ACTIONS(R.string.field_actions), RANGE(R.string.field_range_title), EVIDENCE(R.string.field_evidence),
    GUIDE(R.string.field_guide), ADVANCED(R.string.field_advanced)
}

internal fun Modifier.fieldAnchor(section: FieldSection, positions: MutableMap<FieldSection, Int>): Modifier =
    onGloballyPositioned { positions[section] = it.positionInParent().y.roundToInt() }

@Composable
internal fun FieldLayout(
    onResident: () -> Unit,
    onEmergency: () -> Unit,
    content: @Composable ColumnScope.(MutableMap<FieldSection, Int>, Boolean, () -> Unit, () -> Unit) -> Unit
) {
    val scroll = rememberScrollState()
    val positions = remember { mutableStateMapOf<FieldSection, Int>() }
    var diagnosticsOpen by rememberSaveable { mutableStateOf(false) }
    var destination by remember { mutableStateOf<FieldSection?>(null) }
    val offset = destination?.let { positions[it] }
    LaunchedEffect(destination, offset) {
        if (offset != null) {
            scroll.scrollTo(offset)
            destination = null
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            FieldNavigation(onResident, onEmergency) { section ->
                if (section != FieldSection.ACTIONS) diagnosticsOpen = true
                destination = section
            }
        }
    ) { insets ->
        Box(
            Modifier.fillMaxSize().padding(insets).wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 720.dp).fillMaxWidth().verticalScroll(scroll)
        ) {
            // Anchor offsets belong to the full content column, even after the viewport scrolls.
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                fun closeDiagnostics() {
                    diagnosticsOpen = false
                    FieldSection.values().filter { it != FieldSection.ACTIONS }.forEach { positions.remove(it) }
                }
                content(positions, diagnosticsOpen, {
                    if (diagnosticsOpen) closeDiagnostics() else diagnosticsOpen = true
                }, {
                    closeDiagnostics()
                    destination = FieldSection.ACTIONS
                })
            }
        }
    }
}

@Composable
private fun FieldNavigation(onResident: () -> Unit, onEmergency: () -> Unit, onSection: (FieldSection) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().wrapContentWidth().widthIn(max = 720.dp)
                    .fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onResident, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.field_resident_board))
                }
                TextButton(
                    onClick = onEmergency,
                    modifier = Modifier.heightIn(min = 52.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.field_sos))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.field_jump), Modifier.weight(1f, fill = false))
                        Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        FieldSection.values().forEach { section ->
                            DropdownMenuItem(text = { Text(stringResource(section.label)) }, onClick = {
                                open = false
                                onSection(section)
                            })
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
