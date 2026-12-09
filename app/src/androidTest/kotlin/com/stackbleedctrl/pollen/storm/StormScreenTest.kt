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
