package com.stackbleedctrl.pollen.storm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.emergencyDialIntent
import com.stackbleedctrl.pollen.storm.ui.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StormEmergencyScreenTest {
    @get:Rule val compose = createComposeRule()
    private val strings get() = StormStrings(InstrumentationRegistry.getInstrumentation().targetContext, "en")
    private val address = "17 Example Lane, Unit 2, Drill Village"

    @Test fun dialButtonWorksOfflineWithoutOptInOrContactsAndExcludesTypedAddress() {
        val actions = mutableListOf<StormAction>()
        var dialRequests = 0
        showForm({ StormUiState(enabled = false) }, actions::add, { dialRequests++ })
        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement(address)
        compose.onNodeWithText(strings.get(R.string.storm_dial_911)).assertIsEnabled().performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, dialRequests)
            assertTrue(actions.isEmpty())
        }

        compose.onNode(hasSetTextAction() and hasText(address)).assertExists()
        compose.onNodeWithText(strings.get(R.string.storm_clear_address)).performScrollTo().performClick()
        compose.onNodeWithText(address, substring = true).assertDoesNotExist()
        compose.runOnIdle { assertTrue(actions.isEmpty()) }

        // Inspect the production intent as data. This test never calls startActivity.
        val intent = emergencyDialIntent()
        assertEquals(Intent.ACTION_DIAL, intent.action)
        assertEquals("tel:911", intent.dataString)
        assertNull(intent.extras)
        assertNull(intent.clipData)
        assertNull(intent.selector)
        assertNull(intent.type)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        @Suppress("DEPRECATION")
        val requested = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
        assertFalse(Manifest.permission.CALL_PHONE in requested)
    }

    @Test fun privateAddressRequiresFreshRecipientChoiceAndFinalConfirmation() {
        val actions = mutableListOf<StormAction>()
        val contacts = listOf(
            StormPerson("first", "Alex", StormRole.NEIGHBOR, true),
            StormPerson("second", "Morgan", StormRole.NEIGHBOR, true)
        )
        var passRequests = 0
        var dialRequests = 0
        val state = mutableStateOf(StormUiState(enabled = true, contacts = contacts))
        showForm({ state.value }, actions::add,
            onDial = { dialRequests++ }, onSaved = { passRequests++ })
        val review = strings.get(R.string.storm_beacon_review)
        val send = strings.get(R.string.storm_beacon_send)
        val approve = strings.get(R.string.storm_beacon_approve, "Morgan")
        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement(address)
        compose.onNodeWithText(review).performScrollTo().assertIsNotEnabled()
        compose.onNode(hasText("Morgan", substring = true) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText(review).assertIsEnabled().performScrollTo().performClick()
        compose.onNodeWithText(send).assertIsNotEnabled()
        compose.onNodeWithText(approve).performScrollTo().performClick()
        compose.onNodeWithText(send).assertIsEnabled()
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
        compose.onNodeWithText(strings.get(R.string.storm_cancel)).performClick()
        compose.onNodeWithText(send).assertDoesNotExist()
        compose.runOnIdle {
            assertTrue(actions.isEmpty())
            assertEquals(0, passRequests)
        }
        compose.onNode(hasSetTextAction() and hasText(address)).assertExists()
        compose.onNodeWithText(review).assertIsNotEnabled()
        compose.onNodeWithText("Alex").performScrollTo().performClick()
        compose.onNodeWithText("Morgan").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText(address)).assertExists()
        compose.onNodeWithText(review).performScrollTo().performClick()
        compose.onNodeWithText(send).assertIsNotEnabled()
        compose.onNodeWithText(approve).performScrollTo().performClick()
        compose.onNodeWithText(send).performClick()
        compose.runOnIdle {
            assertEquals(listOf(StormAction.AddressBeacon("second", address, true)), actions)
            assertEquals(0, passRequests)
            state.value = state.value.copy(feedback = StormFeedback(R.string.storm_address_saved, 1))
        }
        // Keep the address readable for the call while a separate action opens nearby handoff.
        compose.onNodeWithText(address).assertExists()
        compose.onAllNodes(hasText(review) and hasClickAction() and isEnabled()).assertCountEquals(0)
        compose.onNodeWithText(strings.get(R.string.storm_dial_911)).performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(1, dialRequests)
            assertEquals(0, passRequests)
            assertEquals(1, actions.size)
        }
        compose.onNodeWithText(strings.get(R.string.storm_beacon_pass)).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, passRequests)
            assertEquals(1, actions.size)
        }
    }

    @Test fun addressAppearsOnlyOnChosenPhoneWhileSenderRemainsPaired() {
        // Deliberately supply clear text to the view model fixture: the rendering boundary
        // must still hide it when this phone is only carrying someone else's sealed record.
        val row = StormRow("beacon", StormKind.ADDRESS_BEACON, "sender", 100, 200,
            address, area = "private area sentinel", recipient = "chosen", receivedHere = true, canExport = true)
        val pairedSender = StormPerson("sender", "Alex", StormRole.NEIGHBOR, false)
        val audience = mutableStateOf(StormUiState(self = "relay", contacts = listOf(pairedSender)))
        val english = strings
        compose.setContent {
            CompositionLocalProvider(LocalStormStrings provides english) {
                MaterialTheme { RecordCard(row, audience.value, true, {}, {}) }
            }
        }
        compose.onNodeWithText(address, substring = true).assertDoesNotExist()
        compose.onNodeWithText(row.area).assertDoesNotExist()
        compose.onNodeWithText(english.get(R.string.storm_export)).assertDoesNotExist()
        compose.runOnIdle { audience.value = audience.value.copy(self = "chosen") }
        compose.onNodeWithText(address).assertExists()
        compose.onNodeWithText(english.get(R.string.storm_export)).assertDoesNotExist()
        compose.runOnIdle { audience.value = audience.value.copy(contacts = emptyList()) }
        compose.onNodeWithText(address, substring = true).assertDoesNotExist()
        compose.onNodeWithText(english.get(R.string.storm_sealed)).assertExists()
    }

    private fun showForm(state: () -> StormUiState, act: (StormAction) -> Unit, onDial: () -> Unit,
                         onSaved: () -> Unit = {}) {
        val english = strings
        compose.setContent {
            CompositionLocalProvider(LocalStormStrings provides english) {
                MaterialTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        EmergencyForm(state(), act, onDial, {}, onSaved)
                    }
                }
            }
        }
    }
}
