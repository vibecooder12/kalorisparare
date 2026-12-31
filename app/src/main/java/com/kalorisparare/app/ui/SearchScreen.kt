package com.kalorisparare.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kalorisparare.app.R
import com.kalorisparare.app.data.Product
import com.kalorisparare.app.domain.isBarcode

private const val FOODS_BEFORE_PRODUCTS = 5

@Composable
fun SearchScreen(form: EntryForm.Search, dayViewModel: DayViewModel) {
    val viewModel: SearchViewModel = viewModel(factory = AppViewModelFactory)
    val query by viewModel.query.collectAsStateWithLifecycle()
    val foods by viewModel.swedishFoods.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()
    val lookup by dayViewModel.lookup.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val english = appLocale().language == "en"

    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        viewModel.setEnglish(english)
        if (!started) {
            started = true
            viewModel.setQuery(form.query)
            focus.requestFocus()
        }
    }

    // Pasted barcodes often contain spaces.
    val digits = query.filterNot { it.isWhitespace() }
    val numeric = digits.length >= 6 && digits.all { it.isDigit() }
    val barcode = digits.takeIf { numeric && isBarcode(it) }

    fun submit() {
        keyboard?.hide()
        if (barcode != null) dayViewModel.lookUp(barcode, form.meal) else if (!numeric) viewModel.searchOnline()
    }
    fun pick(product: Product) = dayViewModel.open(EntryForm.Food(form.meal, prefill = product.toPrefill()))
    fun back() = dayViewModel.open(EntryForm.Food(form.meal))
    BackHandler(onBack = ::back)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding().imePadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = ::back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::setQuery,
                    label = { Text(stringResource(R.string.search_hint)) },
                    singleLine = true,
                    trailingIcon = if (query.isEmpty()) null else {
                        {
                            IconButton(onClick = { viewModel.setQuery("") }) {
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
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                if (numeric) {
                    item {
                        BarcodeLookup(barcode, lookup, onLookUp = ::submit) { code ->
                            dayViewModel.fillInManually(code, form.meal)
                        }
                    }
                } else if (query.isBlank()) {
                    item { Text(stringResource(R.string.search_intro), Modifier.padding(vertical = 16.dp)) }
                } else {
                    item { SectionTitle(stringResource(R.string.section_swedish_foods)) }
                    if (foods.isEmpty()) item { Message(stringResource(R.string.no_foods)) }
                    val shown = if (showAllFoods) foods else foods.take(FOODS_BEFORE_PRODUCTS)
                    items(shown) { ProductRow(it) { pick(it) } }
                    if (foods.size > shown.size) {
                        item {
                            TextButton(onClick = { showAllFoods = true }) {
                                Text(stringResource(R.string.show_more, foods.size))
                            }
                        }
                    }
                    item { SectionTitle(stringResource(R.string.section_products)) }
                    onlineResults(online, onSearch = ::submit, onPick = ::pick)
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
}

private fun LazyListScope.onlineResults(online: OnlineSearch, onSearch: () -> Unit, onPick: (Product) -> Unit) {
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
            items(online.products) { ProductRow(it) { onPick(it) } }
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
            lookup is Lookup.Loading -> CircularProgressIndicator()
            lookup is Lookup.Failed -> LookupFailed(onRetry = onLookUp, onFillIn = { onFillIn(lookup.barcode) })
            else -> Button(onClick = onLookUp, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.look_up_barcode, barcode))
            }
        }
    }
}

/** Shown when a barcode can't be looked up because the service is out of reach. */
@Composable
fun LookupFailed(onRetry: () -> Unit, onFillIn: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.search_failed))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
            TextButton(onClick = onFillIn) { Text(stringResource(R.string.fill_in_manually)) }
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
private fun ProductRow(product: Product, onClick: () -> Unit) {
    val locale = appLocale()
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(top = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(product.name, style = MaterialTheme.typography.bodyLarge)
        val kcal = product.kcalPer100?.let { stringResource(product.unit.kcalText, it.grouped(locale)) }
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
