package com.stackbleedctrl.pollen

/**
 * Alpha 10.40 intentionally has no boot receiver.
 *
 * This marker documents the removed behavior for source-history readers. POLLEN
 * activation remains explicit from the UI until a future, user-enabled durable
 * restoration contract is implemented and proven against Android background
 * execution rules.
 */
internal object BootActivationContract {
    const val AUTOMATIC_BOOT_ACTIVATION_ENABLED: Boolean = false
}
