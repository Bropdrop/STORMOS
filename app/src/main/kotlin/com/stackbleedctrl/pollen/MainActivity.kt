package com.stackbleedctrl.pollen

import android.Manifest
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import android.content.pm.PackageManager
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import com.stackbleedctrl.pollen.storm.StormViewModel
import com.stackbleedctrl.pollen.storm.ui.StormAction
import com.stackbleedctrl.pollen.storm.ui.StormScreen
import com.stackbleedctrl.pollen.storm.ui.StormNearbyStatus
import com.stackbleedctrl.pollen.storm.ui.toStormNearbyStatus
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.stackbleedctrl.pollen.oslayer.PollenBrainService
import com.stackbleedctrl.pollen.tasks.TaskStatus
import com.stackbleedctrl.pollen.ui.PollenConsoleScreen
import dagger.hilt.android.AndroidEntryPoint

internal fun emergencyDialIntent(): Intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "911", null))

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val storm: StormViewModel by viewModels()
    private var foreground by mutableStateOf(false)
    private var fieldRequested by mutableStateOf(false)
    private var fieldPermissionMissing by mutableStateOf(false)
    private var fieldStartupError by mutableStateOf<String?>(null)
    private var fieldStartRequested = false
    private var residentPaused = false
    private var permissionPrompted = false
    private var permissionPending = false

    private val nearbyPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionPending = false
        startRequestedNearby(prompt = false)
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun residentAction(action: StormAction) {
        when (action) {
            StormAction.StartDiscovery -> {
                residentPaused = false
                startRequestedNearby(prompt = true, retry = true)
            }
            StormAction.StopDiscovery, StormAction.Disable -> {
                residentPaused = true
                storm.act(action)
            }
            StormAction.Enable -> {
                residentPaused = false
                permissionPrompted = false
                storm.act(action)
            }
            else -> storm.act(action)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        fieldRequested = NearbyStartup.fieldEnabled(this)
        residentPaused = savedInstanceState?.getBoolean("nearby_resident_paused") ?: false
        permissionPrompted = savedInstanceState?.getBoolean("nearby_permission_prompted") ?: false

        vm.dashboardInitialized()
        handleNfcIntent(intent)

        setContent {
            var inStorm by rememberSaveable {
                mutableStateOf(intent?.action !in setOf(NfcAdapter.ACTION_NDEF_DISCOVERED, NfcAdapter.ACTION_TAG_DISCOVERED))
            }
            var emergencyFromField by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(foreground, storm.state.enabled, fieldRequested) {
                if (foreground) startRequestedNearby(prompt = !permissionPrompted)
            }
            LaunchedEffect(foreground, inStorm) {
                if (foreground && !inStorm && !getSharedPreferences("field_nearby", MODE_PRIVATE).contains("enabled")) {
                    enableFieldDiscovery()
                }
            }
            if (inStorm || emergencyFromField) {
                StormScreen(storm.state, ::residentAction,
                    onBack = { if (emergencyFromField) emergencyFromField = false else finish() },
                    onFieldConsole = {
                        emergencyFromField = false
                        inStorm = false
                        // First entry opts into automatic Field startup. A saved pause is respected.
                        if (!getSharedPreferences("field_nearby", MODE_PRIVATE).contains("enabled")) {
                            enableFieldDiscovery()
                        }
                    },
                    onDial911 = ::open911Dialler,
                    openEmergencyInitially = emergencyFromField
                )
                return@setContent
            }
            BackHandler { inStorm = true }
            val radioStatus by vm.nearbyRadioStatus.collectAsState()
            val uiState = vm.state
            val completedCount = uiState.tasks.count { it.status == TaskStatus.COMPLETED }
            val failedCount = uiState.tasks.count { it.status == TaskStatus.FAILED }
            val pendingCount = uiState.tasks.count { it.status == TaskStatus.PENDING }
            val averageLatencyMs = uiState.tasks
                .mapNotNull { it.latencyMs }
                .filter { it >= 0L }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.toLong()

            PollenConsoleScreen(
                onApprovePhone = vm::trustSelectedPeer,
                selectedPeerVerificationCode = uiState.selectedPeerVerificationCode,
                receivedMissionMessageId = uiState.receivedMissionMessageId,
                receivedMissionSenderLabel = uiState.receivedMissionSenderLabel,
                receivedMissionMessageBody = uiState.receivedMissionMessageBody,
                fieldExchangeStatus = uiState.fieldExchangeStatus,
                onStormMode = { inStorm = true },
                onEmergency = { emergencyFromField = true },
                fieldDiscoveryRequested = fieldRequested,
                fieldNearbyStatus = when {
                    !fieldRequested -> StormNearbyStatus.OFF
                    fieldPermissionMissing -> StormNearbyStatus.PERMISSION_REQUIRED
                    fieldStartupError != null || radioStatus.fieldServiceError != null -> StormNearbyStatus.FAILED
                    else -> radioStatus.toStormNearbyStatus()
                },
                fieldNearbyError = fieldStartupError ?: radioStatus.fieldServiceError
                    ?: radioStatus.takeIf { it.failureReason != null }?.description(),
                onPauseNearby = ::pauseFieldDiscovery,
                connected = uiState.peerCount > 0,
                peerCount = uiState.peerCount,
                selectedPeerLabel = uiState.selectedPeerLabel,
                peerFreshnessLabel = uiState.peerFreshnessLabel,
                taskRouteReady = uiState.taskRouteReady,
                keyModeLabel = uiState.keyModeLabel,
                encryptionModeLabel = uiState.encryptionModeLabel,
                missionModeLabel = uiState.missionModeLabel,
                infrastructureLabel = uiState.infrastructureLabel,
                missionSummary = uiState.missionSummary,
                missionAlertLabel = uiState.missionAlertLabel,
                missionReadinessScore = uiState.missionReadinessScore,
                missionReadinessLabel = uiState.missionReadinessLabel,
                missionReadinessBreakdown = uiState.missionReadinessBreakdown,
                missionRecommendedAction = uiState.missionRecommendedAction,
                missionGroupLabel = uiState.missionGroupLabel,
                missionGroupActive = uiState.missionGroupActive,
                relayForwardCount = uiState.relayForwardCount,
                lastRelayLabel = uiState.lastRelayLabel,
                seekModeLabel = uiState.seekModeLabel,
                seekSummary = uiState.seekSummary,
                distressBeaconLabel = uiState.distressBeaconLabel,
                rescueFlagLabel = uiState.rescueFlagLabel,
                lastDistressSignalLabel = uiState.lastDistressSignalLabel,
                lastDistressSignalAt = uiState.lastDistressSignalAt,
                seekContactLabel = uiState.seekContactLabel,
                seekContactRssiLabel = uiState.seekContactRssiLabel,
                seekContactConfidenceLabel = uiState.seekContactConfidenceLabel,
                seekContactLastSeenAt = uiState.seekContactLastSeenAt,
                seekBleScannerLabel = uiState.seekBleScannerLabel,
                seekBleContactCount = uiState.seekBleContactCount,
                seekContactBroadcastCount = uiState.seekContactBroadcastCount,
                lastSeekBroadcastLabel = uiState.lastSeekBroadcastLabel,
                pendingCoordinateRequestLabel = uiState.pendingCoordinateRequestLabel,
                pendingCoordinateRequestTaskId = uiState.pendingCoordinateRequestTaskId,
                pendingCoordinateRequestAt = uiState.pendingCoordinateRequestAt,
                coordinateConsentDiagnosticLabel = uiState.coordinateConsentDiagnosticLabel,
                activeSendChannelReady = uiState.activeSendChannelReady,
                activeSendChannelLabel = uiState.activeSendChannelLabel,
                lastPeerCoordinateLabel = uiState.lastPeerCoordinateLabel,
                lastPeerCoordinateDistanceLabel = uiState.lastPeerCoordinateDistanceLabel,
                lastPeerCoordinateBearingLabel = uiState.lastPeerCoordinateBearingLabel,
                lastPeerCoordinateFreshnessLabel = uiState.lastPeerCoordinateFreshnessLabel,
                lastPeerCoordinateFixAgeLabel = uiState.lastPeerCoordinateFixAgeLabel,
                lastPeerCoordinateQualityLabel = uiState.lastPeerCoordinateQualityLabel,
                lastPeerCoordinateAccuracyLabel = uiState.lastPeerCoordinateAccuracyLabel,
                lastPeerCoordinateConfidenceLabel = uiState.lastPeerCoordinateConfidenceLabel,
                lastPeerCoordinateNavigationSummary = uiState.lastPeerCoordinateNavigationSummary,
                lastPeerCoordinateReceivedAt = uiState.lastPeerCoordinateReceivedAt,
                localLocationReadinessLabel = uiState.localLocationReadinessLabel,
                localLocationFixLabel = uiState.localLocationFixLabel,
                localLocationAccuracyLabel = uiState.localLocationAccuracyLabel,
                localLocationAgeLabel = uiState.localLocationAgeLabel,
                lastNfcTagSummary = uiState.lastNfcTagSummary,
                lastNfcTagType = uiState.lastNfcTagType,
                lastNfcTagId = uiState.lastNfcTagId,
                lastNfcTagLabel = uiState.lastNfcTagLabel,
                lastNfcTagMission = uiState.lastNfcTagMission,
                lastNfcTagRaw = uiState.lastNfcTagRaw,
                lastNfcTagScannedAt = uiState.lastNfcTagScannedAt,
                fieldMetricsSessionDurationLabel = uiState.fieldMetricsSessionDurationLabel,
                fieldMetricsBatteryStartPercent = uiState.fieldMetricsBatteryStartPercent,
                fieldMetricsBatteryCurrentPercent = uiState.fieldMetricsBatteryCurrentPercent,
                fieldMetricsBatteryDrainLabel = uiState.fieldMetricsBatteryDrainLabel,
                lastIntent = uiState.lastIntent.ifBlank { "Mesh Health Check" },
                lastDecision = uiState.lastDecision,
                meshStatus = uiState.meshStatus,
                debugLines = uiState.debugLines,
                identity = uiState.identity,
                tasks = uiState.tasks,
                eventLog = uiState.eventLog,
                aiSummary = uiState.aiSummary,
                aiRecommendedAction = uiState.aiRecommendedAction,
                aiConfidence = uiState.aiConfidence,
                aiHealthScore = uiState.aiHealthScore,
                fullTestRunning = uiState.fullTestRunning,
                missionDemoRunning = uiState.missionDemoRunning,
                missionDemoStep = uiState.missionDemoStep,
                missionDemoTotal = uiState.missionDemoTotal,
                rangeProbeRunning = uiState.rangeProbeRunning,
                rangeProbeSent = uiState.rangeProbeSent,
                rangeProbeTotal = uiState.rangeProbeTotal,
                rangeProbeSubmitted = uiState.rangeProbeSubmitted,
                rangeProbeReturned = uiState.rangeProbeReturnedIds.size,
                averageLatencyMs = averageLatencyMs,
                completedCount = completedCount,
                failedCount = failedCount,
                pendingCount = pendingCount,
                buildLabel = uiState.buildLabel,
                protocolLabel = uiState.protocolLabel,
                trustedPeerLabel = uiState.trustedPeerLabel,
                peerProtocolVersion = uiState.peerProtocolVersion,
                peerSupportedTasks = uiState.peerSupportedTasks,
                compatibilityStatus = uiState.compatibilityStatus,
                demoSequenceRunning = uiState.demoSequenceRunning,
                demoSequenceStep = uiState.demoSequenceStep,
                demoSequenceTotal = uiState.demoSequenceTotal,
                peerCapabilitySummary = uiState.peerCapabilitySummary,
                recommendedSafeTask = uiState.recommendedSafeTask,
                alphaVerifyRunning = uiState.alphaVerifyRunning,
                alphaVerifyStep = uiState.alphaVerifyStep,
                alphaVerifyTotal = uiState.alphaVerifyTotal,
                fieldTestRunning = uiState.fieldTestRunning,
                fieldTestCheckCount = uiState.fieldTestCheckCount,
                fieldTestDistanceLabel = uiState.fieldTestDistanceLabel,
                fieldTestEnvironment = uiState.fieldTestEnvironment,
                fieldTestChecklistRunning = uiState.fieldTestChecklistRunning,
                fieldTestChecklistStep = uiState.fieldTestChecklistStep,
                fieldTestChecklistTotal = uiState.fieldTestChecklistTotal,
                connectionStartedAt = uiState.connectionStartedAt,
                lastDisconnectedAt = uiState.lastDisconnectedAt,
                lastReconnectedAt = uiState.lastReconnectedAt,
                reconnectCount = uiState.reconnectCount,
                onStartBrain = ::enableFieldDiscovery,
                onRunIntent = {
                    vm.submitIntent("Mesh Health Check")
                },
                onMeshPing = vm::meshPing,
                onRefreshTrustedRoute = vm::refreshTrustedRoute,
                onAlphaTask = vm::sendAlphaTask,
                onSendMissionMessage = vm::sendMissionMessagePreset,
                onSendMissionAck = { vm.sendMissionAckPreset("ACK received") },
                onEvaluateMissionAckRetryPath = vm::evaluateMissionAckRetryPath,
                onRunControlledMissionAckRetry = vm::runControlledMissionAckRetry,
                onEvaluatePathAttestationPlan = vm::evaluatePathAttestationPlan,
                onRotateSessionScopedKey = vm::rotateSessionScopedKey,
                onGeneratePathAttestationReceipt = vm::generatePathAttestationReceipt,
                onEvaluateTrustedRerouteAfterAckTimeout = vm::evaluateTrustedRerouteAfterAckTimeout,
                onSampleBatteryAndConnectionStability = vm::sampleBatteryAndConnectionStability,
                onGenerateFieldAnalyticsExportV2 = vm::generateFieldAnalyticsExportV2,
                onRunTrustPolicyStressTest = vm::runTrustPolicyStressTest,
                onTrustSelectedPeer = vm::trustSelectedPeer,
                onClearTrustedPeer = vm::clearTrustedPeer,
                onExportLogs = ::shareTesterLog,
                onRunFullMeshTest = vm::runFullMeshTest,
                onRunMissionDemoSequence = vm::runMissionDemoSequence,
                onRunCompatibilityCheck = vm::runCompatibilityCheck,
                onRunDemoSequence = vm::runDemoSequence,
                onRunAlphaVerification = vm::runAlphaVerification,
                onStartFieldTest = vm::startFieldTest,
                onMarkFieldDistanceCheck = vm::markFieldDistanceCheck,
                onEndFieldTest = vm::endFieldTest,
                onRunFieldTestChecklist = vm::runFieldTestChecklist,
                onRunRelayFoundationTest = vm::runRelayFoundationTest,
                onRunRangeProbe = vm::runRangeProbe,
                onSharePendingCoordinates = { vm.shareCoordinatesForPendingRequest(uiState.pendingCoordinateRequestTaskId) },
                onDenyCoordinateRequest = { vm.denyPendingCoordinateRequest(uiState.pendingCoordinateRequestTaskId) },
                onRefreshLocalLocationReadiness = vm::refreshLocalLocationReadiness,
                onStartFieldMetricsSession = vm::startFieldMetricsSession,
                onRefreshFieldMetrics = vm::refreshFieldMetrics,
                onStartEphemeralMissionGroup = vm::startEphemeralMissionGroup,
                onClearEphemeralMissionGroup = vm::clearEphemeralMissionGroup,
                onActivateSeekMode = vm::activateSeekMode,
                onActivateDistressBeacon = vm::activateDistressBeacon,
                onActivateRescueFlag = vm::activateRescueFlag,
                onSimulateSeekContact = vm::simulateSeekContact,
                onStartBleSeekScan = vm::startBleSeekScan,
                onStopBleSeekScan = vm::stopBleSeekScan,
                onClearSeekState = vm::clearSeekAndDistressState
            )
        }
    }

    private fun open911Dialler() {
        try {
            startActivity(emergencyDialIntent())
        } catch (_: ActivityNotFoundException) {
            showDiallerUnavailable()
        } catch (_: SecurityException) {
            showDiallerUnavailable()
        }
    }

    private fun showDiallerUnavailable() {
        Toast.makeText(this, R.string.sos_dialler_unavailable, Toast.LENGTH_LONG).show()
    }

    private fun shareTesterLog() {
        val logText = vm.buildTesterLog()

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.field_log_subject))
            putExtra(Intent.EXTRA_TEXT, logText)
        }

        startActivity(
            Intent.createChooser(
                sendIntent,
                getString(R.string.field_log_chooser)
            )
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNfcIntent(intent)
    }

    private fun handleNfcIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action != NfcAdapter.ACTION_NDEF_DISCOVERED &&
            action != NfcAdapter.ACTION_TAG_DISCOVERED
        ) {
            return
        }

        val payload = readNfcTextPayload(intent)
        vm.onNfcMissionTagScanned(payload)
    }

    @Suppress("DEPRECATION")
    private fun readNfcTextPayload(intent: Intent): String? {
        val rawMessages = intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
            ?: return null

        return rawMessages
            .mapNotNull { it as? NdefMessage }
            .flatMap { message -> message.records.toList() }
            .mapNotNull { record ->
                val payload = record.payload ?: return@mapNotNull null
                if (payload.isEmpty()) return@mapNotNull null

                val type = String(record.type ?: ByteArray(0), Charsets.UTF_8)

                if (type == "T" && payload.size > 1) {
                    val status = payload[0].toInt()
                    val langLength = status and 0x3F
                    val isUtf16 = (status and 0x80) != 0
                    val textStart = 1 + langLength
                    if (payload.size <= textStart) return@mapNotNull null
                    val charset = if (isUtf16) Charsets.UTF_16 else Charsets.UTF_8
                    String(payload, textStart, payload.size - textStart, charset).trim()
                } else {
                    String(payload, Charsets.UTF_8).trim()
                }
            }
            .firstOrNull { it.isNotBlank() }
    }

    override fun onResume() {
        super.onResume()
        foreground = true
    }

    override fun onPause() {
        foreground = false
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("nearby_resident_paused", residentPaused)
        outState.putBoolean("nearby_permission_prompted", permissionPrompted)
        super.onSaveInstanceState(outState)
    }

    private fun enableFieldDiscovery() {
        if (!NearbyStartup.setFieldEnabled(this, true)) {
            fieldStartupError = getString(R.string.nearby_preference_failed)
            return
        }
        fieldRequested = true
        startRequestedNearby(prompt = true, retry = true, fieldExtras = true)
    }

    private fun pauseFieldDiscovery() {
        if (!NearbyStartup.setFieldEnabled(this, false)) {
            fieldStartupError = getString(R.string.nearby_preference_failed)
            return
        }
        fieldRequested = false
        fieldStartRequested = false
        fieldStartupError = null
        stopService(Intent(this, PollenBrainService::class.java))
    }

    private fun startRequestedNearby(prompt: Boolean, retry: Boolean = false, fieldExtras: Boolean = false) {
        if (!foreground) return
        val residentWanted = storm.state.enabled && !residentPaused
        if (!residentWanted && !fieldRequested) return
        val missing = NearbyStartup.permissions().filterNot(::granted)
        fieldPermissionMissing = fieldRequested && missing.isNotEmpty()
        if (missing.isNotEmpty()) {
            if (residentWanted) storm.radioPermissionDenied()
            if (fieldRequested) {
                fieldStartRequested = false
                vm.permissionsDenied(missing.joinToString())
                stopService(Intent(this, PollenBrainService::class.java))
            }
        } else {
            if (residentWanted && (retry || !storm.state.sharingRequested)) storm.act(StormAction.StartDiscovery)
            if (fieldRequested && (retry || !fieldStartRequested)) {
                try {
                    vm.permissionsReady()
                    vm.startBrain()
                    ContextCompat.startForegroundService(this, Intent(this, PollenBrainService::class.java))
                    fieldStartRequested = true
                    fieldStartupError = null
                    vm.brainServiceStarted()
                } catch (error: RuntimeException) {
                    fieldStartupError = "${error.javaClass.simpleName}: ${error.message.orEmpty().take(160)}"
                }
            }
        }
        if (!prompt || permissionPending) return
        val permissions = NearbyStartup.permissions().toMutableList()
        if (fieldExtras) {
            permissions += Manifest.permission.ACCESS_COARSE_LOCATION
            permissions += Manifest.permission.ACCESS_FINE_LOCATION
            if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        }
        if (permissions.all(::granted)) return
        permissionPrompted = true
        permissionPending = true
        nearbyPermissions.launch(permissions.distinct().toTypedArray())
    }
}
