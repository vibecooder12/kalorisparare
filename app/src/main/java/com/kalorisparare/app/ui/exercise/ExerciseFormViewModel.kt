package com.kalorisparare.app.ui.exercise

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.domain.MAX_ENTRY_KCAL
import com.kalorisparare.app.domain.MAX_MINUTES
import com.kalorisparare.app.domain.STANDARD_WEIGHT_KG
import com.kalorisparare.app.domain.TrainingActivity
import com.kalorisparare.app.domain.exerciseKcal
import com.kalorisparare.app.ui.common.stored
import com.kalorisparare.app.ui.toIntIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

private const val DRAFT = "draft"

/**
 * What is typed in the exercise form. The numbers are kept as the texts they were typed as.
 *
 * @property name the name of an activity of the user's own. A preset has its name from the app.
 * @property kcal the calories the user typed. For a preset they count only while [ownKcal] is true.
 * @property ownKcal true when the user has put a figure of their own in place of minutes times the preset's rate.
 */
@Serializable
data class ExerciseDraft(
    val name: String = "",
    val kcal: String = "",
    val minutes: String = "",
    val ownKcal: Boolean = false,
)

/** How the exercise form ended. */
sealed interface ExerciseFormResult {
    data class Saved(val date: LocalDate) : ExerciseFormResult
    data class Deleted(val entry: ExerciseEntry) : ExerciseFormResult

    /** The entry that was to be changed is not in the diary any more. */
    data object Gone : ExerciseFormResult
}

/** The calories per minute that a preset is counted with in the form, and where the figure comes from. */
sealed interface ExerciseRate {
    val kcalPerMinute: Double

    /**
     * The rate an entry in the diary was saved with. It stays, whatever the user weighs now: the diary is a record
     * of what was logged.
     */
    data class Saved(override val kcalPerMinute: Double) : ExerciseRate

    /**
     * The rate at the weight the user has now.
     *
     * @property logged false when the user has logged no weight and [weightKg] is the standard one.
     */
    data class AtWeight(override val kcalPerMinute: Double, val weightKg: Double, val logged: Boolean) : ExerciseRate
}

/**
 * @property editing true when the form changes an entry that is in the diary.
 * @property activity the preset that is logged, or null for an activity with a name and calories of the user's own.
 * @property rate the preset's calories per minute. Null without a preset.
 * @property draft null until what the form starts with has been read.
 * @property failed true when the last attempt to store something did not go through.
 * @property result set when the form is done and should close.
 */
data class ExerciseFormState(
    val editing: Boolean,
    val activity: TrainingActivity? = null,
    val rate: ExerciseRate? = null,
    val draft: ExerciseDraft? = null,
    val failed: Boolean = false,
    val result: ExerciseFormResult? = null,
) {
    /** The typed minutes, or null if there are none or they can't be used. */
    val minutesValue: Int? get() = draft?.minutes?.toIntIn(1..MAX_MINUTES)

    /** Minutes times the preset's rate, when there is a preset and the minutes can be used. */
    val calculatedKcal: Int? get() = rate?.let { rate -> minutesValue?.let { exerciseKcal(rate.kcalPerMinute, it) } }

    /** True while the calories are the calculated ones. They are until the user types a figure of their own. */
    val followsRate: Boolean get() = activity != null && draft?.ownKcal == false

    /** What the calorie field shows: the calculation while it is followed, otherwise what the user typed. */
    val kcalText: String get() = if (followsRate) calculatedKcal?.toString() ?: "" else draft?.kcal ?: ""

    /** The calories that would be saved, or null if they can't be used. */
    val kcalValue: Int? get() = kcalText.toIntIn(1..MAX_ENTRY_KCAL)

    /** A preset needs its minutes. For an activity of the user's own they may be left out. */
    val minutesOk: Boolean
        get() = minutesValue != null || (activity == null && draft?.minutes?.isBlank() == true)

    val canSave: Boolean
        get() = kcalValue != null && minutesOk && (activity != null || draft?.name?.isNotBlank() == true)
}

