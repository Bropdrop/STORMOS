package com.stackbleedctrl.pollen.swarm

import android.content.Context
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.tasks.Task
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.stackbleedctrl.pollen.storm.StormNearbyLink
import com.stackbleedctrl.pollen.identity.DeviceIdProvider
import com.stackbleedctrl.pollen.mesh.MeshCrypto
import com.stackbleedctrl.pollen.mesh.MeshPacket
import com.stackbleedctrl.pollen.mesh.MeshPacketType
import com.stackbleedctrl.pollen.oslayer.BrainEvent
import com.stackbleedctrl.pollen.oslayer.BrainEventBus
import com.stackbleedctrl.pollen.security.NodeTrustManager
import com.stackbleedctrl.pollen.security.SensitiveTaskPolicy
import com.stackbleedctrl.pollen.tasks.AlphaTaskType
import com.stackbleedctrl.pollen.tasks.AlphaTaskEngine
import com.stackbleedctrl.pollen.tracing.PollenTracer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NearbyMeshCoordinator @Inject constructor(
    @ApplicationContext context: Context,
    private val trustManager: NodeTrustManager,
    private val sensitiveTaskPolicy: SensitiveTaskPolicy,
    private val tracer: PollenTracer,
    private val bus: BrainEventBus
) {

    private val recentRelayFingerprints = ArrayDeque<String>()
    private val relayAttemptCounts = mutableMapOf<String, Int>()
    private var relayGuardWindowStartedAt: Long = 0L
    private var relayGuardWindowForwardCount: Int = 0

    private companion object {
        private const val RELAY_RECENT_FINGERPRINT_LIMIT = 64
        private const val RELAY_PACKET_ATTEMPT_LIMIT = 3
        private const val RELAY_RATE_WINDOW_MS = 60_000L
        private const val RELAY_RATE_FORWARD_LIMIT = 24
        private const val RELAY_MIN_SCORE_TO_CONTINUE = 40
    }

    private val client: ConnectionsClient = Nearby.getConnectionsClient(context)
    private val serviceId: String = context.packageName
    private val localIdentity = DeviceIdProvider.getIdentity(context)
    private val localName: String = "${localIdentity.displayName} · ${localIdentity.nodeId.takeLast(4)}"
    private val alphaTaskEngine = AlphaTaskEngine(context)
    private val peers: LinkedHashMap<String, PeerNode> = linkedMapOf()
    private val maxPacketAgeMs = 60_000L
    private val recentPacketNonces: LinkedHashMap<String, Long> = linkedMapOf()
    private val maxRecentPacketNonces = 200
    private val recentRelayMessageIds: LinkedHashMap<String, Long> = linkedMapOf()
    private val maxRecentRelayMessageIds = 200

    val stormLink = StormNearbyLink { endpointId, frame, failed ->
        runCatching { client.sendPayload(endpointId, Payload.fromBytes(frame.toByteArray(Charsets.UTF_8))) }
            .onSuccess { task -> task.addOnFailureListener { failed() } }
            .onFailure { failed() }
    }
    private val radios = NearbyRadioSession()
    val radioStatus = radios.status
    private val fieldActive get() = radios.hasOwner(NearbyOwner.FIELD)
    private val stormActive get() = radios.hasOwner(NearbyOwner.RESIDENT)

    fun openStormLink(listener: StormNearbyLink.Listener) {
        stormLink.attach(listener)
        ensureRadios(NearbyOwner.RESIDENT)
    }

    fun closeStormLink() {
        stormLink.detach()
        if (radios.release(NearbyOwner.RESIDENT)) stopRadios()
    }

    fun disconnectStormPeer(id: String) {
        stormLink.disconnected(id)
        client.disconnectFromEndpoint(id)
    }

    fun fieldServiceFailed(reason: String) {
        radios.fieldServiceFailed(reason)
        bus.tryEmit(BrainEvent.MeshStatus(reason))
    }

    fun start() {
        val joining = !fieldActive
        ensureRadios(NearbyOwner.FIELD)
        if (joining) peers.values.filter { it.connected }.forEach { peer ->
            trustManager.notePeer(peer.id)
            emitMeshStatus("POLLEN_PEER_LABEL|${peer.name}")
        }
    }

    private fun ensureRadios(owner: NearbyOwner) {
        val previous = radioStatus.value
        val attempts = radios.acquire(owner)
        if (previous.failureReason != null) emitMeshStatus("Previous startup · ${previous.description()}")
        emitMeshStatus(radioStatus.value.description())
        for (attempt in attempts) {
            val task = try {
                when (attempt.role) {
                    NearbyRole.ADVERTISING -> client.startAdvertising(
                        localName, serviceId, lifecycle(attempt),
                        AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
                    )
                    NearbyRole.DISCOVERY -> client.startDiscovery(
                        serviceId, discovery(attempt),
                        DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
                    )
                }
            } catch (error: RuntimeException) {
                finishStartup(attempt, sdkReason(error))
                continue
            }
            task.addOnCompleteListener { result ->
                val failure = when {
                    result.isSuccessful -> null
                    result.isCanceled -> "cancelled"
                    else -> sdkReason(result.exception)
                }
                finishStartup(attempt, failure)
            }
        }
    }

    private fun finishStartup(attempt: NearbyRadioSession.Attempt, failure: String?) {
        if (!radios.complete(attempt, failure)) return
        if (failure != null) stormLink.radioFailure()
        emitMeshStatus(radioStatus.value.description())
    }

    private fun sdkReason(error: Exception?): String = when (error) {
        is ApiException -> "${ConnectionsStatusCodes.getStatusCodeString(error.statusCode)} (${error.statusCode})"
        null -> "unknown SDK failure"
        else -> error.javaClass.simpleName
    }

    fun stop() {
        if (!fieldActive) return
        if (radios.release(NearbyOwner.FIELD)) {
            stopRadios()
        } else {
            // A resident session may keep its approved links after Field is paused.
            bus.tryEmit(BrainEvent.MeshStatus("Field discovery paused"))
            bus.tryEmit(BrainEvent.PeerCountChanged(0))
        }
    }

    private fun stopRadios() {
        stormLink.reset()
        client.stopAllEndpoints()
        client.stopAdvertising()
        client.stopDiscovery()
        peers.clear()
        emitMeshStatus("Mesh stopped")
    }

    fun peers(): List<PeerNode> = peers.values.toList()

    fun broadcast(text: String) {
        if (stormActive && !fieldActive) return
        val connectedPeers = peers.filterValues { it.connected }

        if (connectedPeers.isEmpty()) {
            emitMeshStatus("No connected peers to send payload")
            return
        }

        connectedPeers.keys.forEach { endpointId ->
            client.sendPayload(endpointId, Payload.fromBytes(text.toByteArray()))
        }

        emitMeshStatus("Payload sent to ${connectedPeers.size} peer(s)")
    }

    fun sendToPeer(endpointId: String, text: String): Boolean {
        if (stormActive && !fieldActive) return false
        val peer = peers[endpointId]

        if (peer?.connected != true) {
            emitMeshStatus("Target peer unavailable: ${peerLabel(endpointId)}")
            return false
        }

        client.sendPayload(endpointId, Payload.fromBytes(text.toByteArray()))
        emitMeshStatus("Payload sent directly to ${peerLabel(endpointId)}")
        return true
    }


    private fun relayFingerprintFor(packetId: String, taskName: String): String {
        return "$packetId:$taskName"
    }

    private fun rememberRelayFingerprint(fingerprint: String) {
        recentRelayFingerprints.addLast(fingerprint)
        while (recentRelayFingerprints.size > RELAY_RECENT_FINGERPRINT_LIMIT) {
            recentRelayFingerprints.removeFirst()
        }
    }

    private fun hasRelayLoopFingerprint(fingerprint: String): Boolean {
        return recentRelayFingerprints.contains(fingerprint)
    }

    private fun relayAttemptAllowed(fingerprint: String): Boolean {
        val next = (relayAttemptCounts[fingerprint] ?: 0) + 1
        relayAttemptCounts[fingerprint] = next
        return next <= RELAY_PACKET_ATTEMPT_LIMIT
    }

    private fun relayRateAllowed(now: Long): Boolean {
        if (relayGuardWindowStartedAt == 0L || now - relayGuardWindowStartedAt > RELAY_RATE_WINDOW_MS) {
            relayGuardWindowStartedAt = now
            relayGuardWindowForwardCount = 0
        }

        relayGuardWindowForwardCount += 1
        return relayGuardWindowForwardCount <= RELAY_RATE_FORWARD_LIMIT
    }

    private fun isReplayPacket(packetNonce: String): Boolean {
        val now = System.currentTimeMillis()

        val expired = recentPacketNonces
            .filterValues { now - it > maxPacketAgeMs }
            .keys

        expired.forEach { recentPacketNonces.remove(it) }

        if (recentPacketNonces.containsKey(packetNonce)) {
            return true
        }

        recentPacketNonces[packetNonce] = now

        while (recentPacketNonces.size > maxRecentPacketNonces) {
            val oldestKey = recentPacketNonces.entries.firstOrNull()?.key ?: break
            recentPacketNonces.remove(oldestKey)
        }

        return false
    }

    private fun connectedPeerCount(): Int =
        peers.values.count { it.connected }

    private fun markRelayMessageSeen(messageId: String): Boolean {
        val now = System.currentTimeMillis()

        val expired = recentRelayMessageIds
            .filterValues { now - it > maxPacketAgeMs }
            .keys

        expired.forEach { recentRelayMessageIds.remove(it) }

        if (recentRelayMessageIds.containsKey(messageId)) {
            return false
        }

        recentRelayMessageIds[messageId] = now

        while (recentRelayMessageIds.size > maxRecentRelayMessageIds) {
            val oldestKey = recentRelayMessageIds.entries.firstOrNull()?.key ?: break
            recentRelayMessageIds.remove(oldestKey)
        }

        return true
    }

    private fun relayRouteOnce(
        sourceEndpointId: String,
        message: MeshMessage,
        packet: MeshPacket
    ) {
        val taskName = packet.taskType ?: packet.type.name

        emitMeshStatus(
            "Relay candidate: $taskName · packet=${packet.packetId.takeLast(8)} · ttl=${message.ttl}"
        )

        if (message.ttl <= 0) {
            emitMeshStatus("Relay skipped: ttl expired $taskName")
            emitMeshStatus("RELAY_SKIPPED_TTL_EXPIRED: task=$taskName · packet=${packet.packetId.takeLast(8)}")
            return
        }

        if (!markRelayMessageSeen(packet.packetId)) {
            emitMeshStatus(
                "Relay skipped: duplicate packet $taskName · packet=${packet.packetId.takeLast(8)}"
            )
            emitMeshStatus("RELAY_SKIPPED_DUPLICATE: task=$taskName · packet=${packet.packetId.takeLast(8)}")
            return
        }

        if (isSensitiveTask(packet)) {
            emitMeshStatus(
                "Relay skipped: sensitive task relay disabled for $taskName"
            )
            emitMeshStatus("RELAY_SKIPPED_SENSITIVE_PAYLOAD: task=$taskName · packet=${packet.packetId.takeLast(8)}")
            return
        }

        if (!packet.integrityValid()) {
            emitMeshStatus(
                "Relay skipped: invalid integrity $taskName"
            )
            emitMeshStatus("RELAY_SKIPPED_INVALID_INTEGRITY: task=$taskName · packet=${packet.packetId.takeLast(8)}")
            return
        }

        if (packet.isStale(maxPacketAgeMs)) {
            emitMeshStatus(
                "Relay skipped: stale $taskName"
            )
            emitMeshStatus("RELAY_SKIPPED_STALE_PACKET: task=$taskName · packet=${packet.packetId.takeLast(8)}")
            return
        }

        if (packet.missionExpiresAt != null &&
            System.currentTimeMillis() > packet.missionExpiresAt
        ) {
            emitMeshStatus(
                "Relay skipped: expired mission group ${packet.missionGroupId ?: "unknown"}"
            )
            emitMeshStatus("RELAY_SKIPPED_EXPIRED_MISSION_GROUP: task=$taskName · group=${packet.missionGroupId ?: "unknown"} · packet=${packet.packetId.takeLast(8)}")
            return
        }

        val connectedPeers = peers
            .filterKeys { endpointId -> endpointId != sourceEndpointId }
            .filterValues { peer -> peer.connected }

        if (connectedPeers.isEmpty()) {
            emitMeshStatus("Relay skipped: no downstream peers for $taskName")
            emitMeshStatus("RELAY_SKIPPED_NO_DOWNSTREAM_PEERS: task=$taskName · packet=${packet.packetId.takeLast(8)}")
            return
        }

        val relayed = message.copy(ttl = message.ttl - 1)
        val encoded = relayed.encode()

        connectedPeers.keys.forEach { endpointId ->
            client.sendPayload(endpointId, Payload.fromBytes(encoded.toByteArray()))
        }

        emitMeshStatus(
            "POLLEN_RELAY_FORWARDED|$taskName|${connectedPeers.size}|${message.ttl - 1}"
        )
        emitMeshStatus(
            "Relay forwarded: $taskName · peers=${connectedPeers.size} · ttl=${message.ttl - 1} · packet=${packet.packetId.takeLast(8)}"
        )
        val downstreamPeerCount = connectedPeers.size
        val nextTtl = message.ttl - 1
        val safeTaskBonus = if (
            taskName.contains("MISSION", ignoreCase = true) ||
                taskName.contains("TASK", ignoreCase = true) ||
                taskName.contains("FIELD_NOTE", ignoreCase = true)
        ) {
            10
        } else {
            0
        }

        val ttlScore = when {
            message.ttl <= 1 -> -25
            message.ttl == 2 -> 10
            else -> 15
        }

        val downstreamScore = when {
            downstreamPeerCount <= 0 -> -100
            downstreamPeerCount == 1 -> 5
            else -> 15
        }

        val relayCandidateScore = (
            50 +
                ttlScore +
                downstreamScore +
                safeTaskBonus
        ).coerceIn(0, 100)

        val relayCandidateBand = when {
            relayCandidateScore >= 85 -> "STRONG"
            relayCandidateScore >= 65 -> "GOOD"
            relayCandidateScore >= 40 -> "WEAK"
            else -> "BLOCKED_OR_POOR"
        }

        val relayCandidateReason = listOf(
            "base=50",
            "ttlScore=$ttlScore",
            "downstreamScore=$downstreamScore",
            "safeTaskBonus=$safeTaskBonus",
            if (message.ttl > 1) "ttl-ok" else "ttl-low",
            if (downstreamPeerCount > 1) "multi-downstream" else "limited-downstream",
            if (safeTaskBonus > 0) "mission-task-safe" else "non-mission-task",
            "band=$relayCandidateBand"
        ).joinToString("+")

        val relayFingerprint = relayFingerprintFor(packet.packetId, taskName)
        val relayGuardNow = System.currentTimeMillis()

        if (hasRelayLoopFingerprint(relayFingerprint)) {
            emitMeshStatus("RELAY_SKIPPED_LOOP_GUARD: task=$taskName · packet=${packet.packetId.takeLast(8)}")
            return
        }

        if (!relayAttemptAllowed(relayFingerprint)) {
            emitMeshStatus("RELAY_SKIPPED_LOOP_GUARD: task=$taskName · reason=attempt-limit · packet=${packet.packetId.takeLast(8)}")
            return
        }

        if (!relayRateAllowed(relayGuardNow)) {
            emitMeshStatus("RELAY_SKIPPED_RATE_LIMIT: task=$taskName · windowMs=$RELAY_RATE_WINDOW_MS · limit=$RELAY_RATE_FORWARD_LIMIT")
            return
        }

        if (relayCandidateScore < RELAY_MIN_SCORE_TO_CONTINUE) {
            emitMeshStatus("RELAY_SKIPPED_SCORE_TOO_LOW: task=$taskName · score=$relayCandidateScore · min=$RELAY_MIN_SCORE_TO_CONTINUE · packet=${packet.packetId.takeLast(8)}")
            return
        }

        rememberRelayFingerprint(relayFingerprint)
        emitMeshStatus("RELAY_ABUSE_GUARD_ACTIVE: task=$taskName · score=$relayCandidateScore · packet=${packet.packetId.takeLast(8)}")

        emitMeshStatus(
            "RELAY_CANDIDATE_SCORE: task=$taskName · score=$relayCandidateScore · " +
                "band=$relayCandidateBand · ttl=${message.ttl} · nextTtl=$nextTtl · " +
                "peers=$downstreamPeerCount · reason=$relayCandidateReason · " +
                "packet=${packet.packetId.takeLast(8)}"
        )
        emitMeshStatus(
            "RELAY_ROUTE_ALLOWED: task=$taskName · score=$relayCandidateScore · " +
                "band=$relayCandidateBand · peers=$downstreamPeerCount · ttl=$nextTtl · " +
                "packet=${packet.packetId.takeLast(8)}"
        )
    }

    private fun peerLabel(endpointId: String): String {
        val peerName = peers[endpointId]?.name
            ?.takeIf { it.isNotBlank() }

        return peerName ?: endpointId
    }

    private fun isSensitiveTask(packet: MeshPacket): Boolean {
        return packet.taskType == AlphaTaskType.LOCATION_SNAPSHOT.name ||
            packet.taskType == AlphaTaskType.REQUEST_COORDINATES.name ||
            packet.taskType == AlphaTaskType.SHARE_COORDINATES.name ||
            packet.taskType == AlphaTaskType.COORDINATE_REQUEST_DENIED.name
    }

    private fun sensitiveTaskSecurityFailure(
        packet: MeshPacket,
        endpointId: String
    ): String? {
        val taskName = packet.taskType ?: packet.type.name
        val peerName = peerLabel(endpointId)

        if (!packet.usesPeerKey()) {
            return "Sensitive task rejected: $taskName requires peer-key encryption · from=$peerName"
        }

        if (packet.senderLabel.isNullOrBlank()) {
            return "Sensitive task rejected: $taskName missing sender label · from=$peerName"
        }

        if (peers[endpointId]?.connected != true) {
            return "Sensitive task rejected: $taskName route not fresh/connected · from=$peerName"
        }

        if (!trustManager.trusted(endpointId)) {
            return "Sensitive task rejected: $taskName peer not trusted · from=$peerName"
        }

        if (!sensitiveTaskPolicy.isTrustedPeerLabel(packet.senderLabel)) {
            val expected = sensitiveTaskPolicy.currentTrustedPeerLabel().ifBlank { "none" }
            return "Sensitive task rejected: $taskName sender not locally trusted · expected=$expected · got=${packet.senderLabel ?: "none"}"
        }

        return null
    }

    private fun emitMeshStatus(text: String) {
        if (stormActive && !fieldActive) return
        tracer.trace("mesh", text)
        bus.tryEmit(BrainEvent.MeshStatus(text))
        bus.tryEmit(BrainEvent.PeerCountChanged(connectedPeerCount()))
    }

    private fun lifecycle(attempt: NearbyRadioSession.Attempt): ConnectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (!radios.isCurrent(attempt)) return
            peers[endpointId] = PeerNode(
                id = endpointId,
                name = info.endpointName,
                connected = false
            )

            radios.recordConnectionEvent("Connection initiated; acceptance requested")
            stormLink.initiated(endpointId, info.endpointName, info.authenticationDigits.orEmpty())
            emitMeshStatus("Connection initiated: ${info.endpointName}")
            emitMeshStatus("POLLEN_PEER_LABEL|${info.endpointName}")
            submitConnectionStep(attempt, "Accept connection") {
                client.acceptConnection(endpointId, payloads(attempt))
            }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (!radios.isCurrent(attempt)) return
            val connected = result.status.isSuccess

            peers[endpointId] =
                peers[endpointId]?.copy(connected = connected)
                    ?: PeerNode(
                        id = endpointId,
                        name = endpointId,
                        connected = connected
                    )

            radios.recordConnectionEvent(if (connected) "Connected" else "Connection failed: ${result.status.statusCode}")
            if (connected) stormLink.connected(endpointId) else stormLink.disconnected(endpointId)
            if (connected) {
                if (fieldActive) trustManager.notePeer(endpointId)
                emitMeshStatus("Connected node: ${peerLabel(endpointId)}")
            } else {
                emitMeshStatus("Connection failed: ${result.status.statusCode}")
            }
        }

        override fun onDisconnected(endpointId: String) {
            if (!radios.isCurrent(attempt)) return
            radios.recordConnectionEvent("Disconnected")
            stormLink.disconnected(endpointId)
            peers[endpointId] =
                peers[endpointId]?.copy(connected = false)
                    ?: PeerNode(
                        id = endpointId,
                        name = endpointId,
                        connected = false
                    )

            emitMeshStatus("Disconnected node: ${peerLabel(endpointId)}")
        }
    }

    private fun submitConnectionStep(
        attempt: NearbyRadioSession.Attempt, operation: String, submit: () -> Task<Void>
    ) {
        fun failed(error: Exception) {
            if (!radios.isCurrent(attempt)) return
            val event = "$operation failed: ${sdkReason(error)}"
            radios.recordConnectionEvent(event)
            emitMeshStatus(event)
        }
        try {
            submit().addOnFailureListener { failed(it) }
        } catch (error: RuntimeException) {
            failed(error)
        }
    }

    private fun discovery(attempt: NearbyRadioSession.Attempt): EndpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (!radios.isCurrent(attempt)) return
            radios.recordSighting()
            if (!peers.recordSighting(endpointId, info.endpointName)) return
            emitMeshStatus("Found node: ${info.endpointName}")
            emitMeshStatus("POLLEN_PEER_LABEL|${info.endpointName}")
            radios.recordConnectionEvent("Connection requested")
            submitConnectionStep(attempt, "Request connection") {
                client.requestConnection(localName, endpointId, lifecycle(attempt))
            }
        }

        override fun onEndpointLost(endpointId: String) {
            if (!radios.isCurrent(attempt)) return
            val label = peerLabel(endpointId)
            peers.loseSighting(endpointId)
            emitMeshStatus("No longer advertising: $label")
        }
    }

    private fun payloads(attempt: NearbyRadioSession.Attempt): PayloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (!radios.isCurrent(attempt)) return
            val text = payload.asBytes()?.decodeToString() ?: return

            if (stormLink.handle(endpointId, text, fieldActive)) return

            tracer.trace("mesh", "received from=$endpointId msg=$text")
            trustManager.notePeer(endpointId)

            val message = MeshMessage.decode(text)

            if (message == null) {
                emitMeshStatus("Received raw from $endpointId: $text")
                return
            }

            when (message.type) {
                MeshMessageType.HELLO -> {
                    emitMeshStatus("HELLO from ${message.fromNodeId}")
                }

                MeshMessageType.PING -> {
                    emitMeshStatus("PING from ${message.fromNodeId}: ${message.payload}")
                }

                MeshMessageType.INTENT -> {
                    emitMeshStatus("INTENT from ${message.fromNodeId}: ${message.payload}")
                }

                MeshMessageType.ACK -> {
                    emitMeshStatus("ACK from ${message.fromNodeId}: ${message.payload}")
                }

                MeshMessageType.LOG -> {
                    emitMeshStatus("LOG from ${message.fromNodeId}: ${message.payload}")
                }

                MeshMessageType.ROUTE -> {
                    val packet = MeshPacket.fromJson(message.payload)

                    if (packet == null) {
                        emitMeshStatus("ROUTE from ${message.fromNodeId}: ${message.payload}")
                        return
                    }

                    relayRouteOnce(
                        sourceEndpointId = endpointId,
                        message = message,
                        packet = packet
                    )

                    if (packet.usesPeerKey() && packet.senderLabel.isNullOrBlank()) {
                        emitMeshStatus(
                            "Packet rejected: peer-key packet missing sender label ${packet.taskType ?: packet.type.name}"
                        )
                        return
                    }

                    val inboundPeerKeyMaterial = if (packet.usesPeerKey()) {
                        packet.senderLabel?.let { senderLabel ->
                            MeshCrypto.peerKeyMaterial(localName, senderLabel)
                        }
                    } else {
                        null
                    }

                    val decryptedPacket = packet.decryptPayload(inboundPeerKeyMaterial)

                    if (decryptedPacket == null) {
                        val failedType = packet.taskType ?: packet.type.name
                        val failedSender = packet.senderLabel
                            ?: packet.fromNodeId.ifBlank { "Unknown peer" }
                        val failedTask = packet.taskId
                            ?: packet.packetId
                            ?: "unknown"
                        val failedEncryption = if (packet.usesPeerKey()) "aes-gcm-peer-v0" else "legacy/default"
                        if (
                            failedType == AlphaTaskType.REQUEST_COORDINATES.name ||
                            failedType == AlphaTaskType.SHARE_COORDINATES.name
                        ) {
                            emitMeshStatus(
                                "COORDINATE_DECRYPT_FAILED: type=$failedType · sender=$failedSender · task=$failedTask · encryption=$failedEncryption"
                            )
                        }
                        emitMeshStatus(
                            "Packet rejected: decrypt failed $failedType"
                        )
                        return
                    }

                    val coordinateDecryptType = decryptedPacket.taskType ?: decryptedPacket.type.name
                    if (
                        coordinateDecryptType == AlphaTaskType.REQUEST_COORDINATES.name ||
                        coordinateDecryptType == AlphaTaskType.SHARE_COORDINATES.name
                    ) {
                        val decryptSender = decryptedPacket.senderLabel
                            ?: decryptedPacket.fromNodeId.ifBlank { "Unknown peer" }
                        val decryptTask = decryptedPacket.taskId
                            ?: decryptedPacket.packetId
                            ?: "unknown"
                        val decryptEncryption = if (packet.usesPeerKey()) "aes-gcm-peer-v0" else "legacy/default"
                        emitMeshStatus(
                            "COORDINATE_DECRYPT_PASS: type=$coordinateDecryptType · sender=$decryptSender · task=$decryptTask · encryption=$decryptEncryption"
                        )
                    }

                    val packetAgeMs = decryptedPacket.ageMs()
                    val integrityState = when {
                        !decryptedPacket.hasIntegrityTag() -> "missing"
                        decryptedPacket.integrityValid() -> "valid"
                        else -> "invalid"
                    }

                    val packetSender = decryptedPacket.senderLabel ?: decryptedPacket.fromNodeId

                    val encryptionState = when {
                        packet.usesPeerKey() -> "peer-key"
                        packet.isEncrypted() -> "alpha-fallback"
                        else -> "none"
                    }

                    val missionGroupState = decryptedPacket.missionGroupId?.let { groupId ->
                        val expiry = decryptedPacket.missionExpiresAt?.toString() ?: "unknown"
                        " · mission=$groupId · expires=$expiry"
                    } ?: ""

                    emitMeshStatus(
                        "Packet security: ${decryptedPacket.taskType ?: decryptedPacket.type.name} from $packetSender · age=${packetAgeMs}ms · integrity=$integrityState · encryption=$encryptionState$missionGroupState"
                    )

                    if (!decryptedPacket.integrityValid()) {
                        emitMeshStatus(
                            "Packet rejected: invalid integrity ${decryptedPacket.taskType ?: decryptedPacket.type.name}"
                        )
                        return
                    }

                    if (isReplayPacket(decryptedPacket.packetNonce)) {
                        emitMeshStatus(
                            "Packet rejected: replay ${decryptedPacket.taskType ?: decryptedPacket.type.name} · nonce=${decryptedPacket.packetNonce.takeLast(6)}"
                        )
                        return
                    }

                    if (decryptedPacket.isStale(maxPacketAgeMs)) {
                        emitMeshStatus(
                            "Packet rejected: stale ${decryptedPacket.taskType ?: decryptedPacket.type.name} · age=${packetAgeMs}ms"
                        )
                        return
                    }

                    if (decryptedPacket.missionExpiresAt != null &&
                        System.currentTimeMillis() > decryptedPacket.missionExpiresAt
                    ) {
                        emitMeshStatus(
                            "Packet rejected: expired mission group ${decryptedPacket.missionGroupId ?: "unknown"}"
                        )
                        return
                    }

                    when (decryptedPacket.type) {
                        MeshPacketType.TASK_REQUEST -> {
                            emitMeshStatus("TASK_REQUEST ${decryptedPacket.taskType} from ${decryptedPacket.fromNodeId}")

                            if (decryptedPacket.taskType == "REQUEST_COORDINATES") {
                                emitMeshStatus(
                                    "REQUEST_COORDINATES received; preparing consent prompt · " +
                                        "from=${decryptedPacket.senderLabel?.ifBlank { decryptedPacket.fromNodeId } ?: decryptedPacket.fromNodeId} · " +
                                        "taskId=${decryptedPacket.taskId}"
                                )
                                val requester = decryptedPacket.senderLabel
                                    ?.takeIf { it.isNotBlank() }
                                    ?: decryptedPacket.fromNodeId.ifBlank { "Unknown peer" }
                                val requestTaskId = decryptedPacket.taskId
                                    ?.takeIf { it.isNotBlank() }
                                    ?: decryptedPacket.packetId

                                bus.tryEmit(
                                    BrainEvent.MeshStatus(
                                        "POLLEN_COORDINATE_REQUEST|$requester|$requestTaskId"
                                    )
                                )

                                emitMeshStatus("COORDINATE_REQUEST pending approval from $requester")
                                return
                            }

                            when (decryptedPacket.taskType) {
                                AlphaTaskType.DISTRESS_BEACON.name,
                                AlphaTaskType.RESCUE_FLAG.name,
                                AlphaTaskType.DRONE_RELAY_CONTACT.name -> {
                                    val sender = decryptedPacket.senderLabel ?: decryptedPacket.fromNodeId
                                    val taskName = decryptedPacket.taskType ?: "UNKNOWN"
                                    emitMeshStatus("POLLEN_DISTRESS_SIGNAL|$taskName|$sender")
                                }

                                AlphaTaskType.DEVICE_PRESENCE_REPORT.name,
                                AlphaTaskType.SEEK_SCAN.name -> {
                                    val sender = decryptedPacket.senderLabel ?: decryptedPacket.fromNodeId
                                    val taskName = decryptedPacket.taskType ?: "UNKNOWN"
                                    val payload = decryptedPacket.payload
                                        ?.replace("|", "/")
                                        ?.take(120)
                                        ?: "No payload"

                                    emitMeshStatus("POLLEN_SEEK_CONTACT|$taskName|$sender|$payload")
                                }
                            }

                            if (isSensitiveTask(decryptedPacket)) {
                                val failure = sensitiveTaskSecurityFailure(
                                    packet = packet,
                                    endpointId = endpointId
                                )

                                if (failure != null) {
                                    emitMeshStatus(failure)
                                    return
                                }

                                emitMeshStatus(
                                    "Sensitive task approved: ${decryptedPacket.taskType} · peer-key · trusted · fresh route"
                                )

                                if (decryptedPacket.taskType == AlphaTaskType.REQUEST_COORDINATES.name) {
                                    val requester = decryptedPacket.senderLabel ?: decryptedPacket.fromNodeId
                                    val requestTaskId = decryptedPacket.taskId
                                        ?.takeIf { it.isNotBlank() }
                                        ?: decryptedPacket.packetId
                                    emitMeshStatus("POLLEN_COORDINATE_REQUEST|$requester|$requestTaskId")
                                    emitMeshStatus("Coordinate request awaiting explicit local approval")
                                    return
                                }
                            }

                            val responsePeerKeyMaterial = decryptedPacket.senderLabel?.let { senderLabel ->
                                MeshCrypto.peerKeyMaterial(localName, senderLabel)
                            }

                            val rawResult = alphaTaskEngine.handleTask(decryptedPacket)
                                .copy(senderLabel = localName)

                            rawResult.payload?.let { localResultPayload ->
                                if (
                                    localResultPayload.contains("MISSION_MESSAGE_RECEIVED:", ignoreCase = true) ||
                                    localResultPayload.contains("MISSION_ACK_RECEIVED:", ignoreCase = true)
                                ) {
                                    emitMeshStatus(localResultPayload)
                                }
                            }

                            val result = rawResult.encryptPayload(responsePeerKeyMaterial)

                            val response = MeshMessage(
                                type = MeshMessageType.ROUTE,
                                fromNodeId = result.fromNodeId,
                                toNodeId = decryptedPacket.fromNodeId,
                                payload = result.toJson()
                            )

                            broadcast(response.encode())
                            emitMeshStatus("TASK_RESULT sent: ${result.taskType}")
                        }

                        MeshPacketType.TASK_RESULT -> {
                            if (isSensitiveTask(decryptedPacket) && !packet.usesPeerKey()) {
                                emitMeshStatus(
                                    "Sensitive result rejected: ${decryptedPacket.taskType} requires peer-key encryption"
                                )
                                return
                            }

                            if (isSensitiveTask(decryptedPacket) && decryptedPacket.senderLabel.isNullOrBlank()) {
                                emitMeshStatus(
                                    "Sensitive result rejected: ${decryptedPacket.taskType} missing sender label"
                                )
                                return
                            }

                            if (isSensitiveTask(decryptedPacket)) {
                                emitMeshStatus(
                                    "Sensitive result accepted: ${decryptedPacket.taskType ?: decryptedPacket.type.name} · encryption=$encryptionState · integrity=$integrityState"
                                )
                            }

                            bus.tryEmit(BrainEvent.MeshStatus("POLLEN_TASK_RESULT|${decryptedPacket.toJson()}"))
                            emitMeshStatus("TASK_RESULT from ${decryptedPacket.fromNodeId}: ${decryptedPacket.payload}")
                        }

                        else -> {
                            emitMeshStatus("PACKET ${decryptedPacket.type} from ${decryptedPacket.fromNodeId}")
                        }
                    }
                }
            }
        }

        override fun onPayloadTransferUpdate(
            endpointId: String,
            update: PayloadTransferUpdate
        ) = Unit
    }
}