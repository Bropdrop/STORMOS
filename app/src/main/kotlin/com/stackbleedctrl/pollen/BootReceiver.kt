package com.stackbleedctrl.pollen

/**
 * Explicit Android activation invariant.
 *
 * No boot receiver is registered in the manifest. POLLEN activation remains a
 * deliberate user action until durable user-enabled state and a compliant
 * background restoration mechanism are implemented and proven.
 */
internal object BootActivationContract {
    const val AUTOMATIC_BOOT_ACTIVATION_ENABLED: Boolean = false
}