/**
 * The exercise form, for a preset activity or one of the user's own. What is typed is kept through rotation and
 * through Android putting the app away.
 *
 * With a preset, the calories are the minutes times the preset's calories per minute until the user types another
 * figure. The rate is the one for the user's weight now, and it follows a weight that is logged while the form is
 * open. An entry that is changed keeps the rate it was saved with, unless the user chooses its activity anew.
 */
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
        viewModelScope.launch {
            val entry = key.entryId?.let { id -> repository.exerciseOn(key.date).first().firstOrNull { it.id == id } }
            if (key.entryId != null && entry == null) {
                _state.update { it.copy(result = ExerciseFormResult.Gone) }
                return@launch
            }
            existing = entry
            val recent = if (entry == null) repository.recentExercises.first() else emptyList()
            repository.settings.map { it.weightKg }.distinctUntilChanged().collect { weightKg ->
                _state.update { if (it.draft == null) start(it, entry, recent, weightKg) else it.atWeight(weightKg) }
            }
        }
    }

    /** The form as it opens: with what the key asks for, on top of the entry that is changed if there is one. */
    private fun start(
        state: ExerciseFormState,
        entry: ExerciseEntry?,
        recent: List<ExerciseEntry>,
        weightKg: Double?,
    ): ExerciseFormState {
        val restored = saved.get<String>(DRAFT)?.let { Json.decodeFromString<ExerciseDraft>(it) }
        val chosen = TrainingActivity.byId(key.activity)
        val kept = TrainingActivity.byId(entry?.activity).takeIf { key.activity == null && key.name == null }
        val activity = chosen ?: kept
        val rate = when {
            activity == null -> null
            activity == kept && entry?.kcalPerMinute != null -> ExerciseRate.Saved(entry.kcalPerMinute)
            else -> activity.rateAt(weightKg)
        }
        val draft = restored ?: when {
            // The entry as it is in the diary. Its calories are the user's own if the rate does not give them.
            activity != null && activity == kept && entry != null -> {
                val follows = rate != null && entry.minutes != null &&
                    exerciseKcal(rate.kcalPerMinute, entry.minutes) == entry.kcal
                ExerciseDraft(
                    kcal = if (follows) "" else entry.kcal.toString(),
                    minutes = entry.minutes?.toString() ?: "",
                    ownKcal = !follows,
                )
            }
            // A preset from the list, for as long as last time unless the form it replaces had its minutes.
            activity != null -> {
                val last = recent.firstOrNull { it.activity == activity.id }
                ExerciseDraft(minutes = (key.minutes ?: entry?.minutes ?: last?.minutes)?.toString() ?: "")
            }
            // An activity of the user's own: the entry that is changed, or the same as last time under that name.
            else -> {
                val name = key.name?.takeIf { it.isNotBlank() } ?: entry?.name ?: ""
                val last = entry ?: recent.firstOrNull { it.activity == null && it.name.sameNameAs(name) }
                ExerciseDraft(
                    name = name,
                    kcal = last?.kcal?.toString() ?: "",
                    minutes = (key.minutes ?: last?.minutes)?.toString() ?: "",
                )
            }
        }
        return state.copy(activity = activity, rate = rate, draft = draft)
    }

    /** A rate that is counted on the user's weight follows the weight. One that was saved with an entry stays. */
    private fun ExerciseFormState.atWeight(weightKg: Double?): ExerciseFormState =
        if (activity != null && rate is ExerciseRate.AtWeight) copy(rate = activity.rateAt(weightKg)) else this

    private fun TrainingActivity.rateAt(weightKg: Double?) =
        ExerciseRate.AtWeight(kcalPerMinute(weightKg), weightKg ?: STANDARD_WEIGHT_KG, logged = weightKg != null)

    private fun String.sameNameAs(other: String) = trim().equals(other.trim(), ignoreCase = true)

    private fun edit(change: (ExerciseDraft) -> ExerciseDraft) {
        _state.update { state ->
            val draft = state.draft ?: return
            state.copy(draft = change(draft), failed = false)
        }
        _state.value.draft?.let { saved[DRAFT] = Json.encodeToString(it) }
    }

    fun setName(name: String) = edit { it.copy(name = name) }
    fun setMinutes(minutes: String) = edit { it.copy(minutes = minutes) }

    /** The user typed in the calorie field. With a preset, the figure is theirs from then on. */
    fun setKcal(kcal: String) {
        val state = _state.value
        // The field can report the text it was given. That is not the user typing.
        if (state.followsRate && kcal == state.kcalText) return
        edit { it.copy(kcal = kcal, ownKcal = state.activity != null) }
    }

    /** Back to minutes times the rate, after the user had typed calories of their own. */
    fun followRate() = edit { it.copy(kcal = "", ownKcal = false) }

    /**
     * @param presetName the name of the preset in the language the app is shown in. It is stored with the entry
     *   for a version of the app that does not know the preset. Not used for an activity of the user's own.
     */
    fun save(presetName: String?) {
        val state = _state.value
        val draft = state.draft ?: return
        val kcal = state.kcalValue ?: return
        if (!state.canSave) return
        val name = if (state.activity != null) presetName ?: return else draft.name.trim()
        // An entry that is changed keeps everything the form doesn't show. That includes a preset that this version
        // does not know, from a newer one: it is shown as the user's own activity, and stays that preset with its
        // rate for as long as the user leaves its name alone and does not choose another activity.
        val unknown = existing?.takeIf {
            state.activity == null && key.activity == null && key.name == null && it.name.trim() == name
        }
        val entry = (existing ?: ExerciseEntry(date = key.date, name = name, minutes = null, kcal = kcal)).copy(
            name = name,
            minutes = state.minutesValue,
            kcal = kcal,
            activity = state.activity?.id ?: unknown?.activity,
            kcalPerMinute = state.rate?.kcalPerMinute ?: unknown?.kcalPerMinute,
        )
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
