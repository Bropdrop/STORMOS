package com.stackbleedctrl.pollen.storm

import com.stackbleedctrl.pollen.storm.ui.StormAction
import com.stackbleedctrl.pollen.storm.ui.StormPeer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A named Send tap saves first. Only that tap can hand the newly saved item to its chosen peer. */
internal suspend fun submitStormPost(
    post: StormAction.Post,
    openStore: () -> StormStore,
    forward: (StormPeer, List<StormEnvelope>) -> Unit
) {
    val target = post.target
    require(target == null || post.kind in setOf(StormKind.REQUEST, StormKind.OFFER, StormKind.REPLY))
    val bundle = withContext(Dispatchers.IO) {
        val store = openStore()
        val record = store.publish(post.kind, post.body, post.area, post.ttlMinutes, post.outward, post.parent)
        if (target == null) emptyList() else store.handoff(record.id)
    }
    if (target != null) forward(target, bundle)
}
