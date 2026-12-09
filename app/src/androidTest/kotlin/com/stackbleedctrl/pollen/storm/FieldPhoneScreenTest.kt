package com.stackbleedctrl.pollen.storm

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.ui.PollenConsoleScreen
import com.stackbleedctrl.pollen.storm.ui.StormNearbyStatus
import com.stackbleedctrl.pollen.storm.ui.StormStrings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FieldPhoneScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun visiblePhoneMustBeApprovedAndReplyBelongsToTheCurrentPhone() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val language = context.getSharedPreferences("storm_ui", 0).getString("language", null)
            ?: context.resources.configuration.locales[0].language
        val words = StormStrings(context, if (language == "fr") "fr" else "en")
        val approved = mutableStateOf(false)
        val connected = mutableStateOf(true)
        val code = mutableStateOf("")
        val sender = mutableStateOf("Someone else")
        val sent = mutableListOf<String>()
        var acknowledged = 0
        compose.setContent {
            PollenConsoleScreen(
                connected = connected.value, peerCount = if (connected.value) 1 else 0,
                // A previously approved connection had the same display name.
                selectedPeerLabel = "Moto", trustedPeerLabel = "Moto",
                selectedPeerVerificationCode = code.value, taskRouteReady = connected.value,
                keyModeLabel = if (approved.value) "Key Active" else "Unpaired",
                fieldDiscoveryRequested = true, fieldNearbyStatus = StormNearbyStatus.READY,
                receivedMissionMessageId = "m1", receivedMissionSenderLabel = sender.value,
                receivedMissionMessageBody = "At the hall", onSendMissionAck = { acknowledged++ },
                onSendMissionMessage = { body, _ -> sent += body },
                onApprovePhone = { label, digits ->
                    assertEquals("Moto", label)
                    assertEquals("1234", digits)
                    approved.value = true
                }
            )
        }

        val approve = words.get(R.string.field_phone_approve, "Moto")
        val message = words.get(R.string.field_phone_message)
        val reply = words.get(R.string.field_phone_reply)
        compose.onNodeWithText(words.get(R.string.field_range_title)).assertDoesNotExist()
        compose.onNodeWithText(approve).assertDoesNotExist()
        compose.runOnIdle { code.value = "1234" }
        compose.onNodeWithText(message).assertDoesNotExist()
        compose.onNodeWithText(approve).performScrollTo().performClick()
        compose.onNodeWithText(message).performScrollTo().performClick()
        compose.onNodeWithText("At the hall").assertDoesNotExist()
        compose.onNodeWithText(reply).assertDoesNotExist()

        compose.runOnIdle { sender.value = "Moto" }
        compose.onNodeWithText("At the hall").assertExists()
        compose.onNodeWithText(reply).performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("On my way")
        compose.onNodeWithText(words.get(R.string.field_phone_send)).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf(words.get(R.string.field_phone_message_body), "On my way"), sent)
            assertEquals(1, acknowledged)
            connected.value = false
        }
        compose.onNodeWithText(words.get(R.string.field_phone_offline, "Moto")).assertExists()
        compose.onNodeWithText(reply).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
    }
}
