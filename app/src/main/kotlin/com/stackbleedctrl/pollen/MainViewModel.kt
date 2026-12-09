package com.stackbleedctrl.pollen

import android.content.Context
import android.os.SystemClock
import android.os.VibratorManager
import android.os.Vibrator
import android.os.VibrationEffect
import android.os.Build
import android.os.BatteryManager
import android.app.NotificationManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stackbleedctrl.pollen.ai.AiSignal
import com.stackbleedctrl.pollen.ai.AiSignalType
import com.stackbleedctrl.pollen.ai.PollenAiEngine
import com.stackbleedctrl.pollen.identity.DeviceIdProvider
import com.stackbleedctrl.pollen.location.LocationSnapshotProvider
import com.stackbleedctrl.pollen.mesh.MeshCrypto
import com.stackbleedctrl.pollen.nfc.NfcTagParser
import com.stackbleedctrl.pollen.mesh.MeshPacket
import com.stackbleedctrl.pollen.mesh.MeshPacketType
import com.stackbleedctrl.pollen.sdk.PollenSdk
import com.stackbleedctrl.pollen.swarm.NearbyMeshCoordinator
import com.stackbleedctrl.pollen.security.MissionAuditLog
import com.stackbleedctrl.pollen.security.SensitiveTaskPolicy
import com.stackbleedctrl.pollen.seek.BleSeekScanner
import com.stackbleedctrl.pollen.seek.SeekBleContact
import com.stackbleedctrl.pollen.tasks.AlphaTaskState
import com.stackbleedctrl.pollen.tasks.RangeProbeEvidence
import com.stackbleedctrl.pollen.tasks.AlphaTaskType
import com.stackbleedctrl.pollen.tasks.TaskStatus
import com.stackbleedctrl.pollen.transport.TransportCapabilityRegistry
import com.stackbleedctrl.pollen.version.PollenBuildInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt
import kotlin.math.sin
import kotlin.math.roundToInt
import kotlin.math.pow
import kotlin.math.cos
import kotlin.math.atan2
import kotlin.math.PI

