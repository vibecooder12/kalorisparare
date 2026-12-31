package com.kalorisparare.app.ui.scan

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.kalorisparare.app.data.Meal
import com.kalorisparare.app.ui.ScanScreen
import com.kalorisparare.app.ui.food.FoodForm
import com.kalorisparare.app.ui.food.Lookup
import com.kalorisparare.app.ui.food.unknownProduct
import com.kalorisparare.app.ui.nav.DateSerializer
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.search.Search
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * The barcode scanner, which finds a packaged product to log.
 *
 * The screen itself is still `ui/ScanScreen.kt`: BarcodeReaderTest reads `productBarcodeReader` from there.
 *
 * @property date the day and [meal] that the food is for.
 */
@Serializable
data class Scan(@Serializable(with = DateSerializer::class) val date: LocalDate, val meal: Meal) : NavKey

fun EntryProviderScope<NavKey>.scanEntries(shell: Shell) {
    entry<Scan> { key ->
        val repository = shell.container.repository
        val viewModel = viewModel { ScanViewModel(repository) }
        val lookup by viewModel.lookup.collectAsStateWithLifecycle()

        // The form takes the scanner's place: back from it must not start the camera, which would read the same
        // barcode and ask Open Food Facts once more.
        fun fillIn(form: FoodForm) = shell.navigator.replaceAll(form)
        val found = lookup as? Lookup.Found
        LaunchedEffect(found) {
            if (found != null) fillIn(FoodForm(key.date, key.meal, prefill = found.prefill))
        }

        ScanScreen(
            lookup = lookup,
            onBarcode = viewModel::scanned,
            onRetry = viewModel::retry,
            onFillIn = { barcode ->
                fillIn(FoodForm(key.date, key.meal, prefill = unknownProduct(barcode).copy(notice = null)))
            },
            onTypeNumber = { shell.navigator.replace(Search(key.date, key.meal)) },
            onBack = shell.navigator::back,
        )
    }
}
