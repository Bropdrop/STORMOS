package com.stackbleedctrl.pollen.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.stackbleedctrl.pollen.storm.ui.NoticeboardTheme
import java.util.Locale

/** Keep the resident's chosen language for field navigation, including its offline English fallback. */
@Composable
fun PollenTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val device = LocalConfiguration.current
    val language = remember(context) { context.getSharedPreferences("storm_ui", 0).getString("language", null) }
    val local = remember(context, device, language) {
        val locale = when (language) {
            "fr" -> Locale.CANADA_FRENCH
            "en", "mic" -> Locale.CANADA
            else -> device.locales[0]
        }
        val configuration = Configuration(device)
        configuration.setLocale(locale)
        context.createConfigurationContext(configuration)
    }
    NoticeboardTheme {
        CompositionLocalProvider(
            LocalContext provides local,
            LocalConfiguration provides local.resources.configuration,
            content = content
        )
    }
}
