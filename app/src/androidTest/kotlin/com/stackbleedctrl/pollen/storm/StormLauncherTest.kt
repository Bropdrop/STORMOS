package com.stackbleedctrl.pollen.storm

import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import com.stackbleedctrl.pollen.MainActivity
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.storm.ui.StormStrings
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class StormLauncherTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun residentCanOpenOptInAndSaveWaterRequest() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val options = context.getSharedPreferences("storm_options", Context.MODE_PRIVATE)
        val language = context.getSharedPreferences("storm_ui", Context.MODE_PRIVATE)
        val previousOptIn = if (options.contains("enabled")) options.getBoolean("enabled", false) else null
        val previousLanguage = language.getString("language", null)
        check(options.edit().putBoolean("enabled", false).commit())
        check(language.edit().putString("language", "en").commit())
        val launcher = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
        try {
            ActivityScenario.launch<MainActivity>(launcher).use {
                compose.onNodeWithText("StormOS").assertExists()
                assertFalse(options.getBoolean("enabled", false))
                // Navigate through the real launcher with Storm Mode off. Do not invoke a platform dialler.
                val strings = StormStrings(context, "en")
                click(strings.get(R.string.storm_emergency_help))
                compose.onNodeWithText(strings.get(R.string.storm_dial_911)).assertIsEnabled()
                assertFalse(options.getBoolean("enabled", false))
                pressBack()
                click("Turn on Storm Mode")
                compose.waitUntil(20_000) { options.getBoolean("enabled", false) }
                compose.waitUntil(10_000) { compose.onAllNodesWithText("I need help").fetchSemanticsNodes().isNotEmpty() }
                val store = StormStore.open(context)
                val existing = store.items().mapTo(mutableSetOf()) { it.envelope.id }
                click("I need help")
                click("Water")
                click("Save request")
                compose.waitUntil(10_000) {
                    store.items().any { row ->
                        row.envelope.id !in existing && row.envelope.kind == StormKind.REQUEST &&
                            row.text == "Water" && !row.envelope.outward
                    }
                }
                compose.waitUntil(10_000) { compose.onAllNodesWithText("Water").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText("Requests and offers").assertExists()
                compose.onAllNodesWithText("Water").onFirst().assertExists()
            }
        } finally {
            options.edit().apply {
                if (previousOptIn == null) remove("enabled") else putBoolean("enabled", previousOptIn)
            }.commit()
            language.edit().putString("language", previousLanguage).commit()
        }
    }

    private fun click(label: String) {
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        list.performScrollToNode(hasText(label))
        compose.onNodeWithText(label).performClick()
    }
}
