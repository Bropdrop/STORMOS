package com.stackbleedctrl.pollen.decision.route

data class RouteCandidate(
    val peerLabel: String,
    val trusted: Boolean,
    val liveChannelReady: Boolean,
    val lastSeenAtMs: Long?,
    val transportReady: Boolean,
    val batteryPercent: Int? = null,
    val hopCount: Int = 1
)
