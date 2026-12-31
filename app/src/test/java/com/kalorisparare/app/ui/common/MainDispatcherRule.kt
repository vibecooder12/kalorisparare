package com.kalorisparare.app.ui.common

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** Lets ViewModels run in a test without a phone: what they start on the main thread runs at once, in the test. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(UnconfinedTestDispatcher())
    override fun finished(description: Description) = Dispatchers.resetMain()
}

/**
 * Waits for the state that a ViewModel reaches when its work is done, and returns it. The food sources and the
 * settings do their work on other threads, so a test waits for the result itself instead of for a moment in time.
 */
suspend fun <T> StateFlow<T>.await(reached: (T) -> Boolean): T = withTimeout(5_000) { first(reached) }

/** What Android hands a ViewModel when it starts the app again after putting it away: a copy of what was saved. */
fun androidx.lifecycle.SavedStateHandle.afterRestore() =
    androidx.lifecycle.SavedStateHandle(keys().associateWith { get<Any?>(it) })
