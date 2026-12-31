package com.kalorisparare.app.ui

import com.kalorisparare.app.ui.add.addEntries
import com.kalorisparare.app.ui.recipe.recipeEntries
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.kalorisparare.app.ui.common.FeverGlow
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fitInside
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.WindowInsetsRulers
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import com.kalorisparare.app.AppContainer
import com.kalorisparare.app.R
import com.kalorisparare.app.ui.common.Messages
import com.kalorisparare.app.ui.day.DiaryTab
import com.kalorisparare.app.ui.day.diaryEntries
import com.kalorisparare.app.ui.exercise.exerciseEntries
import com.kalorisparare.app.ui.food.foodEntries
import com.kalorisparare.app.ui.goal.GoalTab
import com.kalorisparare.app.ui.goal.goalEntries
import com.kalorisparare.app.ui.history.HistoryTab
import com.kalorisparare.app.ui.history.historyEntries
import com.kalorisparare.app.ui.nav.BottomSheetSceneStrategy
import com.kalorisparare.app.ui.nav.Navigator
import com.kalorisparare.app.ui.nav.Shell
import com.kalorisparare.app.ui.nav.entries
import com.kalorisparare.app.ui.nav.isSheet
import com.kalorisparare.app.ui.nav.rememberNavigationState
import com.kalorisparare.app.ui.scan.scanEntries
import com.kalorisparare.app.ui.search.searchEntries
import com.kalorisparare.app.ui.settings.settingsEntries
import com.kalorisparare.app.ui.weight.WeightTab
import com.kalorisparare.app.ui.weight.weightEntries

private class Tab(val key: NavKey, @StringRes val label: Int, @DrawableRes val icon: Int)

// In the order of the bar. The first tab is where the app starts and where back ends.
private val tabs = listOf(
    Tab(DiaryTab, R.string.tab_day, R.drawable.ic_tab_diary),
    Tab(WeightTab, R.string.tab_weight, R.drawable.ic_tab_weight),
    Tab(HistoryTab, R.string.tab_history, R.drawable.ic_tab_history),
    Tab(GoalTab, R.string.tab_goal, R.drawable.ic_tab_goal),
)
private val tabKeys = tabs.map { it.key }

/**
 * Every feature's screens and sheets. A feature is a folder under `ui/` with its navigation keys, its ViewModels,
 * its screens and the function that registers them here. That line is all the shell knows about it.
 */
private fun EntryProviderScope<NavKey>.features(shell: Shell) {
    diaryEntries(shell)
    foodEntries(shell)
    searchEntries(shell)
    scanEntries(shell)
    exerciseEntries(shell)
    weightEntries(shell)
    historyEntries(shell)
    goalEntries(shell)
    settingsEntries(shell)
    recipeEntries(shell)
    addEntries(shell)
}

private const val FADE_MILLIS = 150

private val fade: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform =
    { fadeIn(tween(FADE_MILLIS)) togetherWith fadeOut(tween(FADE_MILLIS)) }

/**
 * The app's shell: the bar with the four tabs, and inside it the screen or sheet that is open. Where the user is
 * survives rotation and Android putting the app away, and so does every screen's own state.
 */
@Composable
fun App(container: AppContainer) {
    val state = rememberNavigationState(tabKeys)
    val navigator = remember(state) { Navigator(state) }
    val messages = viewModel { Messages() }
    val shell = remember(container, navigator, messages) { Shell(container, navigator, messages) }
    val entries = state.entries(remember(shell) { entryProvider { features(shell) } })

    // A screen that was opened from a tab takes the whole window. A sheet leaves the bar where it is, behind it.
    val opened = entries.drop(if (state.tab == state.home) 1 else 2)
    val fullScreen = opened.any { !it.isSheet }
    val bar = rememberNavigationSuiteScaffoldState()
    LaunchedEffect(fullScreen) { if (fullScreen) bar.hide() else bar.show() }

    val fever by remember(container) { feverToday(container) }.collectAsStateWithLifecycle(false)
    val type = navigationType()
    // On a fever day the edges of the whole window glow, on every screen and over the app's own bar.
    Box(Modifier.fillMaxSize()) {
    NavigationSuiteScaffold(
        navigationItems = {
            tabs.forEach { tab ->
                NavigationSuiteItem(
                    selected = state.tab == tab.key,
                    onClick = { navigator.open(tab.key) },
                    icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                    // On one line at every text size: a label that does not fit gets smaller letters, not a
                    // second line with the last letter of the word on it.
                    label = {
                        val size = LocalTextStyle.current.fontSize.takeIf { it.isSpecified } ?: 12.sp
                        Text(
                            stringResource(tab.label),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = size * 0.5f, maxFontSize = size),
                        )
                    },
                    navigationSuiteType = type,
                )
            }
        },
        navigationSuiteType = type,
        state = bar,
    ) {
        // The screens stay clear of the system's bars, the camera cutout and the keyboard, wherever the app's
        // own bar is, and need not think of them.
        Box(
            Modifier
                .fillMaxSize()
                .fitInside(WindowInsetsRulers.SafeDrawing.current)
                .consumeWindowInsets(WindowInsets.safeDrawing),
        ) {
            NavDisplay(
                entries = entries,
                sceneStrategies = remember { listOf(BottomSheetSceneStrategy()) },
                transitionSpec = fade,
                popTransitionSpec = fade,
                onBack = navigator::back,
            )
            // The messages lie at the bottom of a box of their own, which has the size of the screens and nothing
            // else in it. Straight in the box above, a message that came while nothing else on the screen changed
            // was not moved to its place and lay out of sight behind the bar. This box says nothing to a screen
            // reader, so the screen under a message stays within reach.
            Box(Modifier.fillMaxSize()) {
                SnackbarHost(messages.host, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
    if (fever) FeverGlow(Modifier.matchParentSize())
    }
}

/** Whether today is a fever day, followed while the app is open: over midnight, and as the diary changes. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun feverToday(container: AppContainer): Flow<Boolean> = flow {
    while (true) {
        emit(container.today())
        delay(30_000)
    }
}.distinctUntilChanged().flatMapLatest { day -> container.repository.summaries(day, day).map { it.single().fever } }

/**
 * The tabs are a bar along the bottom on a phone held upright, and a rail along the side where that leaves the
 * screens more room: on a phone held sideways and in wide windows.
 */
@Composable
private fun navigationType(): NavigationSuiteType {
    val window = LocalWindowInfo.current.containerSize
    val wide = with(LocalDensity.current) { window.width.toDp() } >= 600.dp
    return if (wide || window.width > window.height) {
        NavigationSuiteType.WideNavigationRailCollapsed
    } else {
        NavigationSuiteType.ShortNavigationBarCompact
    }
}
