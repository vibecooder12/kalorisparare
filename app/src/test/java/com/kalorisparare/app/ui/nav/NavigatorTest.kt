package com.kalorisparare.app.ui.nav

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class NavigatorTest {
    private object Home : NavKey
    private object Other : NavKey
    private data class Screen(val name: String) : NavKey

    private val state = NavigationState(listOf(Home, Other))
    private val navigator = Navigator(state)

    @Test fun `the app starts on the first tab, at its own screen`() {
        assertEquals(Home, state.tab)
        assertEquals(listOf<NavKey>(Home), state.stack)
    }

    @Test fun `a tab is found the way it was left`() {
        navigator.open(Screen("a"))
        navigator.open(Other)
        assertEquals(listOf<NavKey>(Other), state.stack)
        navigator.open(Home)
        assertEquals(listOf(Home, Screen("a")), state.stack)
    }

    @Test fun `back closes what is on top, one at a time`() {
        navigator.open(Screen("a"))
        navigator.open(Screen("b"))
        navigator.back()
        assertEquals(listOf(Home, Screen("a")), state.stack)
        navigator.back()
        assertEquals(listOf<NavKey>(Home), state.stack)
    }

    @Test fun `back from another tab goes to the first one`() {
        navigator.open(Other)
        navigator.back()
        assertEquals(Home, state.tab)
    }

    @Test fun `back at the first tab's own screen changes nothing, so that the system leaves the app`() {
        navigator.back()
        assertEquals(Home, state.tab)
        assertEquals(listOf<NavKey>(Home), state.stack)
    }

    @Test fun `opening the screen on top again does not open it twice`() {
        navigator.open(Screen("a"))
        navigator.open(Screen("a"))
        assertEquals(listOf(Home, Screen("a")), state.stack)
    }

    @Test fun `opening a screen that is open further down returns to it`() {
        navigator.open(Screen("a"))
        navigator.open(Screen("b"))
        navigator.open(Screen("a"))
        assertEquals(listOf(Home, Screen("a")), state.stack)
    }

    @Test fun `replace takes the place of the screen on top only`() {
        navigator.open(Screen("a"))
        navigator.open(Screen("b"))
        navigator.replace(Screen("c"))
        assertEquals(listOf(Home, Screen("a"), Screen("c")), state.stack)
    }

    @Test fun `replace never takes the place of the tab's own screen`() {
        navigator.replace(Screen("a"))
        assertEquals(listOf(Home, Screen("a")), state.stack)
    }

    @Test fun `replaceAll leaves the tab's screen and the new one`() {
        navigator.open(Screen("a"))
        navigator.open(Screen("b"))
        navigator.replaceAll(Screen("c"))
        assertEquals(listOf(Home, Screen("c")), state.stack)
    }

    @Test fun `showDay closes what is open, goes to the diary and asks it for the day`() {
        val day = LocalDate.of(2026, 6, 14)
        navigator.open(Screen("on the first tab"))
        navigator.open(Other)
        navigator.open(Screen("on the other tab"))
        navigator.showDay(day)
        assertEquals(Home, state.tab)
        assertEquals(listOf<NavKey>(Home), state.stack)
        assertEquals(day, state.dayToShow)
        navigator.open(Other)
        assertEquals(listOf<NavKey>(Other), state.stack)

        navigator.dayShown()
        assertNull(state.dayToShow)
    }
}
