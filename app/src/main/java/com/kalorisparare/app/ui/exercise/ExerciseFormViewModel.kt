package com.kalorisparare.app.ui.exercise

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.domain.MAX_ENTRY_KCAL
import com.kalorisparare.app.domain.MAX_MINUTES
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.toIntIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

private const val DRAFT = "draft"

/** What is typed in the exercise form. The numbers are kept as the texts they were typed as. */
@Serializable
data class ExerciseDraft(val name: String = "", val kcal: String = "", val minutes: String = "")

/** How the exercise form ended. */
sealed interface ExerciseFormResult {
    data class Saved(val date: LocalDate) : ExerciseFormResult
    data class Deleted(val entry: ExerciseEntry) : ExerciseFormResult

    /** The entry that was to be changed is not in the diary any more. */
    data object Gone : ExerciseFormResult
}

/**
 * @property editing true when the form changes an entry that is in the diary.
 * @property draft null until the entry to change has been read.
 * @property failed true when the last attempt to store something did not go through.
 * @property result set when the form is done and should close.
 */
data class ExerciseFormState(
    val editing: Boolean,
    val draft: ExerciseDraft? = null,
    val failed: Boolean = false,
    val result: ExerciseFormResult? = null,
) {
    /** The typed calories, or null if they can't be used. */
    val kcalValue: Int? get() = draft?.kcal?.toIntIn(1..MAX_ENTRY_KCAL)

    /** The typed minutes, or null if there are none or they can't be used. */
    val minutesValue: Int? get() = draft?.minutes?.toIntIn(1..MAX_MINUTES)

    /** The minutes may be left out. */
    val minutesOk: Boolean get() = draft?.minutes?.isBlank() == true || minutesValue != null

    val canSave: Boolean get() = draft?.name?.isNotBlank() == true && kcalValue != null && minutesOk
}

/** The exercise form. What is typed is kept through rotation and through Android putting the app away. */
class ExerciseFormViewModel(
    private val saved: SavedStateHandle,
    private val key: ExerciseForm,
    private val repository: Repository,
) : ViewModel() {
    private val _state = MutableStateFlow(ExerciseFormState(editing = key.entryId != null))
    val state: StateFlow<ExerciseFormState> = _state

    private var existing: ExerciseEntry? = null
    private var storing = false

    init {
        val restored = saved.get<String>(DRAFT)?.let { Json.decodeFromString<ExerciseDraft>(it) }
        if (key.entryId == null) {
            _state.update { it.copy(draft = restored ?: ExerciseDraft()) }
        } else {
            viewModelScope.launch {
                val entry = repository.exerciseOn(key.date).first().firstOrNull { it.id == key.entryId }
                existing = entry
                _state.update {
                    if (entry == null) {
                        it.copy(result = ExerciseFormResult.Gone)
                    } else {
                        it.copy(
                            draft = restored
                                ?: ExerciseDraft(entry.name, entry.kcal.toString(), entry.minutes?.toString() ?: ""),
                        )
                    }
                }
            }
        }
    }

    private fun edit(change: (ExerciseDraft) -> ExerciseDraft) {
        _state.update { state ->
            val draft = state.draft ?: return
            state.copy(draft = change(draft), failed = false)
        }
        _state.value.draft?.let { saved[DRAFT] = Json.encodeToString(it) }
    }

    fun setName(name: String) = edit { it.copy(name = name) }
    fun setKcal(kcal: String) = edit { it.copy(kcal = kcal) }
    fun setMinutes(minutes: String) = edit { it.copy(minutes = minutes) }

    fun save() {
        val state = _state.value
        val draft = state.draft ?: return
        val kcal = state.kcalValue ?: return
        if (!state.canSave) return
        val name = draft.name.trim()
        // An entry that is changed keeps everything the form doesn't show.
        val entry = existing?.copy(name = name, minutes = state.minutesValue, kcal = kcal)
            ?: ExerciseEntry(date = key.date, name = name, minutes = state.minutesValue, kcal = kcal)
        finish(ExerciseFormResult.Saved(entry.date)) { repository.saveExercise(entry) }
    }

    fun delete() {
        val entry = existing ?: return
        finish(ExerciseFormResult.Deleted(entry)) { repository.deleteExercise(entry) }
    }

    /**
     * The form closes only once the change is stored. Until then it stays as it is, and a change that did not go
     * through can be tried again.
     */
    private fun finish(result: ExerciseFormResult, change: suspend () -> Unit) {
        if (storing || _state.value.result != null) return
        storing = true
        viewModelScope.launch {
            val stored = stored(change)
            storing = false
            _state.update { if (stored) it.copy(result = result, failed = false) else it.copy(failed = true) }
        }
    }
}
