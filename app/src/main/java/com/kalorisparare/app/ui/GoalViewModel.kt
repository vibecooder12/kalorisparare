package com.kalorisparare.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.WeightEntry
import com.kalorisparare.app.data.loggedKg
import com.kalorisparare.app.domain.ActivityLevel
import com.kalorisparare.app.domain.GoalCalculator
import com.kalorisparare.app.domain.GoalMode
import com.kalorisparare.app.domain.GoalSettings
import com.kalorisparare.app.domain.Sex
import com.kalorisparare.app.domain.SuggestedGoal
import com.kalorisparare.app.domain.goalOn
import com.kalorisparare.app.ui.common.stored
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * What is filled in on the goal form. The numbers are kept as the texts they were typed as.
 *
 * @property weight only used until a weight is logged: from then on the form shows the latest logged one.
 */
@Serializable
data class GoalDraft(
    val mode: GoalMode = GoalMode.SUGGESTED,
    val manual: String = "",
    val sex: Sex? = null,
    val birthYear: String = "",
    val height: String = "",
    val weight: String = "",
    val activity: ActivityLevel = ActivityLevel.SEDENTARY,
    val weeklyChange: Double = 0.0,
    val exerciseAdds: Boolean = true,
)

/** Where the form's draft is kept while the app is put away, so that it is there when the user comes back. */
interface DraftStore {
    fun read(): String?
    fun write(draft: String)
}

/** Remembers the suggestion that the user turned down, so that the same one is not offered every time. */
interface DeclinedSuggestion {
    var kcal: Int?
}

/**
 * @property weight the user's weight: the latest logged one. Null until one is logged.
 * @property goalInForce today's goal, null before the first one is saved.
 * @property offer a suggestion that differs from today's goal because the weight or the year has changed, and that
 *   the user has not turned down. The goal changes only when they take it.
 */
data class GoalFormState(
    val draft: GoalDraft,
    val weight: WeightEntry?,
    val today: LocalDate,
    val goalInForce: Int?,
    val offer: SuggestedGoal?,
) {
    val birthYears: IntRange
        get() = today.year - GoalCalculator.ageRange.last..today.year - GoalCalculator.ageRange.first

    /** The typed weight as the diary would keep it, null if it can't be used. Only asked for when none is logged. */
    val typedWeight: Double? get() = draft.weight.toDecimalIn(GoalCalculator.weightRange)?.let(::loggedKg)

    /** The form as it would be saved. A field that can't be used is null in it. */
    val settings: GoalSettings
        get() = GoalSettings(
            mode = draft.mode,
            manualKcal = draft.manual.toIntIn(GoalCalculator.manualRange),
            sex = draft.sex,
            birthYear = draft.birthYear.toIntIn(birthYears),
            heightCm = draft.height.toDecimalIn(GoalCalculator.heightRange),
            weightKg = weight?.kg ?: typedWeight,
            activity = draft.activity,
            weeklyChangeKg = draft.weeklyChange,
            exerciseAddsToBudget = draft.exerciseAdds,
        )

    val suggestion: SuggestedGoal? get() = GoalCalculator.suggest(settings, today)

    /** The goal that saving the form gives, null while the form does not give one. */
    val goal: Int? get() = if (draft.mode == GoalMode.MANUAL) settings.manualKcal else suggestion?.kcal
}

/**
 * The goal form. What is typed survives a change of tab, rotation and Android putting the app away.
 *
 * @param today the day a saved goal applies from.
 * @param decimal writes a stored number the way the user types one, with their decimal sign.
 */
class GoalViewModel(
    private val drafts: DraftStore,
    private val repository: Repository,
    private val today: () -> LocalDate,
    private val declined: DeclinedSuggestion,
    private val decimal: (Double) -> String,
) : ViewModel() {
    private val draft = MutableStateFlow(drafts.read()?.let { Json.decodeFromString<GoalDraft>(it) })
    private val turnedDown = MutableStateFlow(declined.kcal)

    /** Null until the stored form has been read. */
    val state: StateFlow<GoalFormState?> = combine(
        draft,
        repository.weights,
        repository.goalChanges,
        repository.suggestionToConfirm,
        turnedDown,
    ) { draft, weights, goals, suggestion, turnedDown ->
        draft?.let {
            val day = today()
            GoalFormState(it, weights.lastOrNull(), day, goals.goalOn(day), suggestion?.takeIf { s -> s.kcal != turnedDown })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _saved = MutableStateFlow<Boolean?>(null)

    /** How the last save went: true when the goal is stored, false when it could not be, null in between. */
    val saved: StateFlow<Boolean?> = _saved

    init {
        if (draft.value == null) {
            viewModelScope.launch {
                val stored = repository.settings.first()
                draft.compareAndSet(
                    null,
                    GoalDraft(
                        mode = stored.mode,
                        manual = stored.manualKcal?.toString() ?: "",
                        sex = stored.sex,
                        birthYear = stored.birthYear?.toString() ?: "",
                        height = stored.heightCm?.let(decimal) ?: "",
                        activity = stored.activity,
                        weeklyChange = stored.weeklyChangeKg,
                        exerciseAdds = stored.exerciseAddsToBudget,
                    ),
                )
            }
        }
    }

    fun edit(change: (GoalDraft) -> GoalDraft) {
        draft.update { it?.let(change) }
        draft.value?.let { drafts.write(Json.encodeToString(it)) }
    }

    /** Saves the form, and the goal it gives applies from today. A typed weight is logged for today. */
    fun save() {
        val state = state.value ?: return
        val kcal = state.goal ?: return
        viewModelScope.launch { store(state.settings, kcal) }
    }

    /** Takes the offered suggestion as the goal from today, with the form as it was last saved. */
    fun takeOffer() {
        val offer = state.value?.offer ?: return
        viewModelScope.launch { store(repository.settings.first(), offer.kcal) }
    }

    /** Keeps today's goal. The same suggestion is not offered again, a different one is. */
    fun keepGoal() {
        val offer = state.value?.offer ?: return
        declined.kcal = offer.kcal
        turnedDown.value = offer.kcal
    }

    private suspend fun store(settings: GoalSettings, kcal: Int) {
        val went = stored { repository.saveGoal(settings, kcal, today()) }
        if (went) {
            // What was turned down was turned down in favour of the goal that applied then. With a new goal the
            // same suggestion is news again.
            declined.kcal = null
            turnedDown.value = null
            // A typed first weight is in the weight log now, and the form shows it from there.
            edit { it.copy(weight = "") }
        }
        _saved.value = went
    }

    /** The screen has told the user how the save went. */
    fun savedShown() { _saved.value = null }
}
