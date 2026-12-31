package com.kalorisparare.app

import android.content.Context
import com.kalorisparare.app.data.AppSettings
import com.kalorisparare.app.data.Repository
import java.time.LocalDate

/**
 * What the screens need from outside themselves. There is one for the whole app, and each ViewModel is handed
 * the parts it uses when it is created, so that a test can hand it others.
 */
class AppContainer(
    val repository: Repository,
    val settings: AppSettings,
    /** Today's date. A function, because the app can stay open past midnight and tests choose the day. */
    val today: () -> LocalDate = LocalDate::now,
)

private var container: AppContainer? = null

/** The running app's container, built the first time it is asked for. Only for the main thread. */
val Context.appContainer: AppContainer
    get() = container ?: (applicationContext as CalorieApp).let { app ->
        AppContainer(app.repository, AppSettings(app)).also { container = it }
    }
