package com.kalorisparare.app.ui.weight

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.WeightEntry
import com.kalorisparare.app.domain.GoalCalculator
import com.kalorisparare.app.domain.SuggestedGoal
import com.kalorisparare.app.domain.toDecimalOrNull
import com.kalorisparare.app.ui.common.stored
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

private const val DRAFT = "draft"

/** The weight that the plus and minus buttons start from when nothing has been logged or typed. */
private const val FIRST_WEIGHT = 70.0

// Up to three digits, and one decimal at most after a comma or a point.
private val WEIGHT = Regex("""\d{1,3}([.,]\d)?""")

/** The weight that [text] says, if it is one that the diary takes: 30 to 350 kg with one decimal at most. */
fun weightOrNull(text: String): Double? =
    text.trim().takeIf(WEIGHT::matches)?.toDecimalOrNull()?.takeIf { it in GoalCalculator.weightRange }

/** A weight as the field shows it, with one decimal after [separator]. */
fun weightText(kg: Double, separator: Char): String = "%.1f".format(Locale.ROOT, kg).replace('.', separator)

/**
 * What is filled in on the sheet.
 *
 * @property kg the weight as the text it was typed as.
 * @property day the day it is for, as its epoch day.
 */
@Serializable
data class WeightDraft(val kg: String, val day: Long)

/** How the sheet ended. */
sealed interface LogWeightResult {
    /**
     * @property suggestion the goal that the app suggests now, when this weight moved it and it is another than
     *   the goal in force. Null when the weight changed nothing about what is suggested.
     */
    data class Saved(val suggestion: SuggestedGoal?) : LogWeightResult
    data class Deleted(val entry: WeightEntry) : LogWeightResult
}

/**
 * @property draft null until the weights have been read.
 * @property replaces the weight that the chosen day has already. Saving puts the new one in its place.
 * @property changing true when the sheet was opened on a day's weight to change or remove it.
 * @property failed true when the last attempt to store something did not go through.
 * @property result set when the sheet is done and should close.
 */
data class LogWeightState(
    val today: LocalDate,
    val draft: WeightDraft? = null,
    val replaces: WeightEntry? = null,
    val changing: Boolean = false,
    val failed: Boolean = false,
    val result: LogWeightResult? = null,
) {
    val date: LocalDate get() = draft?.let { LocalDate.ofEpochDay(it.day) } ?: today

    /** The typed weight, or null if it can't be used. */
    val kgValue: Double? get() = draft?.kg?.let(::weightOrNull)

    val canSave: Boolean get() = kgValue != null
}

/**
 * The sheet in which a weight is logged or changed. What is filled in is kept through rotation and through Android
 * putting the app away.
 *
 * @param separator the decimal sign of the user's language, for the weight that the sheet opens with.
 * @param declined the suggested goal that the user has turned down in the goal form, if any.
 */
class LogWeightViewModel(
    private val saved: SavedStateHandle,
    private val key: LogWeight,
    private val repository: Repository,
    now: () -> LocalDate,
    private val separator: Char,
    private val declined: () -> Int? = { null },
) : ViewModel() {
    private val today = now()
    private val _state = MutableStateFlow(LogWeightState(today))
    val state: StateFlow<LogWeightState> = _state

    private var weights: List<WeightEntry> = emptyList()
    private var storing = false

    init {
        viewModelScope.launch {
            weights = repository.weights.first()
            val restored = saved.get<String>(DRAFT)?.let { Json.decodeFromString<WeightDraft>(it) }
            val date = minOf(key.date ?: today, today)
            // The day's own weight when it has one, to change it. Otherwise the latest, which is close to the new one.
            val shown = weights.firstOrNull { it.date == date } ?: weights.lastOrNull()
            val draft = restored ?: WeightDraft(shown?.let { weightText(it.kg, separator) } ?: "", date.toEpochDay())
            _state.update { it.withDraft(draft) }
        }
    }

    private fun LogWeightState.withDraft(draft: WeightDraft): LogWeightState {
        val onDay = weights.firstOrNull { it.date.toEpochDay() == draft.day }
        val changing = key.date != null && onDay != null && onDay.date == key.date
        return copy(draft = draft, replaces = onDay, changing = changing, failed = false)
    }

    private fun edit(change: (WeightDraft) -> WeightDraft) {
        _state.update { state ->
            val draft = state.draft ?: return
            state.withDraft(change(draft))
        }
        _state.value.draft?.let { saved[DRAFT] = Json.encodeToString(it) }
    }

    fun setKg(kg: String) = edit { it.copy(kg = kg) }

    /** A day in the future becomes today: nobody has weighed themselves tomorrow. */
    fun setDate(date: LocalDate) = edit { it.copy(day = minOf(date, today).toEpochDay()) }

    /**
     * One step of 0,1 kg up or down, from what the field says or, if that is nothing usable, the latest weight.
     * With neither, the first press gives a weight to step from.
     */
    fun step(up: Boolean) = edit { draft ->
        val range = GoalCalculator.weightRange
        val from = weightOrNull(draft.kg)
            ?: draft.kg.toDecimalOrNull()?.coerceIn(range)
            ?: weights.lastOrNull()?.kg
            ?: return@edit draft.copy(kg = weightText(FIRST_WEIGHT, separator))
        val tenths = (from * 10).roundToInt() + if (up) 1 else -1
        draft.copy(kg = weightText((tenths / 10.0).coerceIn(range), separator))
    }

    fun save() {
        val state = _state.value
        val kg = state.kgValue ?: return
        finish {
            // Only a suggestion that this weight moved is news: one that waited already, or that stays where it
            // was because the weight is the same or not the latest, is not.
            val before = repository.suggestionToConfirm.first()
            repository.saveWeight(state.date, kg)
            val after = repository.suggestionToConfirm.first()
            // Nor is one that the user has said no to: the goal form would not offer it.
            LogWeightResult.Saved(after.takeIf { it?.kcal != before?.kcal && it?.kcal != declined() })
        }
    }

    fun delete() {
        val entry = _state.value.replaces ?: return
        finish {
            repository.deleteWeight(entry.date)
            LogWeightResult.Deleted(entry)
        }
    }

    /** The sheet closes only once the change is stored. Until then it stays as it is, to try again. */
    private fun finish(change: suspend () -> LogWeightResult) {
        if (storing || _state.value.result != null) return
        storing = true
        viewModelScope.launch {
            var result: LogWeightResult? = null
            val stored = stored { result = change() }
            storing = false
            _state.update { if (stored) it.copy(result = result, failed = false) else it.copy(failed = true) }
        }
    }
}