@HiltViewModel
class MainViewModel @Inject constructor(
    private val sdk: PollenSdk,
    mesh: NearbyMeshCoordinator,
    private val sensitiveTaskPolicy: SensitiveTaskPolicy,
    private val missionAuditLog: MissionAuditLog,
    private val transportCapabilityRegistry: TransportCapabilityRegistry,
    @ApplicationContext private val appContext: Context
) : ViewModel() {

    val nearbyRadioStatus = mesh.radioStatus

    // Alpha 10.12 ACK hardening state
    private var latestReceivedMissionMessageIdState: String? = null
    private var latestReceivedMissionMessageBodyState: String? = null
    private var latestReceivedMissionSenderState: String? = null
    private val missionAckTimeoutMs: Long = 60_000L



    private var currentProbe: RangeProbeEvidence? = null
    private val taskTimeoutMs = 8_000L
    private val coordinateConsentTimeoutMs = 60_000L
    private val peerFreshMs = 10_000L
    private val missionCoordinateFreshMs = 10 * 60 * 1000L
    private val aiEngine = PollenAiEngine()
    private val locationProvider = LocationSnapshotProvider(appContext)
    private val bleSeekScanner = BleSeekScanner(appContext) { contact ->
        viewModelScope.launch {
            handleBleSeekContact(contact)
        }
    }
    private val recentSeekContactBroadcasts = mutableMapOf<String, Long>()
    private val seekContactBroadcastCooldownMs = 120_000L
    private var lastAiPeerCount: Int? = null
    private var routeRefreshLoopStarted = false
    private var lastAutoRouteRefreshAt = 0L
    private val autoRouteRefreshCooldownMs = 15_000L

    var state by mutableStateOf(
        PollenUiState(
            identity = DeviceIdProvider.getIdentity(appContext)
        )
    )
        private set

    init {
        appendDebug("MainViewModel started")
        logEvent("Alpha 0.2 dashboard initialized")

        sdk.brain.handleDecision { decision ->
            appendDebug("decision: ${decision.summary}")
            state = state.copy(lastDecision = decision.summary)
        }

        sdk.brain.handleMeshStatus { status ->
            appendDebug("brain mesh status: $status")

            if (status.startsWith("POLLEN_TASK_RESULT|")) {
                val rawPacket = status.removePrefix("POLLEN_TASK_RESULT|")
                MeshPacket.fromJson(rawPacket)?.let { packet ->
                    val receivedAt = SystemClock.elapsedRealtime()
                    val accepted = reconcileTaskResult(packet)
                    if (accepted && packet.type == MeshPacketType.TASK_RESULT && packet.success == true) {
                        viewModelScope.launch {
                            val probe = currentProbe ?: return@launch
                            val matched = probe.reply(packet.taskId ?: return@launch, packet.taskType, packet.fromNodeId,
                                packet.senderLabel, packet.toNodeId, true, receivedAt)
                            if (matched) updateProbeEvidence(probe)
                        }
                    }
                }
            } else if (
                status.contains("MISSION_MESSAGE_RECEIVED:", ignoreCase = true) ||
                status.contains("MISSION_ACK_RECEIVED:", ignoreCase = true)
            ) {

                if (status.contains("MISSION_MESSAGE_RECEIVED:", ignoreCase = true)) {

                    val messageId = status
                        .substringAfter("id=", "")
                        .substringBefore(" ·")
                        .substringBefore(" ")
                        .trim()

                    if (messageId.isNotBlank()) {
                        latestReceivedMissionMessageIdState = messageId
                        latestReceivedMissionMessageBodyState = status

                        appendDebug("ACK TARGET REMEMBERED: $messageId")
                    }
                }

                logEvent(status)
                appendDebug("local mission proof: $status")
                refreshMeshOperatingState("mission-proof-update")
            } else if (status.startsWith("POLLEN_PEER_LABEL|")) {
                val label = status.removePrefix("POLLEN_PEER_LABEL|").trim()
                if (label.isNotBlank()) {
                    val now = System.currentTimeMillis()
                    state = state.copy(
                        lastPeerLabel = label,
                        selectedPeerLabel = label,
                        selectedPeerLastSeenMs = now,
                        peerFreshnessLabel = "Fresh",
                        taskRouteReady = state.peerCount > 0
                    )
                    appendDebug("peer label updated: $label")
                    logEvent("Peer target identified: $label")
                }
            } else if (status.startsWith("POLLEN_RELAY_FORWARDED|")) {
                val parts = status.removePrefix("POLLEN_RELAY_FORWARDED|").split("|")
                val taskName = parts.getOrNull(0).orEmpty().ifBlank { "UNKNOWN" }
                val peerTotal = parts.getOrNull(1).orEmpty().ifBlank { "0" }
                val ttl = parts.getOrNull(2).orEmpty().ifBlank { "0" }

                state = state.copy(
                    relayForwardCount = state.relayForwardCount + 1,
                    lastRelayLabel = "$taskName · forwarded to $peerTotal peer(s) · ttl=$ttl"
                )

                appendDebug("relay forwarded: $taskName peers=$peerTotal ttl=$ttl")
                logEvent("Relay forwarded: $taskName · peers=$peerTotal · ttl=$ttl")
            } else if (status.startsWith("POLLEN_DISTRESS_SIGNAL|")) {
                val parts = status.removePrefix("POLLEN_DISTRESS_SIGNAL|").split("|")
                val taskName = parts.getOrNull(0).orEmpty().ifBlank { "UNKNOWN" }
                val sender = parts.getOrNull(1).orEmpty().ifBlank { "Unknown node" }

                val label = "$taskName from $sender"

                state = state.copy(
                    lastDistressSignalLabel = label,
                    lastDistressSignalAt = System.currentTimeMillis(),
                    missionModeLabel = "DISTRESS_SIGNAL",
                    missionAlertLabel = label,
                    missionSummary = "Distress/rescue signal received"
                )
                refreshMeshOperatingState("mission-proof-update")
                hapticDistress()

                appendDebug("distress/rescue signal received: $label")
                logEvent("Distress/rescue signal received: $label")
            } else if (status.startsWith("POLLEN_SEEK_CONTACT|")) {
                val parts = status.removePrefix("POLLEN_SEEK_CONTACT|").split("|")
                val taskName = parts.getOrNull(0).orEmpty().ifBlank { "UNKNOWN" }
                val sender = parts.getOrNull(1).orEmpty().ifBlank { "Unknown node" }
                val payload = parts.getOrNull(2).orEmpty().ifBlank { "No payload" }

                val rssiRegex = Regex("RSSI=([-0-9]+)")
                val rssi = rssiRegex.find(payload)?.groupValues?.getOrNull(1)?.toIntOrNull()
                val confidence = rssi?.let { seekConfidenceForRssi(it) } ?: "Unknown"

                val contactLabel = "$taskName from $sender · $payload"

                state = state.copy(
                    seekModeLabel = "Active",
                    seekSummary = "SEEK contact reported by peer",
                    seekContactLabel = contactLabel,
                    seekContactRssiLabel = rssi?.let { "${it}dBm" } ?: "Unknown",
                    seekContactConfidenceLabel = confidence,
                    seekContactLastSeenAt = System.currentTimeMillis(),
                    missionAlertLabel = "SEEK contact reported",
                    missionSummary = "SEEK contact reported · $confidence confidence"
                )
                refreshMeshOperatingState("mission-proof-update")
                hapticSeekContact()

                appendDebug("SEEK contact reported: $contactLabel")
                logEvent("SEEK contact reported: $contactLabel · confidence=$confidence")
            } else if (status.startsWith("POLLEN_COORDINATE_REQUEST|")) {
                val parts = status.removePrefix("POLLEN_COORDINATE_REQUEST|").split("|")
                val requester = parts.getOrNull(0).orEmpty().trim()
                val requestTaskId = parts.getOrNull(1).orEmpty().trim()

                if (requester.isNotBlank()) {
                    if (!isValidCoordinateRequestTaskId(requestTaskId)) {
                        markInvalidCoordinateConsent(requester, requestTaskId, "early_mesh_status")
                    } else {
                        state = state.copy(
                            pendingCoordinateRequestLabel = requester,
                            pendingCoordinateRequestTaskId = requestTaskId,
                        pendingCoordinateRequestAt = System.currentTimeMillis(),
                        missionSummary = "Peer is asking for your location"
                    )
                    refreshMeshOperatingState("mission-proof-update")
                    hapticCoordinateRequest()

                    appendDebug("coordinate request pending from: $requester")
                    logEvent("Peer is asking for your location: $requester")
                    }
                }
            } else {
                when {
                    status.contains("Target peer unavailable", ignoreCase = true) ||
                        status.contains("No target peer available", ignoreCase = true) ||
                        status.contains("No connected peers", ignoreCase = true) -> {
                        markActiveSendChannelUnavailable(status)
                        logEvent("SEND_CHANNEL_UNAVAILABLE: $status")
                    }

                    status.contains("Targeted mesh task packet sent", ignoreCase = true) ||
                        status.contains("Payload sent directly", ignoreCase = true) ||
                        status.contains("Payload sent to", ignoreCase = true) ||
                        status.contains("TASK_RESULT from", ignoreCase = true) -> {
                        markActiveSendChannelReady(status)
                        logEvent("SEND_CHANNEL_READY: $status")
                    }
                }

                state = state.copy(meshStatus = status)
            }
        }

        sdk.brain.handlePeerCount { count ->
            appendDebug("peer count: $count")

            val livePeerCount = count
            val rememberedTrustedPeer = state.lastPeerLabel.isNotBlank()

            updateConnectionStability(rawCount = livePeerCount, effectiveCount = livePeerCount)

            val now = System.currentTimeMillis()
            val selectedLabel = when {
                livePeerCount > 0 && state.lastPeerLabel.isNotBlank() -> state.lastPeerLabel
                livePeerCount > 0 -> "Visible peer"
                rememberedTrustedPeer -> state.lastPeerLabel
                else -> ""
            }

            val sendChannelReady = livePeerCount > 0
            val sendChannelLabel = if (sendChannelReady) {
                "Live Nearby endpoint available"
            } else if (rememberedTrustedPeer) {
                "Trusted peer remembered, but live send channel unavailable"
            } else {
                "No active send channel confirmed"
            }

            state = state.copy(
                peerCount = livePeerCount,
                selectedPeerLabel = selectedLabel,
                selectedPeerLastSeenMs = if (livePeerCount > 0) now else state.selectedPeerLastSeenMs,
                peerFreshnessLabel = if (livePeerCount > 0) "Fresh" else if (rememberedTrustedPeer) "Known peer · send channel unavailable" else "No peer",
                taskRouteReady = livePeerCount > 0,
                activeSendChannelReady = sendChannelReady,
                activeSendChannelLabel = sendChannelLabel
            )

            if (!sendChannelReady && rememberedTrustedPeer) {
                appendDebug("trusted peer remembered but active send channel unavailable: ${state.lastPeerLabel}")
                logEvent("SEND_CHANNEL_STALE_TRUSTED_PEER: ${state.lastPeerLabel}")
            }

            refreshPeerCapabilityState()
            refreshMissionState()

            if (lastAiPeerCount != livePeerCount) {
                lastAiPeerCount = livePeerCount

                runAi(
                    AiSignal(
                        type = AiSignalType.PEER_COUNT_CHANGED,
                        message = "Peer count changed",
                        peerCount = livePeerCount,
                        meshStatus = state.meshStatus,
                        trustedPeerLabel = state.trustedPeerLabel
                    )
                )
            }
        }

        appendDebug("Waiting for Nearby startup")
    }

    private fun shouldAutoRefreshTrustedRoute(): Boolean {
        val now = System.currentTimeMillis()
        val trusted = state.trustedPeerLabel.isNotBlank()
        val keyed = state.encryptionModeLabel == "Peer-to-peer" || state.keyModeLabel == "Key Active"
        val staleOrLost = state.peerFreshnessLabel != "Fresh" || !state.taskRouteReady

        return trusted &&
            keyed &&
            staleOrLost &&
            now - lastAutoRouteRefreshAt >= autoRouteRefreshCooldownMs
    }

    private fun startRouteRefreshLoop() {
        if (routeRefreshLoopStarted) return

        routeRefreshLoopStarted = true

        viewModelScope.launch {
            while (true) {
                delay(5_000L)

                if (shouldAutoRefreshTrustedRoute()) {
                    lastAutoRouteRefreshAt = System.currentTimeMillis()
                    appendDebug("refreshing trusted route")
                    logEvent("Refreshing trusted route")
                    sdk.meshPing()
                }
            }
        }
    }

    fun refreshTrustedRoute() {
        appendDebug("manual route refresh requested")
        logEvent("Manual route refresh requested")

        lastAutoRouteRefreshAt = System.currentTimeMillis()

        viewModelScope.launch {
            sdk.meshPing()
            appendDebug("manual route refresh ping sent")
            logEvent("Manual route refresh ping sent")
        }
    }

    fun submitIntent(raw: String) {
        state = state.copy(lastIntent = raw)
        appendDebug("intent pressed: $raw")

        viewModelScope.launch {
            sdk.submitIntent(raw)
            appendDebug("intent submitted")
        }
    }

    fun startBrain() {
        startRouteRefreshLoop()
        appendDebug("Field Nearby startup requested")
        logEvent("Field Nearby startup requested")
        state = state.copy(meshStatus = "Starting brain service...")
        refreshMissionState()
        runAi(
            AiSignal(
                type = AiSignalType.BRAIN_STARTED,
                message = "Brain service requested",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel
            )
        )
    }
fun dashboardInitialized() {
    state = state.copy(
        eventLog = listOf("Alpha 0.3 dashboard initialized") + state.eventLog,
        debugLines = listOf("dashboard initialized") + state.debugLines
    )
}

fun brainServiceStarted() {
    state = state.copy(
        eventLog = listOf("Brain foreground service requested") + state.eventLog,
        debugLines = listOf("foreground service start requested") + state.debugLines
    )
}
    fun permissionsReady() {
        appendDebug("permissions ready")
        logEvent("Permissions ready")
        state = state.copy(meshStatus = "Permissions ready")
        refreshMissionState()
        runAi(
            AiSignal(
                type = AiSignalType.PERMISSIONS_READY,
                message = "Permissions ready",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel
            )
        )
    }

    fun permissionsDenied(denied: String) {
        appendDebug("permissions denied: $denied")
        logEvent("Permissions denied: $denied")
        state = state.copy(meshStatus = "Permissions missing")
        runAi(
            AiSignal(
                type = AiSignalType.PERMISSIONS_DENIED,
                message = denied,
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel
            )
        )
    }

    fun meshPing() {
        appendDebug("PING pressed")
        logEvent("Ping requested")

        viewModelScope.launch {
            sdk.meshPing()
            appendDebug("sdk.meshPing called")
            logEvent("sdk.meshPing called")
        }
    }

    private fun shouldSuppressHapticsForDnd(): Boolean {
        return try {
            val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                notificationManager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE ||
                    notificationManager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun deviceVibrator(): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun triggerHaptic(
        pattern: LongArray,
        amplitudes: IntArray? = null
    ) {
        if (shouldSuppressHapticsForDnd()) {
            appendDebug("haptic suppressed: DND active")
            return
        }

        val vibrator = deviceVibrator() ?: return

        if (!vibrator.hasVibrator()) {
            return
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (amplitudes != null) {
                    VibrationEffect.createWaveform(pattern, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(pattern, -1)
                }

                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        } catch (_: Exception) {
            appendDebug("haptic failed")
        }
    }

    private fun hapticSeekContact() {
        triggerHaptic(
            pattern = longArrayOf(0, 50, 100, 50),
            amplitudes = intArrayOf(0, 100, 0, 150)
        )
    }

    private fun hapticCoordinateRequest() {
        triggerHaptic(
            pattern = longArrayOf(0, 70, 80, 70),
            amplitudes = intArrayOf(0, 120, 0, 180)
        )
    }

    private fun hapticCoordinateSuccess() {
        triggerHaptic(
            pattern = longArrayOf(0, 40, 70, 120),
            amplitudes = intArrayOf(0, 90, 0, 180)
        )
    }

    private fun hapticWarning() {
        triggerHaptic(
            pattern = longArrayOf(0, 180),
            amplitudes = intArrayOf(0, 160)
        )
    }

    private fun hapticDistress() {
        triggerHaptic(
            pattern = longArrayOf(0, 260, 80, 360, 80, 460),
            amplitudes = intArrayOf(0, 180, 0, 220, 0, 255)
        )
    }

    private fun currentBatteryPercent(): Int? {
        return try {
            val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                ?: return null

            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                .takeIf { it >= 0 }
        } catch (_: Exception) {
            null
        }
    }

    private fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L

        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun startFieldMetricsSession() {
        val now = System.currentTimeMillis()
        val battery = currentBatteryPercent()

        state = state.copy(
            fieldMetricsSessionStartedAt = now,
            fieldMetricsBatteryStartPercent = battery,
            fieldMetricsBatteryCurrentPercent = battery,
            fieldMetricsBatteryDrainLabel = "0%",
            fieldMetricsSessionDurationLabel = "0s",
            connectionStabilityScore = 60,
            connectionStabilityLabel = "New session · not sampled",
            peerFreshnessScore = 0,
            peerFreshnessStatusLabel = "New session · no peer freshness sample",
            longestDisconnectLabel = "New session",
            lastConnectionStabilitySampleAt = null,
            missionSummary = "Field metrics session started"
        )
        refreshMissionState()

        appendDebug("field metrics session started battery=$battery")
        logEvent("Field metrics session started · battery=${battery ?: "unknown"}")
    }

    fun refreshFieldMetrics() {
        val now = System.currentTimeMillis()
        val startedAt = state.fieldMetricsSessionStartedAt
        val currentBattery = currentBatteryPercent()
        val startBattery = state.fieldMetricsBatteryStartPercent

        val durationLabel = if (startedAt != null) {
            formatDurationMs(now - startedAt)
        } else {
            "Not started"
        }

        val drainLabel = if (startBattery != null && currentBattery != null) {
            "${(startBattery - currentBattery).coerceAtLeast(0)}%"
        } else {
            "Unknown"
        }

        state = state.copy(
            fieldMetricsBatteryCurrentPercent = currentBattery,
            fieldMetricsBatteryDrainLabel = drainLabel,
            fieldMetricsSessionDurationLabel = durationLabel
        )

        appendDebug("field metrics refreshed duration=$durationLabel battery=$currentBattery drain=$drainLabel")
        logEvent("Field metrics refreshed · duration=$durationLabel · battery=${currentBattery ?: "unknown"} · drain=$drainLabel")
    }

    private fun refreshSecurityModeLabels() {
        val keyActive = state.trustedPeerLabel.isNotBlank() &&
            state.taskRouteReady &&
            state.peerFreshnessLabel == "Fresh"

        state = state.copy(
            keyModeLabel = if (keyActive) "Key Active" else "Unpaired",
            encryptionModeLabel = if (keyActive) "Peer-to-peer" else "Alpha fallback"
        )
    }

    private fun missionReadinessLabel(score: Int): String {
        return when {
            score >= 90 -> "Field ready"
            score >= 75 -> "Mission capable"
            score >= 55 -> "Mesh forming"
            score >= 35 -> "Limited"
            else -> "Offline ready"
        }
    }

    private fun hasFreshNavigationFix(): Boolean {
        val receivedAt = state.lastPeerCoordinateReceivedAt ?: return false
        val hasFix = state.lastPeerCoordinateLabel != "None"
        val notExpired = System.currentTimeMillis() - receivedAt <= missionCoordinateFreshMs
        val notStale = !state.lastPeerCoordinateQualityLabel.equals("Stale", ignoreCase = true)

        return hasFix && notExpired && notStale
    }



    private fun refreshTransportCapabilityState() {
        val capabilities = transportCapabilityRegistry.refreshAllCapabilities()

        val summary = capabilities.joinToString(" · ") {
            "${it.type.name}: ${it.state.name}"
        }

        val nearby = capabilities.firstOrNull { it.type.name == "NEARBY_MESH" }
        val wifiAware = capabilities.firstOrNull { it.type.name == "WIFI_AWARE" }

        val preferred = when {
            nearby?.state?.name == "ACTIVE" -> "Nearby Mesh"
            wifiAware?.state?.name == "SUPPORTED" -> "Wi-Fi Aware available"
            else -> "Nearby Mesh fallback"
        }

        state = state.copy(
            transportCapabilitySummary = summary,
            preferredTransportLabel = preferred,
            transportUpgradePolicyLabel = "Readiness only · no automatic switching"
        )

        logEvent("TRANSPORT_CAPABILITY_REFRESHED: $summary")
    }

    private fun refreshMeshOperatingState(reason: String) {
        refreshPeerCapabilityState()
        refreshTransportCapabilityState()
        refreshMissionState()
        refreshMissionAssistantUiState()
        logEvent("MESH_STATE_SYNC: reason=$reason · route=${state.taskRouteReady} · freshness=${state.peerFreshnessLabel} · trend=${routeTrendLabel()}")
    }

    private fun refreshMissionState() {
        val hasPeer = state.peerCount > 0
        val hasFreshRoute = state.taskRouteReady && state.peerFreshnessLabel == "Fresh"
        val hasTrust = state.trustedPeerLabel.isNotBlank()
        val hasPeerKey = state.encryptionModeLabel == "Peer-to-peer"
        val hasStaleTrustedRoute = hasTrust && hasPeerKey && !hasFreshRoute
        val hasNavigationFix = hasFreshNavigationFix()
        val hasPendingCoordinateConsent = state.pendingCoordinateRequestLabel.isNotBlank()

        val missionMode = when {
            hasPendingCoordinateConsent -> "CONSENT_REQUIRED"
            hasTrust && hasFreshRoute && hasPeerKey -> "MISSION_ACTIVE"
            hasStaleTrustedRoute -> "ROUTE_STALE"
            hasTrust -> "TRUSTED"
            hasFreshRoute -> "CONNECTED"
            hasPeer -> "SCANNING"
            else -> "OFFLINE_READY"
        }

        val rawScore = (
            25 +
                (if (hasPeer) 15 else 0) +
                (if (hasFreshRoute) 15 else 0) +
                (if (hasTrust) 20 else 0) +
                (if (hasPeerKey) 15 else 0) +
                (if (hasNavigationFix) 10 else 0)
            ).coerceIn(0, 100)

        val score = if (hasNavigationFix) {
            rawScore
        } else {
            rawScore.coerceAtMost(80)
        }

        val summary = when {
            hasPendingCoordinateConsent -> "Peer is asking for your location"
            state.missionGroupActive && state.missionGroupId.isNotBlank() -> "Mission group active: ${state.missionGroupId}"
            hasNavigationFix -> state.lastPeerCoordinateNavigationSummary
            missionMode == "MISSION_ACTIVE" -> "Trusted encrypted mesh active"
            missionMode == "ROUTE_STALE" -> "Refreshing trusted peer route..."
            missionMode == "TRUSTED" -> "Peer trusted, waiting for fresh route"
            missionMode == "CONNECTED" -> "Fresh peer route available"
            missionMode == "SCANNING" -> "Peer detected, establishing route"
            else -> "Ready without tower/cloud infrastructure"
        }

        val missionAlert = if (hasPendingCoordinateConsent) {
            "Coordinate request pending from ${state.pendingCoordinateRequestLabel}"
        } else {
            "None"
        }

        val breakdown = "Peer=${if (hasPeer) "yes" else "no"} · " +
            "Route=${if (hasFreshRoute) "yes" else "no"} · " +
            "Trust=${if (hasTrust) "yes" else "no"} · " +
            "Key=${if (hasPeerKey) "yes" else "no"} · " +
            "Nav=${if (hasNavigationFix) "yes" else "no"}"

        val hasAnyNavigationFix = state.lastPeerCoordinateLabel != "None"

        val recommendedAction = when {
            hasPendingCoordinateConsent -> "Choose Share Coordinates or Deny on this phone"
            !hasPeer -> NEARBY_DISCOVERY_ACTION
            hasStaleTrustedRoute -> "Refresh trusted route"
            !hasFreshRoute -> "Move closer or wait for fresh route"
            !hasTrust -> "Trust selected peer"
            !hasPeerKey -> "Re-trust peer to activate peer-key mode"
            hasAnyNavigationFix && !hasNavigationFix -> "Refresh peer coordinates"
            !hasNavigationFix -> "Request peer coordinates"
            else -> "Mission ready"
        }

        state = state.copy(
            missionModeLabel = missionMode,
            infrastructureLabel = "Not required",
            missionSummary = summary,
            missionAlertLabel = missionAlert,
            missionReadinessScore = score,
            missionReadinessLabel = missionReadinessLabel(score),
            missionReadinessBreakdown = breakdown,
            missionRecommendedAction = recommendedAction
        )
    }

    private fun outboundPeerKeyMaterial(): String? {
        val identity = state.identity ?: DeviceIdProvider.getIdentity(appContext)
        val localLabel = "${identity.displayName} · ${identity.nodeId.takeLast(4)}"
        val peerLabel = state.trustedPeerLabel.ifBlank { state.selectedPeerLabel }

        if (peerLabel.isBlank()) {
            return null
        }

        if (state.trustedPeerLabel.isBlank()) {
            return null
        }

        return MeshCrypto.peerKeyMaterial(localLabel, peerLabel)
    }

    private fun requiresPeerKeyOnly(taskType: AlphaTaskType): Boolean {
        return taskType == AlphaTaskType.LOCATION_SNAPSHOT ||
            taskType == AlphaTaskType.REQUEST_COORDINATES ||
            taskType == AlphaTaskType.SHARE_COORDINATES ||
            taskType == AlphaTaskType.COORDINATE_REQUEST_DENIED
    }

    private fun hasPeerKeyReadyForSensitiveTask(): Boolean {
        return state.trustedPeerLabel.isNotBlank() &&
            state.taskRouteReady &&
            state.peerFreshnessLabel == "Fresh" &&
            outboundPeerKeyMaterial() != null
    }

    private fun peerSupportsSensitiveTask(taskType: AlphaTaskType): Boolean {
        if (!requiresPeerKeyOnly(taskType)) {
            return true
        }

        return peerSupportsTask(taskType)
    }

    private fun activeMissionGroupId(): String? {
        val expiresAt = state.missionGroupExpiresAt ?: return null

        if (!state.missionGroupActive || state.missionGroupId.isBlank()) {
            return null
        }

        if (System.currentTimeMillis() > expiresAt) {
            state = state.copy(
                missionGroupId = "",
                missionGroupLabel = "Mission group expired",
                missionGroupExpiresAt = null,
                missionGroupActive = false
            )
            logEvent("Ephemeral mission group expired")
            return null
        }

        return state.missionGroupId
    }

    fun startEphemeralMissionGroup() {
        val id = "MISSION-" + UUID.randomUUID().toString()
            .replace("-", "")
            .take(6)
            .uppercase(Locale.US)

        val expiresAt = System.currentTimeMillis() + (2 * 60 * 60 * 1000L)

        state = state.copy(
            missionGroupId = id,
            missionGroupLabel = "$id · expires in 2h",
            missionGroupExpiresAt = expiresAt,
            missionGroupActive = true,
            missionSummary = "Ephemeral mission group active: $id"
        )
        refreshMissionState()

        appendDebug("ephemeral mission group started: $id")
        logEvent("Ephemeral mission group started: $id")
    }

    fun clearEphemeralMissionGroup() {
        val oldGroup = state.missionGroupId.ifBlank { "none" }

        state = state.copy(
            missionGroupId = "",
            missionGroupLabel = "No active mission group",
            missionGroupExpiresAt = null,
            missionGroupActive = false,
            missionSummary = "Ephemeral mission group cleared"
        )
        refreshMissionState()

        appendDebug("ephemeral mission group cleared: $oldGroup")
        logEvent("Ephemeral mission group cleared: $oldGroup")
    }

    fun createTaskPacket(taskType: AlphaTaskType, targetNodeId: String? = null): MeshPacket =
        createTaskPacket(taskType, targetNodeId, UUID.randomUUID().toString().take(8))

    private fun createTaskPacket(taskType: AlphaTaskType, targetNodeId: String?, taskId: String): MeshPacket {
        val identity = state.identity ?: DeviceIdProvider.getIdentity(appContext)

        val packet = MeshPacket(
            type = MeshPacketType.TASK_REQUEST,
            fromNodeId = identity.nodeId,
            toNodeId = targetNodeId,
            taskId = taskId,
            taskType = taskType.name,
            senderLabel = "${identity.displayName} · ${identity.nodeId.takeLast(4)}",
            payload = when (taskType) {
                AlphaTaskType.MESH_ECHO -> "StormOS mesh echo from ${identity.displayName}"
                AlphaTaskType.PING -> "PING from ${identity.displayName}"
                AlphaTaskType.PROTOCOL_VERSION -> "Protocol version request from ${identity.displayName}"
                AlphaTaskType.SUPPORTED_TASKS -> "Supported tasks request from ${identity.displayName}"
                AlphaTaskType.FIELD_NOTE -> "Field note from ${identity.displayName}: Alpha test note received over the StormOS mesh."
                AlphaTaskType.SIMULATED_HELP_SIGNAL -> "SIMULATION ONLY: Help signal test from ${identity.displayName}"
                AlphaTaskType.MISSION_STATUS -> "Mission status request from ${identity.displayName}"
                AlphaTaskType.NODE_CHECKIN -> "Node check-in request from ${identity.displayName}"
                AlphaTaskType.REQUEST_COORDINATES -> "Coordinate request from trusted peer ${identity.displayName}. Approval required on receiving node."
                AlphaTaskType.SHARE_COORDINATES -> "Explicit coordinate share from ${identity.displayName}"
                AlphaTaskType.COORDINATE_REQUEST_DENIED -> "Coordinate request denied by ${identity.displayName}"
                AlphaTaskType.FIELD_REPORT -> "Field report from ${identity.displayName}: Alpha 1.0 mission packet."
                AlphaTaskType.RESOURCE_STATUS -> "Resource status request from ${identity.displayName}"
                AlphaTaskType.EVAC_MARKER -> "Evac marker test from ${identity.displayName}"
                AlphaTaskType.SEEK_SCAN -> "SEEK scan request from ${identity.displayName}: passive anonymous device-presence foundation"
                AlphaTaskType.DEVICE_PRESENCE_REPORT -> "Anonymous device-presence report from ${identity.displayName}: RSSI unknown · identity not collected"
                AlphaTaskType.DISTRESS_BEACON -> "DISTRESS beacon from ${identity.displayName}: local rescue beacon active"
                AlphaTaskType.RESCUE_FLAG -> "RESCUE flag from ${identity.displayName}: active signal to nearby search assets"
                AlphaTaskType.DRONE_RELAY_CONTACT -> "Drone/elevated relay contact report from ${identity.displayName}"
                AlphaTaskType.AIRSPACE_WATCH -> "Airspace watch report from ${identity.displayName}: passive report/log/correlate only"
                else -> null
            },
            missionGroupId = activeMissionGroupId(),
            missionExpiresAt = state.missionGroupExpiresAt
        )

        val newTask = AlphaTaskState(
            taskId = taskId,
            taskType = taskType.name,
            targetNodeId = targetNodeId,
            targetPeerLabel = state.trustedPeerLabel
                .ifBlank { state.selectedPeerLabel }
                .takeIf { it.isNotBlank() },
            status = TaskStatus.PENDING
        )

        state = state.copy(
            tasks = listOf(newTask) + state.tasks
        )

        appendDebug("task created: ${taskType.name}")
        logEvent("Task created: ${taskType.name}")
        runAi(
            AiSignal(
                type = AiSignalType.TASK_CREATED,
                message = "Task created",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel,
                taskType = taskType.name
            )
        )

        return packet.encryptPayload(outboundPeerKeyMaterial())
    }

    private fun extractCoordinateValue(payload: String?, label: String): Double? {
        if (payload.isNullOrBlank()) return null

        val pattern = Regex("$label=([-0-9.]+)")
        return pattern.find(payload)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    private fun extractAgeMs(payload: String?): Long? {
        if (payload.isNullOrBlank()) return null

        val pattern = Regex("Age=([0-9]+)ms")
        return pattern.find(payload)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    private fun formatAgeMs(ageMs: Long?): String {
        if (ageMs == null) return "Unknown"

        val totalSeconds = ageMs / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L

        return when {
            ageMs < 1_000L -> "${ageMs}ms"
            minutes > 0L -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }


    private fun markCoordinateRequestPendingFromMeshStatus(status: String) {
        val isStructuredCoordinateRequest =
            status.startsWith("POLLEN_COORDINATE_REQUEST|", ignoreCase = true)

        val isCoordinateRequestWithTaskId =
            status.contains("REQUEST_COORDINATES", ignoreCase = true) &&
                status.contains("taskId=", ignoreCase = true)

        val isCoordinateRequestStatus =
            isStructuredCoordinateRequest || isCoordinateRequestWithTaskId

        if (!isCoordinateRequestStatus) return

        val structuredParts = if (status.startsWith("POLLEN_COORDINATE_REQUEST|", ignoreCase = true)) {
            status.split("|")
        } else {
            emptyList()
        }

        val requester = when {
            structuredParts.size >= 2 && structuredParts[1].isNotBlank() ->
                structuredParts[1].trim()

            status.contains("from=", ignoreCase = true) ->
                status.substringAfter("from=").substringBefore(" · ").substringBefore("\n").trim()
                    .ifBlank { "trusted peer" }

            status.contains("from ", ignoreCase = true) ->
                status.substringAfter("from ").substringBefore(" · ").substringBefore("\n").trim()
                    .ifBlank { "trusted peer" }

            state.selectedPeerLabel.isNotBlank() ->
                state.selectedPeerLabel

            state.trustedPeerLabel.isNotBlank() ->
                state.trustedPeerLabel

            else ->
                "trusted peer"
        }

        val requestTaskId = when {
            structuredParts.size >= 3 && structuredParts[2].isNotBlank() ->
                structuredParts[2].trim()

            status.contains("taskId=", ignoreCase = true) ->
                status.substringAfter("taskId=").substringBefore(" ").substringBefore("·").trim()
                    .ifBlank { "" }

            status.contains("task=", ignoreCase = true) ->
                status.substringAfter("task=").substringBefore(" ").substringBefore("·").trim()
                    .ifBlank { "" }

            status.contains("packet=", ignoreCase = true) ->
                status.substringAfter("packet=").substringBefore(" ").substringBefore("·").trim()
                    .ifBlank { "" }

            else ->
                "unknown"
        }

        if (state.pendingCoordinateRequestLabel.isBlank()) {
            if (!isValidCoordinateRequestTaskId(requestTaskId)) {
                markInvalidCoordinateConsent(requester, requestTaskId, "mesh_status")
            } else {
                state = state.copy(
                    pendingCoordinateRequestLabel = requester,
                    pendingCoordinateRequestTaskId = requestTaskId,
                    pendingCoordinateRequestAt = System.currentTimeMillis(),
                    missionAlertLabel = "Peer is asking for your location",
                    missionSummary = "Coordinate request pending from $requester",
                missionRecommendedAction = "Choose Share Coordinates or Deny on this phone"
            )

            logEvent("COORDINATE_REQUEST_RECEIVED: requester=$requester · task=$requestTaskId")
            logEvent("COORDINATE_CONSENT_PENDING: requester=$requester · task=$requestTaskId · source=mesh_status")
            }
        }
    }

    private fun coordinateQualityLabel(fixAgeMs: Long?): String {
        return when {
            fixAgeMs == null -> "Unknown"
            fixAgeMs <= 30_000L -> "Fresh"
            fixAgeMs <= 120_000L -> "Aging"
            else -> "Stale"
        }
    }

    private fun extractAccuracyMeters(payload: String?): Float? {
        if (payload.isNullOrBlank()) return null

        val pattern = Regex("Accuracy=([0-9.]+)m")
        return pattern.find(payload)?.groupValues?.getOrNull(1)?.toFloatOrNull()
    }

    private fun formatAccuracy(accuracyMeters: Float?): String {
        return accuracyMeters?.let { "${it.roundToInt()}m" } ?: "Unknown"
    }

    private fun coordinateConfidenceLabel(accuracyMeters: Float?): String {
        return when {
            accuracyMeters == null -> "Unknown"
            accuracyMeters <= 15f -> "High"
            accuracyMeters <= 50f -> "Medium"
            else -> "Low"
        }
    }

    private fun distanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val earthRadiusMeters = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2).pow(2.0) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2).pow(2.0)

        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusMeters * c
    }

    private fun formatDistance(meters: Double): String {
        return if (meters >= 1000.0) {
            "${"%.2f".format(meters / 1000.0)} km"
        } else {
            "${meters.roundToInt()} m"
        }
    }

    private fun bearingDegrees(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)

        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) -
            sin(rLat1) * cos(rLat2) * cos(dLon)

        val bearing = atan2(y, x) * 180.0 / PI
        return (bearing + 360.0) % 360.0
    }

    private fun cardinalDirection(degrees: Double): String {
        val directions = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = (((degrees + 22.5) % 360.0) / 45.0).toInt()
        return directions[index]
    }

    private fun formatBearing(degrees: Double): String {
        return "${cardinalDirection(degrees)} · ${degrees.roundToInt()}°"
    }

    fun refreshLocalLocationReadiness() {
        val snapshot = locationProvider.getLastKnownLocation()

        if (snapshot == null) {
            state = state.copy(
                localLocationReadinessLabel = "Not ready",
                localLocationFixLabel = "No local location fix available",
                localLocationAccuracyLabel = "Unknown",
                localLocationAgeLabel = "Unknown",
                missionSummary = "Location not ready: open Maps/location provider for GPS lock"
            )
            refreshMissionState()

            appendDebug("local location readiness: no fix")
            logEvent("Local location readiness checked: no fix available")
            return
        }

        val ageMs = snapshot.ageMs
        val ageLabel = formatAgeMs(ageMs)
        val accuracyLabel = snapshot.accuracyMeters?.let { "${it.roundToInt()}m" } ?: "Unknown"

        val accuracyMeters = snapshot.accuracyMeters

        val readiness = when {
            ageMs <= 60_000L && (accuracyMeters == null || accuracyMeters <= 25.0) ->
                "Ready"

            ageMs <= 120_000L && (accuracyMeters == null || accuracyMeters <= 50.0) ->
                "Usable"

            ageMs <= 5 * 60 * 1000L && (accuracyMeters == null || accuracyMeters <= 100.0) ->
                "Low confidence"

            ageMs <= 10 * 60 * 1000L ->
                "Aging"

            else ->
                "Stale"
        }

        state = state.copy(
            localLocationReadinessLabel = readiness,
            localLocationFixLabel = "Lat=${snapshot.latitude}, Lng=${snapshot.longitude}",
            localLocationAccuracyLabel = accuracyLabel,
            localLocationAgeLabel = ageLabel,
            missionSummary = "Local location readiness: $readiness"
        )
        refreshMissionState()

        appendDebug("local location readiness: $readiness age=$ageLabel accuracy=$accuracyLabel")
        logEvent("Local location readiness checked: $readiness · age=$ageLabel · accuracy=$accuracyLabel")
    }

    private fun updatePeerCoordinateState(packet: MeshPacket) {
        val isCoordinateResult =
            packet.taskType == AlphaTaskType.REQUEST_COORDINATES.name ||
                packet.taskType == AlphaTaskType.SHARE_COORDINATES.name

        if (!isCoordinateResult || packet.success != true) {
            return
        }

        val peerLat = extractCoordinateValue(packet.payload, "Lat")
        val peerLng = extractCoordinateValue(packet.payload, "Lng")

        if (peerLat == null || peerLng == null) {
            appendDebug("coordinate result parse skipped: missing lat/lng")
            return
        }

        val localSnapshot = locationProvider.getLastKnownLocation()

        val distanceLabel = if (localSnapshot != null) {
            formatDistance(
                distanceMeters(
                    lat1 = localSnapshot.latitude,
                    lon1 = localSnapshot.longitude,
                    lat2 = peerLat,
                    lon2 = peerLng
                )
            )
        } else {
            "Local location unavailable"
        }

        val bearingLabel = if (localSnapshot != null) {
            formatBearing(
                bearingDegrees(
                    lat1 = localSnapshot.latitude,
                    lon1 = localSnapshot.longitude,
                    lat2 = peerLat,
                    lon2 = peerLng
                )
            )
        } else {
            "Local location unavailable"
        }

        val sender = packet.senderLabel ?: packet.fromNodeId
        val coordinateLabel = "Lat=$peerLat, Lng=$peerLng"
        val fixAgeMs = extractAgeMs(packet.payload)
        val fixAgeLabel = formatAgeMs(fixAgeMs)
        val qualityLabel = coordinateQualityLabel(fixAgeMs)
        val accuracyMeters = extractAccuracyMeters(packet.payload)
        val accuracyLabel = formatAccuracy(accuracyMeters)
        val confidenceLabel = coordinateConfidenceLabel(accuracyMeters)
        val receivedAt = System.currentTimeMillis()

        val navigationSummary = "NAV: $distanceLabel · $bearingLabel · $confidenceLabel confidence · $qualityLabel"

        state = state.copy(
            lastPeerCoordinateLabel = "$sender · $coordinateLabel",
            lastPeerCoordinateDistanceLabel = distanceLabel,
            lastPeerCoordinateBearingLabel = bearingLabel,
            lastPeerCoordinateFreshnessLabel = "Received now",
            lastPeerCoordinateFixAgeLabel = fixAgeLabel,
            lastPeerCoordinateQualityLabel = qualityLabel,
            lastPeerCoordinateAccuracyLabel = accuracyLabel,
            lastPeerCoordinateConfidenceLabel = confidenceLabel,
            lastPeerCoordinateNavigationSummary = navigationSummary,
            lastPeerCoordinateReceivedAt = receivedAt,
            missionSummary = navigationSummary
        )
        refreshMissionState()

        appendDebug("peer coordinates received: $coordinateLabel distance=$distanceLabel bearing=$bearingLabel quality=$qualityLabel accuracy=$accuracyLabel confidence=$confidenceLabel")
        logEvent("Peer coordinates received: $sender · $navigationSummary · accuracy=$accuracyLabel · task=${packet.taskType}")
    }

    private fun coordinateResultSummary(packet: MeshPacket): String? {
        val isCoordinateResult =
            packet.taskType == AlphaTaskType.REQUEST_COORDINATES.name ||
                packet.taskType == AlphaTaskType.SHARE_COORDINATES.name

        if (!isCoordinateResult) {
            return null
        }

        val payload = packet.payload.orEmpty()

        return when {
            payload.contains("COORDINATE_REQUEST_DENIED", ignoreCase = true) ->
                "Coordinate request denied by peer"

            payload.contains("Coordinates unavailable", ignoreCase = true) ||
                payload.contains("Location unavailable", ignoreCase = true) ->
                "Coordinate request answered, but peer location is unavailable"

            packet.success == true && payload.contains("Lat=", ignoreCase = true) ->
                "Coordinates received from peer"

            packet.success == false ->
                "Coordinate request failed or expired"

            else ->
                "Coordinate request result received"
        }
    }


    private fun compactPayloadForLog(payload: String?, maxLength: Int = 140): String {
        if (payload.isNullOrBlank()) return "No payload"

        val normalized = payload
            .replace("\n", " ")
            .replace("\r", " ")
            .trim()

        return if (normalized.length <= maxLength) {
            normalized
        } else {
            normalized.take(maxLength) + "..."
        }
    }

    fun onTaskResult(packet: MeshPacket) {
        reconcileTaskResult(packet)
    }

    private fun reconcileTaskResult(packet: MeshPacket): Boolean {
        val taskId = packet.taskId ?: return false
        val existingTask = state.tasks.firstOrNull { it.taskId == taskId }

        val isCoordinateResult =
            packet.taskType == AlphaTaskType.REQUEST_COORDINATES.name ||
                packet.taskType == AlphaTaskType.SHARE_COORDINATES.name ||
                packet.taskType == AlphaTaskType.COORDINATE_REQUEST_DENIED.name ||
                packet.payload.orEmpty().contains("Lat=", ignoreCase = true)

        if (isCoordinateResult) {
            updatePeerCoordinateState(packet)
            appendDebug("coordinate result bound to NAV before task reconciliation: ${packet.taskType}")
            logEvent("COORDINATE_RESULT_BOUND_TO_NAV: task=${packet.taskType} · packet=${packet.packetId.takeLast(8)}")
        }

        if (existingTask == null) {
            if (isCoordinateResult) {
                appendDebug("coordinate result accepted for NAV despite unknown task id: ${packet.taskType}")
                logEvent("Coordinate result accepted for NAV despite unknown task id: ${packet.taskType}")
            } else {
                appendDebug("unknown task result ignored: ${packet.taskType}")
                logEvent("Unknown task result ignored: ${packet.taskType}")
            }
            return false
        }

        if (existingTask.status != TaskStatus.PENDING) {
            if (isCoordinateResult) {
                appendDebug("duplicate coordinate result replayed into NAV state: ${packet.taskType}")
                logEvent("Duplicate coordinate result replayed into NAV state: ${packet.taskType}")
            } else {
                appendDebug("duplicate task result ignored: ${packet.taskType}")
                logEvent("Duplicate result ignored: ${packet.taskType}")
            }
            return false
        }

        val coordinateRequestSatisfiedByShare =
            existingTask.taskType == AlphaTaskType.REQUEST_COORDINATES.name &&
                packet.taskType == AlphaTaskType.SHARE_COORDINATES.name &&
                packet.payload.orEmpty().contains("Lat=", ignoreCase = true)

        if (existingTask.taskType != packet.taskType && !coordinateRequestSatisfiedByShare) {
            appendDebug("task result rejected: task type mismatch expected=${existingTask.taskType} got=${packet.taskType}")
            logEvent("Task result rejected: type mismatch · expected=${existingTask.taskType} got=${packet.taskType}")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Rejected task result type mismatch",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = packet.taskType
                )
            )
            return false
        }

        if (coordinateRequestSatisfiedByShare) {
            appendDebug("REQUEST_COORDINATES satisfied by SHARE_COORDINATES result")
            logEvent("REQUEST_COORDINATES_SATISFIED_BY_SHARE_COORDINATES: task=$taskId")
        }

        if (existingTask.taskType == AlphaTaskType.LOCATION_SNAPSHOT.name ||
            existingTask.taskType == AlphaTaskType.REQUEST_COORDINATES.name ||
            existingTask.taskType == AlphaTaskType.SHARE_COORDINATES.name ||
            existingTask.taskType == AlphaTaskType.COORDINATE_REQUEST_DENIED.name
        ) {
            val expectedPeerLabel = existingTask.targetPeerLabel
            val resultSenderLabel = packet.senderLabel

            if (expectedPeerLabel.isNullOrBlank()) {
                appendDebug("sensitive result rejected: ${existingTask.taskType} missing expected peer binding")
                logEvent("Sensitive result rejected: ${existingTask.taskType} · missing expected peer binding")
                runAi(
                    AiSignal(
                        type = AiSignalType.ERROR,
                        message = "Rejected sensitive result: missing expected peer binding",
                        peerCount = state.peerCount,
                        meshStatus = state.meshStatus,
                        trustedPeerLabel = state.trustedPeerLabel,
                        taskType = packet.taskType
                    )
                )
                return false
            }

            if (resultSenderLabel.isNullOrBlank()) {
                appendDebug("sensitive result rejected: ${existingTask.taskType} missing sender label")
                logEvent("Sensitive result rejected: ${existingTask.taskType} · missing sender label")
                runAi(
                    AiSignal(
                        type = AiSignalType.ERROR,
                        message = "Rejected sensitive result: missing sender label",
                        peerCount = state.peerCount,
                        meshStatus = state.meshStatus,
                        trustedPeerLabel = state.trustedPeerLabel,
                        taskType = packet.taskType
                    )
                )
                return false
            }

            if (resultSenderLabel != expectedPeerLabel) {
                appendDebug("sensitive result rejected: ${existingTask.taskType} sender mismatch expected=$expectedPeerLabel got=$resultSenderLabel")
                logEvent("Sensitive result rejected: ${existingTask.taskType} · sender mismatch")
                runAi(
                    AiSignal(
                        type = AiSignalType.ERROR,
                        message = "Rejected sensitive result: sender mismatch",
                        peerCount = state.peerCount,
                        meshStatus = state.meshStatus,
                        trustedPeerLabel = state.trustedPeerLabel,
                        taskType = packet.taskType
                    )
                )
                return false
            }

            appendDebug("sensitive result route-bound: ${existingTask.taskType} from $resultSenderLabel")
            logEvent("Sensitive result route-bound: ${existingTask.taskType} · $resultSenderLabel")
        }

        val completedAt = System.currentTimeMillis()

        val ackReferenceId =
            packet.payload
                ?.substringAfter("MISSION_ACK_RECEIVED: id=", "")
                ?.substringBefore(" ·")
                ?.trim()
                .orEmpty()

        val updatedTasks = state.tasks.map { task ->
            val matchesDirectTask = task.taskId == taskId

            val matchesAckReference =
                ackReferenceId.isNotBlank() &&
                task.taskId == ackReferenceId

            if (matchesDirectTask || matchesAckReference) {
                task.copy(
                    status = if (packet.success == true) TaskStatus.COMPLETED else TaskStatus.FAILED,
                    result = packet.payload,
                    completedAt = completedAt,
                    latencyMs = completedAt - task.createdAt
                )
            } else {
                task
            }
        }

        val coordinateSummary = coordinateResultSummary(packet)

        state = state.copy(
            tasks = updatedTasks,
            missionSummary = coordinateSummary ?: state.missionSummary
        )
        updatePeerCompatibility(packet)
        updatePeerCoordinateState(packet)

        val updatedTask = updatedTasks.firstOrNull { it.taskId == taskId }

        val compactResultPayload = compactPayloadForLog(packet.payload)

        appendDebug("task result: ${packet.taskType} $compactResultPayload")
        logEvent("Task result: ${packet.taskType} → $compactResultPayload")
        runAi(
            AiSignal(
                type = AiSignalType.TASK_RESULT,
                message = "Task result received",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel,
                taskType = packet.taskType,
                payload = compactResultPayload,
                success = packet.success,
                latencyMs = updatedTask?.latencyMs
            )
        )
        return true
    }




    private fun rangeProbeTaskType(): AlphaTaskType {
        return when (state.compatibilityStatus) {
            "Modern peer" -> AlphaTaskType.NODE_HEALTH
            "Compatible peer" -> AlphaTaskType.MESH_ECHO
            "Legacy echo-only peer" -> AlphaTaskType.MESH_ECHO
            "Limited / older peer" -> AlphaTaskType.MESH_ECHO
            else -> AlphaTaskType.MESH_ECHO
        }
    }

    fun runRangeProbe() {
        if (state.rangeProbeRunning) {
            appendDebug("range probe already running")
            logEvent("Range probe already running")
            return
        }

        val total = state.rangeProbeTotal
        val local = state.identity ?: DeviceIdProvider.getIdentity(appContext)
        val peer = state.trustedPeerLabel.ifBlank { state.lastPeerLabel }.takeIf { it.isNotBlank() }
        val probe = RangeProbeEvidence(local.nodeId, peer, total, taskTimeoutMs)
        currentProbe = probe
        state = state.copy(
            rangeProbeRunning = true, rangeProbeSent = 0, rangeProbeSubmitted = 0,
            rangeProbeReturnedIds = emptyList()
        )

        appendDebug("range probe started")
        logEvent("Range probe started: $total checks")

        viewModelScope.launch {
            repeat(total) { index ->
                state = state.copy(rangeProbeSent = index + 1)
                sendAlphaTask(rangeProbeTaskType(), probe)
                logEvent("Range probe check ${index + 1}/$total attempted")

                if (index < total - 1) {
                    delay(5_000L)
                }
            }

            delay(taskTimeoutMs + 1_000L)

            probe.finish()
            state = state.copy(rangeProbeRunning = false)
            updateProbeEvidence(probe)
            appendDebug("range probe completed")
            logEvent("Range probe completed: ${probe.returnedIds.size}/$total matching replies")
        }
    }



    private fun supportedTaskCount(): Int {
        val raw = state.peerSupportedTasks
        if (raw.isBlank() || raw == "Unknown") return 0
        return raw.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .size
    }



    private fun hasExplicitPeerSupportedTasks(): Boolean {
        val raw = state.peerSupportedTasks
        return raw.isNotBlank() && raw != "Unknown"
    }

    private fun peerSupportsTask(taskType: AlphaTaskType): Boolean {
        val raw = state.peerSupportedTasks
        if (raw.isBlank() || raw == "Unknown") return false

        return raw.split(",")
            .map { it.trim() }
            .any { it == taskType.name }
    }

    private fun safeTaskOrEcho(taskType: AlphaTaskType): AlphaTaskType {
        return if (peerSupportsTask(taskType)) {
            taskType
        } else {
            AlphaTaskType.MESH_ECHO
        }
    }

    private fun recommendedSafeTask(): String {
        val supported = state.peerSupportedTasks

        return when {
            supported.contains(AlphaTaskType.PING.name) -> AlphaTaskType.PING.name
            supported.contains(AlphaTaskType.MESH_ECHO.name) -> AlphaTaskType.MESH_ECHO.name
            state.compatibilityStatus.contains("Legacy", ignoreCase = true) -> AlphaTaskType.MESH_ECHO.name
            state.peerCount > 0 -> AlphaTaskType.MESH_ECHO.name
            else -> "WAIT_FOR_PEER"
        }
    }

    fun peerCapabilitySummary(): String {
        val trust = if (state.trustedPeerLabel.isBlank()) "UNTRUSTED" else "TRUSTED"
        val taskCount = supportedTaskCount()
        val safeTask = recommendedSafeTask()

        return "Peer=${state.lastPeerLabel.ifBlank { "Unknown" }} · $trust · Tasks=$taskCount · Safe=$safeTask"
    }


    fun runAlphaVerification() {
        if (state.alphaVerifyRunning) {
            appendDebug("alpha verification already running")
            logEvent("Alpha verification already running")
            return
        }

        state = state.copy(
            alphaVerifyRunning = true,
            alphaVerifyStep = 0,
            alphaVerifyTotal = 6,
            lastIntent = "Alpha Verification"
        )

        appendDebug("alpha verification started")
        logEvent("Alpha verification started")

        viewModelScope.launch {
            state = state.copy(alphaVerifyStep = 1, lastDecision = "Verify 1/6: compatibility")
            logEvent("Verify 1/6: compatibility check")
            runCompatibilityCheck()

            delay(1_700L)

            val checks = listOf(
                safeTaskOrEcho(AlphaTaskType.PING),
                AlphaTaskType.MESH_ECHO,
                safeTaskOrEcho(AlphaTaskType.DEVICE_STATUS),
                safeTaskOrEcho(AlphaTaskType.FIELD_NOTE),
                recommendedSafeTask().let { safe ->
                    runCatching { AlphaTaskType.valueOf(safe) }.getOrDefault(AlphaTaskType.MESH_ECHO)
                }
            )

            checks.forEachIndexed { index, taskType ->
                val step = index + 2
                state = state.copy(
                    alphaVerifyStep = step,
                    lastDecision = "Verify $step/6: ${taskType.name}"
                )

                logEvent("Verify $step/6: ${taskType.name}")
                sendAlphaTask(taskType)
                delay(900L)
            }

            delay(taskTimeoutMs + 1_000L)

            state = state.copy(
                alphaVerifyRunning = false,
                lastDecision = "Alpha verification completed"
            )

            appendDebug("alpha verification completed")
            logEvent("Alpha verification completed")
        }
    }

    fun runDemoSequence() {
        if (state.demoSequenceRunning) {
            appendDebug("demo sequence already running")
            logEvent("Demo sequence already running")
            return
        }

        val diagnosticTask = when (state.compatibilityStatus) {
            "Modern peer" -> AlphaTaskType.NODE_HEALTH
            else -> AlphaTaskType.MESH_ECHO
        }

        val sequence = listOf(
            safeTaskOrEcho(AlphaTaskType.PING),
            AlphaTaskType.MESH_ECHO,
            safeTaskOrEcho(AlphaTaskType.DEVICE_STATUS),
            safeTaskOrEcho(diagnosticTask),
            safeTaskOrEcho(AlphaTaskType.FIELD_NOTE)
        )

        state = state.copy(
            demoSequenceRunning = true,
            demoSequenceStep = 0,
            demoSequenceTotal = sequence.size,
            lastIntent = "Demo Sequence"
        )

        appendDebug("demo sequence started with compatibility=${state.compatibilityStatus}")
        logEvent("Demo sequence started: ${sequence.size} tasks · diagnostic=${diagnosticTask.name}")

        viewModelScope.launch {
            sequence.forEachIndexed { index, taskType ->
                state = state.copy(
                    demoSequenceStep = index + 1,
                    lastDecision = "Demo step ${index + 1}/${sequence.size}: ${taskType.name}"
                )

                logEvent("Demo step ${index + 1}/${sequence.size}: ${taskType.name}")
                sendAlphaTask(taskType)

                delay(900L)
            }

            delay(taskTimeoutMs + 1_000L)

            state = state.copy(
                demoSequenceRunning = false,
                lastDecision = "Demo sequence completed"
            )

            appendDebug("demo sequence completed")
            logEvent("Demo sequence completed")
        }
    }

    fun activateSeekMode() {
        state = state.copy(
            seekModeLabel = "Active",
            seekSummary = "Passive device-presence search foundation active",
            missionSummary = "SEEK mode active"
        )
        refreshMissionState()

        appendDebug("SEEK mode activated")
        logEvent("SEEK mode activated: passive device-presence foundation")
        sendAlphaTask(AlphaTaskType.SEEK_SCAN)
    }

    fun activateDistressBeacon() {
        state = state.copy(
            distressBeaconLabel = "Active",
            missionSummary = "Distress beacon active"
        )
        refreshMissionState()

        appendDebug("distress beacon activated")
        logEvent("Distress beacon activated")
        sendBroadcastMissionTask(AlphaTaskType.DISTRESS_BEACON)
    }

    fun activateRescueFlag() {
        state = state.copy(
            rescueFlagLabel = "Active",
            missionSummary = "Rescue flag active"
        )
        refreshMissionState()

        appendDebug("rescue flag activated")
        logEvent("Rescue flag activated")
        sendBroadcastMissionTask(AlphaTaskType.RESCUE_FLAG)
    }

    private fun shouldBroadcastSeekContact(contact: SeekBleContact): Boolean {
        val now = System.currentTimeMillis()
        val lastBroadcastAt = recentSeekContactBroadcasts[contact.anonymousId]

        if (lastBroadcastAt != null && now - lastBroadcastAt < seekContactBroadcastCooldownMs) {
            return false
        }

        recentSeekContactBroadcasts[contact.anonymousId] = now

        val expired = recentSeekContactBroadcasts
            .filterValues { now - it > 5 * 60 * 1000L }
            .keys

        expired.forEach { recentSeekContactBroadcasts.remove(it) }

        return true
    }

    private fun broadcastSeekContactReport(
        contact: SeekBleContact,
        confidence: String
    ) {
        if (confidence == "Low") {
            return
        }

        if (!shouldBroadcastSeekContact(contact)) {
            return
        }

        val identity = state.identity ?: DeviceIdProvider.getIdentity(appContext)
        val localLabel = "${identity.displayName} · ${identity.nodeId.takeLast(4)}"
        val groupId = activeMissionGroupId()

        val payload = "Anonymous device-presence report · contact=${contact.anonymousId} · RSSI=${contact.rssi}dBm · confidence=$confidence · source=BLE_SEEK"

        val packet = MeshPacket(
            type = MeshPacketType.TASK_REQUEST,
            fromNodeId = identity.nodeId,
            taskType = AlphaTaskType.DEVICE_PRESENCE_REPORT.name,
            senderLabel = localLabel,
            payload = payload,
            missionGroupId = groupId,
            missionExpiresAt = state.missionGroupExpiresAt
        )

        viewModelScope.launch {
            sdk.sendMeshPacket(packet.toJson())

            state = state.copy(
                seekContactBroadcastCount = state.seekContactBroadcastCount + 1,
                lastSeekBroadcastLabel = "${contact.anonymousId} · RSSI=${contact.rssi}dBm · $confidence"
            )

            hapticSeekContact()

            appendDebug("BLE SEEK contact broadcast: ${contact.anonymousId} rssi=${contact.rssi} confidence=$confidence")
            logEvent("BLE SEEK contact broadcast: anonymous=${contact.anonymousId} · rssi=${contact.rssi} · confidence=$confidence")
        }
    }

    private fun handleBleSeekContact(contact: SeekBleContact) {
        val confidence = seekConfidenceForRssi(contact.rssi)
        val label = "BLE contact ${contact.anonymousId} · RSSI=${contact.rssi}dBm"

        state = state.copy(
            seekModeLabel = "Active",
            seekSummary = "BLE device-presence contact detected",
            seekContactLabel = label,
            seekContactRssiLabel = "${contact.rssi}dBm",
            seekContactConfidenceLabel = confidence,
            seekContactLastSeenAt = contact.seenAtMs,
            seekBleContactCount = state.seekBleContactCount + 1,
            missionAlertLabel = "BLE SEEK contact detected",
            missionSummary = "BLE SEEK contact · $confidence confidence"
        )
        refreshMissionState()

        appendDebug("BLE SEEK contact: ${contact.anonymousId} rssi=${contact.rssi} confidence=$confidence")
        logEvent("BLE SEEK contact: anonymous=${contact.anonymousId} · rssi=${contact.rssi} · confidence=$confidence")

        broadcastSeekContactReport(
            contact = contact,
            confidence = confidence
        )
    }

    fun startBleSeekScan() {
        val started = bleSeekScanner.start()

        if (started) {
            state = state.copy(
                seekBleScannerLabel = "Scanning",
                seekModeLabel = "Active",
                seekSummary = "BLE SEEK scanner active"
            )
            refreshMissionState()

            appendDebug("BLE SEEK scanner started")
            logEvent("BLE SEEK scanner started")
        } else {
            state = state.copy(
                seekBleScannerLabel = "Permission or scanner unavailable",
                seekSummary = "BLE SEEK scanner unavailable"
            )
            refreshMissionState()

            appendDebug("BLE SEEK scanner failed to start")
            logEvent("BLE SEEK scanner failed to start: permission/scanner unavailable")
        }
    }

    fun stopBleSeekScan() {
        bleSeekScanner.stop()

        state = state.copy(
            seekBleScannerLabel = "Stopped",
            seekSummary = "BLE SEEK scanner stopped"
        )
        refreshMissionState()

        appendDebug("BLE SEEK scanner stopped")
        logEvent("BLE SEEK scanner stopped")
    }

    private fun seekConfidenceForRssi(rssi: Int): String {
        return when {
            rssi >= -60 -> "High"
            rssi >= -78 -> "Medium"
            else -> "Low"
        }
    }

    fun simulateSeekContact() {
        val rssi = listOf(-52, -64, -73, -81).random()
        val confidence = seekConfidenceForRssi(rssi)
        val now = System.currentTimeMillis()
        val label = "Anonymous device-presence contact · RSSI=${rssi}dBm"

        state = state.copy(
            seekModeLabel = "Active",
            seekSummary = "Possible anonymous device-presence contact detected",
            seekContactLabel = label,
            seekContactRssiLabel = "${rssi}dBm",
            seekContactConfidenceLabel = confidence,
            seekContactLastSeenAt = now,
            missionAlertLabel = "SEEK contact detected",
            missionSummary = "SEEK contact detected · $confidence confidence"
        )
        refreshMissionState()

        appendDebug("SEEK simulated contact: rssi=$rssi confidence=$confidence")
        logEvent("SEEK simulated device-presence contact: rssi=$rssi · confidence=$confidence")

        sendBroadcastMissionTask(AlphaTaskType.DEVICE_PRESENCE_REPORT)
    }

    fun clearSeekAndDistressState() {
        state = state.copy(
            seekModeLabel = "Ready",
            seekSummary = "Device-presence search foundation inactive",
            distressBeaconLabel = "Inactive",
            rescueFlagLabel = "Inactive",
            seekContactLabel = "No contact",
            seekContactRssiLabel = "Unknown",
            seekContactConfidenceLabel = "Unknown",
            seekContactLastSeenAt = null,
            seekBleScannerLabel = "Stopped",
            seekBleContactCount = 0,
            seekContactBroadcastCount = 0,
            lastSeekBroadcastLabel = "No SEEK reports broadcast",
            missionSummary = "SEEK/distress state cleared"
        )
        refreshMissionState()

        recentSeekContactBroadcasts.clear()

        appendDebug("SEEK/distress state cleared")
        logEvent("SEEK/distress state cleared")
    }

    fun runMissionDemoSequence() {
        if (state.missionDemoRunning) {
            appendDebug("mission demo already running")
            logEvent("Mission demo already running")
            return
        }

        val sequence = listOf(
            AlphaTaskType.MISSION_STATUS,
            AlphaTaskType.NODE_CHECKIN,
            AlphaTaskType.RESOURCE_STATUS,
            AlphaTaskType.FIELD_REPORT,
            AlphaTaskType.REQUEST_COORDINATES
        )

        state = state.copy(
            missionDemoRunning = true,
            missionDemoStep = 0,
            missionDemoTotal = sequence.size,
            lastIntent = "Mission Demo",
            missionSummary = "Mission demo running"
        )

        appendDebug("mission demo started")
        logEvent("Mission demo started: ${sequence.size} mission packets")

        viewModelScope.launch {
            sequence.forEachIndexed { index, taskType ->
                state = state.copy(
                    missionDemoStep = index + 1,
                    lastDecision = "Mission demo ${index + 1}/${sequence.size}: ${taskType.name}",
                    missionSummary = "Mission demo ${index + 1}/${sequence.size}: ${taskType.name}"
                )

                logEvent("Mission demo ${index + 1}/${sequence.size}: ${taskType.name}")
                sendAlphaTask(taskType)

                delay(1_000L)
            }

            delay(taskTimeoutMs + 1_000L)

            state = state.copy(
                missionDemoRunning = false,
                lastDecision = "Mission demo completed",
                missionSummary = "Mission demo completed"
            )

            appendDebug("mission demo completed")
            logEvent("Mission demo completed")
        }
    }


    private fun isValidCoordinateRequestTaskId(taskId: String): Boolean {
        val normalized = taskId.trim()
        return normalized.isNotBlank() &&
            !normalized.equals("unknown", ignoreCase = true) &&
            !normalized.equals("null", ignoreCase = true)
    }

    private fun markInvalidCoordinateConsent(requester: String, taskId: String, source: String) {
        val diagnostic = "No active coordinate request"
        appendDebug("coordinate consent ignored safely: requester=$requester task=$taskId source=$source")
        logEvent("COORDINATE_CONSENT_INVALID_MISSING_TASK_ID_CLEARED: requester=$requester · task=${taskId.ifBlank { "blank" }} · source=$source")

        state = state.copy(
            pendingCoordinateRequestLabel = "",
            pendingCoordinateRequestTaskId = "",
            pendingCoordinateRequestAt = null,
            coordinateConsentDiagnosticLabel = diagnostic,
            missionAlertLabel = "",
            missionSummary = "Coordinate request ignored safely"
        )
    }

    private fun markActiveSendChannelReady(label: String = "Active send channel confirmed") {
        state = state.copy(
            activeSendChannelReady = true,
            activeSendChannelLabel = label
        )
    }

    private fun markActiveSendChannelUnavailable(reason: String) {
        state = state.copy(
            activeSendChannelReady = false,
            activeSendChannelLabel = reason
        )
    }

    fun runFullMeshTest() {
        if (state.fullTestRunning) {
            appendDebug("full mesh test already running")
            logEvent("Full mesh test already running")
            return
        }

        state = state.copy(
            fullTestRunning = true,
            fullTestStartedAt = System.currentTimeMillis(),
            fullTestCompletedAt = null
        )

        appendDebug("full mesh test started")
        logEvent("Full mesh test started")

        viewModelScope.launch {
            val tests = listOf(
                AlphaTaskType.DEVICE_STATUS,
                AlphaTaskType.BATTERY_STATUS,
                AlphaTaskType.DEVICE_VITALS,
                AlphaTaskType.LOCATION_SNAPSHOT,
                AlphaTaskType.FIELD_NOTE,
                AlphaTaskType.MESH_ECHO,
                AlphaTaskType.PING,
                AlphaTaskType.PROTOCOL_VERSION,
                AlphaTaskType.SUPPORTED_TASKS,
                AlphaTaskType.NODE_HEALTH,
                AlphaTaskType.LOCAL_TIMESTAMP
            )

            tests.forEach { taskType ->
                sendAlphaTask(taskType)
                delay(750L)
            }

            delay(taskTimeoutMs + 1_000L)

            state = state.copy(
                fullTestRunning = false,
                fullTestCompletedAt = System.currentTimeMillis()
            )

            appendDebug("full mesh test completed")
            logEvent("Full mesh test completed")
        }
    }

    private fun sendCoordinateDenialResult(
        requester: String,
        requestTaskId: String
    ) {
        if (requestTaskId.isBlank() || requestTaskId == "unknown") {
            appendDebug("coordinate denial result blocked: missing original task id")
            logEvent("Coordinate denial result blocked: missing original task id")
            return
        }

        val peerKeyMaterial = outboundPeerKeyMaterial()

        if (peerKeyMaterial.isNullOrBlank()) {
            appendDebug("coordinate denial result blocked: peer-key unavailable")
            logEvent("Coordinate denial result blocked: peer-key unavailable")
            return
        }

        val identity = state.identity ?: DeviceIdProvider.getIdentity(appContext)
        val localLabel = "${identity.displayName} · ${identity.nodeId.takeLast(4)}"

        val denialResult = MeshPacket(
            type = MeshPacketType.TASK_RESULT,
            fromNodeId = identity.nodeId,
            taskId = requestTaskId,
            taskType = AlphaTaskType.REQUEST_COORDINATES.name,
            senderLabel = localLabel,
            payload = "COORDINATE_REQUEST_DENIED · $localLabel declined to share coordinates with $requester",
            success = false
        ).encryptPayload(peerKeyMaterial)

        if (!denialResult.usesPeerKey()) {
            appendDebug("coordinate denial result blocked: result was not peer-key encrypted")
            logEvent("Coordinate denial result blocked: result was not peer-key encrypted")
            return
        }

        viewModelScope.launch {
            val sent = sdk.sendMeshPacketToBestPeer(denialResult.toJson())

            if (sent) {
                appendDebug("coordinate denial result sent for request=$requestTaskId")
                logEvent("Coordinate denial sent: request=$requestTaskId")
            } else {
                appendDebug("coordinate denial result failed: no peer route")
                logEvent("Coordinate denial failed: no peer route")
            }
        }
    }

    private fun sendCoordinateShareResult(
        requester: String,
        requestTaskId: String
    ) {
        if (requestTaskId.isBlank() || requestTaskId == "unknown") {
            appendDebug("coordinate share result blocked: missing original task id")
            logEvent("Coordinate share result blocked: missing original task id")
            return
        }

        if (recordRouteDecision(PayloadSensitivity.COORDINATE, "COORDINATE") == RouteDecision.ROUTE_BLOCKED_BY_TRUST_POLICY) {
            val reason = routePolicyReason(PayloadSensitivity.COORDINATE)
            appendDebug("coordinate share blocked by trust policy: $reason")
            logEvent("ROUTE_BLOCKED_BY_TRUST_POLICY: payload=COORDINATE · tier=${currentPeerTrustTier().name} · reason=$reason")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Coordinate share blocked by trust policy",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.SHARE_COORDINATES.name
                )
            )
            return
        }

        val peerKeyMaterial = outboundPeerKeyMaterial()

        if (peerKeyMaterial.isNullOrBlank()) {
            appendDebug("coordinate share result blocked: peer-key unavailable")
            logEvent("Coordinate share result blocked: peer-key unavailable")
            return
        }

        val identity = state.identity ?: DeviceIdProvider.getIdentity(appContext)
        val localLabel = "${identity.displayName} · ${identity.nodeId.takeLast(4)}"
        val snapshot = locationProvider.getLastKnownLocation()

        if (snapshot == null) {
            appendDebug("coordinate share unavailable: no local location snapshot · task=$requestTaskId")
            logEvent("COORDINATE_SHARE_UNAVAILABLE: requester=$requester · task=$requestTaskId · reason=no_last_known_fix")
        }

        val shareResult = MeshPacket(
            type = MeshPacketType.TASK_RESULT,
            fromNodeId = identity.nodeId,
            taskId = requestTaskId,
            taskType = AlphaTaskType.SHARE_COORDINATES.name,
            senderLabel = localLabel,
            payload = snapshot?.toDisplayString()
                ?: "Coordinates unavailable: permission missing or no last known fix",
            success = snapshot != null
        ).encryptPayload(peerKeyMaterial)

        if (!shareResult.usesPeerKey()) {
            appendDebug("coordinate share result blocked: result was not peer-key encrypted")
            logEvent("Coordinate share result blocked: result was not peer-key encrypted")
            return
        }

        viewModelScope.launch {
            val sent = sdk.sendMeshPacketToBestPeer(shareResult.toJson())

            if (sent) {
                appendDebug("coordinate share result sent: task=$requestTaskId · requester=$requester · type=SHARE_COORDINATES")
                logEvent("COORDINATE_SHARE_SENT: requester=$requester · task=$requestTaskId · type=SHARE_COORDINATES")
            } else {
                appendDebug("coordinate share result failed: task=$requestTaskId · requester=$requester · no peer route")
                logEvent("COORDINATE_SHARE_FAILED: requester=$requester · task=$requestTaskId · reason=no_peer_route")
            }
        }
    }

    fun shareCoordinatesForPendingRequest() {
        val requester = state.pendingCoordinateRequestLabel
        val requestTaskId = state.pendingCoordinateRequestTaskId

        if (requester.isBlank()) {
            appendDebug("share coordinates blocked: no pending coordinate request")
            logEvent("Share coordinates blocked: no pending request")
            return
        }

        if (!isValidCoordinateRequestTaskId(requestTaskId)) {
            appendDebug("coordinate share blocked: invalid coordinate request task id")
            logEvent("Coordinate share blocked: invalid coordinate request task id")
            markInvalidCoordinateConsent(requester, requestTaskId, "approve_pre_gate")
            return
        }

        appendDebug("coordinate request approved for: $requester")
        logEvent("Coordinate request approved: $requester")

        sendCoordinateShareResult(
            requester = requester,
            requestTaskId = requestTaskId
        )

        state = state.copy(
            pendingCoordinateRequestLabel = "",
            pendingCoordinateRequestTaskId = "",
            pendingCoordinateRequestAt = null,
            missionSummary = "Coordinate request approved and share attempted"
        )
        refreshMissionState()
        hapticCoordinateSuccess()
    }

    fun denyPendingCoordinateRequest() {
        val requester = state.pendingCoordinateRequestLabel
        val requestTaskId = state.pendingCoordinateRequestTaskId

        if (requester.isBlank()) {
            appendDebug("coordinate denial blocked: no pending coordinate requester")
            logEvent("Coordinate denial blocked: no pending requester")
            return
        }

        if (!isValidCoordinateRequestTaskId(requestTaskId)) {
            appendDebug("coordinate denial blocked: invalid coordinate request task id")
            logEvent("Coordinate denial blocked: invalid coordinate request task id")
            markInvalidCoordinateConsent(requester, requestTaskId, "deny_pre_gate")
            return
        }

        appendDebug("coordinate request denied: $requester")
        logEvent("Coordinate request denied: $requester")

        sendCoordinateDenialResult(
            requester = requester,
            requestTaskId = requestTaskId
        )

        state = state.copy(
            pendingCoordinateRequestLabel = "",
            pendingCoordinateRequestTaskId = "",
            pendingCoordinateRequestAt = null,
            missionSummary = "Coordinate request denied and response attempted"
        )
        refreshMissionState()
        hapticWarning()

        runAi(
            AiSignal(
                type = AiSignalType.SENSITIVE_TASK_NOTICE,
                message = "Coordinate request denied",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel,
                taskType = AlphaTaskType.REQUEST_COORDINATES.name
            )
        )
    }

    private fun createBroadcastMissionPacket(taskType: AlphaTaskType): MeshPacket {
        val identity = state.identity ?: DeviceIdProvider.getIdentity(appContext)
        val groupId = activeMissionGroupId()

        return MeshPacket(
            type = MeshPacketType.TASK_REQUEST,
            fromNodeId = identity.nodeId,
            taskType = taskType.name,
            senderLabel = "${identity.displayName} · ${identity.nodeId.takeLast(4)}",
            payload = when (taskType) {
                AlphaTaskType.DISTRESS_BEACON -> "DISTRESS beacon from ${identity.displayName}: local rescue beacon active"
                AlphaTaskType.RESCUE_FLAG -> "RESCUE flag from ${identity.displayName}: active signal to nearby search assets"
                AlphaTaskType.DRONE_RELAY_CONTACT -> "Drone/elevated relay contact report from ${identity.displayName}"
                AlphaTaskType.DEVICE_PRESENCE_REPORT -> "Anonymous device-presence report from ${identity.displayName}: RSSI unknown · identity not collected"
                else -> "Broadcast mission signal from ${identity.displayName}: ${taskType.name}"
            },
            missionGroupId = groupId,
            missionExpiresAt = state.missionGroupExpiresAt
        )
    }

    private fun shouldBroadcastMissionTask(taskType: AlphaTaskType): Boolean {
        return taskType == AlphaTaskType.DISTRESS_BEACON ||
            taskType == AlphaTaskType.RESCUE_FLAG ||
            taskType == AlphaTaskType.DRONE_RELAY_CONTACT ||
            taskType == AlphaTaskType.DEVICE_PRESENCE_REPORT
    }

    private fun sendBroadcastMissionTask(taskType: AlphaTaskType) {
        val packet = createBroadcastMissionPacket(taskType)

        appendDebug("broadcast mission task prepared: ${taskType.name}")
        logEvent("Broadcast mission task prepared: ${taskType.name}")

        viewModelScope.launch {
            sdk.sendMeshPacket(packet.toJson())

            appendDebug("broadcast mission task sent: ${packet.taskType}")
            logEvent("Broadcast mission task sent: ${packet.taskType}")

            runAi(
                AiSignal(
                    type = AiSignalType.TASK_SENT,
                    message = "Broadcast mission signal sent",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = packet.taskType
                )
            )
        }
    }
    fun onNfcMissionTagScanned(rawPayload: String?) {
        val tag = NfcTagParser.parse(rawPayload)

        if (tag == null) {
            appendDebug("NFC tag ignored: not a POLLEN_TAG payload")
            logEvent("NFC_TAG_IGNORED: unsupported or blank payload")
            state = state.copy(
                missionSummary = "NFC tag ignored: expected a StormOS mission tag"
            )
            return
        }

        val scannedAt = System.currentTimeMillis()

        state = state.copy(
            lastNfcTagSummary = tag.summary,
            lastNfcTagType = tag.type,
            lastNfcTagId = tag.id,
            lastNfcTagLabel = tag.label,
            lastNfcTagMission = tag.mission,
            lastNfcTagRaw = tag.rawPayload,
            lastNfcTagScannedAt = scannedAt,
            missionSummary = "NFC mission tag scanned: ${tag.summary}",
            missionRecommendedAction = "Log checkpoint or continue field test"
        )

        appendDebug("NFC mission tag scanned: ${tag.summary}")
        logEvent("NFC_MISSION_TAG_SCANNED: type=${tag.type} · id=${tag.id} · label=${tag.label} · mission=${tag.mission}")
    }

    fun simulateNfcMissionTagScan() {
        val simulatedPayload = "POLLEN_TAG|type=CHECKPOINT|id=SIM-NFC-001|label=Simulated NFC Field Test|mission=FIELD-TEST"
        appendDebug("SIMULATED NFC MISSION TAG BUTTON HIT")
        logEvent("NFC_MISSION_TAG_SIMULATION_REQUESTED: id=SIM-NFC-001")
        onNfcMissionTagScanned(simulatedPayload)
    }

    fun sendMissionMessagePreset(message: String, priority: String = "NORMAL") {
        val safeMessage = message.trim().ifBlank { "I am OK" }
        val safePriority = priority.trim().ifBlank { "NORMAL" }

        appendDebug("MISSION MESSAGE BUTTON HIT: $safeMessage")
        logEvent("MISSION MESSAGE BUTTON HIT: $safeMessage")

        val missionRoutePolicy = routePolicyStatusLine(PayloadSensitivity.MISSION)
        appendDebug("mission route policy: $missionRoutePolicy")
        logEvent("Mission route policy: $missionRoutePolicy")

        if (recordRouteDecision(PayloadSensitivity.MISSION, "MISSION") == RouteDecision.ROUTE_BLOCKED_BY_TRUST_POLICY) {
            val reason = routePolicyReason(PayloadSensitivity.MISSION)
            appendDebug("mission message blocked by trust policy: $reason")
            logEvent("ROUTE_BLOCKED_BY_TRUST_POLICY: payload=MISSION · tier=${currentPeerTrustTier().name} · reason=$reason")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Mission message blocked by trust policy",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        if (!hasUsablePeerForTask(AlphaTaskType.FIELD_NOTE)) {
            appendDebug("mission message paused: waiting for trusted peer")
            logEvent("Mission message paused: waiting for trusted peer")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Refreshing trusted route for mission message",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        val basePacket = createTaskPacket(AlphaTaskType.FIELD_NOTE)
        val missionMessageId = basePacket.taskId
        val packet = basePacket.copy(
            payload = "MISSION_MESSAGE|id=$missionMessageId|priority=$safePriority|body=$safeMessage",
            encryptionMode = "none"
        ).encryptPayload(outboundPeerKeyMaterial())

        viewModelScope.launch {
            appendDebug("mission message send attempt: task=$missionMessageId priority=$safePriority body=$safeMessage")
            logEvent("MISSION_MESSAGE_SEND_ATTEMPT: task=$missionMessageId · priority=$safePriority · body=$safeMessage")

            val sent = sdk.sendMeshPacketToBestPeer(packet.toJson())

            appendDebug("mission message sent=$sent task=$missionMessageId body=$safeMessage")
            logEvent("MISSION_MESSAGE_SENT: task=$missionMessageId · body=$safeMessage · sent=$sent")

            if (sent) {
                val ackPendingAt = System.currentTimeMillis()
                val ackDeadlineAt = ackPendingAt + missionAckTimeoutMs
                state = state.copy(
                    missionAckLastPendingAt = ackPendingAt,
                    missionAckLastSendSessionKeyLabel = state.currentSessionKeyLabel,
                    missionAckRetryStatusLabel = "ACK pending · controlled retry available after timeout"
                )
                logEvent("MISSION_ACK_PENDING: task=$missionMessageId · body=$safeMessage · pendingAt=$ackPendingAt · deadline=$ackDeadlineAt · session=${state.currentSessionKeyLabel}")
                appendDebug("mission ACK pending: task=$missionMessageId body=$safeMessage pendingAt=$ackPendingAt deadline=$ackDeadlineAt")

                runAi(
                    AiSignal(
                        type = AiSignalType.TASK_SENT,
                        message = "Mission message sent",
                        peerCount = state.peerCount,
                        meshStatus = state.meshStatus,
                        trustedPeerLabel = state.trustedPeerLabel,
                        taskType = AlphaTaskType.FIELD_NOTE.name
                    )
                )
            }
        }
    }


    fun runTrustPolicyStressTest() {
        val tier = currentPeerTrustTier()
        val health = routePolicyStatusLine(PayloadSensitivity.HEALTH)
        val mission = routePolicyStatusLine(PayloadSensitivity.MISSION)
        val coordinate = routePolicyStatusLine(PayloadSensitivity.COORDINATE)
        val relayControl = routePolicyStatusLine(PayloadSensitivity.RELAY_CONTROL)

        appendDebug("trust policy stress test: tier=${tier.name} health=$health mission=$mission coordinate=$coordinate relay=$relayControl")
        recordRouteDecision(PayloadSensitivity.HEALTH, "HEALTH_STRESS_TEST")
        recordRouteDecision(PayloadSensitivity.MISSION, "MISSION_STRESS_TEST")
        recordRouteDecision(PayloadSensitivity.COORDINATE, "COORDINATE_STRESS_TEST")
        recordRouteDecision(PayloadSensitivity.RELAY_CONTROL, "RELAY_CONTROL_STRESS_TEST")
        logEvent("TRUST_POLICY_STRESS_TEST: tier=${tier.name}")
        logEvent("TRUST_POLICY_STRESS_HEALTH: $health")
        logEvent("TRUST_POLICY_STRESS_MISSION: $mission")
        logEvent("TRUST_POLICY_STRESS_COORDINATE: $coordinate")
        logEvent("TRUST_POLICY_STRESS_RELAY_CONTROL: $relayControl")

        if (recordRouteDecision(PayloadSensitivity.MISSION, "MISSION_ACK") == RouteDecision.ROUTE_BLOCKED_BY_TRUST_POLICY) {
            logEvent("ROUTE_BLOCKED_BY_TRUST_POLICY: payload=MISSION_STRESS_TEST · tier=${tier.name} · reason=${routePolicyReason(PayloadSensitivity.MISSION)}")
        }

        if (routeDecisionFor(PayloadSensitivity.COORDINATE) == RouteDecision.ROUTE_BLOCKED_BY_TRUST_POLICY) {
            logEvent("ROUTE_BLOCKED_BY_TRUST_POLICY: payload=COORDINATE_STRESS_TEST · tier=${tier.name} · reason=${routePolicyReason(PayloadSensitivity.COORDINATE)}")
        }

        runAi(
            AiSignal(
                type = AiSignalType.TASK_SENT,
                message = "Trust policy stress test evaluated",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel,
                taskType = "TRUST_POLICY_STRESS_TEST"
            )
        )
    }

    fun evaluateMissionAckRetryPath() {
        val policy = missionAckPolicyStatusLine()
        val nextAction = missionAckNextActionLine()
        val tier = currentPeerTrustTier()
        val decision = recordRouteDecision(PayloadSensitivity.MISSION, "MISSION_ACK_RETRY")

        appendDebug("mission ACK retry path evaluated: policy=$policy next=$nextAction tier=${tier.name} decision=${decision.name}")
        logEvent("MISSION_ACK_RETRY_EVALUATED: policy=$policy · next=$nextAction · tier=${tier.name} · decision=${decision.name}")

        if (decision == RouteDecision.ROUTE_BLOCKED_BY_TRUST_POLICY) {
            logEvent("ROUTE_BLOCKED_BY_TRUST_POLICY: payload=MISSION_RETRY · tier=${tier.name} · reason=${routePolicyReason(PayloadSensitivity.MISSION)}")
        }

        runAi(
            AiSignal(
                type = if (decision == RouteDecision.ROUTE_ALLOWED) AiSignalType.TASK_SENT else AiSignalType.ERROR,
                message = "Mission ACK retry path evaluated",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel,
                taskType = AlphaTaskType.FIELD_NOTE.name
            )
        )
    }





    private fun buildPathAttestationReceipt(
        label: String,
        sensitivity: PayloadSensitivity
    ): String {
        val tier = currentPeerTrustTier()
        val decision = recordRouteDecision(sensitivity, label)
        val timestamp = System.currentTimeMillis()
        val sessionKey = state.currentSessionKeyLabel
        val receiptId = "path-receipt-${timestamp.toString(16).takeLast(8)}"

        return "$receiptId · payload=${sensitivity.name} · decision=${decision.name} · tier=${tier.name} · session=$sessionKey · at=$timestamp"
    }

    fun generatePathAttestationReceipt() {
        val missionReceipt = buildPathAttestationReceipt(
            label = "PATH_RECEIPT_MISSION",
            sensitivity = PayloadSensitivity.MISSION
        )
        val coordinateReceipt = buildPathAttestationReceipt(
            label = "PATH_RECEIPT_COORDINATE_POLICY",
            sensitivity = PayloadSensitivity.COORDINATE
        )
        val relayReceipt = buildPathAttestationReceipt(
            label = "PATH_RECEIPT_RELAY_POLICY",
            sensitivity = PayloadSensitivity.RELAY_CONTROL
        )

        val receiptLines = listOf(missionReceipt, coordinateReceipt, relayReceipt)
        val newHistory = (receiptLines + state.pathAttestationReceiptHistory).take(12)

        state = state.copy(
            pathAttestationReceiptCount = state.pathAttestationReceiptCount + 1,
            lastPathAttestationReceiptLabel = missionReceipt,
            pathAttestationReceiptHistory = newHistory,
            pathReceiptPolicyLabel = "Receipt generated · tester export ready",
            pathAttestationStatusLabel = "Receipt generated · autonomous re-route still disabled"
        )

        appendDebug("path attestation receipt generated: $missionReceipt")
        logEvent("PATH_ATTESTATION_RECEIPT_GENERATED: $missionReceipt")
        logEvent("PATH_ATTESTATION_RECEIPT_COORDINATE_POLICY: $coordinateReceipt")
        logEvent("PATH_ATTESTATION_RECEIPT_RELAY_POLICY: $relayReceipt")
        logEvent("PATH_ATTESTATION_EXPORT_READY: receipts=${state.pathAttestationReceiptCount + 1}")
        logEvent("PATH_ATTESTATION_SAFETY: autonomous_re_route=disabled · coordinate_requires=sensitive_trusted_explicit_consent")

        runAi(
            AiSignal(
                type = AiSignalType.TASK_SENT,
                message = "Path attestation receipt generated for tester export",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel,
                taskType = "PATH_ATTESTATION_RECEIPT"
            )
        )
    }

    fun rotateSessionScopedKey() {
        val tier = currentPeerTrustTier()
        val decision = recordRouteDecision(PayloadSensitivity.MISSION, "SESSION_KEY_ROTATION_POLICY")

        appendDebug("session key rotation requested: tier=${tier.name} decision=${decision.name}")
        logEvent("SESSION_KEY_ROTATION_REQUESTED: tier=${tier.name} · decision=${decision.name}")

        if (decision == RouteDecision.ROUTE_BLOCKED_BY_TRUST_POLICY) {
            val reason = routePolicyReason(PayloadSensitivity.MISSION)
            state = state.copy(
                sessionKeyRotationStatusLabel = "Blocked by trust policy · ${tier.name}",
                currentSessionKeyLabel = "Rotation blocked"
            )

            appendDebug("session key rotation blocked by trust policy: $reason")
            logEvent("SESSION_KEY_ROTATION_BLOCKED_BY_POLICY: tier=${tier.name} · reason=$reason")

            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Session key rotation blocked by trust policy",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = "SESSION_KEY_ROTATION"
                )
            )
            return
        }

        if (!hasUsablePeerForTask(AlphaTaskType.FIELD_NOTE)) {
            state = state.copy(
                sessionKeyRotationStatusLabel = "Blocked · no trusted route",
                currentSessionKeyLabel = "Rotation blocked"
            )

            appendDebug("session key rotation blocked: no trusted route")
            logEvent("SESSION_KEY_ROTATION_BLOCKED_NO_TRUSTED_ROUTE: tier=${tier.name}")

            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Session key rotation blocked: no trusted route",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = "SESSION_KEY_ROTATION"
                )
            )
            return
        }

        val rotatedAt = System.currentTimeMillis()
        val nextGeneration = state.sessionKeyRotationCount + 1
        val sessionKeyId = "session-key-v$nextGeneration-${rotatedAt.toString(16).takeLast(6)}"

        state = state.copy(
            sessionKeyRotationCount = nextGeneration,
            sessionKeyRotationLastAt = rotatedAt,
            currentSessionKeyLabel = sessionKeyId,
            sessionKeyRotationStatusLabel = "Rotated · generation $nextGeneration · session-scoped"
        )

        appendDebug("session key rotated: generation=$nextGeneration id=$sessionKeyId tier=${tier.name}")
        logEvent("SESSION_KEY_ROTATED: generation=$nextGeneration · id=$sessionKeyId · tier=${tier.name} · scope=session")
        logEvent("SESSION_KEY_ROTATION_POLICY: manual_controlled · trusted_route_required · coordinate_unchanged")
        logEvent("SESSION_KEY_ROTATION_EXPORT_READY: generation=$nextGeneration · rotatedAt=$rotatedAt")

        runAi(
            AiSignal(
                type = AiSignalType.TASK_SENT,
                message = "Session key rotated for current trusted session",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel,
                taskType = "SESSION_KEY_ROTATION"
            )
        )
    }

    fun evaluatePathAttestationPlan() {
        val tier = currentPeerTrustTier()
        val missionDecision = recordRouteDecision(PayloadSensitivity.MISSION, "PATH_ATTESTATION_MISSION_POLICY")
        val coordinateDecision = recordRouteDecision(PayloadSensitivity.COORDINATE, "PATH_ATTESTATION_COORDINATE_POLICY")
        val relayDecision = recordRouteDecision(PayloadSensitivity.RELAY_CONTROL, "PATH_ATTESTATION_RELAY_POLICY")

        state = state.copy(
            pathAttestationStatusLabel = "Planned · receipts required before autonomous trusted re-route",
            sessionKeyRotationStatusLabel = "Planned · session-scoped rotation target Alpha 4.1",
            pathReceiptPolicyLabel = "Planned · route receipt required for tester export",
            relayHopAttestationPolicyLabel = "Planned · relay hop proof before trusted re-route"
        )

        appendDebug("path attestation plan evaluated: tier=${tier.name} mission=${missionDecision.name} coordinate=${coordinateDecision.name} relay=${relayDecision.name}")
        logEvent("PATH_ATTESTATION_PLAN_EVALUATED: tier=${tier.name} · mission=${missionDecision.name} · coordinate=${coordinateDecision.name} · relay=${relayDecision.name}")
        logEvent("SESSION_KEY_ROTATION_PLAN_EVALUATED: status=planned · target=Alpha_4.1")
        logEvent("PATH_RECEIPT_POLICY: planned · required_for=trusted_re_route_and_tester_export")
        logEvent("RELAY_HOP_ATTESTATION_POLICY: planned · required_before=autonomous_relay_route")
        logEvent("COORDINATE_ATTESTATION_POLICY: explicit_consent_required · sensitive_trusted_only")

        runAi(
            AiSignal(
                type = AiSignalType.TASK_SENT,
                message = "Path attestation and session key rotation plan evaluated",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel,
                taskType = "PATH_ATTESTATION_PLAN"
            )
        )
    }


    private fun hasRecentRoutePolicyBlock(): Boolean {
        return state.routeDecisionHistory.take(5).any {
            it.contains("ROUTE_BLOCKED_BY_TRUST_POLICY", ignoreCase = true)
        }
    }

    private fun missionAckRetryCooldownRemainingMs(now: Long): Long {
        val lastRetryAt = state.missionAckLastRetryAt ?: return 0L
        val elapsed = now - lastRetryAt
        return (state.missionAckRetryCooldownMs - elapsed).coerceAtLeast(0L)
    }


    private fun latestRelayCandidateBandLabel(): String {
        val candidates = state.eventLog + listOf(
            state.meshStatus,
            state.lastRelayLabel
        )

        val latest = candidates.lastOrNull {
            it.contains("RELAY_CANDIDATE_SCORE", ignoreCase = true) ||
                it.contains("RELAY_ROUTE_ALLOWED", ignoreCase = true)
        } ?: return "NO_SCORE"

        return when {
            latest.contains("band=STRONG", ignoreCase = true) -> "STRONG"
            latest.contains("band=GOOD", ignoreCase = true) -> "GOOD"
            latest.contains("band=WEAK", ignoreCase = true) -> "WEAK"
            latest.contains("band=BLOCKED_OR_POOR", ignoreCase = true) -> "BLOCKED_OR_POOR"
            else -> "UNKNOWN"
        }
    }

    private fun hasTrustedRerouteRelayBand(): Boolean {
        val band = latestRelayCandidateBandLabel()
        return band == "STRONG" || band == "GOOD"
    }

    private fun hasPathReceiptForTrustedReroute(): Boolean {
        return state.pathAttestationReceiptCount > 0 ||
            state.pathAttestationReceiptHistory.isNotEmpty()
    }

    private fun hasSessionKeyForTrustedReroute(): Boolean {
        return state.currentSessionKeyLabel.isNotBlank() &&
            state.currentSessionKeyLabel != "Session key not rotated" &&
            state.currentSessionKeyLabel != "Rotation blocked"
    }

    private fun missionAckHasTimedOut(now: Long): Boolean {
        val pendingAt = state.missionAckLastPendingAt ?: return false
        return now - pendingAt >= missionAckTimeoutMs
    }




    private fun nonExportEventLog(): List<String> {
        return state.eventLog.filterNot {
            it.startsWith("EXPORT_V2:", ignoreCase = true) ||
                it.contains("EXPORT_V2: EXPORT_V2:", ignoreCase = true)
        }
    }

    private fun finalFieldVerdictV2(): String {
        val routeBlocked = state.routeDecisionHistory.any {
            it.contains("ROUTE_BLOCKED_BY_TRUST_POLICY", ignoreCase = true)
        }
        val trustedRerouteSent = nonExportEventLog().any {
            it.contains("TRUSTED_REROUTE_SENT: sent=true", ignoreCase = true)
        }
        val retrySent = nonExportEventLog().any {
            it.contains("MISSION_ACK_RETRY_SENT: sent=true", ignoreCase = true)
        }
        val relayScored = nonExportEventLog().any {
            it.contains("RELAY_CANDIDATE_SCORE", ignoreCase = true)
        }

        return when {
            !state.activeSendChannelReady && state.trustedPeerLabel.isNotBlank() ->
                "WATCH · trusted peer known but active send channel unavailable"
            trustedRerouteSent -> "PASS · trusted mission re-route sent after ACK timeout"
            retrySent -> "PASS · controlled mission ACK retry sent"
            relayScored -> "PARTIAL · relay candidate scored; verify downstream delivery with 3 phones"
            routeBlocked -> "BLOCKED · trust policy denied unsafe route as expected"
            state.connectionStabilityScore >= 70 -> "PASS · stable field session metrics recorded"
            else -> "OBSERVED · export captured; continue field testing"
        }
    }

    fun generateFieldAnalyticsExportV2() {
        appendDebug("field tester analytics export v2 generated")
        logEvent("FIELD_TESTER_ANALYTICS_EXPORT_V2_GENERATED: verdict=${finalFieldVerdictV2()}")
        logEvent("FIELD_TESTER_ANALYTICS_EXPORT_V2_SUMMARY: stability=${state.connectionStabilityLabel} · receipts=${state.pathAttestationReceiptCount} · reroutes=${state.trustedRerouteAttemptCount}")

        logEvent("EXPORT_V2: ROUTE DECISION HISTORY")
        state.routeDecisionHistory.take(12).forEach { logEvent("EXPORT_V2: $it") }

        logEvent("EXPORT_V2: ACK RETRY HISTORY")
        nonExportEventLog().filter {
            it.contains("MISSION_ACK_RETRY", ignoreCase = true) ||
                it.contains("TRUSTED_REROUTE", ignoreCase = true)
        }.takeLast(12).forEach { logEvent("EXPORT_V2: $it") }

        logEvent("EXPORT_V2: SESSION KEY ROTATION")
        logEvent("EXPORT_V2: Current session key: ${state.currentSessionKeyLabel}")
        logEvent("EXPORT_V2: Rotation count: ${state.sessionKeyRotationCount}")
        logEvent("EXPORT_V2: Rotation status: ${state.sessionKeyRotationStatusLabel}")

        logEvent("EXPORT_V2: PATH ATTESTATION RECEIPTS")
        state.pathAttestationReceiptHistory.take(8).forEach { logEvent("EXPORT_V2: $it") }

        logEvent("EXPORT_V2: RELAY CANDIDATE SCORES")
        nonExportEventLog().filter {
            it.contains("RELAY_CANDIDATE_SCORE", ignoreCase = true) ||
                it.contains("RELAY_ROUTE_ALLOWED", ignoreCase = true)
        }.takeLast(8).forEach { logEvent("EXPORT_V2: $it") }

        logEvent("EXPORT_V2: RELAY ABUSE GUARD")
        nonExportEventLog().filter {
            it.contains("RELAY_ABUSE_GUARD_ACTIVE", ignoreCase = true) ||
                it.contains("RELAY_SKIPPED_LOOP_GUARD", ignoreCase = true) ||
                it.contains("RELAY_SKIPPED_RATE_LIMIT", ignoreCase = true) ||
                it.contains("RELAY_SKIPPED_SCORE_TOO_LOW", ignoreCase = true)
        }.takeLast(8).forEach { logEvent("EXPORT_V2: $it") }

        logEvent("EXPORT_V2: BATTERY / CONNECTION STABILITY")
        logEvent("EXPORT_V2: Stability: ${state.connectionStabilityLabel}")
        logEvent("EXPORT_V2: Battery drain: ${state.fieldMetricsBatteryDrainLabel}")
        logEvent("EXPORT_V2: Session duration: ${state.fieldMetricsSessionDurationLabel}")
        logEvent("EXPORT_V2: Reconnects: ${state.reconnectCount}")
        logEvent("EXPORT_V2: Peer freshness: ${state.peerFreshnessStatusLabel}")

        runAi(
            AiSignal(
                type = AiSignalType.TASK_SENT,
                message = "Field tester analytics export v2 generated",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel,
                taskType = "FIELD_ANALYTICS_EXPORT_V2"
            )
        )
    }

    fun sampleBatteryAndConnectionStability() {
        val now = System.currentTimeMillis()
        val sessionStartedAt = state.fieldMetricsSessionStartedAt
        val durationMs = sessionStartedAt?.let { now - it } ?: 0L

        val batteryStart = state.fieldMetricsBatteryStartPercent
        val batteryCurrent = state.fieldMetricsBatteryCurrentPercent
        val batteryDrain = if (batteryStart != null && batteryCurrent != null) {
            (batteryStart - batteryCurrent).coerceAtLeast(0)
        } else {
            null
        }

        val peerFreshnessScore = when {
            state.peerCount <= 0 -> 0
            state.peerFreshnessLabel.contains("fresh", ignoreCase = true) -> 95
            state.peerFreshnessLabel.contains("good", ignoreCase = true) -> 85
            state.peerFreshnessLabel.contains("stale", ignoreCase = true) -> 35
            else -> 60
        }

        val reconnectPenalty = (state.reconnectCount * 8).coerceAtMost(40)
        val freshnessPenalty = when {
            peerFreshnessScore >= 85 -> 0
            peerFreshnessScore >= 60 -> 10
            peerFreshnessScore > 0 -> 25
            else -> 35
        }

        val batteryPenalty = when {
            batteryDrain == null -> 5
            batteryDrain <= 2 -> 0
            batteryDrain <= 5 -> 5
            batteryDrain <= 10 -> 12
            else -> 20
        }

        val stabilityScore = (100 - reconnectPenalty - freshnessPenalty - batteryPenalty).coerceIn(0, 100)

        val stabilityLabel = when {
            stabilityScore >= 85 -> "Excellent"
            stabilityScore >= 70 -> "Good"
            stabilityScore >= 50 -> "Watch"
            else -> "Poor"
        }

        val durationLabel = if (durationMs > 0L) {
            val minutes = durationMs / 60_000L
            "${minutes}m"
        } else {
            "Not started"
        }

        val drainLabel = if (batteryDrain != null) {
            "$batteryDrain% over $durationLabel"
        } else {
            "Unknown"
        }

        val lastDisconnectedAt = state.lastDisconnectedAt
        val lastReconnectedAt = state.lastReconnectedAt

        val disconnectLabel = when {
            lastDisconnectedAt == null -> "No disconnect recorded"
            lastReconnectedAt == null -> "Disconnected"
            else -> {
                val disconnectMs = (lastReconnectedAt - lastDisconnectedAt).coerceAtLeast(0L)
                "${disconnectMs / 1000L}s"
            }
        }

        state = state.copy(
            fieldMetricsBatteryDrainLabel = drainLabel,
            fieldMetricsSessionDurationLabel = durationLabel,
            connectionStabilityScore = stabilityScore,
            connectionStabilityLabel = "$stabilityLabel · $stabilityScore/100",
            peerFreshnessScore = peerFreshnessScore,
            peerFreshnessStatusLabel = "${state.peerFreshnessLabel} · score=$peerFreshnessScore",
            longestDisconnectLabel = disconnectLabel,
            lastConnectionStabilitySampleAt = now
        )

        appendDebug("connection stability sampled: score=$stabilityScore battery=$drainLabel reconnects=${state.reconnectCount} peerFreshness=$peerFreshnessScore")
        logEvent("CONNECTION_STABILITY_SAMPLE: score=$stabilityScore · label=$stabilityLabel · reconnects=${state.reconnectCount} · duration=$durationLabel")
        logEvent("BATTERY_FIELD_DRAIN_RECORDED: drain=$drainLabel · start=$batteryStart · current=$batteryCurrent")
        logEvent("PEER_FRESHNESS_SAMPLE: score=$peerFreshnessScore · label=${state.peerFreshnessLabel} · peers=${state.peerCount}")
        logEvent("RECONNECT_STABILITY_SCORE: reconnects=${state.reconnectCount} · longestDisconnect=$disconnectLabel · score=$stabilityScore")

        runAi(
            AiSignal(
                type = AiSignalType.TASK_SENT,
                message = "Battery and connection stability sampled",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel,
                taskType = "CONNECTION_STABILITY_SAMPLE"
            )
        )
    }

    private fun routeTrendLabel(): String {
        val freshness = state.peerFreshnessScore
        val reconnects = state.reconnectCount
        val stability = state.connectionStabilityScore
        val latency = averageLatencyMs() ?: 0L.toLong().toLong()
        val ackTimeouts = missionAckTimeoutCount()

        return when {
            state.peerCount <= 0 ->
                "NO ROUTE"

            freshness >= 90 &&
            stability >= 85 &&
            reconnects == 0 &&
            ackTimeouts == 0 &&
            latency in 1L..1200L ->
                "OPTIMAL"

            freshness >= 80 &&
            stability >= 70 &&
            reconnects <= 1 &&
            ackTimeouts <= 1 ->
                "STABLE"

            freshness >= 60 &&
            stability >= 50 ->
                "RECOVERING"

            reconnects >= 3 ||
            ackTimeouts >= 2 ||
            stability < 45 ->
                "DEGRADED"

            else ->
                "UNSTABLE"
        }
    }


    fun evaluateTrustedRerouteAfterAckTimeout() {
        val now = System.currentTimeMillis()
        val tier = currentPeerTrustTier()
        val decision = recordRouteDecision(PayloadSensitivity.MISSION, "TRUSTED_REROUTE_ACK_TIMEOUT")
        val relayBand = latestRelayCandidateBandLabel()
        val retryCount = state.missionAckRetryCount
        val retryLimit = state.missionAckRetryLimit

        appendDebug("trusted re-route evaluated: tier=${tier.name} decision=${decision.name} relayBand=$relayBand retry=$retryCount/$retryLimit")
        logEvent("TRUSTED_REROUTE_EVALUATED: tier=${tier.name} · decision=${decision.name} · relayBand=$relayBand · retry=$retryCount/$retryLimit")

        state = state.copy(
            trustedRerouteLastBandLabel = relayBand,
            trustedRerouteLastDecisionLabel = decision.name
        )

        if (!missionAckHasTimedOut(now)) {
            state = state.copy(
                trustedRerouteStatusLabel = "Blocked · ACK timeout not reached"
            )
            appendDebug("trusted re-route blocked: ACK timeout not reached")
            logEvent("TRUSTED_REROUTE_BLOCKED_ACK_TIMEOUT_NOT_REACHED")
            return
        }

        if (decision == RouteDecision.ROUTE_BLOCKED_BY_TRUST_POLICY) {
            val reason = routePolicyReason(PayloadSensitivity.MISSION)
            state = state.copy(
                trustedRerouteStatusLabel = "Blocked by trust policy · ${tier.name}"
            )
            appendDebug("trusted re-route blocked by policy: $reason")
            logEvent("TRUSTED_REROUTE_BLOCKED_BY_POLICY: tier=${tier.name} · reason=$reason")
            return
        }

        if (!hasUsablePeerForTask(AlphaTaskType.FIELD_NOTE)) {
            state = state.copy(
                trustedRerouteStatusLabel = "Blocked · no trusted mission route"
            )
            appendDebug("trusted re-route blocked: no trusted route")
            logEvent("TRUSTED_REROUTE_BLOCKED_NO_TRUSTED_ROUTE: tier=${tier.name}")
            return
        }

        if (!hasPathReceiptForTrustedReroute()) {
            state = state.copy(
                trustedRerouteStatusLabel = "Blocked · no path receipt"
            )
            appendDebug("trusted re-route blocked: no path receipt")
            logEvent("TRUSTED_REROUTE_BLOCKED_NO_RECEIPT")
            return
        }

        if (!hasSessionKeyForTrustedReroute()) {
            state = state.copy(
                trustedRerouteStatusLabel = "Blocked · no session key"
            )
            appendDebug("trusted re-route blocked: no session key")
            logEvent("TRUSTED_REROUTE_BLOCKED_NO_SESSION_KEY")
            return
        }

        if (!hasTrustedRerouteRelayBand()) {
            state = state.copy(
                trustedRerouteStatusLabel = "Blocked · relay score too low: $relayBand"
            )
            appendDebug("trusted re-route blocked: low relay score band=$relayBand")
            logEvent("TRUSTED_REROUTE_BLOCKED_LOW_SCORE: band=$relayBand")
            return
        }

        if (retryCount >= retryLimit) {
            state = state.copy(
                trustedRerouteStatusLabel = "Blocked · retry limit reached $retryCount/$retryLimit"
            )
            appendDebug("trusted re-route blocked: retry limit reached")
            logEvent("TRUSTED_REROUTE_BLOCKED_RETRY_LIMIT: count=$retryCount · limit=$retryLimit")
            return
        }

        val nextAttempt = retryCount + 1
        val packet = createTaskPacket(AlphaTaskType.FIELD_NOTE).copy(
            payload = "MISSION_TRUSTED_REROUTE|reason=ACK_TIMEOUT|attempt=$nextAttempt|limit=$retryLimit|band=$relayBand|session=${state.currentSessionKeyLabel}"
        )

        state = state.copy(
            missionAckRetryCount = nextAttempt,
            trustedRerouteAttemptCount = state.trustedRerouteAttemptCount + 1,
            trustedRerouteLastAt = now,
            trustedRerouteStatusLabel = "Trusted re-route queued · attempt $nextAttempt/$retryLimit · band=$relayBand"
        )

        viewModelScope.launch {
            appendDebug("trusted mission re-route send attempt: attempt=$nextAttempt/$retryLimit band=$relayBand")
            logEvent("TRUSTED_REROUTE_ALLOWED: payload=MISSION · attempt=$nextAttempt · limit=$retryLimit · band=$relayBand · session=${state.currentSessionKeyLabel}")

            val sent = sdk.sendMeshPacketToBestPeer(packet.toJson())

            state = state.copy(
                trustedRerouteStatusLabel = if (sent) {
                    "Trusted re-route sent · attempt $nextAttempt/$retryLimit"
                } else {
                    "Trusted re-route failed to send · attempt $nextAttempt/$retryLimit"
                }
            )

            appendDebug("trusted mission re-route sent=$sent attempt=$nextAttempt/$retryLimit")
            logEvent("TRUSTED_REROUTE_SENT: sent=$sent · payload=MISSION · attempt=$nextAttempt · band=$relayBand")

            runAi(
                AiSignal(
                    type = if (sent) AiSignalType.TASK_SENT else AiSignalType.ERROR,
                    message = if (sent) "Trusted mission re-route sent" else "Trusted mission re-route failed",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = "TRUSTED_REROUTE_ACK_TIMEOUT"
                )
            )
        }
    }

    fun runControlledMissionAckRetry() {
        val now = System.currentTimeMillis()
        val tier = currentPeerTrustTier()
        val decision = recordRouteDecision(PayloadSensitivity.MISSION, "MISSION_ACK_HARDENED_RETRY")
        val retryCount = state.missionAckRetryCount
        val retryLimit = state.missionAckRetryLimit
        val pendingAt = state.missionAckLastPendingAt
        val cooldownRemaining = missionAckRetryCooldownRemainingMs(now)

        appendDebug("hardened mission ACK retry requested: count=$retryCount/$retryLimit tier=${tier.name} decision=${decision.name}")
        logEvent("MISSION_ACK_RETRY_HARDENED_REQUESTED: count=$retryCount/$retryLimit · tier=${tier.name} · decision=${decision.name}")

        if (pendingAt == null) {
            state = state.copy(
                missionAckRetryStatusLabel = "Blocked · no pending mission ACK"
            )
            appendDebug("hardened ACK retry blocked: no pending ACK")
            logEvent("MISSION_ACK_RETRY_NO_PENDING_ACK")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Controlled ACK retry blocked: no pending ACK",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        if (cooldownRemaining > 0L) {
            state = state.copy(
                missionAckRetryStatusLabel = "Cooldown active · ${cooldownRemaining}ms remaining"
            )
            appendDebug("hardened ACK retry cooldown active: ${cooldownRemaining}ms remaining")
            logEvent("MISSION_ACK_RETRY_COOLDOWN_ACTIVE: remainingMs=$cooldownRemaining")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Controlled ACK retry cooldown active",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        if (state.missionAckLastSendSessionKeyLabel != "No mission send session" &&
            state.currentSessionKeyLabel != state.missionAckLastSendSessionKeyLabel
        ) {
            state = state.copy(
                missionAckRetryStatusLabel = "Blocked · session changed since mission send"
            )
            appendDebug("hardened ACK retry blocked: session key changed since mission send")
            logEvent("MISSION_ACK_RETRY_SESSION_CHANGED: sentSession=${state.missionAckLastSendSessionKeyLabel} · currentSession=${state.currentSessionKeyLabel}")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Controlled ACK retry blocked: session changed",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        if (hasRecentRoutePolicyBlock()) {
            state = state.copy(
                missionAckRetryStatusLabel = "Blocked · recent route policy block"
            )
            appendDebug("hardened ACK retry blocked: recent route policy block")
            logEvent("MISSION_ACK_RETRY_RECENT_POLICY_BLOCK")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Controlled ACK retry blocked: recent route policy block",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        if (decision == RouteDecision.ROUTE_BLOCKED_BY_TRUST_POLICY) {
            val reason = routePolicyReason(PayloadSensitivity.MISSION)
            state = state.copy(
                missionAckRetryStatusLabel = "Blocked by trust policy · ${tier.name}"
            )
            appendDebug("hardened ACK retry blocked by trust policy: $reason")
            logEvent("MISSION_ACK_RETRY_BLOCKED_BY_POLICY: tier=${tier.name} · reason=$reason")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Controlled ACK retry blocked by trust policy",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        if (!hasUsablePeerForTask(AlphaTaskType.FIELD_NOTE)) {
            state = state.copy(
                missionAckRetryStatusLabel = "Blocked · no trusted route"
            )
            appendDebug("hardened ACK retry blocked: no trusted route")
            logEvent("MISSION_ACK_RETRY_BLOCKED_NO_TRUSTED_ROUTE: tier=${tier.name}")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Controlled ACK retry blocked: no trusted route",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        if (retryCount >= retryLimit) {
            state = state.copy(
                missionAckRetryStatusLabel = "Retry limit reached · $retryCount/$retryLimit"
            )
            appendDebug("hardened ACK retry blocked: limit reached $retryCount/$retryLimit")
            logEvent("MISSION_ACK_RETRY_LIMIT_REACHED: count=$retryCount · limit=$retryLimit")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Controlled ACK retry limit reached",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        val nextAttempt = retryCount + 1
        val packet = createTaskPacket(AlphaTaskType.FIELD_NOTE).copy(
            payload = "MISSION_ACK_RETRY|mode=CONTROLLED_HARDENED|attempt=$nextAttempt|limit=$retryLimit|pendingAt=$pendingAt"
        )

        state = state.copy(
            missionAckRetryCount = nextAttempt,
            missionAckLastRetryAt = now,
            missionAckRetryStatusLabel = "Hardened retry $nextAttempt/$retryLimit queued"
        )

        viewModelScope.launch {
            appendDebug("hardened mission ACK retry send attempt: $nextAttempt/$retryLimit")
            logEvent("MISSION_ACK_RETRY_HARDENED_READY: attempt=$nextAttempt · limit=$retryLimit · tier=${tier.name}")

            val sent = sdk.sendMeshPacketToBestPeer(packet.toJson())

            state = state.copy(
                missionAckRetryStatusLabel = if (sent) {
                    "Hardened retry $nextAttempt/$retryLimit sent"
                } else {
                    "Hardened retry $nextAttempt/$retryLimit failed to send"
                }
            )

            appendDebug("hardened mission ACK retry sent=$sent attempt=$nextAttempt/$retryLimit")
            logEvent("MISSION_ACK_RETRY_SENT: sent=$sent · attempt=$nextAttempt · limit=$retryLimit · hardened=true")

            runAi(
                AiSignal(
                    type = if (sent) AiSignalType.TASK_SENT else AiSignalType.ERROR,
                    message = if (sent) "Hardened controlled ACK retry sent" else "Hardened controlled ACK retry failed",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
        }
    }

    fun sendMissionAckPreset(message: String = "ACK received") {
        val safeMessage = message.trim().ifBlank { "ACK received" }

        appendDebug("MISSION ACK BUTTON HIT: $safeMessage")
        logEvent("MISSION ACK BUTTON HIT: $safeMessage")

        val ackRoutePolicy = routePolicyStatusLine(PayloadSensitivity.MISSION)
        appendDebug("mission ACK route policy: $ackRoutePolicy")
        logEvent("Mission ACK route policy: $ackRoutePolicy")

        if (routeDecisionFor(PayloadSensitivity.MISSION) == RouteDecision.ROUTE_BLOCKED_BY_TRUST_POLICY) {
            val reason = routePolicyReason(PayloadSensitivity.MISSION)
            appendDebug("mission ACK blocked by trust policy: $reason")
            logEvent("ROUTE_BLOCKED_BY_TRUST_POLICY: payload=MISSION_ACK · tier=${currentPeerTrustTier().name} · reason=$reason")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Mission ACK blocked by trust policy",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        if (!hasUsablePeerForTask(AlphaTaskType.FIELD_NOTE)) {
            appendDebug("mission ACK paused: waiting for trusted peer")
            logEvent("Mission ACK paused: waiting for trusted peer")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Refreshing trusted route for mission ACK",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        val ackTargetId = latestReceivedMissionMessageId()

        if (ackTargetId.isBlank()) {
            appendDebug("mission ACK blocked: no received mission message")
            logEvent("MISSION_ACK_BLOCKED_NO_RECEIVED_MESSAGE: tap ACK LAST MESSAGE only after a mission message arrives")
            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "No received mission message to ACK",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = AlphaTaskType.FIELD_NOTE.name
                )
            )
            return
        }

        val basePacket = createTaskPacket(AlphaTaskType.FIELD_NOTE)
        val packet = basePacket.copy(
            payload = "MISSION_ACK|id=$ackTargetId|body=$safeMessage",
            encryptionMode = "none"
        ).encryptPayload(outboundPeerKeyMaterial())

        viewModelScope.launch {
            appendDebug("mission ACK send attempt: id=$ackTargetId packet=${basePacket.taskId} body=$safeMessage")
            logEvent("MISSION_ACK_SEND_ATTEMPT: id=$ackTargetId · packet=${basePacket.taskId} · body=$safeMessage")

            val sent = sdk.sendMeshPacketToBestPeer(packet.toJson())

            appendDebug("mission ACK sent=$sent id=$ackTargetId packet=${basePacket.taskId} body=$safeMessage")
            logEvent("MISSION_ACK_SENT: id=$ackTargetId · packet=${basePacket.taskId} · body=$safeMessage · sent=$sent")

            if (sent) {
                logEvent("MISSION_ACK_SEND_CONFIRMED: id=$ackTargetId · packet=${basePacket.taskId} · body=$safeMessage · at=${System.currentTimeMillis()}")
                appendDebug("mission ACK send confirmed locally: id=$ackTargetId body=$safeMessage")

                runAi(
                    AiSignal(
                        type = AiSignalType.TASK_SENT,
                        message = "Mission ACK sent",
                        peerCount = state.peerCount,
                        meshStatus = state.meshStatus,
                        trustedPeerLabel = state.trustedPeerLabel,
                        taskType = AlphaTaskType.FIELD_NOTE.name
                    )
                )
            }
        }
    }


    private fun updateProbeEvidence(probe: RangeProbeEvidence) {
        if (currentProbe === probe) state = state.copy(
            rangeProbeSubmitted = probe.submittedCount, rangeProbeReturnedIds = probe.returnedIds
        )
    }

    fun sendAlphaTask(taskType: AlphaTaskType) = sendAlphaTask(taskType, null)

    private fun sendAlphaTask(taskType: AlphaTaskType, probe: RangeProbeEvidence?) {
        appendDebug("ALPHA TASK BUTTON HIT: ${taskType.name}")
        logEvent("ALPHA TASK BUTTON HIT: ${taskType.name}")

        if (taskType == AlphaTaskType.REQUEST_COORDINATES) {
            state = state.copy(
                lastDecision = "REQUEST_COORDINATES button fired",
                missionSummary = "REQUEST_COORDINATES button fired locally"
            )
            refreshMissionState()
        }

        if (shouldBroadcastMissionTask(taskType)) {
            sendBroadcastMissionTask(taskType)
            return
        }

        if (requiresPeerKeyOnly(taskType) && !hasPeerKeyReadyForSensitiveTask()) {
            appendDebug("blocked sensitive task: ${taskType.name} requires trusted peer + fresh route + peer-key mode")
            logEvent("Sensitive task blocked: ${taskType.name} · requires trusted peer + fresh route + peer-key encryption")
            runAi(
                AiSignal(
                    type = AiSignalType.SENSITIVE_TASK_NOTICE,
                    message = "Blocked ${taskType.name}: peer-key-only enforcement failed",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = taskType.name
                )
            )
            return
        }

        if (requiresPeerKeyOnly(taskType) && hasExplicitPeerSupportedTasks() && !peerSupportsSensitiveTask(taskType)) {
            appendDebug("blocked sensitive task: ${taskType.name} not advertised by peer")
            logEvent("Sensitive task blocked: ${taskType.name} · peer explicitly does not advertise support")
            runAi(
                AiSignal(
                    type = AiSignalType.SENSITIVE_TASK_NOTICE,
                    message = "Blocked ${taskType.name}: peer explicitly does not advertise support",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = taskType.name
                )
            )
            return
        }

        logSensitiveTaskNotice(taskType)

        if (!hasUsablePeerForTask(taskType)) {
            appendDebug("blocked task: ${taskType.name} / no usable peer")
            logEvent("Task paused: ${taskType.name} · waiting for trusted peer")

            runAi(
                AiSignal(
                    type = AiSignalType.ERROR,
                    message = "Refreshing trusted route for task: ${taskType.name}",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = taskType.name
                )
            )

            return
        }

        val outboundTaskType = routeTaskTypeForSend(taskType)

        if (requiresPeerKeyOnly(taskType) && outboundTaskType != taskType) {
            appendDebug("blocked sensitive task downgrade: requested=${taskType.name} routed=${outboundTaskType.name}")
            logEvent("Sensitive task blocked: ${taskType.name} · no fallback/downgrade allowed")
            runAi(
                AiSignal(
                    type = AiSignalType.SENSITIVE_TASK_NOTICE,
                    message = "Blocked ${taskType.name}: sensitive task downgrade rejected",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = taskType.name
                )
            )
            return
        }

        val packet = if (probe == null) createTaskPacket(outboundTaskType)
            else createTaskPacket(outboundTaskType, null, UUID.randomUUID().toString())

        if (requiresPeerKeyOnly(taskType) && !packet.usesPeerKey()) {
            appendDebug("blocked sensitive task: ${taskType.name} packet was not peer-key encrypted")
            logEvent("Sensitive task blocked: ${taskType.name} · packet encryption mode=${packet.encryptionMode}")
            return
        }

        val taskId = packet.taskId

        viewModelScope.launch {
            appendDebug("mesh send attempt: ${taskType.name} routeReady=${state.taskRouteReady} peer=${state.selectedPeerLabel.ifBlank { "none" }} trust=${state.trustedPeerLabel.ifBlank { "none" }} encryption=${packet.encryptionMode}")
            logEvent("Mesh send attempt: ${taskType.name} · route=${state.taskRouteReady} · trust=${state.trustedPeerLabel.ifBlank { "none" }} · encryption=${packet.encryptionMode}")

            if (probe != null && taskId != null) probe.begin(taskId, outboundTaskType.name, SystemClock.elapsedRealtime())
            val sent = sdk.sendMeshPacketToBestPeer(packet.toJson())
            if (probe != null && taskId != null) {
                probe.submission(taskId, sent)
                updateProbeEvidence(probe)
            }

            appendDebug("mesh send result: ${taskType.name} sent=$sent")
            logEvent("Mesh send result: ${taskType.name} · sent=$sent")

            if (sent) {
                appendDebug("targeted mesh task sent: ${packet.taskType}")
                logEvent("Targeted task sent: ${packet.taskType}")
                runAi(
                    AiSignal(
                        type = AiSignalType.TASK_SENT,
                        message = "Task sent",
                        peerCount = state.peerCount,
                        meshStatus = state.meshStatus,
                        trustedPeerLabel = state.trustedPeerLabel,
                        taskType = packet.taskType
                    )
                )
            } else {
                appendDebug("targeted mesh task failed: no peer")
                logEvent("No peer available for task: ${packet.taskType}")
                runAi(
                    AiSignal(
                        type = AiSignalType.ERROR,
                        message = "No peer available for task: ${packet.taskType}",
                        peerCount = state.peerCount,
                        meshStatus = state.meshStatus,
                        trustedPeerLabel = state.trustedPeerLabel,
                        taskType = packet.taskType
                    )
                )
            }
        }

        if (taskId != null) {
            scheduleTaskTimeout(taskId, taskType)
        }
    }


    private fun hasUsablePeerForTask(taskType: AlphaTaskType): Boolean {
        val now = System.currentTimeMillis()
        val lastSeen = state.selectedPeerLastSeenMs
        val fresh = lastSeen != null && now - lastSeen <= peerFreshMs

        val trustedPeerVisible = state.trustedPeerLabel.isNotBlank()
        val selectedPeerVisible = state.selectedPeerLabel.isNotBlank()
        val lastPeerVisible = state.lastPeerLabel.isNotBlank()
        val hasAnyPeer = state.peerCount > 0 || trustedPeerVisible || selectedPeerVisible || lastPeerVisible

        val coreFieldTestTask = when (taskType) {
            AlphaTaskType.PING,
            AlphaTaskType.MESH_ECHO,
            AlphaTaskType.NODE_CHECKIN,
            AlphaTaskType.DEVICE_STATUS,
            AlphaTaskType.DEVICE_VITALS,
            AlphaTaskType.FIELD_NOTE,
            AlphaTaskType.REQUEST_COORDINATES,
            AlphaTaskType.PROTOCOL_VERSION,
            AlphaTaskType.SUPPORTED_TASKS -> true
            else -> false
        }

        if (state.peerCount > 0 && fresh) {
            state = state.copy(
                peerFreshnessLabel = "Fresh",
                taskRouteReady = true
            )
            return true
        }

        if (coreFieldTestTask && trustedPeerVisible && state.taskRouteReady) {
            state = state.copy(
                selectedPeerLabel = state.selectedPeerLabel.ifBlank { state.trustedPeerLabel },
                peerFreshnessLabel = if (fresh) "Fresh" else "TEST ALLOWANCE — trusted route visible, route aging",
                taskRouteReady = true
            )
            appendDebug("task gate allowed by trusted route visibility: ${taskType.name} peer=${state.trustedPeerLabel}")
            logEvent("TASK_GATE_ALLOWED_TRUSTED_ROUTE: task=${taskType.name} · peer=${state.trustedPeerLabel} · freshness=${state.peerFreshnessLabel}")
            return true
        }

        if (coreFieldTestTask && trustedPeerVisible && !state.taskRouteReady) {
            state = state.copy(
                selectedPeerLabel = state.selectedPeerLabel.ifBlank { state.trustedPeerLabel },
                peerFreshnessLabel = "TEST ALLOWANCE — trusted peer visible, route aging",
                taskRouteReady = true
            )
            appendDebug("task gate allowed core test task with trusted peer visible: ${taskType.name}")
            logEvent("TASK_GATE_ALLOWED_CORE_TEST: task=${taskType.name} · trustedPeer=${state.trustedPeerLabel}")
            return true
        }

        if (state.peerCount > 0 && !fresh) {
            state = state.copy(
                peerFreshnessLabel = "Stale",
                taskRouteReady = false
            )
            appendDebug("blocked task: ${taskType.name} / peer stale")
            logEvent("Task paused: ${taskType.name} · trusted peer visible but send freshness stale")
            return false
        }

        if (lastPeerVisible && fresh) {
            appendDebug("peer fallback available for ${taskType.name}: ${state.lastPeerLabel}")
            state = state.copy(
                selectedPeerLabel = state.lastPeerLabel,
                peerFreshnessLabel = "Fresh",
                taskRouteReady = true
            )
            return true
        }

        state = state.copy(
            peerFreshnessLabel = if (hasAnyPeer) "Peer visible · send channel unavailable" else "No peer",
            taskRouteReady = false
        )

        if (hasAnyPeer) {
            appendDebug("blocked task: ${taskType.name} / peer visible but send channel unavailable")
            logEvent("TASK_GATE_BLOCKED_SEND_CHANNEL: task=${taskType.name} · peerCount=${state.peerCount} · trusted=${state.trustedPeerLabel.ifBlank { "none" }}")
        }

        return false
    }

    private fun logSensitiveTaskNotice(taskType: AlphaTaskType) {
        when (taskType) {
            AlphaTaskType.LOCATION_SNAPSHOT -> {
                if (state.trustedPeerLabel.isBlank()) {
                    appendDebug("sensitive task warning: LOCATION_SNAPSHOT without trusted peer")
                    logEvent("Sensitive alpha task: LOCATION_SNAPSHOT sent without trusted peer")
                    runAi(
                        AiSignal(
                            type = AiSignalType.SENSITIVE_TASK_NOTICE,
                            message = "LOCATION_SNAPSHOT without trusted peer",
                            peerCount = state.peerCount,
                            meshStatus = state.meshStatus,
                            trustedPeerLabel = state.trustedPeerLabel,
                            taskType = taskType.name
                        )
                    )
                } else {
                    appendDebug("sensitive task approved: LOCATION_SNAPSHOT for ${state.trustedPeerLabel}")
                    logEvent("Sensitive task approved: LOCATION_SNAPSHOT · trusted peer ${state.trustedPeerLabel}")
                    runAi(
                        AiSignal(
                            type = AiSignalType.SENSITIVE_TASK_NOTICE,
                            message = "LOCATION_SNAPSHOT for trusted peer",
                            peerCount = state.peerCount,
                            meshStatus = state.meshStatus,
                            trustedPeerLabel = state.trustedPeerLabel,
                            taskType = taskType.name
                        )
                    )
                }
            }

            AlphaTaskType.SIMULATED_HELP_SIGNAL -> {
                appendDebug("simulation notice: SIMULATED_HELP_SIGNAL is not an emergency alert")
                logEvent("Simulation only: SIMULATED_HELP_SIGNAL is not an emergency alert")
            }

            AlphaTaskType.BEACON_PEER -> {
                appendDebug("beacon notice: BEACON_PEER may trigger local vibration")
                logEvent("Beacon peer requested: local vibration alert")
            }

            else -> Unit
        }
    }

    private fun scheduleTaskTimeout(
        taskId: String,
        taskType: AlphaTaskType
    ) {
        viewModelScope.launch {
            val timeoutMs =
                if (taskType == AlphaTaskType.REQUEST_COORDINATES)
                    coordinateConsentTimeoutMs
                else
                    taskTimeoutMs

            delay(timeoutMs)

            val targetTask = state.tasks.firstOrNull { it.taskId == taskId }
            if (targetTask == null || targetTask.status != TaskStatus.PENDING) {
                return@launch
            }

            val completedAt = System.currentTimeMillis()

            val updatedTasks = state.tasks.map { task ->
                if (task.taskId == taskId) {
                    task.copy(
                        status = TaskStatus.FAILED,
                        result = "Timed out waiting for mesh result",
                        completedAt = completedAt,
                        latencyMs = completedAt - task.createdAt
                    )
                } else {
                    task
                }
            }

            state = state.copy(tasks = updatedTasks)

            appendDebug("task timeout: ${targetTask.taskType}")
            logEvent("Task timeout: ${targetTask.taskType}")
            runAi(
                AiSignal(
                    type = AiSignalType.TASK_TIMEOUT,
                    message = "Task timeout",
                    peerCount = state.peerCount,
                    meshStatus = state.meshStatus,
                    trustedPeerLabel = state.trustedPeerLabel,
                    taskType = targetTask.taskType
                )
            )
        }
    }

    fun simulateLocalTask(taskType: AlphaTaskType) {
        val packet = createTaskPacket(taskType)

        val simulatedResult = MeshPacket(
            type = MeshPacketType.TASK_RESULT,
            fromNodeId = packet.fromNodeId,
            taskId = packet.taskId,
            taskType = packet.taskType,
            payload = when (taskType) {
                AlphaTaskType.DEVICE_STATUS -> "ONLINE"
                AlphaTaskType.BATTERY_STATUS -> "Battery check ready for mesh wiring"
                AlphaTaskType.DEVICE_VITALS -> "Device vitals ready for mesh wiring"
                AlphaTaskType.BEACON_PEER -> "Beacon simulation complete"
                AlphaTaskType.LOCATION_SNAPSHOT -> "Location snapshot ready for mesh wiring"
                AlphaTaskType.FIELD_NOTE -> "Field note simulation complete"
                AlphaTaskType.SIMULATED_HELP_SIGNAL -> "SIMULATION ONLY: Help signal simulation complete"
                AlphaTaskType.LOCAL_TIMESTAMP -> System.currentTimeMillis().toString()
                AlphaTaskType.MESH_ECHO -> packet.payload ?: "EMPTY_ECHO"
                AlphaTaskType.PING -> "PONG · local simulation · peers=${state.peerCount}"
                AlphaTaskType.PROTOCOL_VERSION -> PollenBuildInfo.protocolPayload()
                AlphaTaskType.SUPPORTED_TASKS -> AlphaTaskType.entries.joinToString(",") { it.name }
                AlphaTaskType.NODE_HEALTH -> "Node healthy · peers=${state.peerCount} · mesh=${state.meshStatus}"
                AlphaTaskType.MISSION_STATUS -> "MISSION_READY · local simulation · infrastructure=not required"
                AlphaTaskType.NODE_CHECKIN -> "CHECKIN_OK · local simulation · peers=${state.peerCount}"
                AlphaTaskType.REQUEST_COORDINATES -> "Coordinate request simulation complete"
                AlphaTaskType.SHARE_COORDINATES -> "Coordinate share simulation complete"
                AlphaTaskType.COORDINATE_REQUEST_DENIED -> "COORDINATE_REQUEST_DENIED · local simulation"
                AlphaTaskType.FIELD_REPORT -> "FIELD_REPORT_ACK · local simulation"
                AlphaTaskType.RESOURCE_STATUS -> "RESOURCE_STATUS · local simulation · battery/status ready"
                AlphaTaskType.EVAC_MARKER -> "EVAC_MARKER_ACK · local simulation"
                AlphaTaskType.SEEK_SCAN -> "SEEK_SCAN_READY · local simulation"
                AlphaTaskType.DEVICE_PRESENCE_REPORT -> "DEVICE_PRESENCE_REPORT_ACK · local simulation"
                AlphaTaskType.DISTRESS_BEACON -> "DISTRESS_BEACON_ACTIVE · local simulation"
                AlphaTaskType.RESCUE_FLAG -> "RESCUE_FLAG_ACTIVE · local simulation"
                AlphaTaskType.DRONE_RELAY_CONTACT -> "DRONE_RELAY_CONTACT_ACK · local simulation"
                AlphaTaskType.AIRSPACE_WATCH -> "AIRSPACE_WATCH_READY · local simulation"
            },
            success = true
        )

        onTaskResult(simulatedResult)
    }



    fun completedTaskCount(): Int =
        state.tasks.count { it.status == TaskStatus.COMPLETED }

    fun failedTaskCount(): Int =
        state.tasks.count { it.status == TaskStatus.FAILED }

    fun pendingTaskCount(): Int =
        state.tasks.count { it.status == TaskStatus.PENDING }

    fun averageLatencyMs(): Long? {
        val latencies = state.tasks
            .mapNotNull { it.latencyMs }
            .filter { it >= 0L }

        if (latencies.isEmpty()) return null

        return latencies.average().toLong()
    }


    private fun runAi(signal: AiSignal) {
        val decision = aiEngine.evaluate(signal)

        val failedTasks = state.tasks.count { it.status == TaskStatus.FAILED }
        val pendingTasks = state.tasks.count { it.status == TaskStatus.PENDING }
        val healthScore = aiEngine.meshHealthScore(
            peerCount = state.peerCount,
            failedTasks = failedTasks,
            pendingTasks = pendingTasks
        )

        state = state.copy(
            aiSummary = decision.summary,
            aiRecommendedAction = decision.recommendedAction.name,
            aiConfidence = decision.confidence,
            aiHealthScore = healthScore
        )

        appendDebug("AI: ${decision.summary}")
        appendDebug("AI action: ${decision.recommendedAction}")
        appendDebug("AI health score: $healthScore")
        logEvent("AI: ${decision.summary}")
    }



    private fun refreshPeerCapabilityState() {
        state = state.copy(
            peerCapabilitySummary = peerCapabilitySummary(),
            recommendedSafeTask = recommendedSafeTask()
        )
    }

    private fun updatePeerCompatibility(packet: MeshPacket) {
        when (packet.taskType) {
            AlphaTaskType.PROTOCOL_VERSION.name -> {
                val value = packet.payload ?: "Unknown"
                state = state.copy(
                    peerProtocolVersion = value,
                    compatibilityStatus = "Protocol detected"
                )
                refreshPeerCapabilityState()
                appendDebug("peer protocol: $value")
                logEvent("Peer protocol detected: $value")
            }

            AlphaTaskType.SUPPORTED_TASKS.name -> {
                val value = packet.payload ?: "Unknown"
                val supportsPing = value.contains(AlphaTaskType.PING.name)
                val supportsEcho = value.contains(AlphaTaskType.MESH_ECHO.name)
                val supportsHealth = value.contains(AlphaTaskType.NODE_HEALTH.name)

                val status = when {
                    supportsPing && supportsEcho && supportsHealth -> "Modern peer"
                    supportsPing && supportsEcho -> "Compatible peer"
                    supportsEcho -> "Legacy echo-only peer"
                    else -> "Limited / older peer"
                }

                state = state.copy(
                    peerSupportedTasks = value,
                    compatibilityStatus = status
                )

                refreshPeerCapabilityState()
                appendDebug("peer supported tasks: $value")
                logEvent("Peer compatibility: $status")
            }
        }
    }

    fun trustSelectedPeer() {
        val label = state.selectedPeerLabel.ifBlank { state.lastPeerLabel }

        if (label.isBlank()) {
            appendDebug("trust peer blocked: no selected peer")
            logEvent("Trust blocked: no selected peer")
            return
        }

        if (!state.taskRouteReady || state.peerFreshnessLabel != "Fresh") {
            appendDebug("trust peer blocked: route not ready for $label")
            logEvent("Trust blocked: $label is not fresh/route-ready")
            return
        }

        state = state.copy(
            trustedPeerLabel = label
        )
        sensitiveTaskPolicy.trustPeerLabel(label)
        refreshSecurityModeLabels()
        refreshMissionState()

        appendDebug("trusted peer set: $label")
        logEvent("Trusted peer set: $label")

        runAi(
            AiSignal(
                type = AiSignalType.TRUST_CHANGED,
                message = "Trusted peer set",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel
            )
        )
    }

    fun clearTrustedPeer() {
        val oldLabel = state.trustedPeerLabel

        state = state.copy(
            trustedPeerLabel = ""
        )
        sensitiveTaskPolicy.clearTrustedPeerLabel()
        refreshSecurityModeLabels()
        refreshMissionState()

        appendDebug("trusted peer cleared: ${oldLabel.ifBlank { "none" }}")
        logEvent("Trusted peer cleared")

        runAi(
            AiSignal(
                type = AiSignalType.TRUST_CHANGED,
                message = "Trusted peer cleared",
                peerCount = state.peerCount,
                meshStatus = state.meshStatus,
                trustedPeerLabel = state.trustedPeerLabel
            )
        )
    }

    fun runCompatibilityCheck() {
        appendDebug("compatibility check started")
        logEvent("Compatibility check started")
        sendAlphaTask(AlphaTaskType.PROTOCOL_VERSION)

        viewModelScope.launch {
            delay(750L)
            sendAlphaTask(AlphaTaskType.SUPPORTED_TASKS)
        }
    }


    private fun formatDuration(ms: Long?): String {
        if (ms == null || ms <= 0L) return "Unknown"

        val totalSeconds = ms / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L

        return if (minutes > 0) {
            "${minutes}m ${seconds}s"
        } else {
            "${seconds}s"
        }
    }

    private fun currentConnectionUptimeMs(): Long? {
        val startedAt = state.connectionStartedAt ?: return null
        return System.currentTimeMillis() - startedAt
    }

    private fun updateConnectionStability(rawCount: Int, effectiveCount: Int) {
        val now = System.currentTimeMillis()
        val wasConnected = state.peerCount > 0
        val isConnected = effectiveCount > 0

        state = when {
            !wasConnected && isConnected -> {
                state.copy(
                    connectionStartedAt = state.connectionStartedAt ?: now,
                    lastReconnectedAt = now,
                    reconnectCount = if (state.connectionStartedAt == null) {
                        state.reconnectCount
                    } else {
                        state.reconnectCount + 1
                    }
                )
            }

            wasConnected && rawCount == 0 && state.lastPeerLabel.isBlank() -> {
                state.copy(
                    lastDisconnectedAt = now
                )
            }

            else -> state
        }
    }

    private fun routeTaskTypeForSend(requested: AlphaTaskType): AlphaTaskType {
        val alwaysAllowed = setOf(
            AlphaTaskType.MESH_ECHO,
            AlphaTaskType.PROTOCOL_VERSION,
            AlphaTaskType.SUPPORTED_TASKS
        )

        if (requested in alwaysAllowed) return requested

        val knownCapabilities = state.peerSupportedTasks.isNotBlank() && state.peerSupportedTasks != "Unknown"

        if (knownCapabilities && !peerSupportsTask(requested)) {
            appendDebug("task fallback: ${requested.name} -> MESH_ECHO")
            logEvent("Fallback task: ${requested.name} unsupported, using MESH_ECHO")
            return AlphaTaskType.MESH_ECHO
        }

        if (!knownCapabilities && state.compatibilityStatus == "Not checked") {
            if (requested == AlphaTaskType.PING || requested == AlphaTaskType.NODE_HEALTH || requested == AlphaTaskType.LOCAL_TIMESTAMP) {
                appendDebug("task fallback: ${requested.name} -> MESH_ECHO while compatibility unknown")
                logEvent("Compatibility unknown: using safe MESH_ECHO instead of ${requested.name}")
                return AlphaTaskType.MESH_ECHO
            }
        }

        return requested
    }

    fun runRelayFoundationTest() {
        appendDebug("relay foundation test started")
        logEvent("Relay foundation test started")

        state = state.copy(
            lastIntent = "Relay Foundation Test",
            lastDecision = "Sending safe relay-capable packets",
            missionSummary = "Relay foundation test running"
        )

        viewModelScope.launch {
            sendAlphaTask(AlphaTaskType.MESH_ECHO)
            delay(900L)

            sendMissionMessagePreset("Relay test packet", "NORMAL")
            delay(900L)

            sendAlphaTask(AlphaTaskType.FIELD_NOTE)
            delay(900L)

            state = state.copy(
                lastDecision = "Relay foundation test completed",
                missionSummary = "Relay foundation test completed"
            )

            appendDebug("relay foundation test completed")
            logEvent("Relay foundation test completed")
        }
    }


    fun runFieldTestChecklist() {
        if (state.fieldTestChecklistRunning) {
            appendDebug("field test checklist already running")
            logEvent("Field test checklist already running")
            return
        }

        if (!state.fieldTestRunning) {
            startFieldTest()
        }

        state = state.copy(
            fieldTestChecklistRunning = true,
            fieldTestChecklistStep = 0,
            fieldTestChecklistTotal = 5,
            lastIntent = "Field Test Checklist",
            lastDecision = "Field test checklist started"
        )

        appendDebug("field test checklist started")
        logEvent("Field test checklist started")

        viewModelScope.launch {
            val steps = listOf(
                "MESH_ECHO" to AlphaTaskType.MESH_ECHO,
                "NODE_CHECKIN" to AlphaTaskType.NODE_CHECKIN,
                "RESOURCE_STATUS" to AlphaTaskType.RESOURCE_STATUS,
                "MISSION_MESSAGE" to AlphaTaskType.FIELD_NOTE,
                "REQUEST_COORDINATES" to AlphaTaskType.REQUEST_COORDINATES
            )

            steps.forEachIndexed { index, pair ->
                val label = pair.first
                val taskType = pair.second

                state = state.copy(
                    fieldTestChecklistStep = index + 1,
                    lastDecision = "Field test ${index + 1}/${steps.size}: $label"
                )

                logEvent("Field test checklist ${index + 1}/${steps.size}: $label")

                if (label == "MISSION_MESSAGE") {
                    sendMissionMessagePreset("Field test checkpoint", "NORMAL")
                } else {
                    sendAlphaTask(taskType)
                }

                delay(1_100L)
            }

            markFieldDistanceCheck()

            delay(taskTimeoutMs + 1_000L)

            state = state.copy(
                fieldTestChecklistRunning = false,
                lastDecision = "Field test checklist completed"
            )

            appendDebug("field test checklist completed")
            logEvent("Field test checklist completed")
        }
    }


    fun startFieldTest() {
        startFieldMetricsSession()

        if (state.fieldTestRunning) {
            appendDebug("field test already running")
            logEvent("Field test already running")
            return
        }

        state = state.copy(
            fieldTestRunning = true,
            fieldTestStartedAt = System.currentTimeMillis(),
            fieldTestEndedAt = null,
            fieldTestCheckCount = 0,
            fieldTestDistanceLabel = "Start point",
            fieldTestEnvironment = "Indoor/outdoor",
            lastIntent = "Field Distance Test"
        )

        appendDebug("field distance test started")
        logEvent("Field distance test started")
    }

    fun markFieldDistanceCheck() {
        val nextCheck = state.fieldTestCheckCount + 1
        val label = "Checkpoint $nextCheck · separation not measured"

        state = state.copy(
            fieldTestCheckCount = nextCheck,
            fieldTestDistanceLabel = label
        )

        appendDebug("field distance check $nextCheck at $label")
        logEvent("Field distance check $nextCheck: $label · peers=${state.peerCount} · health=${state.aiHealthScore}/100")

        sendAlphaTask(AlphaTaskType.MESH_ECHO)
    }

    fun endFieldTest() {
        if (!state.fieldTestRunning) {
            appendDebug("field test not running")
            logEvent("Field test not running")
            return
        }

        state = state.copy(
            fieldTestRunning = false,
            fieldTestEndedAt = System.currentTimeMillis()
        )

        appendDebug("field distance test ended")
        logEvent("Field distance test ended after ${state.fieldTestCheckCount} checks")
    }



    private fun extractMissionId(line: String, marker: String): String {
        if (!line.contains(marker, ignoreCase = true)) return ""
        return line.substringAfter("id=", "")
            .substringAfter("task=", "")
            .substringBefore(" ·")
            .substringBefore("|")
            .substringBefore(" ")
            .trim()
    }

    private fun latestSentMissionMessageId(): String {
        return state.eventLog.asReversed()
            .firstOrNull {
                it.contains("MISSION_MESSAGE_SENT:", ignoreCase = true) ||
                    it.contains("MISSION_MESSAGE_SEND_ATTEMPT:", ignoreCase = true)
            }
            ?.substringAfter("task=", "")
            ?.substringBefore(" ·")
            ?.substringBefore(" ")
            ?.trim()
            .orEmpty()
    }

    private fun latestReceivedMissionMessageId(): String {
        val fromState = latestReceivedMissionMessageIdState.orEmpty()
        if (fromState.isNotBlank()) {
            appendDebug("ACK TARGET FROM RECEIVE STATE: $fromState")
            return fromState
        }

        appendDebug("ACK TARGET NOT FOUND")
        return ""
    }

    private fun latestPendingMissionMessageId(): String {
        return state.eventLog.asReversed()
            .firstOrNull { it.contains("MISSION_ACK_PENDING:", ignoreCase = true) }
            ?.substringAfter("task=", "")
            ?.substringBefore(" ·")
            ?.substringBefore(" ")
            ?.trim()
            .orEmpty()
    }

    private fun hasMissionAckReceivedFor(messageId: String): Boolean {
        if (messageId.isBlank()) return false

        return state.tasks.any { task ->
            task.result?.contains("MISSION_ACK_RECEIVED: id=$messageId", ignoreCase = true) == true
        } || state.eventLog.any { event ->
            event.contains("MISSION_ACK_RECEIVED: id=$messageId", ignoreCase = true)
        }
    }

    private fun missionMessageCount(): Int {
        return state.tasks.count { task ->
            val result = task.result.orEmpty()
            val type = task.taskType

            result.contains("MISSION_MESSAGE_RECEIVED", ignoreCase = true) ||
                result.contains("FIELD_REPORT_ACK", ignoreCase = true) ||
                result.contains("CHECKIN_OK", ignoreCase = true) ||
                result.contains("RESOURCE_STATUS", ignoreCase = true) ||
                type.equals(AlphaTaskType.FIELD_REPORT.name, ignoreCase = true) ||
                type.equals(AlphaTaskType.NODE_CHECKIN.name, ignoreCase = true) ||
                type.equals(AlphaTaskType.RESOURCE_STATUS.name, ignoreCase = true)
        } + state.eventLog.count { event ->
            event.contains("Mission demo completed", ignoreCase = true)
        }
    }

    private fun missionMessageSentCount(): Int {
        return state.eventLog.count { event ->
            event.contains("MISSION_MESSAGE_SENT:", ignoreCase = true) ||
                event.contains("MISSION_ACK_PENDING:", ignoreCase = true) ||
                event.contains("MISSION_MESSAGE_SEND_ATTEMPT:", ignoreCase = true)
        }
    }

    private fun isConfirmedMissionAckProof(line: String): Boolean {
        return line.contains("MISSION_ACK_RECEIVED", ignoreCase = true) ||
            line.contains("DIRECT_MESSAGE_ACK_CONFIRMED", ignoreCase = true) ||
            line.contains("FIELD_REPORT_ACK", ignoreCase = true) ||
            line.contains("CHECKIN_OK", ignoreCase = true)
    }

    private fun missionAckCount(): Int {
        val taskAckProofs = state.tasks.count { task ->
            isConfirmedMissionAckProof(task.result.orEmpty())
        }

        val eventAckProofs = state.eventLog.count { event ->
            isConfirmedMissionAckProof(event) &&
                !event.contains("MISSION_ACK_SEND_ATTEMPT", ignoreCase = true) &&
                !event.contains("MISSION_ACK_SENT", ignoreCase = true) &&
                !event.contains("ACK_TIMEOUT", ignoreCase = true) &&
                !event.contains("PENDING_ACK", ignoreCase = true)
        }

        return taskAckProofs + eventAckProofs
    }

    private fun coordinateDeniedCount(): Int {
        return state.tasks.count { task ->
            task.taskType == AlphaTaskType.REQUEST_COORDINATES.name &&
                task.result?.contains("COORDINATE_REQUEST_DENIED", ignoreCase = true) == true
        }
    }

    private fun coordinateUnavailableCount(): Int {
        return state.tasks.count { task ->
            task.taskType == AlphaTaskType.REQUEST_COORDINATES.name &&
                (
                    task.result?.contains("Coordinates unavailable", ignoreCase = true) == true ||
                        task.result?.contains("Location unavailable", ignoreCase = true) == true
                )
        }
    }


    private fun isConfirmedCoordinateProof(line: String): Boolean {
        return line.contains("Lat=", ignoreCase = true) ||
            line.contains("NAV:", ignoreCase = true) ||
            line.contains("COORDINATE_RESULT_BOUND_TO_NAV", ignoreCase = true) ||
            line.contains("REQUEST_COORDINATES_SATISFIED_BY_SHARE_COORDINATES", ignoreCase = true) ||
            line.contains("COORDINATE_SHARE_SENT", ignoreCase = true)
    }

    private fun coordinateFixCount(): Int {
        val taskCoordinateProofs = state.tasks.count { task ->
            val result = task.result.orEmpty()
            val isCoordinateTask = task.taskType == AlphaTaskType.REQUEST_COORDINATES.name ||
                task.taskType == AlphaTaskType.SHARE_COORDINATES.name

            isCoordinateTask &&
                task.status == TaskStatus.COMPLETED &&
                isConfirmedCoordinateProof(result)
        }

        val eventCoordinateProofs = state.eventLog.count { event ->
            isConfirmedCoordinateProof(event) &&
                !event.contains("COORDINATE_REQUEST_DENIED", ignoreCase = true) &&
                !event.contains("Coordinates unavailable", ignoreCase = true) &&
                !event.contains("Location unavailable", ignoreCase = true)
        }

        val navSummaryProof = if (state.lastPeerCoordinateNavigationSummary.startsWith("NAV:")) 1 else 0

        return taskCoordinateProofs + eventCoordinateProofs + navSummaryProof
    }

    private fun latestMissionAckPendingDeadline(): Long? {
        return state.eventLog.asReversed()
            .firstOrNull { it.contains("MISSION_ACK_PENDING:", ignoreCase = true) }
            ?.substringAfter("deadline=", "")
            ?.substringBefore(" ")
            ?.substringBefore("·")
            ?.trim()
            ?.toLongOrNull()
    }

    private fun latestMissionAckPendingBody(): String {
        return state.eventLog.asReversed()
            .firstOrNull { it.contains("MISSION_ACK_PENDING:", ignoreCase = true) }
            ?.substringAfter("body=", "")
            ?.substringBefore(" ·")
            ?.trim()
            .orEmpty()
            .ifBlank { "mission message" }
    }

    private fun missionAckTimeoutCount(): Int {
        val deadline = latestMissionAckPendingDeadline() ?: return 0
        val hasAck = missionAckCount() > 0

        return if (!hasAck && System.currentTimeMillis() > deadline) 1 else 0
    }

    private fun missionAckNextActionLine(): String {
        val deadline = latestMissionAckPendingDeadline()
        val hasAck = missionAckCount() > 0

        return when {
            hasAck ->
                "No retry needed. ACK confirmed."

            deadline == null ->
                "No pending ACK. Send a mission message to start ACK tracking."

            System.currentTimeMillis() <= deadline ->
                "Hold current route until ACK window expires."

            currentPeerTrustTier() == PeerTrustTier.SENSITIVE_TRUSTED ||
                currentPeerTrustTier() == PeerTrustTier.TRUSTED ->
                "Retry allowed on trusted route. Re-route may be attempted when alternate trusted peer path is available."

            currentPeerTrustTier() == PeerTrustTier.PROVISIONAL ->
                "Do not retry mission payload through provisional route. Confirm trust first."

            else ->
                "Do not retry. No trusted route available."
        }
    }

    private fun missionAckPolicyStatusLine(): String {
        val deadline = latestMissionAckPendingDeadline()
        val hasAck = missionAckCount() > 0

        return when {
            hasAck -> "ACK_CONFIRMED - mission ACK observed"
            deadline == null -> "NOT_TESTED - run Mission Demo or send Field Report and confirm ACK"
            System.currentTimeMillis() > deadline ->
                "ACK_TIMEOUT - " + latestMissionAckPendingBody() + " exceeded " + (missionAckTimeoutMs / 1000) + "s ACK window"
            else -> {
                val remaining = ((deadline - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                "PENDING_ACK - waiting up to ${remaining}s for ACK"
            }
        }
    }

    private fun latestProofLine(vararg markers: String): String {
        return state.eventLog.asReversed().firstOrNull { event ->
            markers.any { marker -> event.contains(marker, ignoreCase = true) }
        } ?: state.tasks.asReversed().firstOrNull { task ->
            val result = task.result.orEmpty()
            markers.any { marker -> result.contains(marker, ignoreCase = true) }
        }?.let { task ->
            "${task.taskType} · ${task.status} · ${task.result ?: "pending"}"
        } ?: "None"
    }

    private fun proofLineOrStatus(
        fallbackStatus: String,
        vararg markers: String
    ): String {
        val proof = latestProofLine(*markers)
        return if (proof == "None") fallbackStatus else proof
    }

    private fun coordinateRequestProofLine(): String {
        return proofLineOrStatus(
            "NOT TESTED — no coordinate request observed",
            "COORDINATE_REQUEST_RECEIVED",
            "REQUEST_COORDINATES",
            "ALPHA TASK BUTTON HIT: REQUEST_COORDINATES"
        )
    }

    private fun coordinateConsentProofLine(): String {
        return proofLineOrStatus(
            "NOT TESTED — no coordinate consent decision observed",
            "COORDINATE_CONSENT_PENDING",
            "Coordinate request pending approval",
            "Coordinate request approved",
            "Coordinate request denied"
        )
    }

    private fun coordinateShareSentProofLine(): String {
        return proofLineOrStatus(
            "NOT TESTED — no coordinate share send proof observed",
            "COORDINATE_SHARE_SENT",
            "coordinate share result sent",
            "ALPHA TASK BUTTON HIT: SHARE_COORDINATES"
        )
    }

    private fun coordinateDecryptProofLine(): String {
        val failed = latestProofLine("COORDINATE_DECRYPT_FAILED")
        if (failed != "None") {
            return "FAILED — $failed"
        }

        val passed = latestProofLine("COORDINATE_DECRYPT_PASS")
        if (passed != "None") {
            return "PASS — $passed"
        }

        val legacyFailed = latestProofLine("Packet rejected: decrypt failed SHARE_COORDINATES")
        if (legacyFailed != "None") {
            return "FAILED — $legacyFailed"
        }

        return "NOT TESTED — no coordinate decrypt attempt observed"
    }

    private fun coordinateNavigationProofLine(): String {
        val navSummary = state.lastPeerCoordinateNavigationSummary
        val hasPeerCoordinates = navSummary.contains("Lat=", ignoreCase = true) ||
            navSummary.contains("Lng=", ignoreCase = true) ||
            coordinateFixCount() > 0
        val hasNavSummary = navSummary.contains("NAV:", ignoreCase = true) &&
            !navSummary.contains("No peer navigation fix", ignoreCase = true)

        val distanceUnavailable = navSummary.contains("Local location unavailable", ignoreCase = true) ||
            state.lastPeerCoordinateDistanceLabel.contains("Local location unavailable", ignoreCase = true) ||
            state.lastPeerCoordinateDistanceLabel.equals("Unknown", ignoreCase = true)

        val bearingUnavailable = navSummary.contains("Local location unavailable", ignoreCase = true) ||
            state.lastPeerCoordinateBearingLabel.contains("Local location unavailable", ignoreCase = true) ||
            state.lastPeerCoordinateBearingLabel.equals("Unknown", ignoreCase = true)

        val hasNumericDistance = state.lastPeerCoordinateDistanceLabel.any { it.isDigit() }
        val hasNumericBearing = state.lastPeerCoordinateBearingLabel.any { it.isDigit() }

        val decryptProof = coordinateDecryptProofLine()
        val decryptPassed = decryptProof.startsWith("PASS", ignoreCase = true)

        return when {
            hasPeerCoordinates && (!hasNavSummary || distanceUnavailable || bearingUnavailable) ->
                "WAIT — peer coordinates received, but distance/bearing need local location. Enable Location, wait for local fix, then retry or refresh."

            hasPeerCoordinates && hasNavSummary && decryptPassed && hasNumericDistance && hasNumericBearing ->
                "PASS — NAV distance/bearing proof confirmed: $navSummary"

            hasPeerCoordinates && hasNavSummary && !decryptPassed ->
                "WAIT — NAV summary observed but strict proof requires coordinate decrypt PASS"

            hasPeerCoordinates ->
                "PARTIAL — peer coordinates received; distance/bearing waiting on local location fix"

            else ->
                "WAIT — no confirmed NAV distance + bearing yet"
        }
    }

    private fun peerRoleAuditBlock(): String {
        val coordinateRequester = proofLineOrStatus(
            "Unknown",
            "COORDINATE_REQUEST_RECEIVED",
            "COORDINATE_CONSENT_PENDING"
        )
        val coordinateResponder = proofLineOrStatus(
            "Unknown",
            "COORDINATE_SHARE_SENT",
            "COORDINATE_DECRYPT_PASS",
            "COORDINATE_DECRYPT_FAILED"
        )
        val lastMissionPeer = proofLineOrStatus(
            "Unknown",
            "MISSION_MESSAGE_RECEIVED:",
            "MISSION_MESSAGE_SENT:",
            "MISSION_MESSAGE_SEND_ATTEMPT:"
        )
        val lastAckPeer = proofLineOrStatus(
            if (missionAckCount() > 0 || missionAckPolicyStatusLine().contains("ACK_CONFIRMED", ignoreCase = true)) {
                "ACK_CONFIRMED — mission ACK observed"
            } else {
                "Unknown"
            },
            "MISSION_ACK_RECEIVED:",
            "MISSION_ACK_SENT:",
            "MISSION_ACK_CONFIRMED:"
        )

        return """
PEER ROLE AUDIT
---------------
Trusted route peer: ${state.trustedPeerLabel.ifBlank { "Untrusted" }}
Selected peer: ${state.selectedPeerLabel.ifBlank { "None" }}
NAV target: ${state.lastPeerCoordinateLabel.ifBlank { "None" }}
Last coordinate requester: $coordinateRequester
Last coordinate responder/provider: $coordinateResponder
Last mission message peer: $lastMissionPeer
Last ACK peer: $lastAckPeer
""".trim()
    }

    private fun missionAssistantWhatHappenedLines(): List<String> {
        val lines = mutableListOf<String>()

        lines += if (state.taskRouteReady && state.trustedPeerLabel.isNotBlank()) {
            "Trusted peer route is active: ${state.trustedPeerLabel}"
        } else {
            "Trusted peer route is not fully ready yet"
        }

        lines += "Encryption mode: ${state.encryptionModeLabel}"

        val decryptProof = coordinateDecryptProofLine()
        lines += when {
            decryptProof.startsWith("FAILED", ignoreCase = true) ->
                "Coordinate decrypt failed; coordinate packet reached the receiver but could not be accepted"
            decryptProof.startsWith("PASS", ignoreCase = true) ->
                "Coordinate decrypt proof passed"
            else ->
                "Coordinate decrypt proof is not tested yet"
        }

        val navProof = coordinateNavigationProofLine()
        lines += when {
            navProof.startsWith("PASS", ignoreCase = true) ->
                "Peer coordinates received; distance/bearing waiting on local location fix"
            else ->
                "Navigation proof still needs a coordinate request/approval cycle"
        }

        lines += when {
            missionMessageCount() > 0 && missionAckCount() > 0 ->
                "Mission message and ACK have both been observed"
            missionMessageCount() > 0 ->
                "Mission message observed; ACK still needs confirmation"
            else ->
                "Mission message proof has not been run yet"
        }

        lines += "Relay status: ${relayTestVerdict()}"
        lines += "Spatial Mesh: planned / inactive"
        lines += "Drone / Robotics Bridge: planned / inactive"

        return lines
    }

    private fun missionAssistantRecommendedActionLines(): List<String> {
        val actions = mutableListOf<String>()
        val decryptProof = coordinateDecryptProofLine()
        val navProof = coordinateNavigationProofLine()
        val ackConfirmed = missionAckCount() > 0

        if (!state.taskRouteReady || state.trustedPeerLabel.isBlank()) {
            actions += "Open the field console on both phones and wait for a trusted route"
        }

        if (decryptProof.startsWith("FAILED", ignoreCase = true)) {
            actions += "Check Nearby discovery on both phones, refresh the trusted route, then retry the coordinate request"
        } else if (!navProof.startsWith("PASS", ignoreCase = true)) {
            actions += "Request peer coordinates, approve on receiving phone, then confirm distance + bearing"
        }

        if (missionMessageCount() <= 0) {
            actions += "Send one direct mission message"
        }

        if (!ackConfirmed) {
            actions += "Send or confirm ACK from the receiving phone"
        }

        if (relayTestVerdict().contains("3-phone", ignoreCase = true) ||
            relayTestVerdict().contains("NOT TESTED", ignoreCase = true)
        ) {
            actions += "Use three phones for relay proof"
        }

        if (actions.isEmpty()) {
            actions += "Run a longer distance field session and export logs from both phones"
        }

        return actions.distinct()
    }

    private fun missionAssistantConfidenceLabel(): String {
        val failures = failedTaskCount()
        val timeouts = state.tasks.count { it.result?.contains("Timed out", ignoreCase = true) == true }
        val hasRoute = state.taskRouteReady && state.trustedPeerLabel.isNotBlank()
        val hasNav = coordinateNavigationProofLine().startsWith("PASS", ignoreCase = true)
        val hasAck = missionAckCount() > 0 ||
            missionAckPolicyStatusLine().contains("ACK_CONFIRMED", ignoreCase = true)

        return when {
            hasRoute && hasNav && hasAck && failures <= 2 && timeouts <= 2 -> "High"
            hasRoute && (hasNav || hasAck) -> "Medium"
            else -> "Low"
        }
    }

    private fun missionAssistantBlock(): String {
        val happened = missionAssistantWhatHappenedLines().joinToString("\n") { "- $it" }
        val actions = missionAssistantRecommendedActionLines().joinToString("\n") { "- $it" }

        return """
MISSION ASSISTANT
-----------------
What happened:
$happened

Recommended next action:
$actions

Confidence: ${missionAssistantConfidenceLabel()}
Mode: Advisory only — human remains in control
""".trim()
    }

    private fun androidBackgroundServiceLine(): String {
        return when {
            state.missionModeLabel.contains("active", ignoreCase = true) -> "Active"
            state.taskRouteReady || state.peerCount > 0 -> "Active"
            state.eventLog.any { it.contains("Start Brain", ignoreCase = true) || it.contains("brain", ignoreCase = true) } -> "Active / recently started"
            else -> "Waiting"
        }
    }

    private fun androidNearbyMeshLine(): String = nearbyRadioStatus.value.description()

    private fun androidLocationConsentLine(): String {
        return when {
            state.localLocationReadinessLabel.contains("ready", ignoreCase = true) ||
                state.localLocationReadinessLabel.contains("usable", ignoreCase = true) -> "Ready"
            else -> "Needed / waiting for usable fix"
        }
    }

    private fun androidNfcMissionTagLine(): String {
        return if (state.lastNfcTagSummary.contains("No NFC", ignoreCase = true)) {
            "Ready / no tag scanned"
        } else {
            "Ready — ${state.lastNfcTagSummary}"
        }
    }


    private fun transportCapabilityReadinessBlock(): String {
        return """
TRANSPORT CAPABILITY READINESS
------------------------------
Summary: ${state.transportCapabilitySummary}
Preferred transport: ${state.preferredTransportLabel}
Upgrade policy: ${state.transportUpgradePolicyLabel}
${androidNearbyMeshLine()}
Wi-Fi Aware: Readiness probed where supported
Wi-Fi Direct: Readiness probed where supported
BLE SEEK: Low-power presence readiness
Vehicle powered node: Planned / readiness layer
LoRa / Meshtastic bridge: Future external transport
Mode: Readiness only — no automatic transport switching in this build
""".trim()
    }

    private fun androidCapabilityReadinessBlock(): String {
        return """
ANDROID CAPABILITY READINESS
----------------------------
Background service: ${androidBackgroundServiceLine()}
${androidNearbyMeshLine()}
Location consent: ${androidLocationConsentLine()}
Notification access: Not enabled
Call screening: Not enabled
Local model: Planned
Private memory: Planned
NFC mission tags: ${androidNfcMissionTagLine()}
Spatial Mesh: Planned / inactive
Drone / Robotics Bridge: Planned / inactive
Mode: Readiness only — no new permissions requested in this build
""".trim()
    }

    private fun localAiPrivateMemoryReadinessBlock(): String {
        return """
LOCAL AI / PRIVATE MEMORY READINESS
-----------------------------------
Local model runtime: Planned
On-device inference: Planned
Private memory store: Planned
Memory sync: Local/trusted mesh only — planned
Cloud dependency: None required for planned mode
User consent: Required before memory capture
Data capture: Not active in this build
Safety: Readiness only — no personal data captured
""".trim()
    }

    private fun operatingLayerDashboardBlock(): String {
        val coreMesh = when {
            state.taskRouteReady && state.trustedPeerLabel.isNotBlank() -> "Active — trusted route ready"
            state.peerCount > 0 -> "Active — peer visible"
            state.trustedPeerLabel.isNotBlank() -> "Waiting — trusted peer remembered, live route needed"
            else -> "Waiting — no active peer contact"
        }

        return """
OPERATING LAYER DASHBOARD
-------------------------
Core mesh: $coreMesh
Proof dashboard: Active
Mission Assistant: Advisory only
Android capabilities: Readiness only
Local AI / Private Memory: Planned / inactive
Spatial Mesh: Planned / inactive
Drone / Robotics Bridge: Planned / inactive
Investor demo readiness: Building toward Alpha 8
""".trim()
    }

    private fun investorDemoModeBlock(): String {
        return """
INVESTOR DEMO MODE
------------------
Demo status: Building toward Alpha 8
Core proof: Trusted Android mesh + mission proof audit
Operating layer: Mission Assistant + Android readiness + Local AI/Memory readiness
Future layers: Spatial Mesh + Drone/Robotics Bridge
Demo safety: Alpha software — advisory only, not emergency/life-safety
Best demo flow:
1. Open the field console on two phones and allow Nearby access
2. Confirm trusted peer route
3. Request/approve coordinates
4. Confirm NAV distance + bearing
5. Send mission message
6. Confirm ACK
7. Export tester logs
8. Show Operating Layer Dashboard
""".trim()
    }

    private fun alpha8LaunchChecklistBlock(): String {
        return """
ALPHA 8 LAUNCH CHECKLIST
------------------------
Required before Alpha 8:
- Two-phone trusted route confirmed
- Coordinate request/approval proven
- Coordinate decrypt proof visible
- NAV distance + bearing visible
- Mission message sent/received
- ACK confirmed
- Relay wording honest
- Operating Layer Dashboard visible
- Mission Assistant advisory visible
- Spatial Mesh marked planned/inactive
- Drone / Robotics Bridge marked planned/inactive
- Android Capability Readiness visible
- Local AI / Private Memory readiness visible
- Investor Demo Mode flow visible

Recommended Alpha 8 demo script:
1. Install same APK on two Android phones
2. Open the field console on both phones and allow Nearby access
3. Confirm trusted peer route and peer-to-peer encryption
4. Request coordinates from Phone A
5. Approve coordinate share on Phone B
6. Confirm Coordinate decrypt proof and NAV distance + bearing
7. Send direct mission message
8. Confirm ACK
9. Export tester logs from both phones
10. Show Proof Dashboard, Mission Assistant, Operating Layer Dashboard, and Investor Demo Mode

Alpha 8 gate:
- PASS when trust, coordinate proof, NAV, message, ACK, and dashboards are visible
- PARTIAL when core route works but proof gaps remain
- WAIT when trusted route is not established
""".trim()
    }

    private fun alpha8InvestorDemoOperatingLayerBlock(): String {
        return """
ALPHA 8 INVESTOR DEMO OPERATING LAYER
-------------------------------------
Demo identity: Private AI operating layer for Android
Current proof base: Trusted Android mesh + mission proof audit
Core substrate: Peer-to-peer encryption, trusted route, consent-gated coordinates, NAV proof, mission message, ACK proof, relay audit
Assistant layer: Mission Assistant advisory summaries
Android layer: Capability readiness without new permissions
AI layer: Local AI / Private Memory readiness, no data capture active
Spatial layer: Spatial Mesh planned / inactive
Robotics layer: Drone / Robotics Bridge planned / inactive
Demo status: Ready to package for Alpha 8 field/demo review
Safety: Alpha software — advisory only, human remains in control

Investor framing:
StormOS turns ordinary Android devices into a private, trusted, off-grid operating layer. The current demo proves the core coordination substrate and shows the roadmap toward Android-native AI, private memory, Spatial Mesh, and human-approved drone/robotics participation.
""".trim()
    }


    private fun routeConfidenceLabel(): String {
        val label = state.peerFreshnessLabel

        return when {
            state.taskRouteReady && label.contains("Fresh", ignoreCase = true) ->
                "HIGH — writable trusted route stable"

            state.taskRouteReady && label.contains("Aging", ignoreCase = true) ->
                "MEDIUM — trusted route active but aging"

            label.contains("send channel unavailable", ignoreCase = true) ->
                "RECOVERING — peer visible but live channel stabilizing"

            label.contains("Stale", ignoreCase = true) ->
                "LOW — stale or degraded route"

            state.peerCount > 0 ->
                "LIMITED — peer visible but route not trusted"

            else ->
                "NONE — no active route"
        }
    }

    private fun staleRouteRecoveryGuidanceBlock(): String {
        val trustedPeer = state.trustedPeerLabel.ifBlank { "None" }
        val selectedPeer = state.selectedPeerLabel.ifBlank { "None" }
        val liveRoute = if (state.taskRouteReady) "Active" else "Unavailable"
        val peerDiscovery = if (state.peerCount > 0) "Active — ${state.peerCount} peer(s) visible" else "No active peer contact"
        val sendChannel = when {
            state.taskRouteReady -> "Available"
            state.peerFreshnessLabel.contains("send channel unavailable", ignoreCase = true) -> "Unavailable — trusted peer remembered but live channel is stale"
            state.eventLog.any {
            it.contains("SEND_CHANNEL_STALE_TRUSTED_PEER", ignoreCase = true)
        } ->
            "Recovering — trusted peer discovered but live send channel is stabilizing"
            else -> "Unknown / waiting"
        }
        val routeState = when {
            state.taskRouteReady -> "PASS — live trusted route available"
            trustedPeer != "None" && state.peerCount == 0 -> "WAIT — trusted peer remembered, live route not active"
            trustedPeer != "None" -> "PARTIAL — trusted peer known, route still forming"
            else -> "WAIT — no trusted peer route yet"
        }

        return """
LIVE ROUTE RECOVERY
-------------------
Route state: $routeState
Trusted peer remembered: $trustedPeer
Selected peer: $selectedPeer
Peer discovery: $peerDiscovery
Live route: $liveRoute
Send channel: $sendChannel
Peer freshness: ${state.peerFreshnessLabel}
Route confidence: ${routeConfidenceLabel()}
Route trend: ${routeTrendLabel()}
Route ready: ${state.taskRouteReady}

Recommended recovery:
1. Open the field console on both phones and allow Nearby access
2. Keep devices within 1–3 meters for 30–60 seconds
3. Confirm Bluetooth, Location, and nearby permissions are enabled
4. Wait for peer count > 0 and route ready = true before sending tasks
5. If Nearby reports a startup failure, retry discovery from Field actions
6. Retry coordinate request only after peer freshness becomes Fresh

Tester note:
A remembered trusted peer is not the same as a live route. StormOS may remember the peer and key, but tasks still need an active Nearby send channel.
""".trim()
    }

    private fun refreshMissionAssistantUiState() {
        val summary = missionAssistantWhatHappenedLines()
            .take(3)
            .joinToString(" · ")
            .ifBlank { "Waiting for field data" }
        val action = missionAssistantRecommendedActionLines()
            .take(3)
            .joinToString(" · ")
            .ifBlank { "Open the field console and connect a trusted peer" }

        state = state.copy(
            missionAssistantStatusLabel = "Advisory only — human remains in control",
            missionAssistantConfidenceLabel = missionAssistantConfidenceLabel(),
            missionAssistantSummaryLabel = summary,
            missionAssistantActionLabel = action,
            droneRoboticsBridgeLabel = "Planned / inactive"
        )
    }




    private fun localSpatialScanExportStatus(state: PollenUiState): String {
        val navReady = state.lastPeerCoordinateNavigationSummary.startsWith("NAV:") &&
            state.lastPeerCoordinateDistanceLabel.any { it.isDigit() } &&
            state.lastPeerCoordinateBearingLabel.any { it.isDigit() }

        return when {
            navReady && state.seekBleContactCount > 0 -> "READINESS SIGNALS PRESENT"
            navReady -> "NAV PROOF READY"
            state.seekBleContactCount > 0 -> "BLE / SEEK SIGNAL READY"
            else -> "PLANNED / PERMISSION-GATED"
        }
    }

    private fun localSpatialScanExportReason(state: PollenUiState): String {
        val navReady = state.lastPeerCoordinateNavigationSummary.startsWith("NAV:") &&
            state.lastPeerCoordinateDistanceLabel.any { it.isDigit() } &&
            state.lastPeerCoordinateBearingLabel.any { it.isDigit() }

        return when {
            navReady && state.seekBleContactCount > 0 ->
                "NAV proof and BLE/SEEK contact data are available for future spatial scan planning"
            navReady ->
                "Distance and bearing proof are available for future spatial scan alignment"
            state.seekBleContactCount > 0 ->
                "BLE/SEEK contact signal is available for future spatial context"
            else ->
                "Local scan layer is planned but not active in this build"
        }
    }

    private fun tricorderExportStatus(state: PollenUiState): String {
        return when {
            state.seekBleScannerLabel.contains("active", ignoreCase = true) ||
                state.seekBleScannerLabel.contains("scanning", ignoreCase = true) ||
                state.seekBleContactCount > 0 -> "FOUNDATION ACTIVE"
            state.seekModeLabel.contains("active", ignoreCase = true) -> "PREVIEW READY"
            else -> "PREVIEW READY"
        }
    }

    private fun tricorderExportReason(state: PollenUiState): String {
        return when {
            state.seekBleContactCount > 0 -> "BLE/SEEK contact observed · mesh proof layer available"
            state.seekBleScannerLabel.contains("active", ignoreCase = true) ||
                state.seekBleScannerLabel.contains("scanning", ignoreCase = true) -> "BLE/SEEK scanner active · sensor layers planned"
            state.seekModeLabel.contains("active", ignoreCase = true) -> "SEEK mode active · peer radar preview available"
            else -> "Mesh proof active · BLE/SEEK foundation available · sensors planned"
        }
    }

    private fun peerRadarExportStatus(state: PollenUiState): String {
        val hasNav = state.lastPeerCoordinateNavigationSummary.startsWith("NAV:")
        return when {
            state.trustedPeerLabel.isNotBlank() && state.taskRouteReady && hasNav -> "RADAR PREVIEW ACTIVE"
            state.trustedPeerLabel.isNotBlank() && state.taskRouteReady -> "TRUSTED ROUTE READY"
            state.peerCount > 0 -> "PEER FIELD DETECTED"
            state.seekBleContactCount > 0 -> "BLE CONTACT OBSERVED"
            else -> "WAITING FOR PEERS"
        }
    }

    private fun peerRadarExportLock(state: PollenUiState): String {
        val hasNav = state.lastPeerCoordinateNavigationSummary.startsWith("NAV:")
        val hasDistance = state.lastPeerCoordinateDistanceLabel.any { it.isDigit() }
        val hasBearing = state.lastPeerCoordinateBearingLabel.any { it.isDigit() }

        return when {
            hasNav && hasDistance && hasBearing -> "LOCKED"
            state.peerCount > 0 || state.seekBleContactCount > 0 -> "SEEKING"
            else -> "NO CONTACT"
        }
    }

    private fun directMessageAckProofVerdict(): String {
        val sentMessageId = latestSentMissionMessageId()
        val receivedMessageId = latestReceivedMissionMessageId()
        val proofMessageId = sentMessageId.ifBlank { receivedMessageId }

        val messageSent = state.eventLog.any {
            it.contains("MISSION_MESSAGE_SENT:", ignoreCase = true) &&
                it.contains("sent=true", ignoreCase = true)
        }
        val messageReceived = state.tasks.any {
            it.result?.contains("MISSION_MESSAGE_RECEIVED", ignoreCase = true) == true
        } || state.eventLog.any {
            it.contains("MISSION_MESSAGE_RECEIVED:", ignoreCase = true)
        }
        val ackSent = state.eventLog.any {
            it.contains("MISSION_ACK_SENT:", ignoreCase = true) &&
                it.contains("sent=true", ignoreCase = true)
        }
        val matchingAckReceived = hasMissionAckReceivedFor(proofMessageId)
        val ackReceived = matchingAckReceived || missionAckCount() > 0

        return when {
            proofMessageId.isNotBlank() && matchingAckReceived ->
                "PASS — DIRECT MESSAGE + MATCHING ACK CONFIRMED"
            messageReceived && ackReceived ->
                "PASS — DIRECT MESSAGE + ACK CONFIRMED"
            messageSent && ackSent && ackReceived ->
                "PASS — SENT MESSAGE + ACK CONFIRMED"
            messageSent && ackSent ->
                "PARTIAL — MESSAGE + ACK SENT; VERIFY RECEIVING PHONE EXPORT"
            messageSent || messageReceived ->
                "PARTIAL — MESSAGE OBSERVED; WAITING FOR ACK PROOF"
            else ->
                "NOT TESTED — send direct mission message and ACK"
        }
    }


    private fun latestSearchRescueMessageLine(): String {
        return state.eventLog.asReversed().firstOrNull { event ->
            event.contains("SEARCH/RESCUE", ignoreCase = true) &&
                (
                    event.contains("MISSION_MESSAGE_SENT:", ignoreCase = true) ||
                        event.contains("MISSION_MESSAGE_SEND_ATTEMPT:", ignoreCase = true)
                )
        } ?: state.tasks.asReversed().firstOrNull { task ->
            task.result?.contains("SEARCH/RESCUE", ignoreCase = true) == true
        }?.let { task ->
            "${task.taskType} · ${task.status} · ${task.result ?: "pending"}"
        } ?: "None"
    }

    private fun latestSearchRescuePresetBody(): String {
        val line = latestSearchRescueMessageLine()
        return when {
            line == "None" -> "None"
            line.contains("body=", ignoreCase = true) ->
                line.substringAfter("body=", "")
                    .substringBefore(" ·")
                    .trim()
                    .ifBlank { "Unknown" }
            line.contains("SEARCH/RESCUE", ignoreCase = true) ->
                "SEARCH/RESCUE" + line.substringAfter("SEARCH/RESCUE", "")
                    .substringBefore(" ·")
                    .trim()
            else -> "Unknown"
        }
    }

    private fun latestSearchRescuePriority(): String {
        val line = latestSearchRescueMessageLine()
        return line.substringAfter("priority=", "")
            .substringBefore(" ·")
            .trim()
            .ifBlank { "Unknown" }
    }

    private fun searchRescueMessageSentProofLine(): String {
        return state.eventLog.asReversed().firstOrNull { event ->
            event.contains("SEARCH/RESCUE", ignoreCase = true) &&
                event.contains("MISSION_MESSAGE_SENT:", ignoreCase = true) &&
                event.contains("sent=true", ignoreCase = true)
        } ?: "None"
    }

    private fun searchRescueMessageReceivedProofLine(): String {
        return state.tasks.asReversed().firstOrNull { task ->
            task.result?.contains("MISSION_MESSAGE_RECEIVED", ignoreCase = true) == true &&
                task.result?.contains("SEARCH/RESCUE", ignoreCase = true) == true
        }?.let { task ->
            "${task.taskType} · ${task.status} · ${task.result ?: "pending"}"
        } ?: state.eventLog.asReversed().firstOrNull { event ->
            event.contains("MISSION_MESSAGE_RECEIVED", ignoreCase = true) &&
                event.contains("SEARCH/RESCUE", ignoreCase = true)
        } ?: "None"
    }

    private fun searchRescueAckProofLine(): String {
        val lastSearchRescueId = state.eventLog.asReversed().firstOrNull { event ->
            event.contains("SEARCH/RESCUE", ignoreCase = true) &&
                (
                    event.contains("MISSION_MESSAGE_SENT:", ignoreCase = true) ||
                        event.contains("MISSION_MESSAGE_SEND_ATTEMPT:", ignoreCase = true)
                )
        }?.substringAfter("task=", "")
            ?.substringBefore(" ·")
            ?.substringBefore(" ")
            ?.trim()
            .orEmpty()

        if (lastSearchRescueId.isNotBlank()) {
            val matchingAck = state.tasks.asReversed().firstOrNull { task ->
                task.result?.contains("MISSION_ACK_RECEIVED: id=$lastSearchRescueId", ignoreCase = true) == true
            }?.let { task ->
                "${task.taskType} · ${task.status} · ${task.result ?: "pending"}"
            } ?: state.eventLog.asReversed().firstOrNull { event ->
                event.contains("MISSION_ACK_RECEIVED: id=$lastSearchRescueId", ignoreCase = true)
            }

            if (!matchingAck.isNullOrBlank()) return matchingAck
        }

        return "None"
    }

    private fun searchRescueMessageProofBlock(): String {
        val lastPreset = latestSearchRescuePresetBody()
        val priority = latestSearchRescuePriority()
        val sentProof = searchRescueMessageSentProofLine()
        val receivedProof = searchRescueMessageReceivedProofLine()
        val ackProof = searchRescueAckProofLine()

        val sentStatus = if (sentProof != "None") "yes" else "no"
        val receivedStatus = if (receivedProof != "None") "yes" else "no"
        val ackStatus = if (ackProof != "None") "yes" else "no"

        return """
SEARCH / RESCUE MESSAGE PROOF
-----------------------------
Last preset: $lastPreset
Priority: $priority
Message sent: $sentStatus
Message received: $receivedStatus
ACK received: $ackStatus
Sent proof: $sentProof
Received proof: $receivedProof
ACK proof: $ackProof
Policy: Human-approved field coordination only
Safety: Not emergency dispatch · not medical advice · not life-safety certified
""".trim()
    }

    private fun directMessageAckProofBlock(): String {
        val messageSent = latestProofLine("MISSION_MESSAGE_SENT:", "MISSION_MESSAGE_SEND_ATTEMPT:")
        val messageReceived = latestProofLine("MISSION_MESSAGE_RECEIVED:")
        val rawAckSent = latestProofLine("MISSION_ACK_SENT:", "MISSION_ACK_SEND_ATTEMPT:")
        val rawAckReceived = latestProofLine("MISSION_ACK_RECEIVED:", "MISSION_ACK_CONFIRMED:")
        val ackConfirmed = missionAckCount() > 0
        val ackSent = if (rawAckSent == "None" && ackConfirmed) {
            "ACK_CONFIRMED — mission ACK observed; explicit sent event unavailable"
        } else {
            rawAckSent
        }
        val ackReceived = if (rawAckReceived == "None" && ackConfirmed) {
            "ACK_CONFIRMED — mission ACK observed"
        } else {
            rawAckReceived
        }

        return """
DIRECT MESSAGE / ACK PROOF
--------------------------
Verdict: ${directMessageAckProofVerdict()}
Message sent proof: $messageSent
Message received proof: $messageReceived
ACK sent proof: $ackSent
ACK received proof: $ackReceived
Message count: ${missionMessageCount()}
ACK count: ${missionAckCount()}
ACK policy: ${missionAckPolicyStatusLine()}
""".trim()
    }


    private fun recordRouteDecision(
        sensitivity: PayloadSensitivity,
        payloadLabel: String = sensitivity.name
    ): RouteDecision {
        val tier = currentPeerTrustTier()
        val decision = routeDecisionFor(sensitivity)
        val reason = routePolicyReason(sensitivity)
        val line = "$payloadLabel → ${decision.name} · tier=${tier.name} · reason=$reason"

        state = state.copy(
            routeDecisionHistory = (listOf(line) + state.routeDecisionHistory)
                .distinct()
                .take(10)
        )

        return decision
    }

    private enum class PeerTrustTier {
        DISCOVERED,
        PROVISIONAL,
        TRUSTED,
        SENSITIVE_TRUSTED,
        BLOCKED
    }

    private enum class PayloadSensitivity {
        HEALTH,
        TASK,
        MISSION,
        COORDINATE,
        RELAY_CONTROL
    }

    private enum class RouteDecision {
        ROUTE_ALLOWED,
        ROUTE_BLOCKED_BY_TRUST_POLICY
    }

    private fun currentPeerTrustTier(): PeerTrustTier {
        val peerSeen = state.peerCount > 0
        val trusted = state.trustedPeerLabel.isNotBlank()
        val routeReady = state.taskRouteReady
        val keyReady = state.keyModeLabel.contains("Active", ignoreCase = true) ||
            state.encryptionModeLabel.contains("Active", ignoreCase = true)

        return when {
            !peerSeen -> PeerTrustTier.BLOCKED
            peerSeen && !trusted -> PeerTrustTier.PROVISIONAL
            trusted && routeReady && keyReady -> PeerTrustTier.SENSITIVE_TRUSTED
            trusted && routeReady -> PeerTrustTier.TRUSTED
            trusted -> PeerTrustTier.DISCOVERED
            else -> PeerTrustTier.BLOCKED
        }
    }

    private fun canRoutePayload(
        tier: PeerTrustTier,
        sensitivity: PayloadSensitivity
    ): Boolean {
        return when (sensitivity) {
            PayloadSensitivity.HEALTH ->
                tier == PeerTrustTier.PROVISIONAL ||
                    tier == PeerTrustTier.TRUSTED ||
                    tier == PeerTrustTier.SENSITIVE_TRUSTED

            PayloadSensitivity.TASK,
            PayloadSensitivity.MISSION,
            PayloadSensitivity.RELAY_CONTROL ->
                tier == PeerTrustTier.TRUSTED ||
                    tier == PeerTrustTier.SENSITIVE_TRUSTED

            PayloadSensitivity.COORDINATE ->
                tier == PeerTrustTier.SENSITIVE_TRUSTED
        }
    }

    private fun routeDecisionFor(sensitivity: PayloadSensitivity): RouteDecision {
        return if (canRoutePayload(currentPeerTrustTier(), sensitivity)) {
            RouteDecision.ROUTE_ALLOWED
        } else {
            RouteDecision.ROUTE_BLOCKED_BY_TRUST_POLICY
        }
    }

    private fun routePolicyReason(sensitivity: PayloadSensitivity): String {
        val tier = currentPeerTrustTier()

        return when {
            canRoutePayload(tier, sensitivity) ->
                "payload allowed by current trust tier"

            sensitivity == PayloadSensitivity.COORDINATE ->
                "coordinate payload requires sensitive trusted route"

            sensitivity == PayloadSensitivity.MISSION ->
                "mission payload requires trusted route"

            sensitivity == PayloadSensitivity.RELAY_CONTROL ->
                "relay control requires trusted route"

            sensitivity == PayloadSensitivity.TASK ->
                "task payload requires trusted route"

            else ->
                "health/discovery requires at least provisional peer"
        }
    }

    private fun routePolicyStatusLine(sensitivity: PayloadSensitivity): String {
        val tier = currentPeerTrustTier()
        val decision = routeDecisionFor(sensitivity)
        return "${sensitivity.name}: ${decision.name} · tier=${tier.name} · ${routePolicyReason(sensitivity)}"
    }

    private fun relayForwardedCountFromEvents(): Int {
        return state.eventLog.count { event ->
            event.contains("Relay forwarded", ignoreCase = true)
        }
    }

    private fun relayCandidateCount(): Int {
        return state.eventLog.count { event ->
            event.contains("Relay candidate", ignoreCase = true)
        }
    }

    private fun relayTestVerdict(): String {
        val forwards = state.relayForwardCount
        val peers = state.peerCount
        val downstreamEvidence = relayEventCount() > 0 ||
            relayCandidateCount() > 0 ||
            state.lastRelayLabel.contains("forwarded to", ignoreCase = true) && peers >= 2

        return when {
            forwards <= 0 ->
                "NOT TESTED · use 3 phones for safe mission relay proof"
            downstreamEvidence ->
                "PASS — safe mission relay confirmed"
            else ->
                "PARTIAL — relay forwarding observed; 3-phone proof required"
        }
    }


    private fun relayEventCount(): Int {
        return state.eventLog.count { event ->
            event.contains("Relay candidate", ignoreCase = true) ||
                event.contains("Relay forwarded", ignoreCase = true) ||
                event.contains("Relay skipped", ignoreCase = true)
        }
    }

    private fun relaySkippedCount(): Int {
        return state.eventLog.count { event ->
            event.contains("Relay skipped", ignoreCase = true)
        }
    }

    private fun relayStructuredEventCount(token: String): Int {
        return state.eventLog.count { event ->
            event.contains(token, ignoreCase = true)
        }
    }

    private fun relayTrustSurfaceSummary(): String {
        val allowed = relayStructuredEventCount("RELAY_ROUTE_ALLOWED")
        val sensitiveBlocked = relayStructuredEventCount("RELAY_SKIPPED_SENSITIVE_PAYLOAD")
        val ttlExpired = relayStructuredEventCount("RELAY_SKIPPED_TTL_EXPIRED")
        val duplicate = relayStructuredEventCount("RELAY_SKIPPED_DUPLICATE")
        val stale = relayStructuredEventCount("RELAY_SKIPPED_STALE_PACKET")
        val integrity = relayStructuredEventCount("RELAY_SKIPPED_INVALID_INTEGRITY")
        val noDownstream = relayStructuredEventCount("RELAY_SKIPPED_NO_DOWNSTREAM_PEERS")

        return "allowed=$allowed · sensitiveBlocked=$sensitiveBlocked · ttlExpired=$ttlExpired · duplicate=$duplicate · stale=$stale · integrity=$integrity · noDownstream=$noDownstream"
    }


    private fun testerReadinessVerdict(): String {
        val peerReady = state.peerCount > 0
        val trustReady = state.trustedPeerLabel.isNotBlank()
        val routeReady = state.taskRouteReady
        val keyReady = state.keyModeLabel.contains("Active", ignoreCase = true) ||
                state.encryptionModeLabel.contains("Active", ignoreCase = true)
        val navReady = state.lastPeerCoordinateNavigationSummary.startsWith("NAV:")
        val messageReady = missionMessageCount() > 0 || missionMessageSentCount() > 0
        val ackReady = missionAckCount() > 0

        return when {
            peerReady && trustReady && routeReady && keyReady && navReady && messageReady && ackReady ->
                "PASS — FULL TWO-PHONE FIELD PROOF"
            peerReady && trustReady && routeReady && keyReady && navReady && messageReady ->
                "PASS — CORE FIELD READY"
            peerReady && trustReady && routeReady && keyReady ->
                "PARTIAL — MESH READY, NAV/MESSAGE TEST NEEDED"
            peerReady && trustReady ->
                "PARTIAL — TRUST READY, ROUTE TEST NEEDED"
            peerReady ->
                "PARTIAL — PEER SEEN, TRUST TEST NEEDED"
            nearbyRadioStatus.value.fieldServiceError != null ->
                "FAIL — FIELD SERVICE STARTUP"
            nearbyRadioStatus.value.failureReason != null ->
                "FAIL — NEARBY RADIO STARTUP"
            else ->
                "WAIT — NO PEER CONTACT YET"
        }
    }

    private fun testerReadinessReason(): String {
        val missing = mutableListOf<String>()

        val peerReady = state.peerCount > 0
        val trustReady = state.trustedPeerLabel.isNotBlank()
        val routeReady = state.taskRouteReady
        val keyReady = state.keyModeLabel.contains("Active", ignoreCase = true) ||
                state.encryptionModeLabel.contains("Active", ignoreCase = true)
        val navReady = state.lastPeerCoordinateNavigationSummary.startsWith("NAV:")
        val messageReady = missionMessageCount() > 0 || missionMessageSentCount() > 0
        val ackReady = missionAckCount() > 0

        if (!peerReady) missing += "connected peer"
        if (!trustReady) missing += "trusted peer"
        if (!routeReady) missing += "task route"
        if (!keyReady) missing += "active encryption"
        if (!navReady) missing += "coordinate navigation"
        if (!messageReady) missing += "mission message"
        if (!ackReady) missing += "mission ACK"

        return when {
            peerReady && trustReady && routeReady && keyReady && navReady && messageReady && ackReady ->
                "Full two-phone proof passed: trust, route, encryption, NAV, mission message, and ACK are confirmed."
            peerReady && trustReady && routeReady && keyReady && navReady && messageReady ->
                "Core field proof passed: trust, route, encryption, NAV, and mission message are confirmed. ACK proof still needed for full two-phone field proof."
            missing.isEmpty() ->
                "Core checks passed, but relay proof still requires a three-phone test."
            else ->
                "Missing or unverified: ${missing.joinToString(", ")}."
        }
    }

    private fun testerMissionReadinessLine(): String {
        return when {
            state.missionReadinessScore >= 80 -> "PASS — ${state.missionReadinessScore}/100 · ${state.missionReadinessLabel}"
            state.missionReadinessScore >= 50 -> "PARTIAL — ${state.missionReadinessScore}/100 · ${state.missionReadinessLabel}"
            else -> "WAIT — ${state.missionReadinessScore}/100 · ${state.missionReadinessLabel}"
        }
    }

    private fun testerCoordinateReadinessLine(): String {
        return if (state.lastPeerCoordinateNavigationSummary.startsWith("NAV:")) {
            "PASS — ${state.lastPeerCoordinateNavigationSummary}"
        } else {
            "WAIT — request coordinates, approve on the peer phone, then confirm NAV distance + bearing appears."
        }
    }

    private fun testerTrustReadinessLine(): String {
        return when {
            state.trustedPeerLabel.isNotBlank() && state.taskRouteReady ->
                "PASS — trusted route active for ${state.trustedPeerLabel}"
            state.trustedPeerLabel.isNotBlank() ->
                "PARTIAL — trusted peer known, route not confirmed"
            state.peerCount > 0 ->
                "WAIT — peer discovered, confirm trust on receiving device"
            else ->
                "WAIT — no live connection to a nearby phone"
        }
    }

    private fun testerMessageReadinessLine(): String {
        val sentCount = missionMessageSentCount()

        return when {
            missionMessageCount() > 0 && missionAckCount() > 0 ->
                "PASS — mission message and ACK observed"
            missionMessageCount() > 0 ->
                "PARTIAL — mission message observed, ACK still needed"
            sentCount > 0 && missionAckCount() <= 0 ->
                "PARTIAL — message sent to trusted peer, ACK pending"
            missionAckCount() > 0 ->
                "PARTIAL — ACK observed, mission message still needed"
            else ->
                "NOT TESTED — tap Send Message to Trusted Peer or run Mission Demo"
        }
    }

    private fun testerFriendlyAiAction(action: String): String {
        return when {
            action.equals("SEND_PING", ignoreCase = true) ->
                "RECOMMEND_PING_TEST - peer visible; user may send a safe ping"
            action.equals("OBSERVE", ignoreCase = true) ->
                "OBSERVE"
            action.equals("MARK_PEER_STABLE", ignoreCase = true) ->
                "MARK_PEER_STABLE"
            action.equals("RETRY_OR_RECONNECT", ignoreCase = true) ->
                "RETRY_OR_RECONNECT"
            else -> action
        }
    }

    private fun testerActionLine(): String {
        return when {
            nearbyRadioStatus.value.failureReason != null ->
                "Review the Nearby SDK status, then retry discovery from Field actions."
            state.peerCount <= 0 ->
                "Open the field console on both phones, allow Nearby access and keep the phones close."
            state.trustedPeerLabel.isBlank() ->
                "Use the receiving phone to confirm/deny trust, then rerun the checklist."
            !state.taskRouteReady ->
                "Send PING or DEVICE_STATUS to confirm the trusted task route."
            !state.lastPeerCoordinateNavigationSummary.startsWith("NAV:") ->
                "Request coordinates, approve on the receiving phone, then confirm NAV distance + bearing appears."
            missionMessageCount() <= 0 && missionAckCount() <= 0 && missionMessageSentCount() <= 0 ->
                "Tap Send Message to Trusted Peer or Run Mission Demo, then export this tester log again."
            missionMessageSentCount() > 0 && missionAckCount() <= 0 ->
                "Message sent. Keep both phones awake until ACK confirms, or run Mission Demo for full ACK proof."
            else ->
                "Ready for the next field test: distance, relay, or 3-phone checklist."
        }
    }


    private fun fieldTestSessionStatus(): String {
        return when {
            state.fieldTestRunning -> "Running"
            state.fieldTestStartedAt != null && state.fieldTestEndedAt != null -> "Completed"
            state.fieldTestStartedAt != null -> "Started"
            else -> "Not started"
        }
    }

    fun buildTesterLog(): String {
        refreshMissionAssistantUiState()

        val identity = state.identity ?: DeviceIdProvider.getIdentity(appContext)

        val radioSnapshot = nearbyRadioStatus.value
        val recentTasks = state.tasks.take(12).joinToString("\n") { task ->
            "- ${task.taskType} · ${task.status} · latency=${task.latencyMs ?: "n/a"}ms · result=${task.result ?: "pending"}"
        }.ifBlank {
            "- No tasks recorded"
        }

        val recentEvents = state.eventLog.take(20).joinToString("\n") { event ->
            "- $event"
        }.ifBlank {
            "- No events recorded"
        }

        val recentDebug = state.debugLines.takeLast(20).joinToString("\n") { line ->
            "- $line"
        }.ifBlank {
            "- No debug lines recorded"
        }

        val pendingCoordinateRequest = if (state.pendingCoordinateRequestLabel.isBlank()) {
            if (state.coordinateConsentDiagnosticLabel.isBlank()) {
                "None"
            } else {
                state.coordinateConsentDiagnosticLabel
            }
        } else if (!isValidCoordinateRequestTaskId(state.pendingCoordinateRequestTaskId)) {
            "Invalid coordinate request · missing task id"
        } else {
            "${state.pendingCoordinateRequestLabel} · task=${state.pendingCoordinateRequestTaskId}"
        }

        return """
StormOS TESTER LOG
====================

BUILD
-----
Build: ${state.buildLabel}
Application: ${BuildConfig.APPLICATION_ID} (${BuildConfig.BUILD_TYPE})
Protocol: ${state.protocolLabel}
Generated: ${System.currentTimeMillis()}

DEVICE
------
Name: ${identity.displayName}
Node ID: ${identity.nodeId}
Model: ${identity.modelName}
Role: ${identity.role}

NEARBY
------
${radioSnapshot.description()}
Discovery sightings this session (includes repeats): ${radioSnapshot.sightings}
Latest connection event: ${radioSnapshot.lastConnectionEvent ?: "None this session"}
Field service startup error: ${radioSnapshot.fieldServiceError ?: "None reported"}
Connected Field phones: ${state.peerCount}

TEST VERDICT
------------
Overall: ${testerReadinessVerdict()}
Reason: ${testerReadinessReason()}

Readiness:
- Trust: ${testerTrustReadinessLine()}
- Encryption: ${state.encryptionModeLabel}
- Navigation: ${testerCoordinateReadinessLine()}
- Messages: ${testerMessageReadinessLine()}
- ACK policy: ${missionAckPolicyStatusLine()}
- Relay: ${relayTestVerdict()}
- Mission: ${testerMissionReadinessLine()}

Tester action:
${testerActionLine()}

${directMessageAckProofBlock()}

${searchRescueMessageProofBlock()}

${missionAssistantBlock()}

${androidCapabilityReadinessBlock()}

${localAiPrivateMemoryReadinessBlock()}

${operatingLayerDashboardBlock()}

${investorDemoModeBlock()}

${alpha8LaunchChecklistBlock()}

${alpha8InvestorDemoOperatingLayerBlock()}

${staleRouteRecoveryGuidanceBlock()}

ALPHA ROADMAP
-------------
Historical Alpha milestones:
Alpha 6.4b: Coordinate proof audit
Alpha 6.5: Proof dashboard polish
Alpha 7.0: Mission Assistant foundation
Alpha 7.1: Android capability readiness
Alpha 8.0: Investor/demo operating layer
Alpha 8.5: Spatial Mesh report model
Alpha 9.0: Camera / ARCore / sensor readiness checks
Alpha 10.0: Local spatial scan prototype

SPATIAL MESH
------------
Status: Planned / readiness stub only
Camera access: Not enabled
Depth support: Not checked
ARCore depth: Planned
Motion sensors: Planned
Local scan mode: Planned
Shared mesh map: Planned
Privacy mode: Local-only
Mission use: Future — indoor search, peer positioning, obstacle/hazard notes
Transport: Future reports will ride on existing trusted mesh / mission layer
Safety: Not active in this build

StormOS Spatial Mesh is planned as an additive layer above trusted routes, coordinate consent, mission ACK, and relay proof. It will eventually allow trusted devices to contribute local sensor observations into a private mission map without cloud infrastructure.

DRONE / ROBOTICS BRIDGE
-----------------------
Status: Planned / structured roadmap layer
Mission adapter: Planned
Robot/drone peer identity: Planned
Command safety: Human-approved only
Telemetry bridge: Planned
Spatial Mesh integration: Planned
Transport: Future adapters will ride on existing trusted mesh / mission layer
Safety: Not active in this build

Drone / Robotics Bridge is planned as an additive layer above trusted routes, mission groups, ACK proof, relay proof, and Spatial Mesh. It is intended for future human-approved mission adapters, telemetry reports, and robot/drone participation in the same private field network. It is not active in this build.

VEHICLE / CONVOY LAYER
----------------------
Status: Planned / readiness preview only
Vehicle node: Future Android phone mounted in vehicle can act as a powered trusted mobile node
Convoy mode: Planned — peer spacing, route health, ACK visibility, and relay awareness
Car display: Planned — passive Android Auto / car display companion surface
External power: Vehicle power can extend field runtime for trusted mesh devices
Mobile relay: Planned — vehicle-carried phones may strengthen route coverage
Drone handoff: Future bridge between convoy nodes and elevated relay coordination
Driver safety: Read-only / advisory only
Policy: No vehicle control, no driving automation, no unsafe commands
Safety: Not active in this build

Vehicle / Convoy Layer is planned as an additive layer above trusted routes, route health, NAV proof, ACK proof, and relay proof. It is intended to help field teams understand powered mobile-node readiness, convoy spacing signals, and passive car-display awareness without controlling vehicles or replacing human judgment.

TRICORDER / RADAR PREVIEW
-------------------------
Tricorder status: ${tricorderExportStatus(state)}
Tricorder reason: ${tricorderExportReason(state)}
BLE scanner: ${state.seekBleScannerLabel}
BLE contacts: ${state.seekBleContactCount}
SEEK mode: ${state.seekModeLabel}
SEEK summary: ${state.seekSummary}
Peer radar: ${peerRadarExportStatus(state)}
Radar lock: ${peerRadarExportLock(state)}
Visible peers: ${state.peerCount}
Trusted peer: ${state.trustedPeerLabel.ifBlank { "None" }}
Route ready: ${state.taskRouteReady}
Navigation: ${state.lastPeerCoordinateNavigationSummary}
Distance: ${state.lastPeerCoordinateDistanceLabel}
Bearing: ${state.lastPeerCoordinateBearingLabel}
Freshness: ${state.lastPeerCoordinateFreshnessLabel}
Relay forwards: ${state.relayForwardCount}
Policy: Preview only · no map/camera/lidar/sensor activation

LOCAL SPATIAL SCAN
------------------
Status: ${localSpatialScanExportStatus(state)}
Reason: ${localSpatialScanExportReason(state)}
Camera: Not enabled
Depth: Device-dependent / not checked
ARCore: Planned / not active
Motion sensors: Planned / readiness only
Local scan mode: Preview only
Shared mesh map: Planned / not active
Policy: No camera, AR, lidar, or sensor activation in this build

ALPHA 3 RELIABILITY POLICY
--------------------------
ACK policy: ${missionAckPolicyStatusLine()}
ACK next action: ${missionAckNextActionLine()}
Peer tier: ${currentPeerTrustTier().name}
Health route: ${routePolicyStatusLine(PayloadSensitivity.HEALTH)}
Mission route: ${routePolicyStatusLine(PayloadSensitivity.MISSION)}
Coordinate route: ${routePolicyStatusLine(PayloadSensitivity.COORDINATE)}
Relay control route: ${routePolicyStatusLine(PayloadSensitivity.RELAY_CONTROL)}
Relay trust surface: ${relayTrustSurfaceSummary()}
Retry evaluation: use Evaluate ACK Retry Path button to log MISSION_ACK_RETRY_EVALUATED

MISSION LAYER
-------------
Mission mode: ${state.missionModeLabel}
Infrastructure: ${state.infrastructureLabel}
Mission summary: ${state.missionSummary}
Mission alert: ${state.missionAlertLabel}
Mission group: ${state.missionGroupLabel}
Mission group expires: ${state.missionGroupExpiresAt ?: "None"}
Relay forwards: ${state.relayForwardCount}
Relay events: ${relayEventCount()}
Relay candidates: ${relayCandidateCount()}
Relay skipped: ${relaySkippedCount()}
Relay verdict: ${relayTestVerdict()}
Relay trust surface: ${relayTrustSurfaceSummary()}
Last relay: ${state.lastRelayLabel}
SEEK mode: ${state.seekModeLabel}
SEEK summary: ${state.seekSummary}
Distress beacon: ${state.distressBeaconLabel}
Rescue flag: ${state.rescueFlagLabel}
Last distress signal: ${state.lastDistressSignalLabel}
Last distress signal at: ${state.lastDistressSignalAt ?: "None"}
SEEK contact: ${state.seekContactLabel}
SEEK RSSI: ${state.seekContactRssiLabel}
SEEK confidence: ${state.seekContactConfidenceLabel}
SEEK last seen: ${state.seekContactLastSeenAt ?: "None"}
BLE scanner: ${state.seekBleScannerLabel}
BLE contact count: ${state.seekBleContactCount}
SEEK broadcasts: ${state.seekContactBroadcastCount}
Last SEEK broadcast: ${state.lastSeekBroadcastLabel}
Mission readiness: ${state.missionReadinessScore}/100 · ${state.missionReadinessLabel}
Readiness breakdown: ${state.missionReadinessBreakdown}
Recommended action: ${state.missionRecommendedAction}
Trusted peer: ${state.trustedPeerLabel.ifBlank { "Untrusted" }}
Selected peer: ${state.selectedPeerLabel.ifBlank { "None" }}
Peer freshness: ${state.peerFreshnessLabel}
Route ready: ${state.taskRouteReady}
Pairing: ${state.keyModeLabel}
Encryption: ${state.encryptionModeLabel}
Pending coordinate request: $pendingCoordinateRequest

${peerRoleAuditBlock()}

NFC MISSION TAG
---------------
Status: ${state.lastNfcTagSummary}
Type: ${state.lastNfcTagType}
ID: ${state.lastNfcTagId}
Label: ${state.lastNfcTagLabel}
Mission: ${state.lastNfcTagMission}
Scanned: ${state.lastNfcTagScannedAt ?: "None"}
Raw: ${state.lastNfcTagRaw.ifBlank { "None" }}

NAVIGATION FIX
--------------
Navigation: ${state.lastPeerCoordinateNavigationSummary}
Peer coordinates: ${state.lastPeerCoordinateLabel}
Distance: ${state.lastPeerCoordinateDistanceLabel}
Bearing: ${state.lastPeerCoordinateBearingLabel}
Peer fix age: ${state.lastPeerCoordinateFixAgeLabel}
Fix quality: ${state.lastPeerCoordinateQualityLabel}
Accuracy: ${state.lastPeerCoordinateAccuracyLabel}
Confidence: ${state.lastPeerCoordinateConfidenceLabel}
Received at: ${state.lastPeerCoordinateReceivedAt ?: "None"}

LOCAL LOCATION READINESS
------------------------
Readiness: ${state.localLocationReadinessLabel}
Fix: ${state.localLocationFixLabel}
Accuracy: ${state.localLocationAccuracyLabel}
Age: ${state.localLocationAgeLabel}

FIELD TEST SESSION
------------------
Session: ${fieldTestSessionStatus()}
Started: ${state.fieldTestStartedAt ?: "Not started"}
Ended: ${state.fieldTestEndedAt ?: "Not ended"}
Checklist: ${if (state.fieldTestChecklistRunning) "${state.fieldTestChecklistStep}/${state.fieldTestChecklistTotal} running" else "Ready"}
Checks: ${state.fieldTestCheckCount}
Distance marker: ${state.fieldTestDistanceLabel}
Range probe: ${if (state.rangeProbeRunning) "running" else if (state.rangeProbeSent > 0) "ended" else "not run"}
Checks attempted: ${state.rangeProbeSent}/${state.rangeProbeTotal}
Transport submissions: ${state.rangeProbeSubmitted}
Matching successful replies: ${state.rangeProbeReturnedIds.size}
Returned task IDs: ${state.rangeProbeReturnedIds.joinToString().ifEmpty { "None" }}
Replying node: ${currentProbe?.responder ?: "None"}
Expected peer label: ${currentProbe?.expectedLabel ?: "Unavailable"}
Physical separation: not measured by the probe
Environment: ${state.fieldTestEnvironment}
Mission messages: ${missionMessageCount()}
Mission ACKs: ${missionAckCount()}
Mission ACK policy: ${missionAckPolicyStatusLine()}
Mission ACK next action: ${missionAckNextActionLine()}
Mission ACK timeouts: ${missionAckTimeoutCount()}
Coordinate proof: ${coordinateNavigationProofLine()}
Coordinate request proof: ${coordinateRequestProofLine()}
Coordinate consent proof: ${coordinateConsentProofLine()}
Coordinate share sent proof: ${coordinateShareSentProofLine()}
Coordinate decrypt proof: ${coordinateDecryptProofLine()}
Coordinate navigation proof: ${coordinateNavigationProofLine()}
Coordinate fixes: ${coordinateFixCount()}
Coordinate denied: ${coordinateDeniedCount()}
Coordinate unavailable: ${coordinateUnavailableCount()}

FIELD TEST METRICS
------------------
Session started: ${state.fieldMetricsSessionStartedAt ?: "Not started"}
Session duration: ${state.fieldMetricsSessionDurationLabel}
Battery start: ${state.fieldMetricsBatteryStartPercent?.let { "$it%" } ?: "Unknown"}
Battery current: ${state.fieldMetricsBatteryCurrentPercent?.let { "$it%" } ?: "Unknown"}
Battery drain: ${state.fieldMetricsBatteryDrainLabel}
Task completed: ${completedTaskCount()}
Task failed: ${failedTaskCount()}
Task pending: ${pendingTaskCount()}
Timeouts: ${state.tasks.count { it.result?.contains("Timed out", ignoreCase = true) == true }}
Average latency: ${averageLatencyMs()?.let { "${it}ms" } ?: "n/a"}
Relay forwards: ${state.relayForwardCount}
Relay events: ${relayEventCount()}
Relay candidates: ${relayCandidateCount()}
Relay skipped: ${relaySkippedCount()}
Relay verdict: ${relayTestVerdict()}
BLE contacts: ${state.seekBleContactCount}
SEEK broadcasts: ${state.seekContactBroadcastCount}
Local location readiness: ${state.localLocationReadinessLabel}
Mission group: ${state.missionGroupLabel}

MESH SUMMARY
------------
Peer count: ${state.peerCount}
Compatibility: ${state.compatibilityStatus}
Peer protocol: ${state.peerProtocolVersion}
Peer supported tasks: ${state.peerSupportedTasks}
Completed tasks: ${completedTaskCount()}
Failed tasks: ${failedTaskCount()}
Pending tasks: ${pendingTaskCount()}
Average latency: ${averageLatencyMs()?.let { "${it}ms" } ?: "n/a"}

AI
--
Summary: ${state.aiSummary}
Recommended action: ${testerFriendlyAiAction(state.aiRecommendedAction)}
Confidence: ${(state.aiConfidence * 100).toInt()}%
Health score: ${state.aiHealthScore}/100

RECENT TASKS
------------
$recentTasks

EVENT LOG
---------
$recentEvents

DEBUG
-----
$recentDebug
""".trimIndent()
    }

    private fun logEvent(message: String) {


        val auditEntry = missionAuditLog.record(message)


        val auditedLine = "$message · audit=${auditEntry.hash.take(12)}"



        state = state.copy(


            eventLog = listOf(auditedLine) + state.eventLog.take(79)


        )


    }

    private fun appendDebug(line: String) {
        markCoordinateRequestPendingFromMeshStatus(line)
        val updated = (state.debugLines + line).takeLast(30)
        state = state.copy(debugLines = updated)
    }
}
