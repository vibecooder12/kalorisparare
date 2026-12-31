package com.kalorisparare.app.ui.exercise

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kalorisparare.app.AppContainer
import com.kalorisparare.app.R
import com.kalorisparare.app.data.AppDatabase
import com.kalorisparare.app.data.AppSettings
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.OpenFoodFacts
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.SettingsStore
import com.kalorisparare.app.data.SwedishFoods
import com.kalorisparare.app.data.WeightsMigration
import com.kalorisparare.app.domain.TrainingActivity
import com.kalorisparare.app.domain.exerciseKcal
import com.kalorisparare.app.ui.App
import com.kalorisparare.app.ui.AppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** Logging exercise in the app as it is put together: from the diary through the list and the form, and back. */
@RunWith(AndroidJUnit4::class)
class ExerciseFlowTest {
    @get:Rule val screen = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val day = LocalDate.of(2026, 6, 15)
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .addAutoMigrationSpec(WeightsMigration({ null })).build()
    private val files = File(context.cacheDir, "exercise-flow-${UUID.randomUUID()}")
    private val repository = Repository(
        database.diary(),
        SettingsStore(settingsFile("goal")),
        SwedishFoods { "".byteInputStream() },
        OpenFoodFacts { error("this test asks nobody") },
        today = { day },
    )
    private val container = AppContainer(repository, AppSettings(settingsFile("app")), today = { day })

    private fun settingsFile(name: String) = PreferenceDataStoreFactory.create { File(files, "$name.preferences_pb") }

    @After fun close() {
        database.close()
        files.deleteRecursively()
    }

    private fun text(id: Int, vararg arguments: Any): String = context.getString(id, *arguments)

    private fun stored(): List<ExerciseEntry> = runBlocking { repository.exerciseOn(day).first() }

    private fun show() {
        screen.setContent { AppTheme(dark = false) { App(container) } }
        waitFor(hasContentDescription(text(R.string.add_entry)))
    }

    /**
     * Waits until something on the screen matches. Asking before the app has drawn anything, or while a sheet is
     * on its way in or out, is an error to the test library; here it only means "not yet".
     */
    private fun waitFor(matcher: SemanticsMatcher) {
        try {
            screen.waitUntil(10_000) {
                runCatching { screen.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
            }
        } catch (late: ComposeTimeoutException) {
            // Says what was on the screen instead, which the library's own message leaves out.
            val shown = runCatching { screen.onAllNodes(isRoot()).printToString(maxDepth = 40) }.getOrElse { it.toString() }
            throw AssertionError("Waited for ${matcher.description}. On the screen:\n$shown", late)
        }
    }

    private fun waitForText(text: String) = waitFor(hasText(text))

    @Test fun aPresetIsChosenInTheListGivenItsMinutesAndFoundInTheDiary() {
        val run = TrainingActivity.RUN_10
        val name = text(run.nameRes)
        val rate = run.kcalPerMinute(null)
        show()

        // The diary's round button and then "Exercise" lead to the list, where the search finds the activity by an
        // everyday word.
        screen.onNodeWithContentDescription(text(R.string.add_entry)).performClick()
        waitForText(text(R.string.add_exercise_help))
        screen.onNodeWithText(text(R.string.add_exercise_help)).performClick()
        waitForText(text(R.string.exercise_search))
        screen.onNode(hasSetTextAction() and hasText(text(R.string.exercise_search))).performTextInput("springa 10")
        waitForText(name)
        screen.onNodeWithText(name).performClick()

        // The form says what the activity gives, and the calories follow the minutes.
        waitForText(text(R.string.exercise_minutes))
        screen.onNodeWithText(text(R.string.exercise_no_weight)).assertIsDisplayed()
        screen.onNodeWithText(text(R.string.log_weight)).assertIsDisplayed()
        screen.onNodeWithText(text(R.string.minutes_short, 30)).performScrollTo().performClick()
        val kcal = exerciseKcal(rate, 30)
        waitForText(kcal.toString())
        screen.onNodeWithText(text(R.string.save)).performScrollTo().performClick()

        // Back in the diary, with the entry under its name.
        screen.waitUntil(5_000) { stored().isNotEmpty() }
        assertEquals(listOf(ExerciseEntry(stored().single().id, day, name, 30, kcal, run.id, rate)), stored())
        waitForText(name)
        screen.onNodeWithText(name).performScrollTo().assertIsDisplayed()
        screen.onNodeWithContentDescription(text(R.string.add_entry)).assertExists()
    }

    @Test fun anEntryFromTheVersionBeforeOpensAsItWasTyped() {
        runBlocking { repository.saveExercise(ExerciseEntry(date = day, name = "Promenad", minutes = 45, kcal = 300)) }
        show()

        waitForText("Promenad")
        // At its start: the round button lies over the middle of the row.
        screen.onNodeWithText("Promenad").performScrollTo().performTouchInput { click(Offset(40f, height / 2f)) }
        waitForText(text(R.string.edit_exercise))
        screen.onNode(hasSetTextAction() and hasText("Promenad")).assertExists()
        screen.onNode(hasSetTextAction() and hasText("300")).assertExists()
        screen.onNode(hasSetTextAction() and hasText("45")).assertExists()
        screen.onNodeWithText(text(R.string.exercise_choose_from_list)).assertExists()
    }
}
