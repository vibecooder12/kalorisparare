package com.kalorisparare.app.ui.nav

import android.os.Build
import android.view.ViewParent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.OverlayScene
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/**
 * Shows the entries that are marked with [sheet] as a bottom sheet over the screen below them. The sheet slides
 * up when its key is opened and down when the key leaves the stack, whichever way it leaves.
 */
class BottomSheetSceneStrategy<T : Any> : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        val entry = entries.lastOrNull()?.takeIf { it.isSheet } ?: return null
        return BottomSheetScene(entry.contentKey, entry, entries.dropLast(1), onBack)
    }

    companion object {
        /** The metadata of an entry that is shown as a bottom sheet. */
        fun sheet(): Map<String, Any> = metadata { put(SheetKey, true) }
    }
}

/**
 * A sheet is a window of its own, and Android treats its system bars by the phone's theme: a pale or dark strip
 * behind the three buttons, and icons that are light when the phone is dark. The sheet reaches down behind the
 * buttons in the app's own colour, so the strip is taken away and the icons follow the app's theme, as the activity
 * does for its own window.
 */
@Composable
private fun SystemBarsOfTheApp() {
    val view = LocalView.current
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    SideEffect {
        var parent: ViewParent? = view.parent
        while (parent != null && parent !is DialogWindowProvider) parent = parent.parent
        val window = (parent as? DialogWindowProvider)?.window ?: return@SideEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightNavigationBars = light
            isAppearanceLightStatusBars = light
        }
    }
}

private object SheetKey : NavMetadataKey<Boolean>

/** True for an entry that is shown as a bottom sheet over the screen below it. */
val NavEntry<*>.isSheet: Boolean get() = metadata[SheetKey] == true

@OptIn(ExperimentalMaterial3Api::class)
private class BottomSheetScene<T : Any>(
    override val key: Any,
    private val entry: NavEntry<T>,
    override val previousEntries: List<NavEntry<T>>,
    private val onBack: () -> Unit,
) : OverlayScene<T> {
    override val entries: List<NavEntry<T>> = listOf(entry)
    override val overlaidEntries: List<NavEntry<T>> get() = previousEntries

    private var sheetState: SheetState? = null

    // True from the moment the sheet's entry is on its way out of the stack. The sheet can still be touched while
    // it slides away, and a second "close" would then close the screen below it as well.
    private var leaving = false

    override val content: @Composable () -> Unit = {
        // Forms are short, so there is no half-open position.
        val state = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
        SideEffect { sheetState = state }
        ModalBottomSheet(
            onDismissRequest = {
                if (!leaving) {
                    leaving = true
                    onBack()
                }
            },
            sheetState = state,
        ) {
            SystemBarsOfTheApp()
            // The sheet is a window of its own, and its content has the activity's lifecycle. That is the right
            // one for a sheet, which is on top for as long as it is there. The lifecycle that the navigation
            // display gives an overlay is not used: when a sheet comes back from under a screen that was opened
            // from it, that lifecycle never starts, and the form would not hear from its ViewModel.
            entry.Content()
        }
    }

    /** The entry has left the stack: the sheet slides away, and is taken off the screen when this returns. */
    override suspend fun onRemove() {
        leaving = true
        try {
            sheetState?.hide()
        } catch (interrupted: CancellationException) {
            // A touch on the sheet took over while it was sliding away. It is then taken away where it is,
            // because a sheet that is left on the screen without an entry could never be closed.
            if (!currentCoroutineContext().isActive) {
                // Or the entry is back on the stack and this sheet stays: it must be possible to close again.
                leaving = false
                throw interrupted
            }
        }
    }

    // As for the library's dialog scene: scenes are compared to tell whether what is shown has changed.
    override fun equals(other: Any?): Boolean =
        other is BottomSheetScene<*> && key == other.key && entry == other.entry &&
            previousEntries == other.previousEntries

    override fun hashCode(): Int = key.hashCode()

    override fun toString(): String = "BottomSheetScene(key=$key)"
}
