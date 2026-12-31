package com.kalorisparare.app.ui.exercise

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.kalorisparare.app.R
import com.kalorisparare.app.data.ExerciseEntry
import com.kalorisparare.app.domain.TrainingActivity
import com.kalorisparare.app.domain.TrainingGroup
import java.text.NumberFormat
import java.util.Locale

/**
 * The name of a preset activity. Written out and not looked up by the id, so that the compiler sees that every
 * activity has one and the release build keeps the texts.
 */
@get:StringRes
val TrainingActivity.nameRes: Int
    get() = when (this) {
        TrainingActivity.WALK_SLOW -> R.string.activity_walk_slow
        TrainingActivity.WALK -> R.string.activity_walk
        TrainingActivity.WALK_BRISK -> R.string.activity_walk_brisk
        TrainingActivity.NORDIC_WALK -> R.string.activity_nordic_walk
        TrainingActivity.NORDIC_WALK_BRISK -> R.string.activity_nordic_walk_brisk
        TrainingActivity.HIKE -> R.string.activity_hike
        TrainingActivity.JOG -> R.string.activity_jog
        TrainingActivity.RUN_8 -> R.string.activity_run_8
        TrainingActivity.RUN_10 -> R.string.activity_run_10
        TrainingActivity.RUN_12 -> R.string.activity_run_12
        TrainingActivity.RUN_14 -> R.string.activity_run_14
        TrainingActivity.ORIENTEERING -> R.string.activity_orienteering
        TrainingActivity.BIKE_SLOW -> R.string.activity_bike_slow
        TrainingActivity.BIKE -> R.string.activity_bike
        TrainingActivity.BIKE_BRISK -> R.string.activity_bike_brisk
        TrainingActivity.BIKE_FAST -> R.string.activity_bike_fast
        TrainingActivity.EBIKE -> R.string.activity_ebike
        TrainingActivity.MTB -> R.string.activity_mtb
        TrainingActivity.EXERCISE_BIKE -> R.string.activity_exercise_bike
        TrainingActivity.SPINNING -> R.string.activity_spinning
        TrainingActivity.STRENGTH -> R.string.activity_strength
        TrainingActivity.STRENGTH_HARD -> R.string.activity_strength_hard
        TrainingActivity.CIRCUIT -> R.string.activity_circuit
        TrainingActivity.AEROBICS_LOW -> R.string.activity_aerobics_low
        TrainingActivity.AEROBICS -> R.string.activity_aerobics
        TrainingActivity.CROSSTRAINER -> R.string.activity_crosstrainer
        TrainingActivity.CROSSTRAINER_HARD -> R.string.activity_crosstrainer_hard
        TrainingActivity.ROWING_MACHINE -> R.string.activity_rowing_machine
        TrainingActivity.YOGA -> R.string.activity_yoga
        TrainingActivity.YOGA_POWER -> R.string.activity_yoga_power
        TrainingActivity.PILATES -> R.string.activity_pilates
        TrainingActivity.SWIM_SLOW -> R.string.activity_swim_slow
        TrainingActivity.SWIM -> R.string.activity_swim
        TrainingActivity.SWIM_FAST -> R.string.activity_swim_fast
        TrainingActivity.WATER_AEROBICS -> R.string.activity_water_aerobics
        TrainingActivity.FLOORBALL -> R.string.activity_floorball
        TrainingActivity.FOOTBALL -> R.string.activity_football
        TrainingActivity.FOOTBALL_MATCH -> R.string.activity_football_match
        TrainingActivity.HANDBALL -> R.string.activity_handball
        TrainingActivity.BASKETBALL -> R.string.activity_basketball
        TrainingActivity.ICE_HOCKEY -> R.string.activity_ice_hockey
        TrainingActivity.PADEL -> R.string.activity_padel
        TrainingActivity.TENNIS_SINGLES -> R.string.activity_tennis_singles
        TrainingActivity.TENNIS_DOUBLES -> R.string.activity_tennis_doubles
        TrainingActivity.BADMINTON -> R.string.activity_badminton
        TrainingActivity.TABLE_TENNIS -> R.string.activity_table_tennis
        TrainingActivity.XC_SKI_SLOW -> R.string.activity_xc_ski_slow
        TrainingActivity.XC_SKI -> R.string.activity_xc_ski
        TrainingActivity.XC_SKI_FAST -> R.string.activity_xc_ski_fast
        TrainingActivity.DOWNHILL_SKI -> R.string.activity_downhill_ski
        TrainingActivity.SKATE -> R.string.activity_skate
        TrainingActivity.SKATE_FAST -> R.string.activity_skate_fast
        TrainingActivity.GOLF -> R.string.activity_golf
        TrainingActivity.RIDING -> R.string.activity_riding
        TrainingActivity.DANCE_SLOW -> R.string.activity_dance_slow
        TrainingActivity.DANCE_FAST -> R.string.activity_dance_fast
        TrainingActivity.MARTIAL_ARTS -> R.string.activity_martial_arts
        TrainingActivity.GARDENING -> R.string.activity_gardening
        TrainingActivity.LAWN_MOWING -> R.string.activity_lawn_mowing
        TrainingActivity.SNOW_SHOVELLING -> R.string.activity_snow_shovelling
    }

/** The heading that a group of activities is listed under. */
@get:StringRes
val TrainingGroup.nameRes: Int
    get() = when (this) {
        TrainingGroup.WALKING -> R.string.activity_group_walking
        TrainingGroup.RUNNING -> R.string.activity_group_running
        TrainingGroup.CYCLING -> R.string.activity_group_cycling
        TrainingGroup.GYM -> R.string.activity_group_gym
        TrainingGroup.WATER -> R.string.activity_group_water
        TrainingGroup.TEAM_AND_RACKET -> R.string.activity_group_team_and_racket
        TrainingGroup.SNOW_AND_ICE -> R.string.activity_group_snow_and_ice
        TrainingGroup.OTHER -> R.string.activity_group_other
        TrainingGroup.HOME -> R.string.activity_group_home
    }

/**
 * What an exercise entry is called in the diary and other lists. An entry made from a preset has the preset's name
 * in the language the app is shown in now, whatever language it was logged in. Other entries, and those whose
 * preset this version does not know, have the name that was stored with them.
 */
@Composable
fun exerciseTitle(entry: ExerciseEntry): String =
    TrainingActivity.byId(entry.activity)?.let { stringResource(it.nameRes) } ?: entry.name

/** The languages the activities have names in. The search looks in all of them. */
private val nameLanguages = listOf("sv", "en")

/** Every preset's name in each of the app's languages, for the search. */
@Composable
fun rememberActivityNames(): Map<TrainingActivity, List<String>> {
    val context = LocalContext.current
    return remember(context) {
        val inEach = nameLanguages.map { context.inLanguage(it) }
        TrainingActivity.entries.associateWith { activity -> inEach.map { it.getString(activity.nameRes) } }
    }
}

/**
 * The app's texts in another language than the one it is shown in. Lint warns that a phone may lack a language
 * when the app is installed as a bundle split by language. The texts then come in the language that is there, and
 * the search finds the activities by those names and by their search words, so nothing has to be downloaded.
 */
@SuppressLint("AppBundleLocaleChanges")
private fun Context.inLanguage(tag: String): Context =
    createConfigurationContext(Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })

/** Calories per minute as they are shown: always with one decimal, which is how they are counted with. */
fun Double.asRate(locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }.format(this)
