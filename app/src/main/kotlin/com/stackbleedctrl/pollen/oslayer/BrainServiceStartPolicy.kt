package com.stackbleedctrl.pollen.oslayer

/**
 * Alpha 10.32: deterministic Android Service start policy.
 *
 * Android may call onStartCommand repeatedly on the same Service instance, or recreate the
 * Service after process death and deliver a null START_STICKY intent. A live mesh must not be
 * torn down merely because another start command arrives.
 */
object BrainServiceStartPolicy {
    enum class StartAction {
        START_MESH,
        KEEP_MESH
    }

    fun actionFor(meshStartedInThisServiceInstance: Boolean): StartAction =
        if (meshStartedInThisServiceInstance) StartAction.KEEP_MESH else StartAction.START_MESH

    fun isStickyRestoration(intentPresent: Boolean): Boolean = !intentPresent
}
