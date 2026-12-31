package com.kalorisparare.app.ui.nav

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.AppContainer
import com.kalorisparare.app.R
import com.kalorisparare.app.data.AppDatabase
import com.kalorisparare.app.data.AppSettings
import com.kalorisparare.app.data.HttpResult
import com.kalorisparare.app.data.OpenFoodFacts
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.SettingsStore
import com.kalorisparare.app.data.SwedishFoods
import com.kalorisparare.app.data.WeightsMigration
import com.kalorisparare.app.ui.App
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.ui.AppTheme
import com.kalorisparare.app.ui.common.Messages
import com.kalorisparare.app.ui.grouped
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

/**
 * The main paths through the whole app, on a diary of its own that exists in memory only. The texts are read from
 * the app's resources, so the tests hold in every language and when a wording changes.
 */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(AndroidJUnit4::class)
class AppPathsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val day = LocalDate.of(2026, 6, 15)
    private val files = File(context.cacheDir, "paths-${UUID.randomUUID()}").apply { mkdirs() }
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .addAutoMigrationSpec(WeightsMigration({ null }))
        .build()
    private val repository = Repository(
        database.diary(),
        SettingsStore(PreferenceDataStoreFactory.create { File(files, "goal.preferences_pb") }),
        SwedishFoods { context.assets.open("livsmedel.tsv") },
        // No test reaches the network.
        OpenFoodFacts { HttpResult(503, "") },
        { day },
    )
    private val container = AppContainer(
        repository,
        AppSettings(PreferenceDataStoreFactory.create { File(files, "app.preferences_pb") }),
        { day },
    )

    companion object {
        /**
         * The first activity that a newly installed app starts is made anew by the system some 0.4 seconds later,
         * when the resources of the phone model are laid over the app's (seen in the system log of a fresh
         * emulator: "Config changes=80000000", overlay paths added). That is let happen here, on an empty activity,
         * and not in the middle of whichever test runs first.
         */
        @BeforeClass @JvmStatic fun letTheFirstActivitySettle() {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                var first: Activity? = null
                scenario.onActivity { first = it }
                val end = SystemClock.uptimeMillis() + 3_000
                var made = false
                while (!made && SystemClock.uptimeMillis() < end) {
                    SystemClock.sleep(100)
                    scenario.onActivity { made = it !== first }
                }
            }
        }
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)
    private val add get() = text(R.string.add_entry)

    /** The round button, then "Meal": the form for a food, with no meal chosen yet. */
    private fun openFoodForm() {
        compose.onNodeWithContentDescription(add).performClick()
        compose.onNodeWithText(text(R.string.add_meal)).performClick()
    }

    /**
     * The app on every activity the test gets. The system can make the activity anew under a running test, as the
     * app must expect on a phone, and what the test has done so far is then found again the way a user finds it.
     */
    private val showApp = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, state: Bundle?) {
            (activity as? ComponentActivity)?.setContent { Content() }
        }
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    // Without the phone's keyboard, which the tests do not need: text and the keyboard's action key reach the
    // fields all the same.
    @Composable
    private fun Content() {
        InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }) {
            AppTheme(dark = false) { App(container) }
        }
    }

    @Before fun open() {
        (context.applicationContext as Application).registerActivityLifecycleCallbacks(showApp)
        compose.runOnUiThread { compose.activity.setContent { Content() } }
    }

    @After fun close() {
        (context.applicationContext as Application).unregisterActivityLifecycleCallbacks(showApp)
        database.close()
        files.deleteRecursively()
    }

    /** The texts and descriptions that the phone's accessibility service gets of the window, as TalkBack does. */
    private fun heardByAScreenReader(): Set<String> {
        val heard = mutableSetOf<String>()
        fun read(node: AccessibilityNodeInfo?) {
            node ?: return
            node.text?.let { heard += it.toString() }
            node.contentDescription?.let { heard += it.toString() }
            for (index in 0 until node.childCount) read(node.getChild(index))
        }
        read(InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow)
        return heard
    }

    private fun field(label: Int) = compose.onNode(hasSetTextAction() and hasText(text(label)))

    private fun addPorridge() {
        openFoodForm()
        field(R.string.food_name).performTextInput("Porridge")
        field(R.string.kcal_per_portion).performTextInput("250")
        compose.onNodeWithTag("meal_BREAKFAST").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.save)).performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Porridge")).fetchSemanticsNodes().size == 1 }
    }

    @Test fun addingFoodPutsItInTheDiaryAndClosesTheForm() {
        addPorridge()

        compose.onNodeWithText("Porridge").assertIsDisplayed()
        compose.onNodeWithContentDescription(add).assertIsDisplayed()
        val stored = runBlocking { repository.foodOn(day).first() }.single()
        assertEquals(listOf("Porridge", 250), listOf(stored.name, stored.kcal))
    }

    @Test fun anEntryIsChangedFromItsRow() {
        addPorridge()

        compose.onNodeWithText("Porridge").performTouchInput { click(Offset(40f, height / 2f)) }
        compose.onNodeWithText(text(R.string.edit_food)).assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText("250")).performTextReplacement("300")
        compose.onNodeWithText(text(R.string.save)).performScrollTo().performClick()

        compose.waitUntil(5_000) { runBlocking { repository.foodOn(day).first() }.single().kcal == 300 }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text(R.string.edit_food))).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Porridge").assertIsDisplayed()
    }

    @Test fun holdingAFoodDownMovesItToAnotherMeal() {
        addPorridge()

        compose.onNodeWithText("Porridge").performTouchInput { longClick(Offset(40f, height / 2f)) }
        compose.onNodeWithTag("move_DINNER").performClick()

        compose.waitUntil(5_000) { runBlocking { repository.foodOn(day).first() }.single().meal == Meal.DINNER }
        // The message says where it went, and its button puts it back.
        val moved = text(R.string.moved_to, "Porridge", text(R.string.meal_dinner))
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(moved)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text(R.string.undo)).performClick()
        compose.waitUntil(5_000) { runBlocking { repository.foodOn(day).first() }.single().meal == Meal.BREAKFAST }
    }

    @Test fun aDeletedEntryComesBackWithUndo() {
        addPorridge()

        compose.onNodeWithText("Porridge").performTouchInput { click(Offset(40f, height / 2f)) }
        compose.onNodeWithText(text(R.string.delete)).performScrollTo().performClick()
        compose.waitUntil(5_000) { runBlocking { repository.foodOn(day).first() }.isEmpty() }
        compose.onNodeWithText(text(R.string.entry_deleted)).assertIsDisplayed()

        compose.onNodeWithText(text(R.string.undo)).performClick()
        compose.waitUntil(5_000) { runBlocking { repository.foodOn(day).first() }.size == 1 }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Porridge")).fetchSemanticsNodes().size == 1 }
    }

    @Test fun theKeyboardsNextKeyGoesThroughTheFoodFormAndAWrongNumberIsToldInWords() = nextGoesThroughTheFoodForm()

    /**
     * A phone that was last used with keys lets every button hold the focus, so Next has the unit chips to stop at
     * between the name and the calories. Which of the two states a test finds depends on what ran before it.
     */
    @Test fun nextGoesThroughTheFoodFormOnAPhoneUsedWithKeysToo() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        try {
            nextGoesThroughTheFoodForm()
        } finally {
            InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        }
    }

    private fun nextGoesThroughTheFoodForm() {
        openFoodForm()
        field(R.string.food_name).performTextInput("Porridge")
        field(R.string.food_name).performImeAction()
        field(R.string.kcal_per_portion).assertIsFocused()
        field(R.string.kcal_per_portion).performTextInput("99999")
        val locale = Locale.forLanguageTag(text(R.string.locale_tag))
        val allowed = text(R.string.number_whole_range, 0.grouped(locale), FoodUnit.PORTION.maxKcal.grouped(locale))
        compose.onNodeWithText(allowed, substring = true).assertExists()
        compose.onNodeWithText(text(R.string.save)).assertIsNotEnabled()

        field(R.string.kcal_per_portion).performTextReplacement("250")
        field(R.string.kcal_per_portion).performImeAction()
        field(R.string.portions).assertIsFocused()
        // The form was opened without a meal, so it asks for one before it can be saved.
        compose.onNodeWithText(text(R.string.save)).assertIsNotEnabled()
        compose.onNodeWithTag("meal_LUNCH").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.save)).assertIsEnabled()
    }

    /** A message that a tab's own screen shows, with no form closing and nothing else on the screen changing. */
    @Test fun aMessageShowsOnATabWhereNothingElseChanges() {
        for (tab in listOf(R.string.tab_day, R.string.tab_weight)) {
            compose.onNodeWithText(text(tab)).performClick()
            compose.waitForIdle()
            val messages = ViewModelProvider(compose.activity)[Messages::class.java]
            val message = "Removed on ${text(tab)}"
            compose.runOnUiThread { messages.show(message, "Put back") }

            compose.waitUntil(5_000) { compose.onAllNodes(hasText(message)).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(message).assertIsDisplayed()
            compose.onNodeWithText("Put back").assertIsDisplayed()
            // The screen under the message is still there for a screen reader: a message must not cover it.
            val settings = text(R.string.settings)
            compose.waitUntil(5_000) {
                val heard = heardByAScreenReader()
                message in heard && settings in heard
            }
            // Above the app's bar, not behind it.
            val bar = compose.onNodeWithText(text(R.string.tab_goal)).getUnclippedBoundsInRoot()
            assertTrue(compose.onNodeWithText(message).getUnclippedBoundsInRoot().bottom <= bar.top)
            compose.runOnUiThread { messages.host.currentSnackbarData?.dismiss() }
            compose.waitUntil(5_000) { compose.onAllNodes(hasText(message)).fetchSemanticsNodes().isEmpty() }
        }
    }

    @Test fun aTabIsFoundTheWayItWasLeft() {
        compose.onNodeWithText(text(R.string.tab_goal)).performClick()
        field(R.string.birth_year).performScrollTo().performTextInput("1985")

        compose.onNodeWithText(text(R.string.tab_day)).performClick()
        compose.onNodeWithContentDescription(add).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tab_goal)).performClick()

        compose.onNode(hasSetTextAction() and hasText("1985")).assertIsDisplayed()
    }

    @Test fun theGearOpensSettingsAndBackReturns() {
        compose.onNodeWithContentDescription(text(R.string.settings)).performClick()
        compose.onNodeWithText(text(R.string.theme_dark)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.language)).assertIsDisplayed()

        compose.onNodeWithContentDescription(text(R.string.back)).performClick()
        compose.onNodeWithContentDescription(add).assertIsDisplayed()
    }
}
