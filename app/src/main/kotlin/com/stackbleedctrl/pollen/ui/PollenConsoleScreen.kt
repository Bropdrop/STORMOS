package com.stackbleedctrl.pollen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.NEARBY_DISCOVERY_ACTION
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stackbleedctrl.pollen.identity.DeviceIdentity
import com.stackbleedctrl.pollen.tasks.AlphaTaskState
import com.stackbleedctrl.pollen.tasks.AlphaTaskType
import com.stackbleedctrl.pollen.storm.ui.StormNearbyStatus
import com.stackbleedctrl.pollen.storm.ui.labelRes

@Composable
fun ExportReadyFieldReportCard(
    buildLabel: String,
    protocolLabel: String,
    connected: Boolean,
    peerCount: Int,
    trustedPeerLabel: String,
    completedCount: Int,
    failedCount: Int,
    pendingCount: Int,
    averageLatencyMs: Long?,
    aiHealthScore: Int,
    missionModeLabel: String,
    missionSummary: String,
    seekModeLabel: String,
    distressBeaconLabel: String,
    rescueFlagLabel: String,
    onExportLogs: () -> Unit
) {
    val verdict = when {
        failedCount > 0 -> "REVIEW REQUIRED"
        connected && peerCount > 0 && trustedPeerLabel.isNotBlank() && completedCount > 0 -> "PASS"
        peerCount > 0 -> "PARTIAL PASS"
        else -> "NOT STARTED"
    }

    FieldPanel {
        SectionTitle("EXPORT-READY TESTER REPORT")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Verdict", verdict)
        InfoLine("Build", buildLabel)
        InfoLine("Protocol", protocolLabel)
        InfoLine("Peer discovery", if (peerCount > 0) "Peer visible · $peerCount" else "No peer visible")
        InfoLine("Connection", if (connected) "Connected" else "Searching")
        InfoLine("Trust", trustedPeerLabel.ifBlank { "Not confirmed" })
        InfoLine("Tasks", "Completed $completedCount · Failed $failedCount · Pending $pendingCount")
        InfoLine("Average latency", averageLatencyMs?.let { "${it}ms" } ?: "No sample")
        InfoLine("AI health", "$aiHealthScore/100 · ${aiHealthLabel(aiHealthScore)}")
        InfoLine("Mission mode", missionModeLabel)
        InfoLine("Mission summary", missionSummary)
        InfoLine("SEEK", seekModeLabel)
        InfoLine("Distress", distressBeaconLabel)
        InfoLine("Rescue", rescueFlagLabel)
        InfoLine("Proof", "Android off-grid coordination test using local peer task packets")

        Spacer(modifier = Modifier.height(10.dp))

        FieldButton(
            text = "Export Tester Log",
            modifier = Modifier.fillMaxWidth(),
            onClick = onExportLogs
        )
    }
}

@Composable
fun PhaseFieldChecklistCard(
    connected: Boolean,
    peerCount: Int,
    trustedPeerLabel: String,
    taskRouteReady: Boolean,
    completedCount: Int,
    failedCount: Int,
    missionGroupLabel: String,
    relayForwardCount: Int,
    aiHealthScore: Int,
    seekModeLabel: String,
    distressBeaconLabel: String,
    rescueFlagLabel: String
) {
    val phase2Pass = connected && peerCount > 0 && trustedPeerLabel.isNotBlank() && completedCount > 0
    val phase3Pass = !missionGroupLabel.contains("No active", ignoreCase = true) ||
        relayForwardCount > 0 ||
        taskRouteReady
    val phase4Pass = aiHealthScore > 0

    FieldPanel {
        SectionTitle("PHASE 2–4 FIELD CHECKLIST")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Phase 2 peer discovery", if (peerCount > 0) "PASS · peer visible" else "WAITING · no peer visible")
        InfoLine("Phase 2 trust", if (trustedPeerLabel.isNotBlank()) "PASS · trust confirmed" else "WAITING · confirm trust")
        InfoLine("Phase 2 task result", if (completedCount > 0) "PASS · $completedCount completed" else "WAITING · send Device Status or PING")
        InfoLine("Phase 2 status", if (phase2Pass) "PASS" else "INCOMPLETE")

        Spacer(modifier = Modifier.height(8.dp))

        InfoLine("Phase 3 route", if (taskRouteReady) "PASS · route ready" else "WAITING · route not fresh")
        InfoLine("Phase 3 mission group", if (!missionGroupLabel.contains("No active", ignoreCase = true)) "PASS · $missionGroupLabel" else "OPTIONAL · start mission group")
        InfoLine("Phase 3 relay", if (relayForwardCount > 0) "PASS · $relayForwardCount forwarded" else "READY · relay count 0")
        InfoLine("Phase 3 status", if (phase3Pass) "PASS / READY" else "INCOMPLETE")

        Spacer(modifier = Modifier.height(8.dp))

        InfoLine("Phase 4 AI health", "$aiHealthScore/100 · ${aiHealthLabel(aiHealthScore)}")
        InfoLine("Phase 4 SEEK", seekModeLabel)
        InfoLine("Phase 4 distress", distressBeaconLabel)
        InfoLine("Phase 4 rescue", rescueFlagLabel)
        InfoLine("Phase 4 status", if (phase4Pass) "PASS · AI reporting active" else "WAITING")

        Spacer(modifier = Modifier.height(8.dp))

        InfoLine(
            "Overall",
            when {
                failedCount > 0 -> "REVIEW · $failedCount failed task(s)"
                phase2Pass && phase3Pass && phase4Pass -> "PASS · Phase 2–4 demo path is active"
                phase2Pass -> "GOOD · Phase 2 works, continue Phase 3/4 tests"
                else -> "START · connect two phones and confirm trust"
            }
        )
    }
}

@Composable
fun FieldPeerCard(
    connected: Boolean,
    peerCount: Int,
    selectedPeerLabel: String,
    peerFreshnessLabel: String,
    trustedPeerLabel: String,
    taskRouteReady: Boolean,
    compatibilityStatus: String,
    recommendedSafeTask: String,
    lastPeerCoordinateNavigationSummary: String,
    lastPeerCoordinateDistanceLabel: String,
    lastPeerCoordinateBearingLabel: String,
    lastPeerCoordinateFreshnessLabel: String,
    completedCount: Int,
    failedCount: Int,
    pendingCount: Int
) {
    val peerStatus = when {
        peerCount <= 0 -> "No peer visible"
        connected -> "Peer link active"
        else -> "Peer seen · link refreshing"
    }

    val trustStatus = if (trustedPeerLabel.isNotBlank()) {
        "Trusted · $trustedPeerLabel"
    } else {
        "Untrusted · confirm before field tasks"
    }

    val taskStatus = when {
        failedCount > 0 -> "Review failed task(s)"
        pendingCount > 0 -> "$pendingCount pending task(s)"
        completedCount > 0 -> "$completedCount completed task(s)"
        else -> "No completed task yet"
    }

    FieldPanel {
        SectionTitle("FIELD PEER CARD")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Peer status", peerStatus)
        InfoLine("Selected peer", selectedPeerLabel.ifBlank { "No selected peer" })
        InfoLine("Trust", trustStatus)
        InfoLine("Last seen", peerFreshnessLabel)
        InfoLine("Route", if (taskRouteReady) "Ready for tasking" else "Waiting for route")
        InfoLine("Compatibility audit", compatibilityStatus)
        InfoLine("Safe task", recommendedSafeTask)
        InfoLine("Task history", taskStatus)
        InfoLine("Navigation", lastPeerCoordinateNavigationSummary)
        InfoLine("Distance", lastPeerCoordinateDistanceLabel)
        InfoLine("Bearing", lastPeerCoordinateBearingLabel)
        InfoLine("Coordinate age", lastPeerCoordinateFreshnessLabel)
    }
}

@Composable
fun TesterQuickStartCard(
    connected: Boolean,
    peerCount: Int,
    trustedPeerLabel: String,
    completedCount: Int,
    failedCount: Int,
    onStartBrain: () -> Unit,
    onTrustSelectedPeer: () -> Unit,
    onRefreshLocalLocationReadiness: () -> Unit,
    onSendMissionMessage: (String, String) -> Unit,
    onSendMissionAck: () -> Unit,
    onDeviceStatus: () -> Unit,
    onRequestCoordinates: () -> Unit,
    onExportLogs: () -> Unit
) {
    val currentStep = when {
        !connected || peerCount <= 0 -> "1 · Open the Field console on both phones and wait for a peer"
        trustedPeerLabel.isBlank() -> "2 · Tap Trust Selected Peer for the phone you recognize"
        completedCount <= 0 -> "3 · Send Message to Trusted Peer or Device Status"
        failedCount > 0 -> "4 · Review failed task and move devices closer"
        else -> "PASS · Export tester log or continue field tests"
    }

    FieldPanel {
        SectionTitle("TESTER QUICK START")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Current step", currentStep)
        InfoLine("1", stringResource(R.string.field_open_phones))
        InfoLine("2", "Allow Nearby access and wait for the other phone to appear")
        InfoLine("3", "Confirm trust only for the phone you recognize")
        InfoLine("4", "Send Device Status")
        InfoLine("5", "Request coordinates only when safe")
        InfoLine("6", "Export tester log after the run")

        Spacer(modifier = Modifier.height(10.dp))

        FieldButton(
            text = stringResource(R.string.storm_nearby_retry),
            modifier = Modifier.fillMaxWidth(),
            onClick = onStartBrain
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "Trust Selected Peer",
            modifier = Modifier.fillMaxWidth(),
            onClick = onTrustSelectedPeer
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "Refresh Location",
            modifier = Modifier.fillMaxWidth(),
            onClick = onRefreshLocalLocationReadiness
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "Send Message to Trusted Peer",
            modifier = Modifier.fillMaxWidth()
        ) {
            onSendMissionMessage("Two-phone direct message test", "NORMAL")
        }

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "Send Device Status",
            modifier = Modifier.fillMaxWidth(),
            onClick = onDeviceStatus
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "Request Peer Coordinates",
            modifier = Modifier.fillMaxWidth(),
            onClick = onRequestCoordinates
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "Export Tester Log",
            modifier = Modifier.fillMaxWidth(),
            onClick = onExportLogs
        )
    }
}







@Composable
fun LocalSpatialScanReadinessCard(
    lastPeerCoordinateNavigationSummary: String,
    lastPeerCoordinateDistanceLabel: String,
    lastPeerCoordinateBearingLabel: String,
    seekBleContactCount: Int
) {
    val navReady = lastPeerCoordinateNavigationSummary.startsWith("NAV:") &&
        lastPeerCoordinateDistanceLabel.any { it.isDigit() } &&
        lastPeerCoordinateBearingLabel.any { it.isDigit() }

    val scanStatus = when {
        navReady && seekBleContactCount > 0 -> "READINESS SIGNALS PRESENT"
        navReady -> "NAV PROOF READY"
        seekBleContactCount > 0 -> "BLE / SEEK SIGNAL READY"
        else -> "PLANNED / PERMISSION-GATED"
    }

    val scanReason = when {
        navReady && seekBleContactCount > 0 -> "NAV proof and BLE/SEEK contact data are available for future spatial scan planning"
        navReady -> "Distance and bearing proof are available for future spatial scan alignment"
        seekBleContactCount > 0 -> "BLE/SEEK contact signal is available for future spatial context"
        else -> "Local scan layer is planned but not active in this build"
    }

    FieldPanel {
        SectionTitle("LOCAL SPATIAL SCAN")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Status", scanStatus)
        InfoLine("Reason", scanReason)
        InfoLine("Camera", "Not enabled")
        InfoLine("Depth", "Device-dependent · not checked")
        InfoLine("ARCore", "Planned · not active")
        InfoLine("Motion sensors", "Planned · readiness only")
        InfoLine("Local scan mode", "Preview only")
        InfoLine("Shared mesh map", "Planned · not active")
        InfoLine("Policy", "No camera, AR, lidar, or sensor activation in this build")
    }
}


@Composable
fun ExportVerificationSnapshotCard(
    lastPeerCoordinateNavigationSummary: String,
    lastPeerCoordinateDistanceLabel: String,
    lastPeerCoordinateBearingLabel: String,
    seekBleScannerLabel: String,
    seekBleContactCount: Int
) {
    val navExportStatus = if (
        lastPeerCoordinateNavigationSummary.startsWith("NAV:") &&
        lastPeerCoordinateDistanceLabel.any { it.isDigit() } &&
        lastPeerCoordinateBearingLabel.any { it.isDigit() }
    ) {
        "READY · distance + bearing captured"
    } else {
        "WAIT · request location proof"
    }

    val seekExportStatus = when {
        seekBleContactCount > 0 -> "READY · $seekBleContactCount contact(s) captured"
        seekBleScannerLabel.contains("active", ignoreCase = true) ||
            seekBleScannerLabel.contains("scanning", ignoreCase = true) -> "READY · scanner state captured"
        else -> "READY · inactive state captured"
    }

    FieldPanel {
        SectionTitle("EXPORT PROOF SNAPSHOT")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Tricorder/Radar", "Included in tester log")
        InfoLine("NAV proof", navExportStatus)
        InfoLine("BLE / SEEK", seekExportStatus)
        InfoLine("Safety policy", "Preview-only policy captured")
        InfoLine("Tester action", "Export log after each field run")
    }
}


@Composable
fun PeerRadarPreviewCard(
    peerCount: Int,
    trustedPeerLabel: String,
    taskRouteReady: Boolean,
    lastPeerCoordinateNavigationSummary: String,
    lastPeerCoordinateDistanceLabel: String,
    lastPeerCoordinateBearingLabel: String,
    lastPeerCoordinateFreshnessLabel: String,
    seekBleContactCount: Int,
    relayForwardCount: Int
) {
    val navStatus = if (lastPeerCoordinateNavigationSummary.startsWith("NAV:")) {
        "NAV FIX AVAILABLE"
    } else {
        "NO NAV FIX"
    }

    val radarLock = when {
        lastPeerCoordinateNavigationSummary.startsWith("NAV:") &&
            lastPeerCoordinateDistanceLabel.any { it.isDigit() } &&
            lastPeerCoordinateBearingLabel.any { it.isDigit() } -> "LOCKED"
        peerCount > 0 || seekBleContactCount > 0 -> "SEEKING"
        else -> "NO CONTACT"
    }

    val radarStatus = when {
        trustedPeerLabel.isNotBlank() && taskRouteReady && lastPeerCoordinateNavigationSummary.startsWith("NAV:") ->
            "RADAR PREVIEW ACTIVE"
        trustedPeerLabel.isNotBlank() && taskRouteReady ->
            "TRUSTED ROUTE READY"
        peerCount > 0 ->
            "PEER FIELD DETECTED"
        seekBleContactCount > 0 ->
            "BLE CONTACT OBSERVED"
        else ->
            "WAITING FOR PEERS"
    }

    val radarReason = when {
        trustedPeerLabel.isNotBlank() && taskRouteReady && lastPeerCoordinateNavigationSummary.startsWith("NAV:") ->
            "Trusted field route and NAV proof confirmed"
        trustedPeerLabel.isNotBlank() && taskRouteReady ->
            "Trusted route active · request coordinates for NAV proof"
        peerCount > 0 ->
            "$peerCount peer(s) visible · trust route pending"
        seekBleContactCount > 0 ->
            "$seekBleContactCount BLE/SEEK contact(s) observed"
        else ->
            stringResource(R.string.field_open_phones)
    }

    FieldPanel {
        SectionTitle("PEER RADAR PREVIEW")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Status", radarStatus)
        InfoLine("Reason", radarReason)
        InfoLine("Visible peers", peerCount.toString())
        InfoLine("Trusted peer", trustedPeerLabel.ifBlank { "None" })
        InfoLine("Route", if (taskRouteReady) "Ready" else "Waiting")
        InfoLine("Radar lock", radarLock)
        InfoLine("Navigation", navStatus)
        InfoLine("Distance", lastPeerCoordinateDistanceLabel)
        InfoLine("Bearing", lastPeerCoordinateBearingLabel)
        InfoLine("Freshness", lastPeerCoordinateFreshnessLabel)
        InfoLine("BLE / SEEK contacts", seekBleContactCount.toString())
        InfoLine("Relay forwards", relayForwardCount.toString())
        InfoLine("Policy", "Preview only · no map, camera, lidar, or sensor activation")
    }
}


