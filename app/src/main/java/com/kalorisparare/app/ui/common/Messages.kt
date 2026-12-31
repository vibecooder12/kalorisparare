package com.kalorisparare.app.ui.common

import android.database.SQLException
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * The short messages at the bottom of the screen, such as "Entry deleted" with its Undo. They belong to the app
 * and not to a screen, so a message outlives the form that caused it, and so does what its button does.
 */
class Messages : ViewModel() {
    val host = SnackbarHostState()

    /**
     * Shows [text] in place of any earlier message. With [action], the message has a button with that text and
     * stays longer, and [onAction] runs to its end when the button is pressed.
     */
    fun show(text: String, action: String? = null, onAction: suspend () -> Unit = {}) {
        viewModelScope.launch {
            host.currentSnackbarData?.dismiss()
            val duration = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long
            if (host.showSnackbar(text, action, duration = duration) == SnackbarResult.ActionPerformed) onAction()
        }
    }
}

/**
 * Makes a change to the diary or the settings and tells whether it went through. It does not when the phone's
 * storage is full or failing, and the app then says so and keeps what the user typed, instead of stopping.
 */
suspend fun stored(change: suspend () -> Unit): Boolean =
    try {
        change()
        true
    } catch (_: IOException) {
        false
    } catch (_: SQLException) {
        false
    }
