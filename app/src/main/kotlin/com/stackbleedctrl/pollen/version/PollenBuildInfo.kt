package com.stackbleedctrl.pollen.version

import com.stackbleedctrl.pollen.BuildConfig

object PollenBuildInfo {
    val APP_VERSION_LABEL = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    const val PROTOCOL_VERSION = "0.5"
    const val TASK_LAYER_VERSION = 1
    const val AI_LAYER_VERSION = 1

    fun protocolPayload(): String {
        return "POLLEN_PROTOCOL=$PROTOCOL_VERSION;TASK_LAYER=$TASK_LAYER_VERSION;AI_LAYER=$AI_LAYER_VERSION;APP=$APP_VERSION_LABEL"
    }
}
