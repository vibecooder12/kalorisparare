package com.kalorisparare.app.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import com.kalorisparare.app.AppContainer
import com.kalorisparare.app.ui.common.Messages
import java.time.LocalDate

/** What every feature is handed when it registers its screens. */
class Shell(val container: AppContainer, val navigator: Navigator, val messages: Messages)

/**
 * Where the user is. Each tab has a stack of its own, with the tab's screen at the bottom and what was opened from
 * it on top, so that a tab is found the way it was left.
 */
@Stable
class NavigationState(
    val tabs: List<NavKey>,
    private val tabIndex: MutableIntState,
    private val stacks: List<NavBackStack<NavKey>>,
) {
    /** Every tab at its own screen and the first tab showing. This is how the app starts, and how tests build one. */
    constructor(tabs: List<NavKey>) : this(tabs, mutableIntStateOf(0), tabs.map { NavBackStack(it) })

    /** The tab the app starts on. Back leaves the app from this one only. */
    val home: NavKey get() = tabs.first()

    /** The tab that shows. */
    var tab: NavKey
        get() = tabs[tabIndex.intValue]
        internal set(value) { tabIndex.intValue = tabs.indexOf(value) }

    /** What is open in the tab that shows: the tab's own screen first, the screen the user sees last. */
    val stack: List<NavKey> get() = stackOf(tab)

    internal fun stackOf(tab: NavKey): NavBackStack<NavKey> = stacks[tabs.indexOf(tab)]

    /** A day that the diary has been asked to show and has not taken yet. */
    var dayToShow: LocalDate? by mutableStateOf(null)
        internal set
}

/** The app's navigation state, kept through rotation and through Android putting the app away. */
@Composable
fun rememberNavigationState(tabs: List<NavKey>): NavigationState {
    val tabIndex = rememberSaveable { mutableIntStateOf(0) }
    val stacks = tabs.mapIndexed { index, tab -> key(index) { rememberNavBackStack(tab) } }
    return remember(tabs, tabIndex, stacks) { NavigationState(tabs, tabIndex, stacks) }
}

/**
 * The screens to show, oldest first: the first tab's own screen, and after it what is open in the tab that shows.
 * Back therefore always ends in the first tab.
 *
 * Every tab's screens keep their state and their ViewModels for as long as they are in its stack, whether the tab
 * shows or not.
 */
@Composable
fun NavigationState.entries(entryProvider: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
    val decorated = tabs.mapIndexed { index, tab ->
        key(index) {
            val savedState = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
            val viewModels = rememberViewModelStoreNavEntryDecorator<NavKey>()
            rememberDecoratedNavEntries(
                backStack = stackOf(tab),
                entryDecorators = remember(savedState, viewModels) { listOf(savedState, viewModels) },
                entryProvider = entryProvider,
            )
        }
    }
    val home = decorated.first()
    return if (tab == this.home) home else home.take(1) + decorated[tabs.indexOf(tab)]
}

/** Moves the user between the app's places. Screens are handed this and never touch the stacks themselves. */
@Stable
class Navigator(val state: NavigationState) {
    /**
     * Shows a tab, or opens a screen or a sheet on top of the tab that shows. A screen that is open already is
     * returned to, with what was opened after it closed: a stack never holds the same screen twice.
     */
    fun open(key: NavKey) {
        if (key in state.tabs) {
            state.tab = key
            return
        }
        val stack = state.stackOf(state.tab)
        if (key in stack) {
            while (stack.last() != key) stack.removeLastOrNull()
        } else {
            stack.add(key)
        }
    }

    /** Opens a screen in place of the one on top, as when the scanner hands over to typing the number. */
    fun replace(key: NavKey) {
        val stack = state.stackOf(state.tab)
        if (stack.size > 1) stack.removeLastOrNull()
        open(key)
    }

    /** Opens a screen in place of everything that is open on the tab. */
    fun replaceAll(key: NavKey) {
        closeAll()
        open(key)
    }

    /**
     * One step back: closes what is on top, or goes from another tab to the first one. At the first tab's own
     * screen there is nothing left to do here, and the system lets back leave the app.
     */
    fun back() {
        val stack = state.stackOf(state.tab)
        if (stack.size > 1) stack.removeLastOrNull() else state.tab = state.home
    }

    /** Closes everything that is open on top of the tab that shows. */
    fun closeAll() {
        val stack = state.stackOf(state.tab)
        while (stack.size > 1) stack.removeLastOrNull()
    }

    /** Closes what is open and shows the diary on [date], for example the day an entry was just saved on. */
    fun showDay(date: LocalDate) {
        closeAll()
        state.tab = state.home
        closeAll()
        state.dayToShow = date
    }

    /** The diary calls this when it shows the day it was asked for. */
    fun dayShown() {
        state.dayToShow = null
    }
}
