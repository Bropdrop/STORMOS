package com.stackbleedctrl.pollen.storm

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.storm.ui.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StormScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun requestSavesSelectedCategoryWithExportOff() {
        val strings = StormStrings(context, "en")
        var action: StormAction.Post? = null
        compose.setContent {
            CompositionLocalProvider(LocalStormStrings provides strings) {
                MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) { PostForm(StormKind.REQUEST) { action = it } } }
            }
        }
        compose.onNodeWithText("Save request").assertIsNotEnabled()
        compose.onNodeWithText("Water").performScrollTo().performClick()
        compose.onNodeWithText("Save request").assertIsEnabled().performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(StormKind.REQUEST, action?.kind)
            assertEquals("Water", action?.body)
            assertEquals(false, action?.outward)
            assertTrue((action?.ttlMinutes ?: 0) > 0)
        }
    }

    @Test fun frenchCheckInUsesOnlySelectedContacts() {
        val strings = StormStrings(context, "fr")
        val contacts = listOf(
            StormPerson("a", "Alex", StormRole.NEIGHBOR, true),
            StormPerson("b", "Sam", StormRole.NEIGHBOR, false)
        )
        var sent: StormAction.CheckIn? = null
        compose.setContent {
            CompositionLocalProvider(LocalStormStrings provides strings) {
                MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) { CheckInForm(contacts, {}, {}) { sent = it } } }
            }
        }
        compose.onNodeWithText(strings.get(R.string.storm_send_checkin)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(StormAction.CheckIn(listOf("a"), false), sent) }
    }

    @Test fun waterRequestCanSaveAndSendToTheChosenApprovedSessionInOneAction() {
        val strings = StormStrings(context, "en")
        val peer = StormPeer("samsung-endpoint", "Samsung", PeerStage.TRUSTED, "123456", "approved-session")
        var sent: StormAction.Post? = null
        compose.setContent {
            CompositionLocalProvider(LocalStormStrings provides strings) {
                MaterialTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        PostForm(StormKind.REQUEST, listOf(peer)) { sent = it }
                    }
                }
            }
        }
        compose.onNodeWithText("Water").performScrollTo().performClick()
        compose.onNodeWithText(strings.get(R.string.storm_send_to, "Samsung")).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("Water", sent?.body)
            assertEquals(peer, sent?.target)
            assertEquals(false, sent?.outward)
        }
    }

    @Test fun replySendPreservesTheRequestAndTheExactChosenPhone() {
        val strings = StormStrings(context, "en")
        val peer = StormPeer("moto-endpoint", "Motorola", PeerStage.TRUSTED, "654321", "return-session")
        val row = StormRow("water-request", StormKind.REQUEST, "neighbor", 100, 200, "Water", canReply = true)
        var sent: StormAction.Post? = null
        compose.setContent {
            CompositionLocalProvider(LocalStormStrings provides strings) {
                MaterialTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        RecordCard(row, StormUiState(self = "hall", peers = listOf(peer)), false,
                            { if (it is StormAction.Post) sent = it }, {})
                    }
                }
            }
        }
        compose.onNodeWithText(strings.get(R.string.storm_reply)).performScrollTo().performClick()
        compose.onNodeWithText(strings.get(R.string.storm_write)).performScrollTo().performTextInput("Pickup at 2 pm")
        compose.onNodeWithText(strings.get(R.string.storm_send_reply_to, "Motorola")).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(StormKind.REPLY, sent?.kind)
            assertEquals("water-request", sent?.parent)
            assertEquals("Pickup at 2 pm", sent?.body)
            assertEquals(peer, sent?.target)
        }
    }

    @Test fun oneSidedApprovalOnlyOffersAnOfflineSave() {
        val strings = StormStrings(context, "en")
        val peer = StormPeer("samsung", "Samsung", PeerStage.WAITING, "123456", "waiting-session")
        var sent: StormAction.Post? = null
        compose.setContent {
            CompositionLocalProvider(LocalStormStrings provides strings) {
                MaterialTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        PostForm(StormKind.REQUEST, listOf(peer)) { sent = it }
                    }
                }
            }
        }
        compose.onNodeWithText("Water").performScrollTo().performClick()
        compose.onNodeWithText(strings.get(R.string.storm_waiting_approval)).performScrollTo().assertExists()
        compose.onNodeWithText(strings.get(R.string.storm_send_to, "Samsung")).assertDoesNotExist()
        compose.onNodeWithText(strings.get(R.string.storm_save_request)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(null, sent?.target) }
    }

    @Test fun removedContactShowsSealedMessage() {
        val row = StormRow("item", StormKind.CHECK_IN, "old-sender", 100, 200,
            "content hidden by contact removal", recipient = "me", receivedHere = false)
        val strings = StormStrings(context, "en")
        compose.setContent {
            CompositionLocalProvider(LocalStormStrings provides strings) {
                MaterialTheme { RecordCard(row, StormUiState(self = "me"), false, {}, {}) }
            }
        }
        compose.onNodeWithText(strings.get(R.string.storm_sealed)).assertExists()
        compose.onNodeWithText(row.text).assertDoesNotExist()
        compose.onNodeWithText(strings.get(R.string.storm_okay)).assertDoesNotExist()
    }

    @Test fun nearbyFailureCanRetryWhileAnAttachedResidentCanStillStopSharing() {
        val strings = StormStrings(context, "en")
        val state = mutableStateOf(StormUiState(enabled = true, sharingRequested = true, nearbyStatus = StormNearbyStatus.FAILED))
        val actions = mutableListOf<StormAction>()
        compose.setContent {
            CompositionLocalProvider(LocalStormStrings provides strings) {
                MaterialTheme { NearbyStatus(state.value, { actions.add(it) }, controls = true) }
            }
        }
        compose.onNodeWithText(strings.get(R.string.storm_radio_failed)).assertExists()
        compose.onNodeWithText(strings.get(R.string.storm_nearby_retry)).performClick()
        compose.runOnIdle {
            assertEquals(listOf(StormAction.StartDiscovery), actions)
            state.value = state.value.copy(nearbyStatus = StormNearbyStatus.READY)
        }
        compose.onNodeWithText(strings.get(R.string.storm_nearby_ready)).assertExists()
        compose.onNodeWithText(strings.get(R.string.storm_nearby_retry)).assertDoesNotExist()
        compose.onNodeWithText(strings.get(R.string.storm_stop_scan)).performClick()
        compose.runOnIdle { assertEquals(StormAction.StopDiscovery, actions.last()) }
    }

    @Test fun pendingLanguagePackFallsBackOffline() {
        val strings = StormStrings(context, "mic")
        assertEquals("I need help", strings.get(R.string.storm_need))
        assertTrue(strings.get(R.string.storm_fallback).contains("English"))
        assertEquals("J’ai besoin d’aide", StormStrings(context, "fr").get(R.string.storm_need))
    }
}
