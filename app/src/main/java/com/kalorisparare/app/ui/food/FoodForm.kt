package com.kalorisparare.app.ui.food

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.R
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.data.Product
import com.kalorisparare.app.data.SavedFood
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.UnitMacros
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.nav.BottomSheetSceneStrategy
import com.kalorisparare.app.ui.nav.DateSerializer
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.scan.Scan
import com.kalorisparare.app.ui.search.Search
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * The form for a food entry, as a bottom sheet.
 *
 * @property date the day the entry is logged on.
 * @property meal the meal that is chosen when the form opens.
 * @property entryId the entry to change, or null to add a new one.
 * @property prefill what a search or a scan found, for a new entry.
 */
@Serializable
data class FoodForm(
    @Serializable(with = DateSerializer::class) val date: LocalDate,
    val meal: Meal,
    val entryId: Long? = null,
    val prefill: FoodPrefill? = null,
) : NavKey

/** Something the user should know about a food that was looked up by barcode. */
enum class PrefillNotice { NOT_FOUND, STORE_BARCODE, NO_CALORIES }

/** What the food form starts with when the food comes from a search or a scan. */
@Serializable
data class FoodPrefill(
    val name: String = "",
    val unitKcal: Int? = null,
    val unit: FoodUnit = FoodUnit.GRAM,
    val amount: Double = 100.0,
    val servingAmount: Double? = null,
    val packageAmount: Double? = null,
    val barcode: String? = null,
    val remember: Boolean = false,
    val notice: PrefillNotice? = null,
    val macros: UnitMacros? = null,
)

fun Product.toPrefill() = FoodPrefill(
    name = name,
    unitKcal = kcalPer100,
    unit = unit,
    amount = servingAmount ?: 100.0,
    servingAmount = servingAmount,
    packageAmount = packageAmount,
    barcode = barcode,
    macros = macrosPer100,
)

fun SavedFood.toPrefill() =
    FoodPrefill(name = name, unitKcal = unitKcal, unit = unit, amount = amount, barcode = barcode, macros = unitMacros)

fun EntryProviderScope<NavKey>.foodEntries(shell: Shell) {
    entry<FoodForm>(metadata = BottomSheetSceneStrategy.sheet()) { key ->
        val repository = shell.container.repository
        val locale = appLocale()
        val viewModel = viewModel { FoodFormViewModel(createSavedStateHandle(), key, repository, locale) }
        // Typed text has to come back at once, or the keyboard and the field disagree about what it says.
        val state by viewModel.state.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)

        val deleted = stringResource(R.string.entry_deleted)
        val undo = stringResource(R.string.undo)
        LaunchedEffect(state.result) {
            when (val result = state.result) {
                is FoodFormResult.Saved -> shell.navigator.showDay(result.date)
                is FoodFormResult.Deleted -> {
                    shell.messages.show(deleted, undo) { stored { repository.restoreFood(result.entry) } }
                    shell.navigator.back()
                }
                FoodFormResult.Gone -> shell.navigator.back()
                null -> {}
            }
        }

        FoodSheet(
            state = state,
            viewModel = viewModel,
            onSearch = { meal, name -> shell.navigator.open(Search(key.date, meal, name)) },
            onScan = { meal -> shell.navigator.open(Scan(key.date, meal)) },
            onDismiss = shell.navigator::back,
        )
    }
}
