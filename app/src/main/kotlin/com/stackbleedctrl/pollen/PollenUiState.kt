package com.stackbleedctrl.pollen

import com.stackbleedctrl.pollen.identity.DeviceIdentity
import com.stackbleedctrl.pollen.tasks.AlphaTaskState
import com.stackbleedctrl.pollen.version.PollenBuildInfo

internal const val NEARBY_DISCOVERY_ACTION = "Check Nearby discovery on both phones"

enum class HudMode {
    COMMAND,
    MAP,
    RADAR,
    ANALYTICS,
    TRICORDER,
    VEHICLE
}

data class PollenUiState(
    val hudMode: HudMode = HudMode.COMMAND,
    val lastIntent: String = "",
    val lastDecision: String = "Waiting",
    val meshStatus: String = "Idle",
    val peerCount: Int = 0,
    val debugLines: List<String> = emptyList(),

    val lastPeerLabel: String = "",
    val trustedPeerLabel: String = "",

    val selectedPeerLabel: String = "",
    val selectedPeerVerificationCode: String = "",
    val selectedPeerLastSeenMs: Long? = null,
    val peerFreshnessLabel: String = "No peer",
    val taskRouteReady: Boolean = false,
    val keyModeLabel: String = "Unpaired",
    val encryptionModeLabel: String = "Alpha fallback",

    val missionModeLabel: String = "OFFLINE_READY",
    val infrastructureLabel: String = "Not required",
    val missionSummary: String = "Ready for infrastructureless operation",
    val missionAlertLabel: String = "None",
    val missionReadinessScore: Int = 25,
    val missionReadinessLabel: String = "Offline ready",
    val missionReadinessBreakdown: String = "Peer=no · Route=no · Trust=no · Key=no · Nav=no",
    val missionRecommendedAction: String = NEARBY_DISCOVERY_ACTION,

    val missionGroupId: String = "",
    val missionGroupLabel: String = "No active mission group",
    val missionGroupExpiresAt: Long? = null,
    val missionGroupActive: Boolean = false,

    val relayForwardCount: Int = 0,
    val lastRelayLabel: String = "No relay activity",

    val seekModeLabel: String = "Ready",
    val seekSummary: String = "Device-presence search foundation inactive",
    val distressBeaconLabel: String = "Inactive",
    val rescueFlagLabel: String = "Inactive",
    val lastDistressSignalLabel: String = "None",
    val lastDistressSignalAt: Long? = null,

    val seekContactLabel: String = "No contact",
    val seekContactRssiLabel: String = "Unknown",
    val seekContactConfidenceLabel: String = "Unknown",
    val seekContactLastSeenAt: Long? = null,
    val seekBleScannerLabel: String = "Stopped",
    val seekBleContactCount: Int = 0,
    val seekContactBroadcastCount: Int = 0,
    val lastSeekBroadcastLabel: String = "No SEEK reports broadcast",

    val receivedMissionMessageId: String = "",
    val receivedMissionSenderLabel: String = "",
    val receivedMissionMessageBody: String = "",
    val fieldExchangeStatus: String = "",
    val pendingCoordinateRequestLabel: String = "",
    val pendingCoordinateRequestTaskId: String = "",
    val pendingCoordinateRequestAt: Long? = null,
    val coordinateConsentDiagnosticLabel: String = "",
    val activeSendChannelReady: Boolean = false,
    val activeSendChannelLabel: String = "No active send channel confirmed",

    val lastPeerCoordinateLabel: String = "None",
    val lastPeerCoordinateDistanceLabel: String = "Unknown",
    val lastPeerCoordinateBearingLabel: String = "Unknown",
    val lastPeerCoordinateFreshnessLabel: String = "No coordinate fix",
    val lastPeerCoordinateFixAgeLabel: String = "Unknown",
    val lastPeerCoordinateQualityLabel: String = "No fix",
    val lastPeerCoordinateAccuracyLabel: String = "Unknown",
    val lastPeerCoordinateConfidenceLabel: String = "Unknown",
    val lastPeerCoordinateNavigationSummary: String = "No peer navigation fix",
    val lastPeerCoordinateReceivedAt: Long? = null,

    val localLocationReadinessLabel: String = "Unknown",
    val localLocationFixLabel: String = "No local fix checked",
    val localLocationAccuracyLabel: String = "Unknown",
    val localLocationAgeLabel: String = "Unknown",

    val fieldMetricsSessionStartedAt: Long? = null,
    val fieldMetricsBatteryStartPercent: Int? = null,
    val fieldMetricsBatteryCurrentPercent: Int? = null,
    val fieldMetricsBatteryDrainLabel: String = "Unknown",
    val fieldMetricsSessionDurationLabel: String = "Not started",

    val aiSummary: String = "AI waiting for mesh events",
    val aiRecommendedAction: String = "OBSERVE",
    val aiConfidence: Float = 0f,
    val aiHealthScore: Int = 60,

    val peerProtocolVersion: String = "Unknown",
    val peerSupportedTasks: String = "Unknown",
    val compatibilityStatus: String = "Not checked",

    val demoSequenceRunning: Boolean = false,
    val demoSequenceStep: Int = 0,
    val demoSequenceTotal: Int = 5,

    val missionDemoRunning: Boolean = false,
    val missionDemoStep: Int = 0,
    val missionDemoTotal: Int = 5,

    val peerCapabilitySummary: String = "Peer capability not checked",
    val recommendedSafeTask: String = "WAIT_FOR_PEER",

    val alphaVerifyRunning: Boolean = false,
    val alphaVerifyStep: Int = 0,
    val alphaVerifyTotal: Int = 6,

    val fieldTestRunning: Boolean = false,
    val fieldTestStartedAt: Long? = null,
    val fieldTestEndedAt: Long? = null,
    val fieldTestCheckCount: Int = 0,
    val fieldTestDistanceLabel: String = "Unmarked",
    val fieldTestEnvironment: String = "Indoor/outdoor",
    val fieldTestChecklistRunning: Boolean = false,
    val fieldTestChecklistStep: Int = 0,
    val fieldTestChecklistTotal: Int = 5,

    val connectionStartedAt: Long? = null,
    val lastDisconnectedAt: Long? = null,
    val lastReconnectedAt: Long? = null,
    val reconnectCount: Int = 0,

    val connectionStabilityScore: Int = 60,
    val connectionStabilityLabel: String = "Not sampled",
    val peerFreshnessScore: Int = 0,
    val peerFreshnessStatusLabel: String = "No peer freshness sample",
    val longestDisconnectLabel: String = "Unknown",
    val lastConnectionStabilitySampleAt: Long? = null,

    val routeDecisionHistory: List<String> = emptyList(),

    val missionAckRetryCount: Int = 0,
    val missionAckRetryLimit: Int = 2,
    val missionAckRetryStatusLabel: String = "Controlled ACK retry idle",
    val missionAckLastPendingAt: Long? = null,
    val missionAckLastRetryAt: Long? = null,
    val missionAckRetryCooldownMs: Long = 15000L,
    val missionAckLastSendSessionKeyLabel: String = "No mission send session",

    val pathAttestationStatusLabel: String = "Path attestation planned",
    val sessionKeyRotationStatusLabel: String = "Session key rotation planned",
    val pathReceiptPolicyLabel: String = "Path receipts planned",
    val relayHopAttestationPolicyLabel: String = "Relay hop attestation planned",

    val sessionKeyRotationCount: Int = 0,
    val sessionKeyRotationLastAt: Long? = null,
    val currentSessionKeyLabel: String = "Session key not rotated",

    val pathAttestationReceiptCount: Int = 0,
    val lastPathAttestationReceiptLabel: String = "No path receipt generated",
    val pathAttestationReceiptHistory: List<String> = emptyList(),

    val trustedRerouteStatusLabel: String = "Trusted re-route idle",
    val trustedRerouteAttemptCount: Int = 0,
    val trustedRerouteLastAt: Long? = null,
    val trustedRerouteLastBandLabel: String = "No relay score",
    val trustedRerouteLastDecisionLabel: String = "Not evaluated",

    val buildLabel: String = PollenBuildInfo.APP_VERSION_LABEL,
    val missionAssistantStatusLabel: String = "Advisory only — human remains in control",
    val missionAssistantConfidenceLabel: String = "Low",
    val missionAssistantSummaryLabel: String = "Waiting for field data",
    val missionAssistantActionLabel: String = "Open the Field console on both phones and confirm the peer you trust",
    val droneRoboticsBridgeLabel: String = "Planned / inactive",

    val transportCapabilitySummary: String = "No transport capability scan yet",
    val preferredTransportLabel: String = "Nearby Mesh",
    val transportUpgradePolicyLabel: String = "Readiness only · no automatic switching",
    val lastNfcTagSummary: String = "No NFC mission tag scanned",
    val lastNfcTagType: String = "None",
    val lastNfcTagId: String = "None",
    val lastNfcTagLabel: String = "None",
    val lastNfcTagMission: String = "None",
    val lastNfcTagRaw: String = "",
    val lastNfcTagScannedAt: Long? = null,
    val protocolLabel: String = PollenBuildInfo.PROTOCOL_VERSION,

    val identity: DeviceIdentity? = null,
    val tasks: List<AlphaTaskState> = emptyList(),
    val eventLog: List<String> = emptyList(),

    val fullTestRunning: Boolean = false,
    val fullTestStartedAt: Long? = null,
    val fullTestCompletedAt: Long? = null,

    val rangeProbeRunning: Boolean = false,
    val rangeProbeSent: Int = 0,
    val rangeProbeTotal: Int = 12,
    val rangeProbeSubmitted: Int = 0,
    val rangeProbeReturnedIds: List<String> = emptyList()
)