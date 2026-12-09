package com.stackbleedctrl.pollen.storm.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.storm.STORM_TEST_GATEWAY_ENABLED
import com.stackbleedctrl.pollen.storm.StormKind

private enum class Page(@StringRes val title: Int) {
    HOME(R.string.storm_title), EMERGENCY(R.string.storm_emergency_help), BOARD(R.string.storm_board), PLACES(R.string.storm_places),
    PRIVATE(R.string.storm_activity), PEOPLE(R.string.storm_people), NEARBY(R.string.storm_nearby),
    GATEWAY(R.string.storm_gateway), NEED(R.string.storm_need), OFFER(R.string.storm_offer),
    CHECK_IN(R.string.storm_okay), CENTRE(R.string.storm_report_centre), ROAD(R.string.storm_report_road),
    PAIR(R.string.storm_add_contact), CARD(R.string.storm_my_card), BULLETIN(R.string.storm_post_bulletin)
}

@StringRes
internal fun StormNearbyStatus.labelRes() = when (this) {
    StormNearbyStatus.OFF -> R.string.storm_nearby_off
    StormNearbyStatus.STARTING -> R.string.storm_nearby_starting
    StormNearbyStatus.READY -> R.string.storm_nearby_ready
    StormNearbyStatus.FAILED -> R.string.storm_radio_failed
    StormNearbyStatus.PERMISSION_REQUIRED -> R.string.storm_nearby_permission
}

@Composable
internal fun NearbyStatus(state: StormUiState, onAction: (StormAction) -> Unit, controls: Boolean = false) {
    val retry = state.nearbyStatus.retryable
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(words(state.nearbyStatus.labelRes()), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (retry || (controls && !state.sharingRequested)) {
            BigButton(words(if (retry) R.string.storm_nearby_retry else R.string.storm_scan)) {
                onAction(StormAction.StartDiscovery)
            }
        }
        if (controls && state.sharingRequested) {
            BigButton(words(R.string.storm_stop_scan)) { onAction(StormAction.StopDiscovery) }
        }
    }
}

