package com.kalorisparare.app.ui.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.domain.isStoreBarcode
import java.io.IOException

/** Where the search for a product by its barcode stands. */
sealed interface Lookup {
    data object Idle : Lookup
    data object Loading : Lookup

    /** Open Food Facts could not be reached. */
    data class Failed(val barcode: String) : Lookup

    /** What the food form should start with. The screen opens the form and tells its ViewModel that it has. */
    data class Found(val prefill: FoodPrefill) : Lookup
}

/**
 * Finds a product by its barcode, among the saved foods first and then at Open Food Facts, which is asked once.
 *
 * @param barcode as [com.kalorisparare.app.domain.normalizeBarcode] gives it.
 */
suspend fun Repository.lookUp(barcode: String): Lookup =
    try {
        Lookup.Found(
            savedByBarcode(barcode)?.toPrefill()
                ?: productByBarcode(barcode)?.let { product ->
                    product.toPrefill().copy(
                        barcode = barcode,
                        remember = true,
                        notice = if (product.kcalPer100 == null) PrefillNotice.NO_CALORIES else null,
                    )
                }
                ?: unknownProduct(barcode),
        )
    } catch (_: IOException) {
        Lookup.Failed(barcode)
    }

/** An empty form for a barcode that no source knows. It remembers the barcode, unless it is a shop's own. */
fun unknownProduct(barcode: String): FoodPrefill =
    if (isStoreBarcode(barcode)) {
        FoodPrefill(notice = PrefillNotice.STORE_BARCODE)
    } else {
        FoodPrefill(barcode = barcode, remember = true, notice = PrefillNotice.NOT_FOUND)
    }

/** Shown when a barcode can't be looked up because the service is out of reach. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookupFailed(onRetry: () -> Unit, onFillIn: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.search_failed))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
            TextButton(onClick = onFillIn) { Text(stringResource(R.string.fill_in_manually)) }
        }
    }
}
