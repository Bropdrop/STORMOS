package com.stackbleedctrl.pollen.storm

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import com.stackbleedctrl.pollen.MainActivity
import com.stackbleedctrl.pollen.MainViewModel
import com.stackbleedctrl.pollen.NearbyStartup
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.storm.ui.StormStrings
import com.stackbleedctrl.pollen.swarm.NearbyRadioStatus
import com.stackbleedctrl.pollen.swarm.NearbyRoleStatus
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class NearbyLauncherStartupTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val nearby = NearbyStartupFixture()

    @Test fun welcomeWithoutEitherOptInLeavesBothRolesIdle() {
        ActivityScenario.launch<MainActivity>(nearby.launcher).use { scenario ->
            compose.onNodeWithText(strings().get(R.string.storm_title)).assertExists()
            compose.waitForIdle()
            assertEquals(NearbyRadioStatus(), radio(scenario).value)
            scenario.onActivity { activity ->
                assertFalse(ViewModelProvider(activity)[StormViewModel::class.java].state.sharingRequested)
            }
        }
    }

    @Test fun savedResidentOptInStartsNearbyFromLauncherWithoutAButton() {
        nearby.enableResident()
        ActivityScenario.launch<MainActivity>(nearby.launcher).use { scenario ->
            awaitRadioResult(radio(scenario))
            scenario.onActivity { activity ->
                assertTrue(ViewModelProvider(activity)[StormViewModel::class.java].state.sharingRequested)
                assertFalse(NearbyStartup.fieldEnabled(activity))
            }
        }
    }

    @Test fun savedFieldOptInStartsNearbyFromResidentWelcome() {
        assertTrue(NearbyStartup.setFieldEnabled(nearby.context, true))
        ActivityScenario.launch<MainActivity>(nearby.launcher).use { scenario ->
            awaitRadioResult(radio(scenario))
            scenario.onActivity { activity ->
                assertFalse(ViewModelProvider(activity)[StormViewModel::class.java].state.sharingRequested)
            }
        }
    }

    @Test fun firstFieldEntryAcquiresNearbyAndPauseSurvivesRecreation() {
        ActivityScenario.launch<MainActivity>(nearby.launcher).use { scenario ->
            val radioState = radio(scenario)
            val strings = strings()
            val fieldStrings = StormStrings(nearby.context, if (strings.language == "fr") "fr" else "en")
            val fieldLink = strings.get(R.string.storm_field_console)
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
                .performScrollToNode(hasText(fieldLink))
            compose.onNodeWithText(fieldLink).performClick()
            awaitRadioResult(radioState)
            assertTrue(NearbyStartup.fieldEnabled(nearby.context))

            compose.onNodeWithText(fieldStrings.get(R.string.field_nearby_pause)).performScrollTo().performClick()
            compose.waitUntil(10_000) { radioState.value == NearbyRadioStatus() }
            assertFalse(NearbyStartup.fieldEnabled(nearby.context))

            scenario.recreate()
            compose.onNodeWithText(fieldStrings.get(R.string.field_nearby_resume)).performScrollTo().assertIsDisplayed()
            compose.waitForIdle()
            assertEquals(NearbyRadioStatus(), radio(scenario).value)
            assertFalse(NearbyStartup.fieldEnabled(nearby.context))
        }
    }

    private fun radio(scenario: ActivityScenario<MainActivity>): StateFlow<NearbyRadioStatus> {
        lateinit var status: StateFlow<NearbyRadioStatus>
        scenario.onActivity { status = ViewModelProvider(it)[MainViewModel::class.java].nearbyRadioStatus }
        return status
    }

    private fun awaitRadioResult(status: StateFlow<NearbyRadioStatus>) {
        // Play services can report an unavailable radio on emulators. Require a real SDK outcome.
        compose.waitUntil(45_000) {
            val current = status.value
            current.advertising != NearbyRoleStatus.Idle && current.discovery != NearbyRoleStatus.Idle &&
                (current.ready || current.failureReason != null)
        }
    }

    private fun strings(): StormStrings {
        val context = nearby.context
        val language = context.getSharedPreferences("storm_ui", Context.MODE_PRIVATE)
            .getString("language", null) ?: context.resources.configuration.locales[0].language
        return StormStrings(context, language)
    }
}