@Composable
fun StormScreen(
    state: StormUiState, onAction: (StormAction) -> Unit, onBack: () -> Unit, onFieldConsole: () -> Unit = onBack,
    onDial911: () -> Unit = {}, openEmergencyInitially: Boolean = false
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("storm_ui", 0) }
    val defaultLocale = context.resources.configuration.locales[0].language
    var language by rememberSaveable {
        mutableStateOf(prefs.getString("language", null) ?: if (defaultLocale in setOf("fr", "mic")) defaultLocale else "en")
    }
    val strings = remember(context, language) { StormStrings(context, language) }
    var page by rememberSaveable(openEmergencyInitially) { mutableStateOf(if (openEmergencyInitially) Page.EMERGENCY else Page.HOME) }
    var fromEmergency by rememberSaveable { mutableStateOf(false) }
    var disable by remember { mutableStateOf(false) }
    val goBack: () -> Unit = {
        when (page) {
            Page.HOME -> onBack()
            Page.EMERGENCY -> if (openEmergencyInitially) onBack() else { page = Page.HOME }
            Page.PEOPLE, Page.PRIVATE -> {
                page = if (fromEmergency) Page.EMERGENCY else Page.HOME
                fromEmergency = false
            }
            Page.ROAD, Page.CENTRE, Page.BULLETIN -> page = Page.PLACES
            Page.PAIR, Page.CARD -> page = Page.PEOPLE
            else -> page = Page.HOME
        }
    }
    BackHandler(onBack = goBack)
    LaunchedEffect(state.enabled) { if (!state.enabled && page != Page.EMERGENCY) page = if (openEmergencyInitially) Page.EMERGENCY else Page.HOME }

    NoticeboardTheme {
        CompositionLocalProvider(LocalStormStrings provides strings) {
            val alerts = remember { SnackbarHostState() }
            val feedback = state.feedback
            val feedbackText = feedback?.let { words(it.messageRes) }
            LaunchedEffect(feedback?.sequence, feedbackText) {
                if (feedbackText != null) alerts.showSnackbar(feedbackText)
            }
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxSize().safeDrawingPadding().imePadding(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        state = key(page) { androidx.compose.foundation.lazy.rememberLazyListState() }
                    ) {
                        item {
                            val home = page == Page.HOME
                            val changeLanguage: (String) -> Unit = {
                                language = it
                                prefs.edit().putString("language", it).apply()
                            }
                            if (home && LocalDensity.current.fontScale > 1.4f) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Masthead()
                                    LanguageMenu(language, changeLanguage)
                                }
                            } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.weight(1f)) {
                                    if (home) Masthead()
                                    else TextButton(onClick = goBack, modifier = Modifier.heightIn(min = 52.dp)) {
                                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(words(R.string.storm_back))
                                    }
                                }
                                LanguageMenu(language, changeLanguage)
                            }
                            if (!home) PageTitle(words(page.title))
                        }
                        if (page == Page.HOME) item { EmergencyEntry { page = Page.EMERGENCY } }
                        if (language == "mic") item {
                            if (strings.reviewer == null) Text(words(R.string.storm_fallback))
                            else {
                                Text(words(R.string.storm_reviewed, strings.reviewer.orEmpty(), strings.reviewedOn.orEmpty()))
                                Text(words(R.string.storm_fallback_partial))
                            }
                        }
                        if (page == Page.EMERGENCY) {
                            item {
                                EmergencyForm(state, onAction, onDial911,
                                    onContacts = { fromEmergency = true; page = Page.PEOPLE },
                                    onSaved = { fromEmergency = true; page = Page.PRIVATE })
                            }
                        } else if (!state.enabled) {
                            item { HallPanorama(compact = false) }
                            item { PageTitle(words(R.string.storm_welcome)) }
                            item { Text(words(R.string.storm_intro), style = MaterialTheme.typography.bodyLarge) }
                            item { Text(words(R.string.storm_nearby_opt_in)) }
                            item { BigButton(words(R.string.storm_enable), primary = true) { onAction(StormAction.Enable) } }
                            item { SetUpGuide() }
                            item { SafetyFootnote() }
                            item { FieldConsoleLink(onFieldConsole) }
                        } else when (page) {
                            Page.EMERGENCY -> Unit
                            Page.HOME -> {
                                item { NearbyStatus(state, onAction) }
                                items(state.peers.take(3), key = { "home-peer-${it.id}" }) {
                                    NearbyPhone(it, onAction, showDisconnect = false)
                                }
                                if (state.peers.size > 3) item {
                                    TextButton(onClick = { page = Page.NEARBY }) { Text(words(R.string.storm_connections_more)) }
                                }
                                item { HallPanorama(compact = true) }
                                item { Heading(words(R.string.storm_quick_actions)) }
                                for (target in listOf(Page.NEED, Page.OFFER, Page.CHECK_IN)) {
                                    item { QuickAction(target.title) { page = target } }
                                }
                                item { Heading(words(R.string.storm_local_board)) }
                                item {
                                    BoardLinks(listOf(
                                        BoardLink(Page.BOARD.title, Icons.AutoMirrored.Outlined.List) { page = Page.BOARD },
                                        BoardLink(Page.PLACES.title, Icons.Outlined.Place) { page = Page.PLACES },
                                        BoardLink(Page.PRIVATE.title, Icons.Outlined.MailOutline) { page = Page.PRIVATE }
                                    ))
                                }
                                item { Heading(words(R.string.storm_connections)) }
                                item {
                                    BoardLinks(listOf(
                                        BoardLink(Page.PEOPLE.title, Icons.Outlined.Person) { page = Page.PEOPLE },
                                        BoardLink(Page.NEARBY.title, Icons.Outlined.Share) { page = Page.NEARBY }
                                    ))
                                }
                                item { SafetyFootnote() }
                                item { FieldConsoleLink(onFieldConsole) }
                                if (STORM_TEST_GATEWAY_ENABLED) item {
                                    TextButton(onClick = { page = Page.GATEWAY }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text(words(Page.GATEWAY.title))
                                    }
                                }
                                item {
                                    TextButton(onClick = { disable = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text(words(R.string.storm_disable))
                                    }
                                }
                            }
                            Page.NEED, Page.OFFER, Page.CENTRE, Page.ROAD, Page.BULLETIN -> item {
                                val kind = when (page) {
                                    Page.NEED -> StormKind.REQUEST
                                    Page.OFFER -> StormKind.OFFER
                                    Page.CENTRE -> StormKind.CENTRE
                                    Page.BULLETIN -> StormKind.NOTICE
                                    else -> StormKind.CLOSURE
                                }
                                PostForm(kind, state.peers, onAction) {
                                    onAction(it)
                                    page = if (kind == StormKind.REQUEST || kind == StormKind.OFFER) Page.BOARD else Page.PLACES
                                }
                            }
                            Page.CHECK_IN -> item {
                                CheckInForm(state.contacts, onAction, { page = Page.PEOPLE }) {
                                    onAction(it)
                                    page = Page.PRIVATE
                                }
                            }
                            Page.PEOPLE -> {
                                item { Text(words(R.string.storm_setup_contact_hint)) }
                                item {
                                    BoardLinks(listOf(
                                        BoardLink(R.string.storm_add_contact, Icons.Outlined.Person) { page = Page.PAIR },
                                        BoardLink(R.string.storm_my_card, Icons.Outlined.AccountBox) { page = Page.CARD }
                                    ))
                                }
                                items(state.contacts, key = { it.id }) { ContactRow(it, onAction) }
                            }
                            Page.CARD -> item { MyCard(state.self, state.card) }
                            Page.PAIR -> item { PairForm { onAction(it); page = Page.PEOPLE } }
                            Page.NEARBY -> {
                                item { NearbyStatus(state, onAction, controls = true) }
                                item { Text(words(R.string.storm_scan_hint)) }
                                if (state.peers.isEmpty()) item { Text(words(R.string.storm_no_peers)) }
                                items(state.peers, key = { it.id }) { NearbyPhone(it, onAction) }
                            }
                            Page.BOARD, Page.PLACES, Page.PRIVATE, Page.GATEWAY -> {
                                if (page == Page.PLACES) {
                                    item {
                                        BoardLinks(listOf(
                                            BoardLink(R.string.storm_report_centre, Icons.Outlined.Home) { page = Page.CENTRE },
                                            BoardLink(R.string.storm_report_road, Icons.Outlined.Place) { page = Page.ROAD },
                                            BoardLink(R.string.storm_post_bulletin, Icons.Outlined.Create) { page = Page.BULLETIN }
                                        ))
                                    }
                                }
                                if (page == Page.GATEWAY) item { GatewayControls(state.gatewayBusy, onAction) }
                                val rows = when (page) {
                                    Page.PLACES -> state.items.filter { it.kind in placeKinds }
                                    Page.PRIVATE -> state.items.filter { it.kind in privateKinds }
                                    Page.GATEWAY -> state.items.filter { it.canExport && it.kind !in beaconKinds }
                                    else -> state.items.filter { it.kind in boardKinds }
                                }
                                if (rows.isEmpty()) item {
                                    Text(words(when (page) {
                                        Page.PLACES -> R.string.storm_empty_places
                                        Page.PRIVATE -> R.string.storm_empty_private
                                        Page.GATEWAY -> R.string.storm_empty_export
                                        else -> R.string.storm_empty_board
                                    }))
                                }
                                items(rows, key = { it.id }) { row ->
                                    RecordCard(row, state, page == Page.GATEWAY, onAction, { page = Page.NEARBY })
                                }
                            }
                        }
                    }
                    SnackbarHost(alerts, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().imePadding())
                }
                if (disable) ConfirmDialog(words(R.string.storm_disable), words(R.string.storm_disable_hint), { disable = false }) {
                    disable = false
                    onAction(StormAction.Disable)
                }
            }
        }
    }
}

