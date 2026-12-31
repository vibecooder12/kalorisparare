package com.kalorisparare.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.data.Product
import com.kalorisparare.app.domain.FoodUnit
import com.kalorisparare.app.domain.Points
import kotlin.math.roundToInt
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.testTag
import com.kalorisparare.app.ui.appLocale
import com.kalorisparare.app.ui.common.BackButton
import com.kalorisparare.app.ui.food.Lookup
import com.kalorisparare.app.ui.food.LookupFailed
import com.kalorisparare.app.ui.food.kcalText
import com.kalorisparare.app.ui.grouped

/**
 * @param onSubmit the search key was pressed, or one of the buttons that do the same.
 * @param onFillIn the user wants to type in a product whose barcode could not be looked up.
 */
@Composable
fun SearchScreen(
    state: SearchState,
    onQuery: (String) -> Unit,
    onSubmit: () -> Unit,
    onPick: (Product) -> Unit,
    onFillIn: (String) -> Unit,
    onBack: () -> Unit,
    points: Boolean = false,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val query = state.query

    // The keyboard comes up when the search opens, not again when the user returns to its results.
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!started) {
            started = true
            focus.requestFocus()
        }
    }

    fun submit() {
        keyboard?.hide()
        onSubmit()
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onBack)
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                // A short label: a long one lies on top of the field's frame in a large font, and the text under the
                // empty field says what can be searched for.
                label = { Text(stringResource(R.string.search)) },
                singleLine = true,
                trailingIcon = if (query.isEmpty()) null else {
                    {
                        IconButton(onClick = { onQuery("") }) {
                            Icon(Icons.Default.Clear, stringResource(R.string.clear))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }

        var showAllFoods by rememberSaveable(query) { mutableStateOf(false) }
        // In points mode the foods that cost nothing can be shown alone.
        var onlyZero by rememberSaveable { mutableStateOf(false) }
        val zeroOnly = points && onlyZero
        if (points) {
            FilterChip(
                selected = onlyZero,
                onClick = { onlyZero = !onlyZero },
                label = { Text(stringResource(R.string.zero_point_only)) },
                modifier = Modifier.padding(horizontal = 16.dp).testTag("zero_only"),
            )
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            if (state.numeric) {
                item { BarcodeLookup(state.barcode, state.lookup, onLookUp = ::submit, onFillIn = onFillIn) }
            } else if (query.isBlank()) {
                item { Text(stringResource(R.string.search_intro), Modifier.padding(vertical = 16.dp)) }
            } else {
                val foods = if (zeroOnly) state.foods.filter { it.zeroPoint } else state.foods
                fun foodSection() {
                    item { SectionTitle(stringResource(R.string.section_swedish_foods)) }
                    if (foods.isEmpty()) item { Message(stringResource(if (zeroOnly) R.string.no_zero_point_foods else R.string.no_foods)) }
                    val shown = if (showAllFoods) foods else foods.take(SHOWN_FIRST)
                    items(shown) { ProductRow(it, points) { onPick(it) } }
                    if (foods.size > shown.size) {
                        item {
                            TextButton(onClick = { showAllFoods = true }) {
                                Text(stringResource(R.string.show_more, foods.size))
                            }
                        }
                    }
                }
                fun productSection() {
                    item { SectionTitle(stringResource(R.string.section_products)) }
                    // Packaged products do not say whether they are free, so none of them passes the filter.
                    if (zeroOnly) {
                        item { Message(stringResource(R.string.zero_point_products)) }
                    } else {
                        onlineResults(state.online, points, onSearch = ::submit, onPick = onPick)
                    }
                }
                // The packaged products go on top when they answer the search better than the bundled foods.
                if (state.productsFirst && !zeroOnly) {
                    productSection()
                    foodSection()
                } else {
                    foodSection()
                    productSection()
                }
            }
            item {
                Text(
                    stringResource(R.string.sources),
                    Modifier.padding(vertical = 24.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun LazyListScope.onlineResults(online: OnlineSearch, points: Boolean, onSearch: () -> Unit, onPick: (Product) -> Unit) {
    when (online) {
        OnlineSearch.NotStarted -> item {
            Button(onClick = onSearch, Modifier.fillMaxWidth()) { Text(stringResource(R.string.search_products)) }
        }
        OnlineSearch.Loading -> item { CircularProgressIndicator(Modifier.padding(16.dp)) }
        OnlineSearch.Failed -> item {
            Column {
                Message(stringResource(R.string.search_failed))
                Button(onClick = onSearch) { Text(stringResource(R.string.try_again)) }
            }
        }
        is OnlineSearch.Done -> {
            if (online.products.isEmpty()) item { Message(stringResource(R.string.no_products)) }
            items(online.products) { ProductRow(it, points) { onPick(it) } }
        }
    }
}

@Composable
private fun BarcodeLookup(
    barcode: String?,
    lookup: Lookup,
    onLookUp: () -> Unit,
    onFillIn: (String) -> Unit,
) {
    Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            barcode == null -> Text(stringResource(R.string.barcode_incomplete))
            lookup is Lookup.Failed -> LookupFailed(onRetry = onLookUp, onFillIn = { onFillIn(lookup.barcode) })
            // The form is on its way up once the product is found.
            lookup is Lookup.Loading || lookup is Lookup.Found -> CircularProgressIndicator()
            else -> Button(onClick = onLookUp, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.look_up_barcode, barcode))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun Message(text: String) {
    Text(text, Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ProductRow(product: Product, points: Boolean = false, onClick: () -> Unit) {
    val locale = appLocale()
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(top = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(product.name, style = MaterialTheme.typography.bodyLarge)
        // In points mode a food is shown at what 100 g or ml of it costs, and a free one as free.
        val kcal = product.kcalPer100?.let { kcal ->
            when {
                !points -> stringResource(product.unit.kcalText, kcal.grouped(locale))
                product.zeroPoint -> stringResource(R.string.zero_point_food)
                else -> {
                    val cost = Points.raw(kcal, product.macrosPer100?.total(100.0, product.unit), false, null).roundToInt()
                    stringResource(
                        if (product.unit == FoodUnit.MILLILITER) R.string.points_per_100_ml_value else R.string.points_per_100_g_value,
                        cost.grouped(locale),
                    )
                }
            }
        }
        val origin = if (product.soldInSweden) null else stringResource(R.string.not_sold_in_sweden)
        Text(
            listOfNotNull(kcal, origin).joinToString(" · "),
            Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider()
    }
}