@Composable
fun TricorderReadinessPreviewCard(
    seekModeLabel: String,
    seekBleScannerLabel: String,
    seekBleContactCount: Int,
    droneRoboticsBridgeLabel: String
) {
    val bleStatus = when {
        seekBleScannerLabel.contains("active", ignoreCase = true) ||
            seekBleScannerLabel.contains("scanning", ignoreCase = true) -> "FOUNDATION ACTIVE"
        seekBleContactCount > 0 -> "CONTACT OBSERVED"
        else -> "READY / INACTIVE"
    }

    val tricorderStatus = when {
        seekBleScannerLabel.contains("active", ignoreCase = true) ||
            seekBleScannerLabel.contains("scanning", ignoreCase = true) ||
            seekBleContactCount > 0 -> "FOUNDATION ACTIVE"
        seekModeLabel.contains("active", ignoreCase = true) -> "PREVIEW READY"
        else -> "PREVIEW READY"
    }

    val tricorderReason = when {
        seekBleContactCount > 0 -> "BLE/SEEK contact observed · mesh proof layer available"
        seekBleScannerLabel.contains("active", ignoreCase = true) ||
            seekBleScannerLabel.contains("scanning", ignoreCase = true) -> "BLE/SEEK scanner active · sensor layers planned"
        seekModeLabel.contains("active", ignoreCase = true) -> "SEEK mode active · peer radar preview available"
        else -> "Mesh layer active · BLE/SEEK foundation detected · advanced sensors planned"
    }

    FieldPanel {
        SectionTitle("TRICORDER READINESS")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Status", tricorderStatus)
        InfoLine("Reason", tricorderReason)
        InfoLine("Camera / visual layer", "Planned · permission-gated")
        InfoLine("Depth / AR layer", "Planned · device capability dependent")
        InfoLine("Motion sensors", "Planned · readiness only")
        InfoLine("BLE / SEEK layer", "$bleStatus · $seekBleScannerLabel")
        InfoLine("Peer radar", "Preview · mesh-derived peer state")
        InfoLine("Spatial Mesh", "Planned · additive layer above trusted routes")
        InfoLine("Drone / Robotics Bridge", droneRoboticsBridgeLabel)
        InfoLine("Policy", "Preview only · no camera, AR, drone, or robotics activation")
    }
}



@Composable
fun TransportReadinessCard(
    transportCapabilitySummary: String,
    preferredTransportLabel: String,
    transportUpgradePolicyLabel: String
) {
    FieldPanel {
        SectionTitle("TRANSPORT READINESS")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Preferred", preferredTransportLabel)
        InfoLine("Upgrade policy", transportUpgradePolicyLabel)
        InfoLine("Capabilities", transportCapabilitySummary.take(180))
        InfoLine("Mode", "Readiness only · mesh behavior unchanged")
    }
}


@Composable
fun RouteHealthVisualizationCard(
    meshStatus: String,
    peerFreshnessLabel: String,
    taskRouteReady: Boolean,
    relayForwardCount: Int,
    missionAckRetryStatusLabel: String,
    trustedRerouteStatusLabel: String
) {
    val routeHealth = when {
        peerFreshnessLabel.contains("send channel unavailable", ignoreCase = true) ->
            "RECOVERING"

        peerFreshnessLabel.contains("Stale", ignoreCase = true) ->
            "STALE"

        taskRouteReady && peerFreshnessLabel.contains("Fresh", ignoreCase = true) ->
            "STRONG"

        taskRouteReady ->
            "VERIFYING"

        else ->
            "SEARCHING"
    }

    val movementGuidance = when {
        peerFreshnessLabel.contains("send channel unavailable", ignoreCase = true) ->
            stringResource(R.string.field_route_rebuild)

        peerFreshnessLabel.contains("Stale", ignoreCase = true) ->
            "Move the phones closer to reconnect"

        taskRouteReady && peerFreshnessLabel.contains("Fresh", ignoreCase = true) ->
            "A nearby phone is connected"

        taskRouteReady ->
            "Route exists, but keep devices close until stability improves"

        else ->
            "Searching for nearby phones"
    }

    FieldPanel {
        SectionTitle("ROUTE HEALTH / FIELD STABILITY")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Mesh", meshStatus)
        InfoLine("Route health", routeHealth)
        InfoLine("Route confidence", routeConfidenceUiLabel(peerFreshnessLabel, taskRouteReady))
        InfoLine("Route trend", when {
            peerFreshnessLabel.contains("send channel unavailable", ignoreCase = true) ->
                "RECOVERING"

            peerFreshnessLabel.contains("Stale", ignoreCase = true) ->
                "DEGRADED"

            taskRouteReady && peerFreshnessLabel.contains("Fresh", ignoreCase = true) ->
                "OPTIMAL"

            taskRouteReady && peerFreshnessLabel.contains("Aging", ignoreCase = true) ->
                "STABLE / AGING"

            taskRouteReady ->
                "VERIFYING"

            else ->
                "SEARCHING"
        })
        InfoLine("Peer freshness", peerFreshnessLabel)
        InfoLine("Nearby route", if (taskRouteReady) "ACTIVE" else "NOT READY")
        InfoLine("Relay quality", when {
            relayForwardCount >= 5 -> "STRONG"
            relayForwardCount >= 1 -> "ACTIVE"
            else -> "NONE"
        })
        InfoLine("Relay activity", if (relayForwardCount > 0) "$relayForwardCount relay forward(s)" else "No relay forwards yet")
        InfoLine("ACK retry", missionAckRetryStatusLabel)
        InfoLine("Trusted re-route", trustedRerouteStatusLabel)
        InfoLine("Field guidance", movementGuidance)
    }
}



@Composable
fun ConvoyModePreviewCard(
    peerCount: Int,
    trustedPeerLabel: String,
    taskRouteReady: Boolean,
    lastPeerCoordinateDistanceLabel: String,
    relayForwardCount: Int
) {
    val convoyStatus = when {
        peerCount >= 2 && taskRouteReady -> "PREVIEW READY"
        peerCount > 0 && trustedPeerLabel.isNotBlank() -> "FOUNDATION READY"
        peerCount > 0 -> "PEER DETECTED"
        else -> "PLANNED / INACTIVE"
    }

    val convoyGuidance = when {
        peerCount >= 2 && taskRouteReady -> "Multiple devices visible · convoy spacing preview can use trusted route state"
        peerCount > 0 && trustedPeerLabel.isNotBlank() -> "Trusted peer available · add another phone for convoy-style route proof"
        peerCount > 0 -> "Peer visible · trust route before convoy coordination"
        else -> "Open the Field console on the phones in the convoy"
    }

    FieldPanel {
        SectionTitle("CONVOY MODE PREVIEW")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Status", convoyStatus)
        InfoLine("Vehicle nodes", "Planned · Android phones can ride as powered mobile mesh nodes")
        InfoLine("Visible peers", peerCount.toString())
        InfoLine("Trusted peer", trustedPeerLabel.ifBlank { "None" })
        InfoLine("Trusted route", if (taskRouteReady) "ACTIVE" else "WAITING")
        InfoLine("Spacing signal", lastPeerCoordinateDistanceLabel.ifBlank { "No NAV distance yet" })
        InfoLine("Relay support", if (relayForwardCount > 0) "$relayForwardCount relay forward(s)" else "No relay proof yet")
        InfoLine("Lead / tail roles", "Planned · advisory convoy coordination only")
        InfoLine("Guidance", convoyGuidance)
        InfoLine("Policy", "Preview only · no vehicle control, tracking mandate, or autonomous driving")
    }
}



@Composable
fun CarDisplayReadinessCard(
    taskRouteReady: Boolean,
    peerCount: Int,
    trustedPeerLabel: String
) {
    val displayStatus = when {
        taskRouteReady && trustedPeerLabel.isNotBlank() -> "COMPANION READY"
        peerCount > 0 -> "MESH VISIBLE"
        else -> "PLANNED / INACTIVE"
    }

    FieldPanel {
        SectionTitle("CAR DISPLAY READINESS")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Status", displayStatus)
        InfoLine("Android Auto", "Planned · passive companion display for field state")
        InfoLine("Driver safety", "Read-only glance surface · no interaction while driving")
        InfoLine("Parked field mode", "Recommended for setup, proof export, and coordination")
        InfoLine("Mesh state", if (peerCount > 0) "$peerCount peer(s) visible" else "No visible peers")
        InfoLine("Trusted peer", trustedPeerLabel.ifBlank { "None" })
        InfoLine("Trusted route", if (taskRouteReady) "ACTIVE" else "WAITING")
        InfoLine("Display role", "Show route health, ACK state, NAV proof, and convoy readiness")
        InfoLine("Policy", "No vehicle control, no driving automation, no unsafe commands")
    }
}



@Composable
fun VehicleLayerFoundationCard() {
    FieldPanel {
        SectionTitle("VEHICLE LAYER FOUNDATION")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Status", "PLANNED / INACTIVE")
        InfoLine("Vehicle node", "Future Android phone mounted in vehicle can act as trusted mobile node")
        InfoLine("Convoy mode", "Planned · peer spacing, route health, and ACK visibility")
        InfoLine("External power", "Ready concept · vehicle power can extend field runtime")
        InfoLine("Display link", "Planned · Android Auto / car display companion surface")
        InfoLine("Mobile relay", "Planned · vehicle-carried phone may strengthen trusted route coverage")
        InfoLine("Drone handoff", "Future bridge · vehicle node can support elevated relay coordination")
        InfoLine("Policy", "Readiness only · no vehicle control, driving automation, or unsafe commands")
    }
}



@Composable
fun AlphaSafetyNoticeCard() {
    FieldPanel {
        SectionTitle("ALPHA SAFETY NOTICE")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Use", "Testing and field validation only")
        InfoLine("Limits", "Not for emergency, medical, rescue, or life-safety operations")
        InfoLine("Control", "Human approval required for all field actions")
    }
}



