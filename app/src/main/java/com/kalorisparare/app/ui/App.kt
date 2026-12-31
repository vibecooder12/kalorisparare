package com.kalorisparare.app.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kalorisparare.app.R
import kotlinx.coroutines.launch

private enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    DAY(R.string.tab_day, Icons.Default.Home),
    HISTORY(R.string.tab_history, Icons.Default.DateRange),
    GOAL(R.string.tab_goal, Icons.Default.Settings),
}

@Composable
fun App() {
    val dayViewModel: DayViewModel = viewModel(factory = AppViewModelFactory)
    val historyViewModel: HistoryViewModel = viewModel(factory = AppViewModelFactory)
    val goalViewModel: GoalViewModel = viewModel(factory = AppViewModelFactory)
    var tab by rememberSaveable { mutableStateOf(Tab.DAY) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val goalSaved = stringResource(R.string.goal_saved)

    LifecycleResumeEffect(Unit) {
        dayViewModel.refreshToday()
        historyViewModel.refreshToday()
        onPauseOrDispose {}
    }
    BackHandler(enabled = tab != Tab.DAY) { tab = Tab.DAY }

    val form by dayViewModel.form.collectAsStateWithLifecycle()
    val covered = form is EntryForm.Search || form is EntryForm.Scan

    Scaffold(
        // Keeps screen readers from reaching the diary behind the search and scan screens.
        modifier = if (covered) Modifier.clearAndSetSemantics {} else Modifier,
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            when (tab) {
                Tab.DAY -> DayScreen(dayViewModel, snackbar, onSetGoal = { tab = Tab.GOAL })
                Tab.HISTORY -> HistoryScreen(historyViewModel, onOpenDay = {
                    dayViewModel.showDate(it)
                    tab = Tab.DAY
                })
                Tab.GOAL -> GoalScreen(goalViewModel, onSaved = {
                    tab = Tab.DAY
                    scope.launch { snackbar.showSnackbar(goalSaved) }
                })
            }
        }
    }

    when (val open = form) {
        is EntryForm.Search -> SearchScreen(open, dayViewModel)
        is EntryForm.Scan -> ScanScreen(open, dayViewModel)
        else -> {}
    }
}
