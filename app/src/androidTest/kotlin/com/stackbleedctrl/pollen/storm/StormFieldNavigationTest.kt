package com.stackbleedctrl.pollen.storm

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import com.stackbleedctrl.pollen.MainActivity
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.storm.ui.StormStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class StormFieldNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun residentOpensFieldControlsAndReturnsByButtonAndBack() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        grantFieldEntryPermissions(context)
        val language = context.getSharedPreferences("storm_ui", Context.MODE_PRIVATE)
            .getString("language", null) ?: context.resources.configuration.locales[0].language
        val residentStrings = StormStrings(context, language)
        val fieldStrings = StormStrings(context, if (language == "fr") "fr" else "en")
        val fieldLink = residentStrings.get(R.string.storm_field_console)
        val residentTitle = residentStrings.get(R.string.storm_title)
        val fieldTitle = fieldStrings.get(R.string.field_title)
        assertTrue("Field masthead must carry the product name", fieldTitle.contains("StormOS"))
        val launcher = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)

        ActivityScenario.launch<MainActivity>(launcher).use {
            compose.onNodeWithText(residentTitle).assertIsDisplayed()
            enterFieldConsole(fieldLink)
            compose.onNodeWithText(fieldTitle).assertIsDisplayed()

            compose.onNodeWithText(fieldStrings.get(R.string.field_sos)).assertIsDisplayed().performClick()
            compose.onNodeWithText(residentStrings.get(R.string.storm_dial_911)).assertIsEnabled()
            pressBack()
            compose.onNodeWithText(fieldTitle).assertIsDisplayed()

            jumpTo(fieldStrings, R.string.field_actions)
            // Confirm these operational buttons are reachable without starting radios or sharing logs.
            for (id in listOf(R.string.field_start_brain, R.string.field_export_log)) {
                val label = fieldStrings.get(id)
                compose.onAllNodes(hasText(label) and hasClickAction()).onFirst()
                    .performScrollTo().assertIsDisplayed().assertIsEnabled()
            }
            compose.onNodeWithText(fieldStrings.get(R.string.field_resident_board))
                .assertIsDisplayed().performClick()
            compose.onNodeWithText(residentTitle).assertIsDisplayed()
            compose.onNodeWithText(fieldTitle).assertDoesNotExist()

            enterFieldConsole(fieldLink)
            compose.onNodeWithText(fieldTitle).assertIsDisplayed()
            jumpTo(fieldStrings, R.string.field_range_title)
            compose.onNodeWithText(fieldStrings.get(R.string.field_range_title)).assertIsDisplayed()
            val notChecked = fieldStrings.get(R.string.field_range_not_checked)
            compose.onNodeWithText(notChecked).performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("field_radio_result").assertDoesNotExist()
            compose.onNodeWithText(fieldStrings.get(R.string.field_range_check_phone)).performScrollTo().performClick()
            compose.onNodeWithText(notChecked).assertDoesNotExist()
            verifyHardwareResult(fieldStrings)
            compose.onNodeWithText(fieldStrings.get(R.string.field_range_probe)).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(fieldStrings.get(R.string.field_trial_title)).performScrollTo().performClick()
            compose.onNodeWithText(fieldStrings.get(R.string.field_trial_listen)).performScrollTo().assertIsEnabled()
            compose.onNodeWithText(fieldStrings.get(R.string.field_trial_find)).performScrollTo().assertIsEnabled()
            compose.onNodeWithText(fieldStrings.get(R.string.field_trial_send)).assertDoesNotExist()
            compose.onNodeWithText(fieldStrings.get(R.string.field_trial_close)).performClick()
            pressBack()
            compose.onNodeWithText(residentTitle).assertIsDisplayed()
            compose.onNodeWithText(fieldTitle).assertDoesNotExist()
        }
    }

    private fun verifyHardwareResult(strings: StormStrings) {
        // A phone may report support, no hardware, Bluetooth off, or a permission/read failure.
        // Require a real classified result without assuming the emulator implements a given PHY.
        val labels = listOf(
            R.string.field_range_old_android, R.string.field_range_no_ble, R.string.field_range_unavailable,
            R.string.field_range_off, R.string.field_range_permission, R.string.field_range_read_error,
            R.string.field_range_supported, R.string.field_range_unsupported
        )
        val knownStatus = labels.map { hasText(strings.get(it), substring = true) }.reduce { a, b -> a or b }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("field_radio_result").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("field_radio_result").performScrollTo().assertIsDisplayed()
            .assert(knownStatus or hasAnyDescendant(knownStatus))
    }

    private fun jumpTo(strings: StormStrings, section: Int) {
        compose.onNodeWithText(strings.get(R.string.field_jump)).assertIsDisplayed().performClick()
        val entry = hasText(strings.get(section)) and hasAnyAncestor(isPopup()) and hasClickAction()
        compose.onNode(entry).assertIsDisplayed().performClick()
    }

    private fun enterFieldConsole(fieldLink: String) {
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        list.performScrollToNode(hasText(fieldLink))
        compose.onNodeWithText(fieldLink).performClick()
    }

    private fun grantFieldEntryPermissions(context: Context) {
        // Production requests this set on field entry. Pre-grant it on the instrumented test
        // install so the platform's permission sheets do not intercept navigation assertions.
        val permissions = buildList {
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        for (permission in permissions) {
            if (context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) continue
            val command = "pm grant ${context.packageName} $permission"
            ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
                .bufferedReader().use { it.readText() }
            assertEquals("Field entry permission $permission", PackageManager.PERMISSION_GRANTED,
                context.checkSelfPermission(permission))
        }
    }
}