internal val boardKinds = setOf(StormKind.REQUEST, StormKind.OFFER, StormKind.REPLY, StormKind.RESOLVED)
internal val placeKinds = setOf(StormKind.CENTRE, StormKind.CLOSURE, StormKind.NOTICE, StormKind.CORRECTION, StormKind.WITHDRAWAL)

@Composable
private fun LanguageMenu(language: String, change: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val options = mapOf("en" to "English", "fr" to "Français", "mic" to "Mi’kmaw")
    Box {
        val label = words(R.string.storm_language)
        val current = options[language] ?: "English"
        TextButton(
            { expanded = true },
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "$label · $current" }
        ) {
            Text(current, style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(19.dp))
        }
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { (tag, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { expanded = false; change(tag) })
            }
        }
    }
}

@Composable private fun FieldConsoleLink(open: () -> Unit) {
    TextButton(onClick = open, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(Icons.Outlined.Settings, null, Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text(words(R.string.storm_field_console))
    }
}

@Composable internal fun Heading(text: String) {
    Text(text, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
}

@Composable internal fun BigButton(
    label: String, primary: Boolean = false, enabled: Boolean = true, accessibleSubject: String? = null, onClick: () -> Unit
) {
    val description = accessibleSubject?.let { words(R.string.storm_context_action, label, it) }
    val mod = Modifier.fillMaxWidth().heightIn(min = 56.dp).then(
        if (description == null) Modifier else Modifier.semantics { contentDescription = description }
    )
    val shape = RoundedCornerShape(12.dp)
    if (primary) Button(onClick, mod, enabled = enabled, shape = shape) { Text(label, style = MaterialTheme.typography.titleMedium) }
    else OutlinedButton(onClick, mod, enabled = enabled, shape = shape) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable internal fun Choice(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value, role = Role.Checkbox, onValueChange = change),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(value, onCheckedChange = null)
        Text(label)
    }
}

@Composable internal fun ConfirmDialog(label: String, message: String, cancel: () -> Unit, approve: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, title = { Text(label) }, text = { Text(message) },
        confirmButton = { TextButton(onClick = approve) { Text(label) } },
        dismissButton = { TextButton(onClick = cancel) { Text(words(R.string.storm_cancel)) } })
}