@Composable
fun SearchRescuePresetsCard(
    tasks: List<AlphaTaskState>,
    onSendMissionMessage: (String, String) -> Unit,
    onSendMissionAck: () -> Unit,
    onActivateDistressBeacon: () -> Unit,
    onActivateRescueFlag: () -> Unit
) {
    FieldPanel {
        SectionTitle("SEARCH / RESCUE PRESETS")

        Spacer(modifier = Modifier.height(12.dp))

        val lastReceivedMission = tasks.asReversed()
            .mapNotNull { it.result }
            .firstOrNull { it.contains("MISSION_MESSAGE_RECEIVED", ignoreCase = true) }
            .orEmpty()

        val ackConfirmed = tasks.any {
            it.result?.contains("MISSION_ACK_RECEIVED", ignoreCase = true) == true
        }

        val ackReady = lastReceivedMission.isNotBlank() && !ackConfirmed

        InfoLine("Mode", "Human-approved field coordination only")
        InfoLine(
            "ACK status",
            when {
                ackConfirmed -> "PASS · ACK proof confirmed"
                ackReady -> "READY · this receiver can ACK the last message"
                else -> "WAIT · receive a mission message first"
            }
        )
        InfoLine(
            "Receiver action",
            if (ackReady) "Receiver phone ready · tap ACK LAST MESSAGE now" else "ACK proof appears after the receiving phone confirms the mission task"
        )
        InfoLine(
            "Last received",
            lastReceivedMission
                .replace("MISSION_MESSAGE_RECEIVED:", "")
                .ifBlank { "None yet" }
                .take(120)
        )
        InfoLine("Safety", "Not emergency dispatch · not medical advice · not life-safety certified")

        Spacer(modifier = Modifier.height(10.dp))

        FieldButton(
            text = if (ackReady) "ACK LAST MESSAGE NOW" else "ACK LAST MESSAGE",
            modifier = Modifier.fillMaxWidth(),
            onClick = onSendMissionAck
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FieldButton(text = "I AM OK", modifier = Modifier.weight(1f)) {
                onSendMissionMessage("SEARCH/RESCUE GREEN: I AM OK", "NORMAL")
            }
            FieldButton(text = "NEED HELP", modifier = Modifier.weight(1f)) {
                onSendMissionMessage("SEARCH/RESCUE YELLOW: NEED HELP", "HIGH")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FieldButton(text = "INJURED", modifier = Modifier.weight(1f)) {
                onSendMissionMessage("SEARCH/RESCUE RED: INJURED", "URGENT")
            }
            FieldButton(text = "NEED MEDIC", modifier = Modifier.weight(1f)) {
                onSendMissionMessage("SEARCH/RESCUE RED: NEED MEDIC", "URGENT")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FieldButton(text = "CANNOT WALK", modifier = Modifier.weight(1f)) {
                onSendMissionMessage("SEARCH/RESCUE RED: CANNOT WALK", "URGENT")
            }
            FieldButton(text = "LOW BATTERY", modifier = Modifier.weight(1f)) {
                onSendMissionMessage("SEARCH/RESCUE YELLOW: LOW BATTERY", "HIGH")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FieldButton(text = "LOST", modifier = Modifier.weight(1f)) {
                onSendMissionMessage("SEARCH/RESCUE YELLOW: LOST / DISORIENTED", "HIGH")
            }
            FieldButton(text = "NEED WATER", modifier = Modifier.weight(1f)) {
                onSendMissionMessage("SEARCH/RESCUE YELLOW: NEED WATER", "HIGH")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FieldButton(
                text = "DISTRESS",
                modifier = Modifier.weight(1f),
                onClick = onActivateDistressBeacon
            )
            FieldButton(
                text = "RESCUE FLAG",
                modifier = Modifier.weight(1f),
                onClick = onActivateRescueFlag
            )
        }
    }
}


@Composable
private fun NearbyFieldPhone(
    peerCount: Int,
    selectedPeerLabel: String,
    trustedPeerLabel: String,
    taskRouteReady: Boolean,
    keyActive: Boolean,
    verificationCode: String,
    messageId: String?,
    messageSender: String?,
    messageBody: String?,
    exchangeStatus: String,
    discoveryRequested: Boolean,
    nearbyStatus: StormNearbyStatus,
    nearbyError: String?,
    onStart: () -> Unit,
    onApprove: () -> Unit,
    onRequestLocation: () -> Unit,
    onSendMessage: (String, String) -> Unit,
    onReply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selected = discoveryRequested && peerCount > 0 && taskRouteReady && selectedPeerLabel.isNotBlank()
    val ready = selected && selectedPeerLabel == trustedPeerLabel && keyActive && verificationCode.isNotBlank()
    val status = when {
        !discoveryRequested -> stringResource(R.string.field_nearby_paused)
        ready -> stringResource(R.string.field_phone_ready, selectedPeerLabel, verificationCode)
        selected && verificationCode.isNotBlank() -> stringResource(R.string.field_phone_approve_hint, selectedPeerLabel, verificationCode)
        peerCount > 0 -> stringResource(R.string.field_phone_identifying)
        nearbyStatus.retryable -> stringResource(nearbyStatus.labelRes())
        trustedPeerLabel.isNotBlank() -> stringResource(R.string.field_phone_offline, trustedPeerLabel)
        else -> stringResource(R.string.field_phone_searching)
    }
    FieldPanel(modifier) {
        SectionTitle(stringResource(R.string.storm_nearby))
        Spacer(Modifier.height(8.dp))
        Text(status, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (discoveryRequested && nearbyStatus == StormNearbyStatus.FAILED && !nearbyError.isNullOrBlank()) {
            Text(nearbyError)
        }
        if (!discoveryRequested || nearbyStatus.retryable) {
            FieldButton(
                stringResource(if (discoveryRequested) R.string.storm_nearby_retry else R.string.field_nearby_resume),
                Modifier.fillMaxWidth(), onStart
            )
        }
        if (selected && !ready && verificationCode.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            FieldButton(stringResource(R.string.field_phone_approve, selectedPeerLabel), Modifier.fillMaxWidth(), onApprove)
        }
        if (ready) {
            Spacer(Modifier.height(8.dp))
            if (!messageId.isNullOrBlank() && messageSender == selectedPeerLabel && !messageBody.isNullOrBlank()) {
                InfoLine(stringResource(R.string.field_phone_from, selectedPeerLabel), messageBody)
                FieldButton(stringResource(R.string.field_phone_reply), Modifier.fillMaxWidth(), onReply)
                Spacer(Modifier.height(8.dp))
            }
            var draft by rememberSaveable(selectedPeerLabel, verificationCode) { mutableStateOf("") }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.field_phone_compose)) },
                minLines = 1,
                maxLines = 3
            )
            val checkIn = stringResource(R.string.field_phone_message_body)
            val sendLabel = if (draft.isBlank()) R.string.field_phone_message else R.string.field_phone_send
            FieldButton(stringResource(sendLabel), Modifier.fillMaxWidth()) {
                onSendMessage(draft.trim().ifEmpty { checkIn }, "NORMAL")
            }
            TextButton(onClick = onRequestLocation, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.field_request_location))
            }
        }
        if (exchangeStatus.isNotBlank()) {
            Text(exchangeStatus, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}


@Composable
fun PublicDemoProofCard(
    connected: Boolean,
    peerCount: Int,
    trustedPeerLabel: String,
    completedCount: Int,
    aiHealthScore: Int,
    missionModeLabel: String,
    seekModeLabel: String,
    distressBeaconLabel: String,
    rescueFlagLabel: String
) {
    val demoStatus = if (connected && peerCount > 0 && trustedPeerLabel.isNotBlank() && completedCount > 0) {
        "DEMO PROOF ACTIVE"
    } else {
        "DEMO PROOF PENDING"
    }

    FieldPanel {
        SectionTitle("PUBLIC DEMO PROOF")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Status", demoStatus)
        InfoLine("Peer discovery", if (peerCount > 0) "Visible · $peerCount peer(s)" else "Waiting")
        InfoLine("Trust", trustedPeerLabel.ifBlank { "Not confirmed yet" })
        InfoLine("Task proof", if (completedCount > 0) "$completedCount completed task(s)" else "No completed task yet")
        InfoLine("AI health", "$aiHealthScore/100 · ${aiHealthLabel(aiHealthScore)}")
        InfoLine("Mission mode", missionModeLabel)
        InfoLine("SEEK mode", seekModeLabel)
        InfoLine("Distress beacon", distressBeaconLabel)
        InfoLine("Rescue flag", rescueFlagLabel)
        InfoLine("Proof line", "Android devices coordinating directly without cellular infrastructure")
    }
}

@Composable
fun AiFieldReportCard(
    connected: Boolean,
    peerCount: Int,
    trustedPeerLabel: String,
    selectedPeerLabel: String,
    peerFreshnessLabel: String,
    taskRouteReady: Boolean,
    completedCount: Int,
    failedCount: Int,
    pendingCount: Int,
    averageLatencyMs: Long?,
    aiSummary: String,
    aiRecommendedAction: String,
    aiHealthScore: Int,
    missionSummary: String,
    missionRecommendedAction: String,
    missionAlertLabel: String
) {
    val trustLine = if (trustedPeerLabel.isNotBlank()) {
        "Trusted peer confirmed: $trustedPeerLabel"
    } else {
        "No trusted peer confirmed yet"
    }

    val routeLine = if (taskRouteReady) {
        "Task route is ready"
    } else {
        "Task route is not ready yet"
    }

    val peerLine = when {
        peerCount <= 0 -> "No peer visible yet"
        selectedPeerLabel.isNotBlank() -> "Peer visible: $selectedPeerLabel"
        else -> "$peerCount peer(s) visible"
    }

    val reliabilityLine = when {
        failedCount > 0 -> "Some tasks failed; review range, trust, and routing"
        completedCount > 0 && pendingCount == 0 -> "Recent task flow looks successful"
        pendingCount > 0 -> "Some tasks are still pending"
        else -> "No completed field tasks yet"
    }

    FieldPanel {
        SectionTitle("AI FIELD REPORT")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Plain English", peerLine)
        InfoLine("Trust", trustLine)
        InfoLine("Route", routeLine)
        InfoLine("Freshness", peerFreshnessLabel)
        InfoLine("Reliability", reliabilityLine)
        InfoLine("Tasks", "Completed $completedCount · Failed $failedCount · Pending $pendingCount")
        InfoLine("Latency", averageLatencyMs?.let { "${it}ms average" } ?: "No latency sample yet")
        InfoLine("AI health", "$aiHealthScore/100 · ${aiHealthLabel(aiHealthScore)}")
        InfoLine("AI summary", aiSummary)
        InfoLine("AI next action", aiRecommendedAction)
        InfoLine("Mission summary", missionSummary)
        InfoLine("Mission recommendation", missionRecommendedAction)
        InfoLine("Mission alert", missionAlertLabel)

        Spacer(modifier = Modifier.height(8.dp))

        InfoLine(
            "Tester note",
            if (connected && peerCount > 0 && trustedPeerLabel.isNotBlank() && completedCount > 0) {
                "PASS: peer visible, trust confirmed, and at least one task completed"
            } else {
                "Open the Field console on both phones, confirm trust, then run Device Status or PING"
            }
        )
    }
}

@Composable
fun MissionHardeningCard(
    trustedPeerLabel: String,
    keyModeLabel: String,
    encryptionModeLabel: String,
    compatibilityStatus: String,
    peerProtocolVersion: String,
    peerSupportedTasks: String,
    taskRouteReady: Boolean
) {
    val trustReady = trustedPeerLabel.isNotBlank()
    val encryptionIsAlpha = encryptionModeLabel.contains("none", ignoreCase = true) ||
        encryptionModeLabel.contains("fallback", ignoreCase = true) ||
        encryptionModeLabel.contains("off", ignoreCase = true)

    FieldPanel {
        SectionTitle("MISSION HARDENING STATUS")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Trust gate", if (trustReady) "Enabled · trusted peer selected" else "Action needed · confirm trusted peer")
        InfoLine("Pairing", keyModeLabel)
        InfoLine("Encryption", if (encryptionIsAlpha) "ALPHA WARNING · $encryptionModeLabel" else "Enabled · $encryptionModeLabel")
        InfoLine("Compatibility audit", compatibilityStatus)
        InfoLine("Protocol", peerProtocolVersion)
        InfoLine("Route", if (taskRouteReady) "Fresh trusted route ready" else "No fresh trusted route")
        InfoLine(
            "Field rule",
            if (encryptionIsAlpha) {
                "Use for controlled alpha tests only until encryption hardening is complete"
            } else {
                "Ready for stronger field testing"
            }
        )

        val shortTasks = if (peerSupportedTasks.length > 110) {
            peerSupportedTasks.take(110) + "..."
        } else {
            peerSupportedTasks
        }
        InfoLine("Peer tasks", shortTasks)
    }
}

@Composable
fun NfcMissionTagCard(
    lastNfcTagSummary: String,
    lastNfcTagType: String,
    lastNfcTagId: String,
    lastNfcTagLabel: String,
    lastNfcTagMission: String,
    lastNfcTagRaw: String,
    lastNfcTagScannedAt: Long?,
    onSimulateNfcMissionTag: () -> Unit = {}
) {
    FieldPanel {
        SectionTitle("NFC MISSION TAG")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Status", lastNfcTagSummary)
        InfoLine("Type", lastNfcTagType)
        InfoLine("ID", lastNfcTagId)
        InfoLine("Label", lastNfcTagLabel)
        InfoLine("Mission", lastNfcTagMission)
        InfoLine("Scanned", displayTimestamp(lastNfcTagScannedAt))

        if (lastNfcTagRaw.isNotBlank()) {
            InfoLine("Raw", lastNfcTagRaw.take(96))
        } else {
            InfoLine("Expected", "POLLEN_TAG|type=CHECKPOINT|id=CP-A1|label=Trailhead North|mission=FIELD-TEST")
        }

        Spacer(modifier = Modifier.height(12.dp))

        FieldButton("Simulate NFC Mission Tag") {
            onSimulateNfcMissionTag()
        }
    }
}


private fun routeConfidenceUiLabel(
    peerFreshnessLabel: String,
    taskRouteReady: Boolean
): String {
    return when {
        taskRouteReady && peerFreshnessLabel.contains("Fresh", ignoreCase = true) ->
            "HIGH — live Nearby route"

        taskRouteReady && peerFreshnessLabel.contains("Aging", ignoreCase = true) ->
            "MEDIUM — last route update is aging"

        peerFreshnessLabel.contains("send channel unavailable", ignoreCase = true) ->
            "RECOVERING — peer visible but live channel stabilizing"

        peerFreshnessLabel.contains("Stale", ignoreCase = true) ->
            "LOW — stale or degraded route"

        peerFreshnessLabel.contains("Peer visible", ignoreCase = true) ->
            "LIMITED — waiting for a live route"

        else ->
            "NONE — no active route"
    }
}

fun trustVisualLabel(
    trustedPeerLabel: String,
    peerCount: Int,
    taskRouteReady: Boolean,
    peerFreshnessLabel: String,
    lastNfcTagScannedAt: Long?
): String {
    val hasRecentNfcTag = lastNfcTagScannedAt != null &&
        System.currentTimeMillis() - lastNfcTagScannedAt < 10 * 60 * 1000L

    return when {
        hasRecentNfcTag && trustedPeerLabel.isNotBlank() && taskRouteReady ->
            "🟢 NFC VERIFIED"

        trustedPeerLabel.isNotBlank() && peerFreshnessLabel.equals("Stale", ignoreCase = true) ->
            "🟣 STALE TRUST"

        trustedPeerLabel.isNotBlank() && !taskRouteReady ->
            "🟣 STALE TRUST"

        trustedPeerLabel.isNotBlank() ->
            "🟡 MANUAL TRUST"

        peerCount <= 0 ->
            "🔴 BLOCKED"

        else ->
            "⚫ UNTRUSTED"
    }
}




@Composable
fun CompactProofCardsSection(
    connected: Boolean,
    peerCount: Int,
    trustedPeerLabel: String,
    taskRouteReady: Boolean,
    lastPeerCoordinateNavigationSummary: String,
    relayForwardCount: Int,
    tasks: List<AlphaTaskState>,
    modifier: Modifier = Modifier
) {
    val messageProofReady = tasks.any {
        it.result?.contains("MISSION_MESSAGE_RECEIVED", ignoreCase = true) == true ||
            it.result?.contains("FIELD_NOTE_RECEIVED", ignoreCase = true) == true ||
            it.result?.contains("MISSION_MESSAGE_SENT", ignoreCase = true) == true
    }

    val ackProofReady = tasks.any {
        it.result?.contains("MISSION_ACK_RECEIVED", ignoreCase = true) == true ||
            it.result?.contains("MISSION_ACK_CONFIRMED", ignoreCase = true) == true ||
            it.result?.contains("FIELD_REPORT_ACK", ignoreCase = true) == true ||
            it.result?.contains("CHECKIN_OK", ignoreCase = true) == true
    }

    val coordinateProofReady = lastPeerCoordinateNavigationSummary.startsWith("NAV:")
    val peerDiscoveryStatus = when {
        peerCount > 0 -> "PASS"
        connected -> "WAIT"
        else -> "IDLE"
    }

    val trustedMeshStatus = when {
        trustedPeerLabel.isNotBlank() && taskRouteReady -> "PASS"
        trustedPeerLabel.isNotBlank() || peerCount > 0 -> "PARTIAL"
        else -> "WAIT"
    }

    val consentLocationStatus = when {
        coordinateProofReady -> "PASS"
        trustedPeerLabel.isNotBlank() -> "WAIT"
        else -> "NOT TESTED"
    }

    val missionAckStatus = when {
        messageProofReady && ackProofReady -> "PASS"
        messageProofReady -> "PARTIAL"
        else -> "NOT TESTED"
    }

    val relayRouteStatus = when {
        relayForwardCount > 0 -> "PASS"
        peerCount >= 2 -> "WAIT"
        else -> "NOT TESTED"
    }


    val operatingLayerStatus = listOf(
        "MESH" to peerDiscoveryStatus,
        "TRUST" to trustedMeshStatus,
        "NAV" to consentLocationStatus,
        "ACK" to missionAckStatus,
        "RELAY" to relayRouteStatus,
        "AI" to "ADVISORY"
    )

    FieldPanel(modifier) {
        SectionTitle(stringResource(R.string.field_evidence))

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactProofCard(
                title = "Peer Discovery",
                status = peerDiscoveryStatus,
                detail = if (peerCount > 0) "$peerCount peer(s) visible" else stringResource(R.string.field_open_phones),
                modifier = Modifier.weight(1f)
            )

            CompactProofCard(
                title = "Trusted Mesh",
                status = trustedMeshStatus,
                detail = trustedPeerLabel.ifBlank { "Trust route not confirmed" },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactProofCard(
                title = "Consent Location",
                status = consentLocationStatus,
                detail = if (coordinateProofReady) lastPeerCoordinateNavigationSummary else "Explicit approval required",
                modifier = Modifier.weight(1f)
            )

            CompactProofCard(
                title = "Mission / ACK",
                status = missionAckStatus,
                detail = when {
                    messageProofReady && ackProofReady -> "Message and ACK observed"
                    messageProofReady -> "Mission delivered · receiver ACK pending"
                    else -> "Send mission task and confirm receiver ACK"
                },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactProofCard(
                title = "Relay Route",
                status = relayRouteStatus,
                detail = if (relayForwardCount > 0) "$relayForwardCount relay forward(s)" else "Use 3 phones to verify relay route proof",
                modifier = Modifier.weight(1f)
            )

            CompactProofCard(
                title = "Tricorder / Scan",
                status = "PREVIEW",
                detail = "Radar + spatial readiness",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun CompactProofCard(
    title: String,
    status: String,
    detail: String,
    modifier: Modifier = Modifier
) {
    val indicatorColor = when {
        status.equals("PASS", ignoreCase = true) ||
            status.equals("READY", ignoreCase = true) -> MaterialTheme.colorScheme.primary
        status.equals("PARTIAL", ignoreCase = true) ||
            status.equals("WAIT", ignoreCase = true) -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(indicatorColor, CircleShape)
            )

            Text(
                text = status,
                color = indicatorColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
    }
}


@Composable
fun FieldProofCard(
    buildLabel: String,
    peerCount: Int,
    trustedPeerLabel: String,
    trustVisualLabel: String,
    encryptionModeLabel: String,
    taskRouteReady: Boolean,
    lastPeerCoordinateNavigationSummary: String,
    lastNfcTagSummary: String,
    messageProofReady: Boolean,
    ackProofReady: Boolean,
    onStartBrain: () -> Unit,
    onTrustSelectedPeer: () -> Unit,
    onSendMissionMessage: () -> Unit,
    onSendMissionAck: () -> Unit,
    onRequestCoordinates: () -> Unit,
    onSimulateNfcMissionTag: () -> Unit,
    onExportLogs: () -> Unit
) {
    val hasPeer = peerCount > 0
    val hasTrust = trustedPeerLabel.isNotBlank()
    val hasMessage = messageProofReady
    val hasAck = ackProofReady
    val navReady = lastPeerCoordinateNavigationSummary.startsWith("NAV:")
    val nfcReady = !lastNfcTagSummary.equals("No NFC mission tag scanned", ignoreCase = true)

    val step: String
    val why: String
    val status: String
    val actionLabel: String
    val action: () -> Unit

    when {
        !hasPeer -> {
            step = "Step 1 of 8 · Find a nearby phone"
            why = stringResource(R.string.field_discovery)
            status = "Waiting for peer"
            actionLabel = stringResource(R.string.storm_nearby_retry)
            action = onStartBrain
        }
        !hasTrust -> {
            step = "Step 2 of 8 · Trust Peer"
            why = "Only trusted peers can receive sensitive mission actions."
            status = "Peer visible · trust needed"
            actionLabel = "Trust Peer"
            action = onTrustSelectedPeer
        }
        !hasMessage -> {
            step = "Step 3 of 8 · Send Message"
            why = "Proves task delivery between phones."
            status = "Trust ready · message not proven"
            actionLabel = "Send Message"
            action = onSendMissionMessage
        }
        !hasAck -> {
            step = "Step 4 of 8 · Send ACK"
            why = "Proves the other phone received and confirmed the message."
            status = "Message seen · ACK pending"
            actionLabel = "Send Mission ACK"
            action = onSendMissionAck
        }
        !navReady -> {
            step = "Step 5 of 8 · Request Coordinates"
            why = "Tests consent-gated location sharing and navigation."
            status = "ACK path ready · NAV needed"
            actionLabel = "Request Coordinates"
            action = onRequestCoordinates
        }
        !nfcReady -> {
            step = "Step 6 of 8 · NFC Tag"
            why = "Tests offline mission checkpoint activation."
            status = "NAV ready · NFC proof needed"
            actionLabel = "Simulate NFC Tag"
            action = onSimulateNfcMissionTag
        }
        else -> {
            step = "Step 8 of 8 · Export Proof"
            why = "Creates a field log testers and investors can verify."
            status = "Proof ready"
            actionLabel = "Export Proof Log"
            action = onExportLogs
        }
    }

    FieldPanel {
        SectionTitle("FIELD PROOF")

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Run a trusted two-phone off-grid coordination proof in minutes.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.height(12.dp))

        val missionTimeline = listOf(
            "MESH" to hasPeer,
            "TRUST" to hasTrust,
            "MESSAGE" to hasMessage,
            "ACK" to hasAck,
            "NAV" to navReady,
            "NFC" to nfcReady,
            "EXPORT" to (hasAck && navReady)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            missionTimeline.forEach { (label, complete) ->
                val color = if (complete) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.tertiary
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            color.copy(alpha = 0.35f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(color, CircleShape)
                    )

                    Spacer(modifier = Modifier.height(5.dp))

                    Text(
                        text = label,
                        color = color,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        InfoLine("Build", buildLabel)
        InfoLine("Progress", step)
        InfoLine("Why it matters", why)
        InfoLine("Status", status)
        InfoLine("Mesh", if (hasPeer) "Mesh Ready · $peerCount peer(s)" else "Searching")
        InfoLine("Trust", if (hasTrust) "$trustVisualLabel · $trustedPeerLabel" else "⚫ UNTRUSTED · No trusted peer")
        InfoLine("Encryption", encryptionModeLabel)
        InfoLine("Route", if (taskRouteReady) "Route Ready" else "Route not ready")
        InfoLine("Message", if (hasMessage) "Message Seen" else "Not proven")
        InfoLine("ACK", if (hasAck) "ACK Confirmed" else "ACK Pending")
        InfoLine("NAV", if (navReady) lastPeerCoordinateNavigationSummary else "NAV needed")
        InfoLine("NFC", if (nfcReady) "NFC Ready · $lastNfcTagSummary" else "NFC not tested")

        Spacer(modifier = Modifier.height(12.dp))

        FieldButton(
            text = actionLabel,
            modifier = Modifier.fillMaxWidth(),
            onClick = action
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Advanced tools are available in Engineering Console.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
    }
}


@Composable
fun MissionControlHeroCard(
    connected: Boolean,
    peerCount: Int,
    trustedPeerLabel: String,
    completedCount: Int,
    failedCount: Int,
    aiHealthScore: Int,
    missionModeLabel: String,
    missionAlertLabel: String,
    taskRouteReady: Boolean,
    encryptionModeLabel: String
) {
    val status = when {
        failedCount > 0 -> "REVIEW NEEDED"
        connected && peerCount > 0 && trustedPeerLabel.isNotBlank() && completedCount > 0 -> "OFF-GRID LINK VERIFIED"
        connected && peerCount > 0 && trustedPeerLabel.isNotBlank() -> "TRUSTED PEER READY"
        peerCount > 0 -> "PEER DISCOVERED"
        else -> "WAITING FOR PEER"
    }

    val next = when (status) {
        "OFF-GRID LINK VERIFIED" -> "Export tester log or continue range/mission tests"
        "TRUSTED PEER READY" -> "Send Device Status or PING"
        "PEER DISCOVERED" -> "Confirm trust for your test phone"
        "REVIEW NEEDED" -> "Check failed task, move closer, refresh mesh"
        else -> stringResource(R.string.field_open_phones)
    }

    FieldPanel {
        SectionTitle(stringResource(R.string.field_mission))

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Status", status)
        InfoLine("Next", next)
        InfoLine("Mission mode", missionModeLabel)
        InfoLine("Peer count", peerCount.toString())
        InfoLine("Trust", trustedPeerLabel.ifBlank { "Not confirmed" })
        InfoLine("Route", if (taskRouteReady) "Ready" else "Waiting")
        InfoLine("AI health", "$aiHealthScore/100 · ${aiHealthLabel(aiHealthScore)}")
        InfoLine("Alert", missionAlertLabel)
        InfoLine("Encryption", encryptionModeLabel)
        InfoLine("Proof target", "Android-to-Android off-grid task coordination")
    }
}

@Composable
fun TesterSafetyCard(
    connected: Boolean,
    peerCount: Int,
    selectedPeerLabel: String,
    trustedPeerLabel: String,
    keyModeLabel: String,
    encryptionModeLabel: String,
    taskRouteReady: Boolean,
    peerFreshnessLabel: String
) {
    val trustReady = trustedPeerLabel.isNotBlank()
    val encryptionWarning = encryptionModeLabel.contains("none", ignoreCase = true) ||
        encryptionModeLabel.contains("fallback", ignoreCase = true) ||
        encryptionModeLabel.contains("off", ignoreCase = true)

    FieldPanel {
        SectionTitle("TESTER SAFETY CHECK")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Connection", if (connected) "Peer link active" else "Searching for peer")
        InfoLine("Visible peers", peerCount.toString())
        InfoLine("Selected peer", selectedPeerLabel.ifBlank { "No peer selected" })
        InfoLine("Trust", if (trustReady) "Confirmed · $trustedPeerLabel" else "Untrusted · confirm before field tasks")
        InfoLine("Pairing", keyModeLabel)
        InfoLine("Encryption", if (encryptionWarning) "Alpha warning · $encryptionModeLabel" else encryptionModeLabel)
        InfoLine("Route", if (taskRouteReady) "Ready for task routing" else "Waiting for fresh route")
        InfoLine("Freshness", peerFreshnessLabel)

        Spacer(modifier = Modifier.height(8.dp))

        InfoLine(
            "Rule",
            "Only approve trust, coordinates, or distress tests with devices you recognize"
        )
    }
}

@Composable
fun PhaseRoadmapCard() {
    FieldPanel {
        SectionTitle("PHASE 2–4 ROADMAP")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Phase 2", "Field useful · status, coordinates, help, SEEK")
        InfoLine("Phase 3", "Mission layer · groups, relay, queue, trust hardening")
        InfoLine("Phase 4", "AI field layer · explain, recommend, prioritize")
        InfoLine("Goal", "Off-grid Android coordination without cell service")
        InfoLine("Tester rule", "Confirm trust only for devices you recognize")
    }
}

@Composable
fun Phase2FieldTestCard(
    onDeviceStatus: () -> Unit,
    onRequestCoordinates: () -> Unit,
    onActivateDistressBeacon: () -> Unit,
    onActivateRescueFlag: () -> Unit,
    onStartSeekScan: () -> Unit,
    onNodeCheckIn: () -> Unit
) {
    FieldPanel {
        SectionTitle("PHASE 2 FIELD TEST")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Goal", "Prove useful phone-to-phone off-grid coordination")
        InfoLine("Step 1", stringResource(R.string.field_open_phones))
        InfoLine("Step 2", "Confirm trusted peer")
        InfoLine("Step 3", "Send Device Status")
        InfoLine("Step 4", "Request Peer Coordinates")
        InfoLine("Step 5", "Activate SEEK / Distress test")
        InfoLine("Pass", "Peer replies and result appears below")

        Spacer(modifier = Modifier.height(10.dp))

        FieldButton(
            text = "1 · Send Device Status",
            modifier = Modifier.fillMaxWidth(),
            onClick = onDeviceStatus
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "2 · Request Peer Coordinates",
            modifier = Modifier.fillMaxWidth(),
            onClick = onRequestCoordinates
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "3 · Send Node Check-In",
            modifier = Modifier.fillMaxWidth(),
            onClick = onNodeCheckIn
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "4 · Activate Distress Beacon",
            modifier = Modifier.fillMaxWidth(),
            onClick = onActivateDistressBeacon
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "5 · Activate Rescue Flag",
            modifier = Modifier.fillMaxWidth(),
            onClick = onActivateRescueFlag
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "6 · Start SEEK Scan",
            modifier = Modifier.fillMaxWidth(),
            onClick = onStartSeekScan
        )
    }
}

@Composable
fun Phase3MissionLayerCard(
    missionGroupLabel: String,
    relayForwardCount: Int,
    lastRelayLabel: String,
    taskRouteReady: Boolean,
    peerCapabilitySummary: String,
    recommendedSafeTask: String,
    encryptionModeLabel: String,
    onStartEphemeralMissionGroup: () -> Unit,
    onClearEphemeralMissionGroup: () -> Unit,
    onRunMissionDemoSequence: () -> Unit
) {
    FieldPanel {
        SectionTitle("PHASE 3 MISSION LAYER")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("Mission group", missionGroupLabel)
        InfoLine("Relay forwards", relayForwardCount.toString())
        InfoLine("Last relay", lastRelayLabel)
        InfoLine("Route", if (taskRouteReady) "Fresh route ready" else "Waiting for route")
        InfoLine("Capability", peerCapabilitySummary)
        InfoLine("Safe task", recommendedSafeTask)
        InfoLine("Encryption", encryptionModeLabel)
        InfoLine("Queue", "Offline queue / retry hardening target")

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "Start Mission Group",
            modifier = Modifier.fillMaxWidth(),
            onClick = onStartEphemeralMissionGroup
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "Run Guided Mission Demo",
            modifier = Modifier.fillMaxWidth(),
            onClick = onRunMissionDemoSequence
        )

        Spacer(modifier = Modifier.height(8.dp))

        FieldButton(
            text = "Clear Mission Group",
            modifier = Modifier.fillMaxWidth(),
            onClick = onClearEphemeralMissionGroup
        )
    }
}

@Composable
fun Phase4AiFieldLayerCard(
    aiSummary: String,
    aiRecommendedAction: String,
    aiConfidence: Float,
    aiHealthScore: Int,
    missionRecommendedAction: String,
    missionAlertLabel: String,
    peerFreshnessLabel: String,
    trustedPeerLabel: String
) {
    FieldPanel {
        SectionTitle("PHASE 4 AI FIELD LAYER")

        Spacer(modifier = Modifier.height(12.dp))

        InfoLine("AI summary", aiSummary)
        InfoLine("AI action", aiRecommendedAction)
        InfoLine("AI health", "$aiHealthScore/100 · ${aiHealthLabel(aiHealthScore)}")
        InfoLine("Confidence", "${(aiConfidence * 100).toInt()}%")
        InfoLine("Mission recommendation", missionRecommendedAction)
        InfoLine("Alert", missionAlertLabel)
        InfoLine("Peer freshness", peerFreshnessLabel)
        InfoLine("Trust", if (trustedPeerLabel.isNotBlank()) "🟡 MANUAL TRUST · $trustedPeerLabel" else "⚫ UNTRUSTED · No trusted peer")
    }
}

@Composable
fun MissionMessagesCard(tasks: List<AlphaTaskState>) {
    val messages = tasks
        .filter { task ->
            val result = task.result.orEmpty()
            result.contains("MISSION_MESSAGE_RECEIVED", ignoreCase = true) ||
                result.contains("MISSION_ACK_RECEIVED", ignoreCase = true)
        }
        .take(10)

    FieldPanel {
        SectionTitle("MISSION MESSAGE HISTORY")

        Spacer(modifier = Modifier.height(12.dp))

        if (messages.isEmpty()) {
            InfoLine("Status", "No mission messages yet")
            InfoLine("Send", "MSG: I am OK / Need assistance / Request status")
            InfoLine("Acknowledge", "Use MSG: ACK received after reading")
        } else {
            messages.forEach { task ->
                val result = task.result.orEmpty()
                val peer = task.targetPeerLabel ?: task.targetNodeId ?: "Trusted mesh peer"
                val direction = "IN"

                val priority = when {
                    result.contains("MISSION_ACK_RECEIVED", ignoreCase = true) -> "ACK"
                    result.contains("[DISTRESS]", ignoreCase = true) -> "DISTRESS"
                    result.contains("[URGENT]", ignoreCase = true) -> "URGENT"
                    result.contains("[NORMAL]", ignoreCase = true) -> "NORMAL"
                    else -> "MESSAGE"
                }

                val body = result
                    .replace("MISSION_MESSAGE_RECEIVED:", "")
                    .replace("MISSION_ACK_RECEIVED:", "")
                    .replace("[URGENT]", "")
                    .replace("[DISTRESS]", "")
                    .replace("[NORMAL]", "")
                    .trim()

                val status = when (task.status.name) {
                    "COMPLETED" -> "DELIVERED"
                    "FAILED" -> "FAILED"
                    else -> "SENDING"
                }

                InfoLine("Message", "$direction · $priority · $status")
                InfoLine("Peer", peer)
                InfoLine("Body", body.ifBlank { result })
                InfoLine("Time", task.completedAt?.let { displayTimestamp(it) } ?: displayTimestamp(task.createdAt))

                if (task.latencyMs != null) {
                    InfoLine("Latency", "${task.latencyMs}ms")
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
fun TesterTaskResultsCard(tasks: List<AlphaTaskState>) {
    val recent = tasks.takeLast(5).reversed()

    FieldPanel {
        SectionTitle("TESTER EVENT FEED")

        Spacer(modifier = Modifier.height(12.dp))

        if (recent.isEmpty()) {
            InfoLine("Status", "No field events yet")
            InfoLine("Next", "Send Device Status, PING, or Request Coordinates")
            InfoLine("Pass condition", "A trusted peer replies and this feed shows SUCCESS")
        } else {
            recent.forEach { task ->
                val readable = readableTaskTitle(task.taskType)
                val status = when (task.status.name) {
                    "COMPLETED" -> "SUCCESS"
                    "FAILED" -> "FAILED"
                    else -> "WAITING"
                }

                InfoLine("Event", "$readable · $status")
                InfoLine("Peer", task.targetPeerLabel ?: task.targetNodeId ?: "Mesh peer")
                InfoLine("Meaning", readableTaskMeaning(task.taskType, task.result))
                InfoLine("Result", cleanTaskResult(task.result))
                if (task.latencyMs != null) {
                    InfoLine("Latency", "${task.latencyMs}ms")
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

private fun readableTaskTitle(taskType: String): String {
    return when (taskType) {
        AlphaTaskType.PING.name -> "PING / PONG"
        AlphaTaskType.DEVICE_STATUS.name -> "DEVICE STATUS"
        AlphaTaskType.BATTERY_STATUS.name -> "BATTERY STATUS"
        AlphaTaskType.DEVICE_VITALS.name -> "DEVICE VITALS"
        AlphaTaskType.REQUEST_COORDINATES.name -> "COORDINATE REQUEST"
        AlphaTaskType.SHARE_COORDINATES.name -> "COORDINATES SHARED"
        AlphaTaskType.NODE_CHECKIN.name -> "NODE CHECK-IN"
        AlphaTaskType.MISSION_STATUS.name -> "MISSION STATUS"
        AlphaTaskType.DISTRESS_BEACON.name -> "DISTRESS BEACON"
        AlphaTaskType.RESCUE_FLAG.name -> "RESCUE FLAG"
        AlphaTaskType.SEEK_SCAN.name -> "SEEK SCAN"
        AlphaTaskType.DEVICE_PRESENCE_REPORT.name -> "DEVICE PRESENCE"
        AlphaTaskType.DRONE_RELAY_CONTACT.name -> "DRONE RELAY CONTACT"
        AlphaTaskType.AIRSPACE_WATCH.name -> "AIRSPACE WATCH"
        AlphaTaskType.FIELD_NOTE.name -> "FIELD NOTE / MISSION MESSAGE"
        else -> taskType.replace("_", " ")
    }
}

private fun readableTaskMeaning(taskType: String, result: String?): String {
    val value = result.orEmpty()

    return when (taskType) {
        AlphaTaskType.PING.name -> {
            if (value.contains("PONG", ignoreCase = true)) {
                "Peer is reachable and responding"
            } else {
                "Checking whether peer is reachable"
            }
        }

        AlphaTaskType.DEVICE_STATUS.name -> "Peer reported online/offline status"

        AlphaTaskType.BATTERY_STATUS.name,
        AlphaTaskType.DEVICE_VITALS.name -> "Peer returned battery/device health information"

        AlphaTaskType.REQUEST_COORDINATES.name -> {
            when {
                value.contains("COORDINATE_REQUEST_DENIED", ignoreCase = true) ->
                    "Peer denied the coordinate request"

                value.contains("Coordinates unavailable", ignoreCase = true) ||
                    value.contains("Location unavailable", ignoreCase = true) ->
                    "Peer answered but location was unavailable"

                value.contains("Lat=", ignoreCase = true) ->
                    "Peer shared an approved navigation fix"

                value.contains("Peer is waiting for your approval", ignoreCase = true) ||
                    value.contains("WAITING_FOR_PEER_APPROVAL", ignoreCase = true) ->
                    "Peer received coordinate request and needs local approval"

                value.contains("expired", ignoreCase = true) ||
                    value.contains("Timed out", ignoreCase = true) ->
                    "Coordinate request expired before approval"

                else ->
                    "Coordinate request sent to peer"
            }
        }

        AlphaTaskType.SHARE_COORDINATES.name -> "Peer shared an approved location fix"

        AlphaTaskType.NODE_CHECKIN.name -> "Peer checked into the mission"

        AlphaTaskType.MISSION_STATUS.name -> "Peer returned mission readiness state"

        AlphaTaskType.DISTRESS_BEACON.name -> "Distress beacon state was activated or acknowledged"

        AlphaTaskType.RESCUE_FLAG.name -> "Rescue flag state was activated or acknowledged"

        AlphaTaskType.SEEK_SCAN.name -> "SEEK scan foundation is active"

        AlphaTaskType.DEVICE_PRESENCE_REPORT.name -> "Anonymous nearby device-presence report was logged"

        AlphaTaskType.DRONE_RELAY_CONTACT.name -> "Drone/elevated relay foundation acknowledged"

        AlphaTaskType.AIRSPACE_WATCH.name -> "Passive airspace watch foundation acknowledged"

        AlphaTaskType.FIELD_NOTE.name -> {
            when {
                value.contains("MISSION_ACK_RECEIVED", ignoreCase = true) ->
                    "Mission message acknowledgement received"

                value.contains("MISSION_MESSAGE_RECEIVED", ignoreCase = true) ->
                    "Mission message received over the trusted mesh"

                else ->
                    "Field note received over the trusted mesh"
            }
        }

        else -> "Structured mesh task processed"
    }
}

private fun cleanTaskResult(result: String?): String {
    if (result.isNullOrBlank()) return "Waiting for result"

    return result
        .replace("·", " · ")
        .replace(",", ", ")
        .replace("  ", " ")
        .take(220)
}


@Composable
fun PollenConsoleScreen(
    connected: Boolean = false,
    peerCount: Int = 0,
    selectedPeerLabel: String = "",
    peerFreshnessLabel: String = "No peer",
    taskRouteReady: Boolean = false,
    keyModeLabel: String = "Unpaired",
    encryptionModeLabel: String = "Alpha fallback",
    missionModeLabel: String = "OFFLINE_READY",
    infrastructureLabel: String = "Not required",
    missionSummary: String = "Ready for infrastructureless operation",
    missionAlertLabel: String = "None",
    missionReadinessScore: Int = 25,
    missionReadinessLabel: String = "Offline ready",
    missionReadinessBreakdown: String = "Peer=no · Route=no · Trust=no · Key=no · Nav=no",
    missionRecommendedAction: String = NEARBY_DISCOVERY_ACTION,
    missionGroupLabel: String = "No active mission group",
    missionGroupActive: Boolean = false,
    relayForwardCount: Int = 0,
    lastRelayLabel: String = "No relay activity",
    seekModeLabel: String = "Ready",
    seekSummary: String = "Device-presence search foundation inactive",
    distressBeaconLabel: String = "Inactive",
    rescueFlagLabel: String = "Inactive",
    lastDistressSignalLabel: String = "None",
    lastDistressSignalAt: Long? = null,
    seekContactLabel: String = "No contact",
    seekContactRssiLabel: String = "Unknown",
    seekContactConfidenceLabel: String = "Unknown",
    seekContactLastSeenAt: Long? = null,
    seekBleScannerLabel: String = "Stopped",
    seekBleContactCount: Int = 0,
    seekContactBroadcastCount: Int = 0,
    lastSeekBroadcastLabel: String = "No SEEK reports broadcast",
    pendingCoordinateRequestLabel: String = "",
    pendingCoordinateRequestTaskId: String = "",
    pendingCoordinateRequestAt: Long? = null,
    coordinateConsentDiagnosticLabel: String = "",
    activeSendChannelReady: Boolean = false,
    activeSendChannelLabel: String = "No active send channel confirmed",
    lastPeerCoordinateLabel: String = "None",
    lastPeerCoordinateDistanceLabel: String = "Unknown",
    lastPeerCoordinateBearingLabel: String = "Unknown",
    lastPeerCoordinateFreshnessLabel: String = "No coordinate fix",
    lastPeerCoordinateFixAgeLabel: String = "Unknown",
    lastPeerCoordinateQualityLabel: String = "No fix",
    lastPeerCoordinateAccuracyLabel: String = "Unknown",
    lastPeerCoordinateConfidenceLabel: String = "Unknown",
    lastPeerCoordinateNavigationSummary: String = "No peer navigation fix",
    lastPeerCoordinateReceivedAt: Long? = null,
    localLocationReadinessLabel: String = "Unknown",
    localLocationFixLabel: String = "No local fix checked",
    localLocationAccuracyLabel: String = "Unknown",
    localLocationAgeLabel: String = "Unknown",
    lastNfcTagSummary: String = "No NFC mission tag scanned",
    lastNfcTagType: String = "None",
    lastNfcTagId: String = "None",
    lastNfcTagLabel: String = "None",
    lastNfcTagMission: String = "None",
    lastNfcTagRaw: String = "",
    lastNfcTagScannedAt: Long? = null,
    fieldMetricsSessionDurationLabel: String = "Not started",
    fieldMetricsBatteryStartPercent: Int? = null,
    fieldMetricsBatteryCurrentPercent: Int? = null,
    fieldMetricsBatteryDrainLabel: String = "Unknown",
    lastIntent: String = "Mesh Health Check",
    lastDecision: String = "Waiting",
    meshStatus: String = "Idle",
    debugLines: List<String> = emptyList(),
    routeDecisionHistory: List<String> = emptyList(),
    missionAckRetryCount: Int = 0,
    missionAckRetryLimit: Int = 2,
    missionAckRetryStatusLabel: String = "Controlled ACK retry idle",
    missionAckLastPendingAt: Long? = null,
    missionAckLastRetryAt: Long? = null,
    missionAckRetryCooldownMs: Long = 15000L,
    missionAckLastSendSessionKeyLabel: String = "No mission send session",
    pathAttestationStatusLabel: String = "Path attestation planned",
    sessionKeyRotationStatusLabel: String = "Session key rotation planned",
    pathReceiptPolicyLabel: String = "Path receipts planned",
    relayHopAttestationPolicyLabel: String = "Relay hop attestation planned",
    sessionKeyRotationCount: Int = 0,
    sessionKeyRotationLastAt: Long? = null,
    currentSessionKeyLabel: String = "Session key not rotated",
    pathAttestationReceiptCount: Int = 0,
    lastPathAttestationReceiptLabel: String = "No path receipt generated",
    pathAttestationReceiptHistory: List<String> = emptyList(),
    trustedRerouteStatusLabel: String = "Trusted re-route idle",
    trustedRerouteAttemptCount: Int = 0,
    trustedRerouteLastAt: Long? = null,
    trustedRerouteLastBandLabel: String = "No relay score",
    trustedRerouteLastDecisionLabel: String = "Not evaluated",
    identity: DeviceIdentity? = null,
    tasks: List<AlphaTaskState> = emptyList(),
    eventLog: List<String> = emptyList(),
    trustedPeerLabel: String = "",
    aiSummary: String = "AI waiting for mesh events",
    aiRecommendedAction: String = "OBSERVE",
    aiConfidence: Float = 0f,
    aiHealthScore: Int = 60,
    peerProtocolVersion: String = "Unknown",
    peerSupportedTasks: String = "Unknown",
    compatibilityStatus: String = "Not checked",
    demoSequenceRunning: Boolean = false,
    demoSequenceStep: Int = 0,
    demoSequenceTotal: Int = 5,
    missionDemoRunning: Boolean = false,
    missionDemoStep: Int = 0,
    missionDemoTotal: Int = 5,
    peerCapabilitySummary: String = "Peer capability not checked",
    recommendedSafeTask: String = "WAIT_FOR_PEER",
    alphaVerifyRunning: Boolean = false,
    alphaVerifyStep: Int = 0,
    alphaVerifyTotal: Int = 6,
    fieldTestRunning: Boolean = false,
    fieldTestCheckCount: Int = 0,
    fieldTestDistanceLabel: String = "Unmarked",
    fieldTestEnvironment: String = "Indoor/outdoor",
    fieldTestChecklistRunning: Boolean = false,
    fieldTestChecklistStep: Int = 0,
    fieldTestChecklistTotal: Int = 5,
    connectionStartedAt: Long? = null,
    lastDisconnectedAt: Long? = null,
    lastReconnectedAt: Long? = null,
    reconnectCount: Int = 0,
    connectionStabilityScore: Int = 60,
    connectionStabilityLabel: String = "Not sampled",
    peerFreshnessScore: Int = 0,

    transportCapabilitySummary: String = "No transport capability scan yet",
    preferredTransportLabel: String = "Nearby Mesh",
    transportUpgradePolicyLabel: String = "Readiness only · no automatic switching",
    peerFreshnessStatusLabel: String = "No peer freshness sample",
    longestDisconnectLabel: String = "Unknown",
    lastConnectionStabilitySampleAt: Long? = null,
    buildLabel: String = "Alpha 5.4d-quick-actions-polish",
    protocolLabel: String = "0.5",
    fullTestRunning: Boolean = false,
    rangeProbeRunning: Boolean = false,
    rangeProbeSent: Int = 0,
    rangeProbeTotal: Int = 12,
    averageLatencyMs: Long? = null,
    completedCount: Int = 0,
    failedCount: Int = 0,
    pendingCount: Int = 0,
    onStartBrain: () -> Unit = {},
    onRunIntent: () -> Unit = {},
    onMeshPing: () -> Unit = {},
    onRefreshTrustedRoute: () -> Unit = {},
    onAlphaTask: (AlphaTaskType) -> Unit = {},
    onSendMissionMessage: (String, String) -> Unit = { _, _ -> },
    onSendMissionAck: () -> Unit = {},
    onMissionMessage: (String, String) -> Unit = { _, _ -> },
    onMissionAck: (String) -> Unit = {},
    onEvaluateMissionAckRetryPath: () -> Unit = {},
    onRunControlledMissionAckRetry: () -> Unit = {},
    onEvaluatePathAttestationPlan: () -> Unit = {},
    onRotateSessionScopedKey: () -> Unit = {},
    onGeneratePathAttestationReceipt: () -> Unit = {},
    onEvaluateTrustedRerouteAfterAckTimeout: () -> Unit = {},
    onSampleBatteryAndConnectionStability: () -> Unit = {},
    onGenerateFieldAnalyticsExportV2: () -> Unit = {},
    onRunTrustPolicyStressTest: () -> Unit = {},
    onTrustSelectedPeer: () -> Unit = {},
    onClearTrustedPeer: () -> Unit = {},
    onExportLogs: () -> Unit = {},
    onSimulateNfcMissionTag: () -> Unit = {},
    onRunFullMeshTest: () -> Unit = {},
    onRunRangeProbe: () -> Unit = {},
    onRunCompatibilityCheck: () -> Unit = {},
    onRunDemoSequence: () -> Unit = {},
    onRunMissionDemoSequence: () -> Unit = {},
    onRunAlphaVerification: () -> Unit = {},
    onSharePendingCoordinates: () -> Unit = {},
    onDenyCoordinateRequest: () -> Unit = {},
    onRefreshLocalLocationReadiness: () -> Unit = {},
    onStartFieldMetricsSession: () -> Unit = {},
    onRefreshFieldMetrics: () -> Unit = {},
    onStartEphemeralMissionGroup: () -> Unit = {},
    onClearEphemeralMissionGroup: () -> Unit = {},
    onActivateSeekMode: () -> Unit = {},
    onActivateDistressBeacon: () -> Unit = {},
    onActivateRescueFlag: () -> Unit = {},
    onSimulateSeekContact: () -> Unit = {},
    onStartBleSeekScan: () -> Unit = {},
    onStopBleSeekScan: () -> Unit = {},
    onClearSeekState: () -> Unit = {},
    onStartFieldTest: () -> Unit = {},
    onMarkFieldDistanceCheck: () -> Unit = {},
    onEndFieldTest: () -> Unit = {},
    onRunFieldTestChecklist: () -> Unit = {},
    onRunRelayFoundationTest: () -> Unit = {},
    onStormMode: () -> Unit = {},
    onEmergency: () -> Unit = {},
    rangeProbeSubmitted: Int = 0,
    rangeProbeReturned: Int = 0,
    fieldDiscoveryRequested: Boolean = false,
    fieldNearbyStatus: StormNearbyStatus = StormNearbyStatus.OFF,
    fieldNearbyError: String? = null,
    onPauseNearby: () -> Unit = {},
    receivedMissionMessageId: String? = null,
    receivedMissionSenderLabel: String? = null,
    receivedMissionMessageBody: String? = null,
    fieldExchangeStatus: String = "",
    selectedPeerVerificationCode: String = "",
    onApprovePhone: (String, String) -> Unit = { _, _ -> onTrustSelectedPeer() }
) {
    val visibleIntent = lastIntent.ifBlank { "Mesh Health Check" }
    val visibleDecision = lastDecision.ifBlank { "Waiting" }
    val visibleStatus = meshStatus.ifBlank { "Idle" }

    PollenTheme {
        FieldLayout(onStormMode, onEmergency) { positions, diagnosticsOpen, toggleDiagnostics, showPhone ->
            SectionTitle(stringResource(R.string.field_title))

            if (pendingCoordinateRequestLabel.isNotBlank() && pendingCoordinateRequestTaskId.isNotBlank() &&
                !pendingCoordinateRequestTaskId.equals("unknown", ignoreCase = true)
            ) {
                FieldPanel {
                    SectionTitle(stringResource(R.string.field_phone_location_request, pendingCoordinateRequestLabel))
                    Spacer(Modifier.height(8.dp))
                    FieldButtonPair(
                        stringResource(R.string.field_phone_share_once), onSharePendingCoordinates,
                        stringResource(R.string.field_phone_decline), onDenyCoordinateRequest
                    )
                }
            }

            NearbyFieldPhone(
                peerCount = peerCount,
                selectedPeerLabel = selectedPeerLabel,
                trustedPeerLabel = trustedPeerLabel,
                taskRouteReady = taskRouteReady,
                keyActive = keyModeLabel == "Key Active",
                verificationCode = selectedPeerVerificationCode,
                messageId = receivedMissionMessageId,
                messageSender = receivedMissionSenderLabel,
                messageBody = receivedMissionMessageBody,
                exchangeStatus = fieldExchangeStatus,
                discoveryRequested = fieldDiscoveryRequested,
                nearbyStatus = fieldNearbyStatus,
                nearbyError = fieldNearbyError,
                onStart = onStartBrain,
                onApprove = { onApprovePhone(selectedPeerLabel, selectedPeerVerificationCode) },
                onRequestLocation = { onAlphaTask(AlphaTaskType.REQUEST_COORDINATES) },
                onSendMessage = onSendMissionMessage,
                onReply = onSendMissionAck,
                modifier = Modifier.fieldAnchor(FieldSection.ACTIONS, positions)
            )
            if (coordinateConsentDiagnosticLabel.isNotBlank() && coordinateConsentDiagnosticLabel != fieldExchangeStatus) {
                Text(coordinateConsentDiagnosticLabel, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (lastPeerCoordinateReceivedAt != null && lastPeerCoordinateNavigationSummary.startsWith("NAV:")) {
                FieldPanel {
                    SectionTitle(stringResource(R.string.field_phone_last_location))
                    Text(lastPeerCoordinateLabel)
                    Text(lastPeerCoordinateNavigationSummary)
                    Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(lastPeerCoordinateReceivedAt)))
                }
            }
            FieldPanel {
                if (fieldDiscoveryRequested) {
                    TextButton(onClick = onPauseNearby) { Text(stringResource(R.string.field_nearby_pause)) }
                }
                TextButton(onClick = onExportLogs) { Text(stringResource(R.string.field_export_log)) }
                TextButton(onClick = toggleDiagnostics) {
                    Text(stringResource(if (diagnosticsOpen) R.string.field_phone_hide_tools else R.string.field_phone_show_tools))
                }
            }
            if (!diagnosticsOpen) return@FieldLayout

            FieldRangeCheck(
                running = rangeProbeRunning, attempts = rangeProbeSent, total = rangeProbeTotal,
                submitted = rangeProbeSubmitted, returned = rangeProbeReturned,
                onRunProbe = onRunRangeProbe, modifier = Modifier.fieldAnchor(FieldSection.RANGE, positions)
            )

            MissionControlHeroCard(
                connected = connected,
                peerCount = peerCount,
                trustedPeerLabel = trustedPeerLabel,
                completedCount = completedCount,
                failedCount = failedCount,
                aiHealthScore = aiHealthScore,
                missionModeLabel = missionModeLabel,
                missionAlertLabel = missionAlertLabel,
                taskRouteReady = taskRouteReady,
                encryptionModeLabel = encryptionModeLabel
            )

            CompactProofCardsSection(
                modifier = Modifier.fieldAnchor(FieldSection.EVIDENCE, positions),
                connected = connected,
                peerCount = peerCount,
                trustedPeerLabel = trustedPeerLabel,
                taskRouteReady = taskRouteReady,
                lastPeerCoordinateNavigationSummary = lastPeerCoordinateNavigationSummary,
                relayForwardCount = relayForwardCount,
                tasks = tasks
            )

            TransportReadinessCard(
                transportCapabilitySummary = transportCapabilitySummary,
                preferredTransportLabel = preferredTransportLabel,
                transportUpgradePolicyLabel = transportUpgradePolicyLabel
            )

            AlphaSafetyNoticeCard()

            CollapsiblePanel(
                title = "MISSION ACTION PRESETS",
                initiallyExpanded = false
            ) {
                SearchRescuePresetsCard(
                    tasks = tasks,
                    onSendMissionMessage = onSendMissionMessage,
                    onSendMissionAck = onSendMissionAck,
                    onActivateDistressBeacon = onActivateDistressBeacon,
                    onActivateRescueFlag = onActivateRescueFlag
                )
            }

            TricorderReadinessPreviewCard(
                seekModeLabel = seekModeLabel,
                seekBleScannerLabel = seekBleScannerLabel,
                seekBleContactCount = seekBleContactCount,
                droneRoboticsBridgeLabel = "Planned / inactive"
            )

            LocalSpatialScanReadinessCard(
                lastPeerCoordinateNavigationSummary = lastPeerCoordinateNavigationSummary,
                lastPeerCoordinateDistanceLabel = lastPeerCoordinateDistanceLabel,
                lastPeerCoordinateBearingLabel = lastPeerCoordinateBearingLabel,
                seekBleContactCount = seekBleContactCount
            )

            PeerRadarPreviewCard(
                peerCount = peerCount,
                trustedPeerLabel = trustedPeerLabel,
                taskRouteReady = taskRouteReady,
                lastPeerCoordinateNavigationSummary = lastPeerCoordinateNavigationSummary,
                lastPeerCoordinateDistanceLabel = lastPeerCoordinateDistanceLabel,
                lastPeerCoordinateBearingLabel = lastPeerCoordinateBearingLabel,
                lastPeerCoordinateFreshnessLabel = lastPeerCoordinateFreshnessLabel,
                seekBleContactCount = seekBleContactCount,
                relayForwardCount = relayForwardCount
            )

            ExportVerificationSnapshotCard(
                lastPeerCoordinateNavigationSummary = lastPeerCoordinateNavigationSummary,
                lastPeerCoordinateDistanceLabel = lastPeerCoordinateDistanceLabel,
                lastPeerCoordinateBearingLabel = lastPeerCoordinateBearingLabel,
                seekBleScannerLabel = seekBleScannerLabel,
                seekBleContactCount = seekBleContactCount
            )

            CollapsiblePanel(
                title = "FIELD PROOF DETAILS",
                initiallyExpanded = false
            ) {
                FieldProofCard(
                    buildLabel = buildLabel,
                    peerCount = peerCount,
                    trustedPeerLabel = trustedPeerLabel,
                    trustVisualLabel = trustVisualLabel(
                        trustedPeerLabel = trustedPeerLabel,
                        peerCount = peerCount,
                        taskRouteReady = taskRouteReady,
                        peerFreshnessLabel = peerFreshnessLabel,
                        lastNfcTagScannedAt = lastNfcTagScannedAt
                    ),
                    encryptionModeLabel = encryptionModeLabel,
                    taskRouteReady = taskRouteReady,
                    lastPeerCoordinateNavigationSummary = lastPeerCoordinateNavigationSummary,
                    lastNfcTagSummary = lastNfcTagSummary,
                    messageProofReady = tasks.any {
                        it.result?.contains("MISSION_MESSAGE_RECEIVED", ignoreCase = true) == true ||
                            it.result?.contains("FIELD_NOTE_RECEIVED", ignoreCase = true) == true
                    },
                    ackProofReady = tasks.any {
                        it.result?.contains("MISSION_ACK_RECEIVED", ignoreCase = true) == true ||
                            it.result?.contains("FIELD_REPORT_ACK", ignoreCase = true) == true ||
                            it.result?.contains("CHECKIN_OK", ignoreCase = true) == true
                    },
                    onStartBrain = onStartBrain,
                    onTrustSelectedPeer = showPhone,
                    onSendMissionMessage = { onSendMissionMessage("Two-phone direct message test", "NORMAL") },
                    onSendMissionAck = onSendMissionAck,
                    onRequestCoordinates = { onAlphaTask(AlphaTaskType.REQUEST_COORDINATES) },
                    onSimulateNfcMissionTag = onSimulateNfcMissionTag,
                    onExportLogs = onExportLogs
                )
            }

            CollapsiblePanel(
                title = stringResource(R.string.field_guide),
                modifier = Modifier.fieldAnchor(FieldSection.GUIDE, positions),
                initiallyExpanded = false
            ) {
                TesterQuickStartCard(
                    connected = connected,
                    peerCount = peerCount,
                    trustedPeerLabel = trustedPeerLabel,
                    completedCount = completedCount,
                    failedCount = failedCount,
                    onStartBrain = onStartBrain,
                    onTrustSelectedPeer = showPhone,
                    onRefreshLocalLocationReadiness = onRefreshLocalLocationReadiness,
                    onSendMissionMessage = onSendMissionMessage,
                    onSendMissionAck = onSendMissionAck,
                    onDeviceStatus = { onAlphaTask(AlphaTaskType.DEVICE_STATUS) },
                    onRequestCoordinates = { onAlphaTask(AlphaTaskType.REQUEST_COORDINATES) },
                    onExportLogs = onExportLogs
                )

                Spacer(modifier = Modifier.height(12.dp))

                NfcMissionTagCard(
                    lastNfcTagSummary = lastNfcTagSummary,
                    lastNfcTagType = lastNfcTagType,
                    lastNfcTagId = lastNfcTagId,
                    lastNfcTagLabel = lastNfcTagLabel,
                    lastNfcTagMission = lastNfcTagMission,
                    lastNfcTagRaw = lastNfcTagRaw,
                    lastNfcTagScannedAt = lastNfcTagScannedAt,
                    onSimulateNfcMissionTag = onSimulateNfcMissionTag
                )
            }

            CollapsiblePanel(
                title = "TESTER READINESS + GUIDE",
                initiallyExpanded = false
            ) {
                SectionTitle("TESTER READINESS CHECKLIST")

                Spacer(modifier = Modifier.height(12.dp))

                InfoLine("Peer", if (peerCount > 0) "PASS · peer detected" else "WAIT · open the Field console on both phones and move them closer")
                InfoLine("Trust", if (trustedPeerLabel.isNotBlank()) "PASS · $trustedPeerLabel" else "WAIT · trust selected peer")
                InfoLine("Route", if (taskRouteReady) "PASS · task route ready" else "WAIT · refresh trusted route")
                InfoLine("Pairing", if (keyModeLabel.contains("Active", ignoreCase = true)) "PASS · key active" else "WAIT · pairing/key inactive")
                InfoLine("Encryption", encryptionModeLabel)
                InfoLine("Navigation", if (lastPeerCoordinateNavigationSummary.startsWith("NAV:")) "PASS · $lastPeerCoordinateDistanceLabel · $lastPeerCoordinateBearingLabel" else "WAIT · request peer coordinates")
                InfoLine("Route policy", if (trustedPeerLabel.isNotBlank() && taskRouteReady) "${trustVisualLabel(trustedPeerLabel, peerCount, taskRouteReady, peerFreshnessLabel, lastNfcTagScannedAt)} · mission route allowed" else if (peerCount > 0) "${trustVisualLabel(trustedPeerLabel, peerCount, taskRouteReady, peerFreshnessLabel, lastNfcTagScannedAt)} · health/discovery only" else "${trustVisualLabel(trustedPeerLabel, peerCount, taskRouteReady, peerFreshnessLabel, lastNfcTagScannedAt)} · no peer")
                InfoLine("ACK policy", if (tasks.any { it.result?.contains("MISSION_ACK_RECEIVED", ignoreCase = true) == true || it.result?.contains("FIELD_REPORT_ACK", ignoreCase = true) == true || it.result?.contains("CHECKIN_OK", ignoreCase = true) == true }) "ACK_CONFIRMED · mission ACK observed" else if (tasks.any { it.taskType.contains("FIELD_REPORT", ignoreCase = true) || it.taskType.contains("NODE_CHECKIN", ignoreCase = true) || it.taskType.contains("RESOURCE_STATUS", ignoreCase = true) || it.result?.contains("MISSION_MESSAGE_RECEIVED", ignoreCase = true) == true }) "PENDING_ACK · wait, retry only on trusted route" else "NOT_TESTED · run Mission Demo / Send Field Report + confirm ACK")
                InfoLine("ACK action", if (trustedPeerLabel.isNotBlank() && taskRouteReady) "Trusted retry path available if ACK times out" else if (peerCount > 0) "Do not retry mission over provisional route" else "No retry path · no peer")
                InfoLine("Local location", localLocationReadinessLabel)
                InfoLine("SEEK", seekModeLabel)
                InfoLine("Field test", if (fieldTestRunning) "RUNNING · $fieldTestDistanceLabel" else "READY")
                InfoLine("Recommended", missionRecommendedAction)

                Spacer(modifier = Modifier.height(14.dp))

                SectionTitle("FIELD TEST GUIDE")

                Spacer(modifier = Modifier.height(12.dp))

                InfoLine("1", stringResource(R.string.field_open_phones))
                InfoLine("2", "Confirm peer appears")
                InfoLine("3", "Approve trust on receiving phone")
                InfoLine("4", "Send PING or DEVICE_STATUS")
                InfoLine("5", "Request coordinates and approve")
                InfoLine("6", "Confirm NAV distance + bearing")
                InfoLine("7", "Send mission message")
                InfoLine("8", "Send ACK")
                InfoLine("9", "Run relay test with 3 phones")
                InfoLine("10", "Export tester log")
            }

            CollapsiblePanel(
                title = "SYSTEM BADGES",
                initiallyExpanded = false
            ) {
                InfoLine("Build", buildLabel)
                InfoLine("Protocol", protocolLabel)
                InfoLine("Trust", "${trustVisualLabel(trustedPeerLabel, peerCount, taskRouteReady, peerFreshnessLabel, lastNfcTagScannedAt)} · ${trustedPeerLabel.ifBlank { "No trusted peer" }}")
                InfoLine("Pairing", keyModeLabel)
                InfoLine("Encryption", encryptionModeLabel)
                InfoLine("Compatibility audit", compatibilityStatus)
                InfoLine("Location policy", "Explicit approval only")
                InfoLine("AI action", aiRecommendedAction)
            }

            CollapsiblePanel(
                title = "MISSION ADVISOR",
                initiallyExpanded = false
            ) {
                InfoLine("Mode", missionModeLabel)
                InfoLine("Readiness", "$missionReadinessScore/100 · $missionReadinessLabel")
                InfoLine("Suggested next step", missionRecommendedAction)
                InfoLine("Alert", missionAlertLabel)
                InfoLine("Peer", selectedPeerLabel.ifBlank { "No selected peer" })
                InfoLine("Encryption", encryptionModeLabel)
                InfoLine("Control policy", "Human-approved actions only")

                Spacer(modifier = Modifier.height(10.dp))

                FieldButton(
                    text = stringResource(R.string.storm_nearby_retry),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onStartBrain
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Run Suggested Action",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when {
                        missionRecommendedAction == NEARBY_DISCOVERY_ACTION -> {
                            onStartBrain()
                        }

                        missionRecommendedAction.contains("Trust", ignoreCase = true) ||
                            missionRecommendedAction.contains("Re-trust", ignoreCase = true) -> {
                            showPhone()
                        }

                        missionRecommendedAction.contains("Request peer coordinates", ignoreCase = true) ||
                            missionRecommendedAction.contains("Refresh peer coordinates", ignoreCase = true) -> {
                            onAlphaTask(AlphaTaskType.REQUEST_COORDINATES)
                        }

                        missionRecommendedAction.contains("Refresh trusted route", ignoreCase = true) -> {
                            onRefreshTrustedRoute()
                        }

                        missionRecommendedAction.contains("Move closer", ignoreCase = true) ||
                            missionRecommendedAction.contains("fresh route", ignoreCase = true) -> {
                            onRefreshTrustedRoute()
                        }

                        missionRecommendedAction.contains("Mission ready", ignoreCase = true) -> {
                            onRunMissionDemoSequence()
                        }

                        missionRecommendedAction.contains("Approve or deny", ignoreCase = true) -> {
                            // Consent buttons are shown directly in the Coordinate Consent panel.
                        }

                        else -> {
                            onMeshPing()
                        }
                    }
                }
            }

            if (coordinateConsentDiagnosticLabel.isNotBlank()) {
                Text(
                    text = "Coordinate Consent Diagnostic",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                InfoLine("Status", coordinateConsentDiagnosticLabel)
                InfoLine("Action", "Refresh trusted route and retry coordinate request.")
                Spacer(Modifier.height(8.dp))
            }

            if (
                missionModeLabel == "ROUTE_STALE" ||
                (trustedPeerLabel.isNotBlank() && encryptionModeLabel == "Peer-to-peer" && (!taskRouteReady || peerFreshnessLabel != "Fresh"))
            ) {
                FieldPanel {
                    SectionTitle("ROUTE STALE — REFRESH TRUSTED MESH")

                    Spacer(modifier = Modifier.height(12.dp))

                    InfoLine("Trusted peer", trustedPeerLabel.ifBlank { "None" })
                    InfoLine("Route", if (taskRouteReady) "Route present" else "Route not ready")
                    InfoLine("Freshness", peerFreshnessLabel)
                    InfoLine("Pairing", keyModeLabel)
                    InfoLine("Encryption", encryptionModeLabel)
                    InfoLine("Action", "Refresh route before sending mission tasks")

                    Spacer(modifier = Modifier.height(10.dp))

                    FieldButton(
                        text = "Refresh Trusted Route",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        onRefreshTrustedRoute()
                    }
                }
            }


            CollapsiblePanel(
                title = stringResource(R.string.field_advanced),
                modifier = Modifier.fieldAnchor(FieldSection.ADVANCED, positions),
                initiallyExpanded = false
            ) {
                InfoLine("Mode", "Advanced controls and logs")

            FieldPanel {
                SectionTitle("ADVANCED FIELD ACTIONS")

                Spacer(modifier = Modifier.height(12.dp))

                FieldButton(
                    text = "Request Peer Coordinates",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    onAlphaTask(AlphaTaskType.REQUEST_COORDINATES)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Send Node Check-In",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    onAlphaTask(AlphaTaskType.NODE_CHECKIN)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Activate Distress Beacon",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onActivateDistressBeacon
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Activate Rescue Flag",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onActivateRescueFlag
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Start BLE SEEK Scan",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onStartBleSeekScan
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Stop BLE SEEK Scan",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onStopBleSeekScan
                )
            }

            }

            FieldPanel {
                SectionTitle("ADVANCED LAST RESULT")

                Spacer(modifier = Modifier.height(12.dp))

                InfoLine("Mission summary", missionSummary)
                InfoLine("Navigation", lastPeerCoordinateNavigationSummary)
                InfoLine("SEEK contact", seekContactLabel)
                InfoLine("Distress signal", lastDistressSignalLabel)
                InfoLine("Mesh", meshStatus)
                InfoLine("Last decision", lastDecision)
            }

            FieldPanel {
                SectionTitle("ADVANCED MISSION DETAILS")

                Spacer(modifier = Modifier.height(12.dp))

                InfoLine("Mission mode", missionModeLabel)
                InfoLine("Mission alert", missionAlertLabel)
                InfoLine("Mission readiness", "$missionReadinessScore/100")
                InfoLine("Readiness", missionReadinessLabel)
                InfoLine("Breakdown", missionReadinessBreakdown)
                InfoLine("Recommended action", missionRecommendedAction)
                InfoLine("Mission group", missionGroupLabel)
                InfoLine("Relay forwards", relayForwardCount.toString())
                InfoLine("Last relay", lastRelayLabel)

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Run Relay Foundation Test",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRunRelayFoundationTest
                )
                InfoLine("Infrastructure", infrastructureLabel)
                InfoLine("Mission summary", missionSummary)
                InfoLine("Console", "Primary demo flow is now the top card stack")

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = if (missionGroupActive) "Mission Group Active" else "Start Ephemeral Mission Group",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    onStartEphemeralMissionGroup()
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Clear Mission Group",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    onClearEphemeralMissionGroup()
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Run Suggested Action",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when {
                        missionRecommendedAction == NEARBY_DISCOVERY_ACTION -> {
                            onStartBrain()
                        }

                        missionRecommendedAction.contains("Trust", ignoreCase = true) ||
                            missionRecommendedAction.contains("Re-trust", ignoreCase = true) -> {
                            showPhone()
                        }

                        missionRecommendedAction.contains("Request peer coordinates", ignoreCase = true) ||
                            missionRecommendedAction.contains("Refresh peer coordinates", ignoreCase = true) -> {
                            onAlphaTask(AlphaTaskType.REQUEST_COORDINATES)
                        }

                        missionRecommendedAction.contains("Refresh trusted route", ignoreCase = true) -> {
                            onRefreshTrustedRoute()
                        }

                        missionRecommendedAction.contains("Move closer", ignoreCase = true) ||
                            missionRecommendedAction.contains("fresh route", ignoreCase = true) -> {
                            onRefreshTrustedRoute()
                        }

                        missionRecommendedAction.contains("Mission ready", ignoreCase = true) -> {
                            onRunMissionDemoSequence()
                        }

                        else -> {
                            onMeshPing()
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                InfoLine("Route", if (taskRouteReady) "Fresh route ready" else "Waiting for route")
                InfoLine("Peer", selectedPeerLabel.ifBlank { "No selected peer" })
                InfoLine("Freshness", peerFreshnessLabel)
                InfoLine("Encryption", encryptionModeLabel)
                InfoLine("Navigation", lastPeerCoordinateNavigationSummary)

                if (lastPeerCoordinateLabel != "None") {
                    InfoLine("Peer coordinates", lastPeerCoordinateLabel)
                    InfoLine("Distance estimate", lastPeerCoordinateDistanceLabel)
                    InfoLine("Bearing", lastPeerCoordinateBearingLabel)
                    InfoLine("Peer fix age", lastPeerCoordinateFixAgeLabel)
                    InfoLine("Fix quality", lastPeerCoordinateQualityLabel)
                    InfoLine("Accuracy", lastPeerCoordinateAccuracyLabel)
                    InfoLine("Fix confidence", lastPeerCoordinateConfidenceLabel)
                    InfoLine("Coordinate freshness", lastPeerCoordinateFreshnessLabel)
                    InfoLine("Received age", displayDurationFrom(lastPeerCoordinateReceivedAt))
                } else {
                    InfoLine("Coordinate status", "No peer coordinate fix yet · check sender local location readiness")
                }
            }

            FieldPanel {
                SectionTitle("ADVANCED SEEK / RESCUE DETAILS")

                Spacer(modifier = Modifier.height(12.dp))

                InfoLine("SEEK mode", seekModeLabel)
                InfoLine("Summary", seekSummary)
                InfoLine("Distress beacon", distressBeaconLabel)
                InfoLine("Rescue flag", rescueFlagLabel)
                InfoLine("Last distress signal", lastDistressSignalLabel)
                InfoLine("Signal age", displayDurationFrom(lastDistressSignalAt))
                InfoLine("SEEK contact", seekContactLabel)
                InfoLine("RSSI", seekContactRssiLabel)
                InfoLine("Confidence", seekContactConfidenceLabel)
                InfoLine("Contact age", displayDurationFrom(seekContactLastSeenAt))
                InfoLine("BLE scanner", seekBleScannerLabel)
                InfoLine("BLE contacts", seekBleContactCount.toString())
                InfoLine("SEEK reports sent", seekContactBroadcastCount.toString())
                InfoLine("Last SEEK report", lastSeekBroadcastLabel)
                InfoLine("Safety", "Anonymous presence only · no identity extraction")

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Activate SEEK Mode",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onActivateSeekMode
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Activate Distress Beacon",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onActivateDistressBeacon
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Activate Rescue Flag",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onActivateRescueFlag
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Simulate SEEK Contact",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onSimulateSeekContact
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Start BLE SEEK Scan",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onStartBleSeekScan
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Stop BLE SEEK Scan",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onStopBleSeekScan
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Clear SEEK / Distress State",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onClearSeekState
                )
            }

            FieldPanel {
                SectionTitle("ADVANCED FIELD TEST METRICS")

                Spacer(modifier = Modifier.height(12.dp))

                InfoLine("Session duration", fieldMetricsSessionDurationLabel)
                InfoLine("Battery start", fieldMetricsBatteryStartPercent?.let { "$it%" } ?: "Unknown")
                InfoLine("Battery current", fieldMetricsBatteryCurrentPercent?.let { "$it%" } ?: "Unknown")
                InfoLine("Battery drain", fieldMetricsBatteryDrainLabel)
                InfoLine("Relay forwards", relayForwardCount.toString())
                InfoLine("BLE contacts", seekBleContactCount.toString())
                InfoLine("SEEK reports", seekContactBroadcastCount.toString())

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Start Field Metrics",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onStartFieldMetricsSession
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Refresh Field Metrics",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRefreshFieldMetrics
                )
            }

            FieldPanel {
                SectionTitle("ADVANCED LOCAL LOCATION READINESS")

                Spacer(modifier = Modifier.height(12.dp))

                InfoLine("Ready to share", localLocationReadinessLabel)
                InfoLine("Local fix", localLocationFixLabel)
                InfoLine("Accuracy", localLocationAccuracyLabel)
                InfoLine("Fix age", localLocationAgeLabel)

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Refresh My Location Readiness",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRefreshLocalLocationReadiness
                )
            }

            FieldPanel {
                SectionTitle("COORDINATE CONSENT · SHARE OR DENY")

                Spacer(modifier = Modifier.height(12.dp))

                if (pendingCoordinateRequestLabel.isBlank()) {
                    InfoLine("Status", "No peer is asking for your location right now")
                    InfoLine("Policy", "Coordinates require explicit local share")
                } else {
                    InfoLine("Status", "Peer is waiting for your approval")
                    InfoLine("Requester", pendingCoordinateRequestLabel)
                    InfoLine("Request task", pendingCoordinateRequestTaskId.ifBlank { "Unknown" })
                    InfoLine("Received", displayTimestamp(pendingCoordinateRequestAt))
                    InfoLine("Policy", "Only share if you trust this peer and it is safe.")

                    Spacer(modifier = Modifier.height(8.dp))

                    FieldButton(
                        text = "Share Coordinates",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        onSharePendingCoordinates()
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FieldButton(
                        text = "Deny",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        onDenyCoordinateRequest()
                    }
                }
            }

            FieldPanel {
                SectionTitle("ADVANCED MESH TEST SUMMARY")

                Spacer(modifier = Modifier.height(12.dp))

                InfoLine("Health", meshHealthLabel(connected, failedCount, pendingCount))
                InfoLine("Peers", peerCount.toString())
                InfoLine("Completed", completedCount.toString())
                InfoLine("Failed", failedCount.toString())
                InfoLine("Pending", pendingCount.toString())
                InfoLine("Average latency", averageLatencyMs?.let { "${it}ms" } ?: "No latency yet")
                InfoLine("Full test", if (fullTestRunning) "Running" else "Ready")
                InfoLine("Demo sequence", if (demoSequenceRunning) "$demoSequenceStep/$demoSequenceTotal running" else "Ready")
                InfoLine("Mission demo", if (missionDemoRunning) "$missionDemoStep/$missionDemoTotal running" else "Ready")
                InfoLine("Alpha verify", if (alphaVerifyRunning) "$alphaVerifyStep/$alphaVerifyTotal running" else "Ready")
                InfoLine("Field test", if (fieldTestRunning) "Running · $fieldTestDistanceLabel" else "Ready")
                InfoLine("Range probe", if (rangeProbeRunning) "$rangeProbeSent/$rangeProbeTotal running" else "Ready")
            }

            CollapsiblePanel(
                title = "FIELD DISTANCE TEST",
                initiallyExpanded = false
            ) {

                InfoLine("Status", if (fieldTestRunning) "Running" else "Ready")
                InfoLine("Checklist", if (fieldTestChecklistRunning) "$fieldTestChecklistStep/$fieldTestChecklistTotal running" else "Ready")
                InfoLine("Checks", fieldTestCheckCount.toString())
                InfoLine("Distance", fieldTestDistanceLabel)
                InfoLine("Environment", fieldTestEnvironment)
                InfoLine("Peer count", peerCount.toString())
                InfoLine("AI health", "$aiHealthScore/100")

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = if (fieldTestRunning) "Field Test Running" else "Start Field Test",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onStartFieldTest
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = if (fieldTestChecklistRunning) "Checklist Running" else "Run Field Test Checklist",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRunFieldTestChecklist
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Mark Distance Check",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onMarkFieldDistanceCheck
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "End Field Test",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onEndFieldTest
                )
            }

            CollapsiblePanel(
                title = "3-PHONE RELAY CHECKLIST",
                initiallyExpanded = false
            ) {
                InfoLine("Phone A", "Sender · press Run Relay Foundation Test")
                InfoLine("Phone B", "Middle relay · watch for Relay candidate / forwarded")
                InfoLine("Phone C", "Receiver · watch for mission message or field note")
                InfoLine("Allowed", "MESH_ECHO / FIELD_NOTE / mission messages")
                InfoLine("Blocked", "Sensitive coordinate relay is disabled")
                InfoLine("Pass", "Relay forwarded once and no duplicate loop")
                InfoLine("Relay forwards", relayForwardCount.toString())
                InfoLine("Last relay", lastRelayLabel)

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Run Relay Foundation Test",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRunRelayFoundationTest
                )
            }


            CollapsiblePanel(
                title = "CONNECTION STABILITY",
                initiallyExpanded = false
            ) {

                InfoLine("Uptime", displayDurationFrom(connectionStartedAt))
                InfoLine("Reconnects", reconnectCount.toString())
                InfoLine("Last drop", displayTimestamp(lastDisconnectedAt))
                InfoLine("Last reconnect", displayTimestamp(lastReconnectedAt))
            }

            CollapsiblePanel(
                title = "EXPORT REPORT",
                initiallyExpanded = false
            ) {

                InfoLine("Build", buildLabel)
                InfoLine("Peer", if (peerCount > 0) "Visible" else "Not visible")
                InfoLine("Tasks", "Completed $completedCount · Failed $failedCount · Pending $pendingCount")
                InfoLine("Average latency", averageLatencyMs?.let { "${it}ms" } ?: "No latency yet")
                InfoLine("AI health", "$aiHealthScore/100")
                InfoLine("Compatibility audit", compatibilityStatus)
                InfoLine("Trust", "${trustVisualLabel(trustedPeerLabel, peerCount, taskRouteReady, peerFreshnessLabel, lastNfcTagScannedAt)} · ${trustedPeerLabel.ifBlank { "No trusted peer" }}")
            }

            CollapsiblePanel(
                title = "DEVICE IDENTITY",
                initiallyExpanded = false
            ) {

                InfoLine("Name", identity?.displayName ?: stringResource(R.string.field_node))
                InfoLine("Node ID", identity?.nodeId ?: "Creating identity")
                InfoLine("Model", identity?.modelName ?: "Unknown")
                InfoLine("Role", identity?.role?.name ?: "WORKER")
                InfoLine("Build", buildLabel)
                InfoLine("Protocol", protocolLabel)
            }

            CollapsiblePanel(
                title = "BRAIN STATUS",
                initiallyExpanded = false
            ) {

                InfoLine("Current test", visibleIntent)
                InfoLine("Last decision", visibleDecision)
                InfoLine("Mesh status", visibleStatus)
                InfoLine("Peer count", peerCount.toString())
            }

            CollapsiblePanel(
                title = "AI MESH HEALTH",
                initiallyExpanded = false
            ) {

                InfoLine("Score", "$aiHealthScore/100")
                InfoLine("Assessment", aiHealthLabel(aiHealthScore))
                InfoLine("AI summary", aiSummary)
                InfoLine("Recommended action", aiRecommendedAction)
                InfoLine("Confidence", "${(aiConfidence * 100).toInt()}%")
            }

            CollapsiblePanel(
                title = stringResource(R.string.field_compatibility),
                initiallyExpanded = false
            ) {

                InfoLine("Status", compatibilityStatus)
                InfoLine("Capability", peerCapabilitySummary)
                InfoLine("Recommended safe task", recommendedSafeTask)
                InfoLine("Protocol", peerProtocolVersion)
                InfoLine(
                    "Supported tasks",
                    if (peerSupportedTasks.length > 120) {
                        peerSupportedTasks.take(120) + "..."
                    } else {
                        peerSupportedTasks
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton(
                    text = "Run Compatibility Audit",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRunCompatibilityCheck
                )
            }

            


            CollapsiblePanel(
                title = stringResource(R.string.field_test_controls),
                initiallyExpanded = false
            ) {

                InfoLine("Recommended operational flow", "Mesh → Trust → Message → ACK → NAV → Export")
                InfoLine("Safe task", recommendedSafeTask)
                InfoLine("Compatibility audit", compatibilityStatus)

                Spacer(modifier = Modifier.height(10.dp))

                FieldButton(
                    text = if (fullTestRunning) "Full Mesh Test Running" else "Run Internal Mesh Test",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRunFullMeshTest
                )

                FieldButton(
                    text = if (demoSequenceRunning) "Demo Sequence $demoSequenceStep/$demoSequenceTotal" else "Run Internal Demo Sequence",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRunDemoSequence
                )

                FieldButton(
                    text = if (missionDemoRunning) "Mission Demo $missionDemoStep/$missionDemoTotal" else "Run Guided Mission Demo",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRunMissionDemoSequence
                )

                FieldButton(
                    text = if (alphaVerifyRunning) "Alpha Verification $alphaVerifyStep/$alphaVerifyTotal" else "Run Alpha Verification",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRunAlphaVerification
                )

                FieldButton(
                    text = if (rangeProbeRunning) "Range Probe $rangeProbeSent/$rangeProbeTotal" else "Run Range Probe",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRunRangeProbe
                )
            }

            FieldButton(
                text = "Export Tester Log",
                modifier = Modifier.fillMaxWidth(),
                onClick = onExportLogs
            )

            CollapsiblePanel(
                title = "MESH NETWORK",
                initiallyExpanded = false
            ) {

                InfoLine("Connection", if (connected) "Connected" else "Searching")
                InfoLine("Visible peers", peerCount.toString())
                InfoLine("Active test", "Peer Discovery Test")
                InfoLine("Task routing", if (connected) "Peer route available" else "Local device")
                InfoLine("Queue", "${tasks.count { it.status.name == "PENDING" }} pending")
            }

            CollapsiblePanel(
                title = stringResource(R.string.field_diagnostics),
                initiallyExpanded = false
            ) {

                FieldButton("Device Status") {
                    onAlphaTask(AlphaTaskType.DEVICE_STATUS)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Battery Status") {
                    onAlphaTask(AlphaTaskType.BATTERY_STATUS)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Device Vitals") {
                    onAlphaTask(AlphaTaskType.DEVICE_VITALS)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Beacon Peer · Vibration") {
                    onAlphaTask(AlphaTaskType.BEACON_PEER)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Trust Selected Peer") {
                    showPhone()
                }

                FieldButton("Clear Trust") {
                    onClearTrustedPeer()
                }

                FieldButton("Location Snapshot · Trusted Only") {
                    onAlphaTask(AlphaTaskType.LOCATION_SNAPSHOT)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Mission Status") {
                    onAlphaTask(AlphaTaskType.MISSION_STATUS)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Node Check-In") {
                    onAlphaTask(AlphaTaskType.NODE_CHECKIN)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Request Peer Coordinates") {
                    onAlphaTask(AlphaTaskType.REQUEST_COORDINATES)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Share My Coordinates · Explicit") {
                    onAlphaTask(AlphaTaskType.SHARE_COORDINATES)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Resource Status") {
                    onAlphaTask(AlphaTaskType.RESOURCE_STATUS)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Evac Marker") {
                    onAlphaTask(AlphaTaskType.EVAC_MARKER)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("SEEK Scan Foundation") {
                    onAlphaTask(AlphaTaskType.SEEK_SCAN)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Device Presence Report") {
                    onAlphaTask(AlphaTaskType.DEVICE_PRESENCE_REPORT)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Drone Relay Contact") {
                    onAlphaTask(AlphaTaskType.DRONE_RELAY_CONTACT)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Airspace Watch") {
                    onAlphaTask(AlphaTaskType.AIRSPACE_WATCH)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Send Field Note") {
                    onAlphaTask(AlphaTaskType.FIELD_NOTE)
                }

                
                FieldButton("Evaluate ACK Retry Path") {
                    onEvaluateMissionAckRetryPath()
                }


                Text(
                    text = "Controlled ACK Retry",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Policy: mission ACK only · trusted route required · no unsafe autonomous re-route",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Retry count: $missionAckRetryCount / $missionAckRetryLimit",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Status: $missionAckRetryStatusLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Cooldown: ${missionAckRetryCooldownMs}ms",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Pending ACK at: ${missionAckLastPendingAt ?: "None"}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Mission send session: $missionAckLastSendSessionKeyLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                FieldButton("Run Controlled ACK Retry") {
                    onRunControlledMissionAckRetry()
                }


                Text(
                    text = "Path Attestation / Key Rotation Plan",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Path attestation: $pathAttestationStatusLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Session keys: $sessionKeyRotationStatusLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Path receipts: $pathReceiptPolicyLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Relay hop proof: $relayHopAttestationPolicyLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                FieldButton("Evaluate Path Attestation Plan") {
                    onEvaluatePathAttestationPlan()
                }


                Text(
                    text = "Session Key Rotation",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Current session key: $currentSessionKeyLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Rotation count: $sessionKeyRotationCount",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Status: $sessionKeyRotationStatusLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                FieldButton("Rotate Session Key") {
                    onRotateSessionScopedKey()
                }


                Text(
                    text = "Path Attestation Receipts",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Receipt count: $pathAttestationReceiptCount",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Last receipt: $lastPathAttestationReceiptLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                if (pathAttestationReceiptHistory.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    pathAttestationReceiptHistory.take(5).forEach { receipt ->
                        Text(
                            text = receipt,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                FieldButton("Generate Path Receipt") {
                    onGeneratePathAttestationReceipt()
                }


                Text(
                    text = "Trusted Re-route After ACK Timeout",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Policy: mission only · ACK timeout required · path receipt + session key + GOOD/STRONG relay score",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Status: $trustedRerouteStatusLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Attempts: $trustedRerouteAttemptCount",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Last relay band: $trustedRerouteLastBandLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Last route decision: $trustedRerouteLastDecisionLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                FieldButton("Evaluate Trusted Re-route") {
                    onEvaluateTrustedRerouteAfterAckTimeout()
                }


                Text(
                    text = "Battery / Connection Stability",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Stability: $connectionStabilityLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Battery drain: $fieldMetricsBatteryDrainLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Session duration: $fieldMetricsSessionDurationLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Reconnects: $reconnectCount",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Disconnect duration: $longestDisconnectLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = "Peer freshness: $peerFreshnessStatusLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                FieldButton("Sample Stability") {
                    onSampleBatteryAndConnectionStability()
                }


                FieldButton("Generate Analytics Export v2") {
                    onGenerateFieldAnalyticsExportV2()
                }
                Spacer(Modifier.height(12.dp))


                Spacer(Modifier.height(12.dp))


                Spacer(Modifier.height(12.dp))


                Spacer(Modifier.height(12.dp))


                Spacer(Modifier.height(12.dp))


                Spacer(Modifier.height(12.dp))


                Spacer(Modifier.height(12.dp))



                
                FieldButton("Run Trust Policy Stress Test") {
                    onRunTrustPolicyStressTest()
                }


                Text(
                    text = "Route Decision History",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                if (routeDecisionHistory.isEmpty()) {
                    Text(
                        text = "No route decisions recorded yet. Run Trust Policy Stress Test.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                } else {
                    routeDecisionHistory.take(10).forEach { decisionLine ->
                        Text(
                            text = decisionLine,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))



                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Sim Help Signal · Test Only") {
                    onAlphaTask(AlphaTaskType.SIMULATED_HELP_SIGNAL)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Mesh Echo") {
                    onAlphaTask(AlphaTaskType.MESH_ECHO)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Ping Peer") {
                    onAlphaTask(AlphaTaskType.PING)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Protocol Version") {
                    onAlphaTask(AlphaTaskType.PROTOCOL_VERSION)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Supported Tasks") {
                    onAlphaTask(AlphaTaskType.SUPPORTED_TASKS)
                }

                Spacer(modifier = Modifier.height(8.dp))

                FieldButton("Node Health") {
                    onAlphaTask(AlphaTaskType.NODE_HEALTH)
                }
            }

            CollapsiblePanel(
                title = "TASK CONSOLE",
                initiallyExpanded = false
            ) {

                if (tasks.isEmpty()) {
                    InfoLine("Status", "No alpha tasks yet")
                } else {
                    tasks.take(6).forEach { task ->
                        TaskLine(task)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }

            CollapsiblePanel(
                title = "EVENT LOG",
                initiallyExpanded = false
            ) {

                if (eventLog.isEmpty()) {
                    InfoLine("Status", "Waiting for mesh events")
                } else {
                    eventLog.take(10).forEachIndexed { index, line ->
                        InfoLine("#${index + 1}", line)
                    }
                }
            }

            CollapsiblePanel(
                title = "DEBUG LOG",
                initiallyExpanded = false
            ) {

                if (debugLines.isEmpty()) {
                    InfoLine("Status", "Waiting for tester activity")
                } else {
                    debugLines.takeLast(8).forEachIndexed { index, line ->
                        InfoLine("#${index + 1}", line)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private fun meshHealthLabel(
    connected: Boolean,
    failedCount: Int,
    pendingCount: Int
): String {
    return when {
        pendingCount > 0 -> "Testing"
        failedCount > 0 -> "Needs review"
        connected -> "Good"
        else -> "Searching"
    }
}

private fun aiHealthLabel(score: Int): String {
    return when {
        score >= 85 -> "Strong"
        score >= 70 -> "Stable"
        score >= 50 -> "Needs observation"
        else -> "Needs review"
    }
}

private fun displayDurationFrom(startedAt: Long?): String {
    if (startedAt == null) return "Unknown"

    val elapsedMs = System.currentTimeMillis() - startedAt
    val totalSeconds = elapsedMs / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L

    return if (minutes > 0) {
        "${minutes}m ${seconds}s"
    } else {
        "${seconds}s"
    }
}

private fun displayTimestamp(value: Long?): String {
    return value?.toString() ?: "None"
}

@Composable
private fun CollapsiblePanel(
    title: String,
    initiallyExpanded: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val action = stringResource(if (expanded) R.string.field_hide else R.string.field_show, title)
    FieldPanel(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = action) { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) { SectionTitle(title) }
            Icon(
                if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                contentDescription = null, tint = MaterialTheme.colorScheme.primary
            )
        }
        if (expanded) {
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
internal fun FieldPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).padding(16.dp),
        content = content
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, modifier = Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleLarge
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 5.dp)) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun TaskLine(task: AlphaTaskState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(
            text = task.taskType,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Status: ${task.status}",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )

        task.latencyMs?.let { latency ->
            Text(
                text = "Latency: ${latency}ms",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        task.result?.let { result ->
            Text(
                text = "Result: $result",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun FieldButtonPair(first: String, firstClick: () -> Unit, second: String, secondClick: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 304.dp || LocalDensity.current.fontScale >= 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldButton(first, Modifier.fillMaxWidth(), firstClick)
                FieldButton(second, Modifier.fillMaxWidth(), secondClick)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FieldButton(first, Modifier.weight(1f), firstClick)
                FieldButton(second, Modifier.weight(1f), secondClick)
            }
        }
    }
}

@Composable
private fun FieldButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Text(
            text = text,
            fontWeight = FontWeight.Bold
        )
    }
}
