package com.kalorisparare.app

import java.util.Locale
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import com.kalorisparare.app.data.LanguageChoice
import android.content.Context
import com.kalorisparare.app.data.AppColor
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalorisparare.app.data.ThemeChoice
import com.kalorisparare.app.ui.App
import com.kalorisparare.app.ui.AppTheme
import com.kalorisparare.app.ui.giveNightMode
import com.kalorisparare.app.ui.isDark

class MainActivity : ComponentActivity() {
    // False until the stored theme has been read.
    private var themeKnown = false

    // The language this screen was made in. Another choice makes the screen anew.
    private var language = LanguageChoice.SYSTEM

    /**
     * The user's language for the app, when they chose one, in place of the phone's. It is laid over the
     * configuration here, before the screen has any texts, and Android keeps it there when the phone is turned or
     * its settings change. The choice is read from storage on the spot: a small file, once for each screen.
     */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        language = runBlocking { base.appContainer.settings.language.first() }
        language.tag?.let { tag ->
            applyOverrideConfiguration(Configuration().apply { setLocale(Locale.forLanguageTag(tag)) })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = appContainer
        showSystemBars(dark = resources.configuration.isNight)
        holdFirstFrameUntilThemeIsKnown()
        setContent {
            val stored by container.settings.theme.collectAsStateWithLifecycle(initialValue = null)
            val choice = stored ?: ThemeChoice.SYSTEM
            val dark = choice.isDark()
            val color by container.settings.color.collectAsStateWithLifecycle(initialValue = null)
            SideEffect { themeKnown = stored != null && color != null }
            LaunchedEffect(stored) { stored?.let { giveNightMode(it) } }
            // A new choice of language: the screen is made anew in it, and comes back as it was.
            val chosen by container.settings.language.collectAsStateWithLifecycle(initialValue = language)
            LaunchedEffect(chosen) { if (chosen != language) recreate() }
            DisposableEffect(dark) {
                showSystemBars(dark)
                onDispose {}
            }
            AppTheme(dark, color ?: AppColor.GREEN) { App(container) }
        }
    }

    /**
     * The app draws behind the system's bars, which are see-through, so the strip behind Android's buttons has
     * the colour of whatever the app has there. Their icons are dark on the light theme and light on the dark
     * one: the app's theme, which need not be the phone's.
     */
    private fun showSystemBars(dark: Boolean) {
        val style = if (dark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    /**
     * Android's starting window stays up for the moment it takes to read the settings, so that the app never
     * shows itself in a theme that the user did not choose.
     */
    private fun holdFirstFrameUntilThemeIsKnown() {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (themeKnown) content.viewTreeObserver.removeOnPreDrawListener(this)
                return themeKnown
            }
        })
    }
}

private val Configuration.isNight: Boolean
    get() = uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
