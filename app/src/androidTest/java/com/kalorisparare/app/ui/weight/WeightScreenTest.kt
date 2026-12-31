package com.kalorisparare.app.ui.weight

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.VIEW_MODEL_STORE_OWNER_KEY
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kalorisparare.app.AppContainer
import com.kalorisparare.app.R
import com.kalorisparare.app.data.AppDatabase
import com.kalorisparare.app.data.AppSettings
import com.kalorisparare.app.data.HttpResult
import com.kalorisparare.app.data.OpenFoodFacts
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.SettingsStore
import com.kalorisparare.app.data.SwedishFoods
import com.kalorisparare.app.data.WeightEntry
import com.kalorisparare.app.data.WeightsMigration
import com.kalorisparare.app.ui.AppTheme
import com.kalorisparare.app.ui.common.Messages
import com.kalorisparare.app.ui.day.longDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.util.Locale

/** The weight tab and its sheet on a diary in memory, as the app puts them together. */
@RunWith(AndroidJUnit4::class)
class WeightScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 12, 31)
    private val context get() = rule.activity
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private lateinit var database: AppDatabase
    private lateinit var repository: Repository
    private lateinit var files: File

    /** A sheet has ViewModels of its own, which go when it closes, as an entry of the app's navigation has. */
    private class SheetOwner(private val activity: ComponentActivity) : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
        override val viewModelStore = ViewModelStore()
        override val defaultViewModelProviderFactory get() = activity.defaultViewModelProviderFactory
        override val defaultViewModelCreationExtras: CreationExtras
            get() = MutableCreationExtras(activity.defaultViewModelCreationExtras).apply { set(VIEW_MODEL_STORE_OWNER_KEY, this@SheetOwner) }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Before fun open() {
        files = File(context.cacheDir, "weight-screen-test").apply { deleteRecursively() }
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addAutoMigrationSpec(WeightsMigration({ null }))
            .build()
        repository = Repository(
            database.diary(),
            SettingsStore(PreferenceDataStoreFactory.create(scope = scope) { File(files, "goal.preferences_pb") }),
            SwedishFoods { "".byteInputStream() },
            OpenFoodFacts { HttpResult(404, "") },
            { today },
        )
        val container = AppContainer(
            repository,
            AppSettings(PreferenceDataStoreFactory.create(scope = scope) { File(files, "app.preferences_pb") }),
            { today },
        )
        val messages = Messages()
        rule.setContent {
            var sheet by remember { mutableStateOf<LogWeight?>(null) }
            // No keyboard comes up: on a phone with keys of its own that restarts the activity, and the test's
            // activity then comes back empty.
            InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }) {
                AppTheme(dark = false) {
                    Scaffold(snackbarHost = { SnackbarHost(messages.host) }) { padding ->
                        Box(Modifier.padding(padding)) {
                            WeightTabContent(container, messages, onLog = { sheet = LogWeight(it) }, onGoal = {}, onSettings = {})
                            sheet?.let { key ->
                                val owner = remember(key) { SheetOwner(rule.activity) }
                                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                                    Surface(Modifier.fillMaxSize()) {
                                        LogWeightContent(key, container, messages, onClose = { sheet = null }, onGoal = {})
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @After fun close() {
        database.close()
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
        files.deleteRecursively()
    }

    private fun text(id: Int, vararg arguments: Any) = context.getString(id, *arguments)

    /** The locale the app writes numbers and dates in, as `appLocale()` works it out. */
    private val locale: Locale
        get() {
            val device = context.resources.configuration.locales[0]
            val shown = Locale.forLanguageTag(text(R.string.locale_tag))
            return if (device.language == shown.language) device else shown
        }

    private fun kg(weight: Double) = text(R.string.weight_amount, weight.oneDecimal(locale))

    private fun weights() = runBlocking { repository.weights.first() }

    private fun waitForWeights(vararg expected: WeightEntry) {
        rule.waitUntil(5_000) { weights() == expected.toList() }
    }

    private fun waitForText(text: String) {
        rule.waitUntil(5_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aWeightIsLoggedChangedRemovedAndBroughtBack() {
        // Nothing logged: the tab says what logging gives, and has the button.
        waitForText(text(R.string.weight_empty_title))
        rule.onNodeWithText(text(R.string.log_weight)).performClick()

        // The sheet takes a weight within the limits only.
        waitForText(text(R.string.weight_field))
        rule.onNodeWithText(text(R.string.save)).assertIsNotEnabled()
        rule.onNodeWithText(text(R.string.weight_field)).performTextReplacement("400")
        rule.onNodeWithText(text(R.string.weight_field_error)).assertExists()
        rule.onNodeWithText(text(R.string.save)).assertIsNotEnabled()
        rule.onNodeWithText(text(R.string.weight_field)).performTextReplacement("81,9")
        rule.onNodeWithText(text(R.string.weight_step_up)).performClick()
        rule.onNodeWithText(text(R.string.save)).performClick()
        waitForWeights(WeightEntry(today, 82.0))
        waitForText(text(R.string.weight_entries))
        rule.onAllNodesWithText(kg(82.0)).onLast().assertExists()

        // Pressing the weight in the list opens it to be changed.
        rule.onNodeWithText(text(R.string.weight_first_entry)).performClick()
        waitForText(text(R.string.weight_change_title))
        rule.onNodeWithText(text(R.string.weight_field)).performTextReplacement("83.4")
        rule.onNodeWithText(text(R.string.save)).performClick()
        waitForWeights(WeightEntry(today, 83.4))
        waitForText(text(R.string.weight_entries))

        // Removed from the list, and brought back with Undo.
        rule.onNodeWithContentDescription(text(R.string.weight_remove, longDate(today, locale))).performClick()
        waitForWeights()
        waitForText(text(R.string.weight_removed))
        rule.onNodeWithText(text(R.string.undo)).performClick()
        waitForWeights(WeightEntry(today, 83.4))
        waitForText(kg(83.4))
        assertEquals(listOf(WeightEntry(today, 83.4)), weights())
    }
}
