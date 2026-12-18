package com.kaamwalikhata.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaamwalikhata.payroll.DayStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Opens the real app: add the first helper with three inputs (AC-2) and mark one absence (AC-7). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AppSmokeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun addHelperAndMarkAbsent() {
        val app = ApplicationProvider.getApplicationContext<KhataApp>()
        runBlocking {
            app.container.settingsStore.setLanguage("en")
            app.container.settingsStore.setCoachDone()
            app.container.settingsStore.setNotifAsked()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Add first helper").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Add first helper").performClick()
            compose.waitForIdle()
            // AC-4: Save is off until name, job and amount are valid; a bad amount says so inline.
            compose.onNodeWithText("Save").assertIsNotEnabled()
            compose.onNode(hasSetTextAction() and hasText("Name *")).performTextInput("Sunita")
            compose.onAllNodesWithText("Maid", substring = true).onFirst().scrollIfCan().performClick()
            val amount = compose.onNode(hasSetTextAction() and hasText("Monthly salary", substring = true)).scrollIfCan()
            amount.performTextInput("0")
            compose.onNodeWithText("Enter an amount", substring = true).assertExists()
            compose.onNodeWithText("Save").assertIsNotEnabled()
            amount.performTextClearance()
            amount.performTextInput("6000")
            compose.onNodeWithText("Save").assertIsEnabled()
            compose.onNodeWithText("Save").scrollIfCan().performClick()
            // "Sunita" is also in the form's own field, so wait for the Today card's toggle instead.
            try {
                compose.waitUntil(10_000) { compose.onAllNodesWithText("Didn’t come").fetchSemanticsNodes().isNotEmpty() }
            } catch (e: Throwable) {
                throw AssertionError("Today card never showed:\n" + compose.onRoot().printToString(), e)
            }
            compose.onAllNodesWithText("Didn’t come").onFirst().scrollIfCan().performClick()
            compose.waitUntil(5_000) {
                runBlocking { app.container.repo.current().all.firstOrNull()?.dayEntry(LocalDate.now())?.status } == DayStatus.ABSENT
            }
            val b = runBlocking { app.container.repo.current().all.single() }
            assertEquals("Sunita", b.person.name)
            assertEquals(6000_00L, b.rateOn(LocalDate.now()))
        }
    }

    /** AC-3: picking Milk switches to per-unit pay, shows the unit and a usual quantity of 1 litre. */
    @Test
    fun milkDefaultsToOneLitre() {
        val app = ApplicationProvider.getApplicationContext<KhataApp>()
        runBlocking {
            app.container.settingsStore.setLanguage("en")
            app.container.settingsStore.setCoachDone()
            app.container.settingsStore.setNotifAsked()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Add first helper").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Add first helper").performClick()
            compose.waitForIdle()
            compose.onAllNodesWithText("Milk", substring = true).onFirst().scrollIfCan().performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Per unit").assertIsSelected()
            compose.onNodeWithText("Usual quantity each day").scrollIfCan().assertExists()
            compose.onNodeWithText("Rate per litre", substring = true).assertExists()
            // The stepper shows "1" with the singular word beside it.
            compose.onAllNodesWithText("1").onFirst().assertExists()
            compose.onAllNodesWithText("litre").onFirst().assertExists()
        }
    }
}

private fun SemanticsNodeInteraction.scrollIfCan(): SemanticsNodeInteraction = apply { runCatching { performScrollTo() } }
