package com.kalorisparare.app.domain

import com.kalorisparare.app.data.searchKey
import com.kalorisparare.app.domain.TrainingGroup.CYCLING
import com.kalorisparare.app.domain.TrainingGroup.GYM
import com.kalorisparare.app.domain.TrainingGroup.HOME
import com.kalorisparare.app.domain.TrainingGroup.OTHER
import com.kalorisparare.app.domain.TrainingGroup.RUNNING
import com.kalorisparare.app.domain.TrainingGroup.SNOW_AND_ICE
import com.kalorisparare.app.domain.TrainingGroup.TEAM_AND_RACKET
import com.kalorisparare.app.domain.TrainingGroup.WALKING
import com.kalorisparare.app.domain.TrainingGroup.WATER
import java.math.BigDecimal
import java.math.RoundingMode

/** The weight that calories per minute are counted for until the user has logged one. */
const val STANDARD_WEIGHT_KG = 70.0

/**
 * The headings that the activities are listed under, in the order they are shown. Their names are the strings
 * `activity_group_` + the name here in lower case.
 *
 * @property words everyday words for what is done under the heading, in both of the app's languages, which the
 * search finds every activity under it by: the names say "Löpning" and "Running", people type "springa" and "run".
 */
enum class TrainingGroup(val words: String = "") {
    WALKING("gå promenera gåtur walk stroll"),
    RUNNING("springa spring löpa löprunda jogga run jog"),
    CYCLING("cykla cykel cykeltur bike biking bicycle"),
    GYM("gym gymma gymmet träna workout"),
    WATER("simma simning bada swim"),
    TEAM_AND_RACKET("boll bollsport ball"),
    SNOW_AND_ICE("vinter vintersport winter"),
    OTHER,
    HOME("hemma hushåll hemarbete chores yard"),
}

/**
 * The training activities that the app knows the intensity of, in the order they are shown: by [group], and within
 * an activity from easy to hard.
 *
 * The MET values are from the 2024 Adult Compendium of Physical Activities (Herrmann et al., Journal of Sport and
 * Health Science 13(1), 2024), read at pacompendium.com in December 2026. Each line names the Compendium's code and
 * what it stands for there; padel is the only one without. Speeds are given there in miles per hour; the names of
 * the activities (the strings `activity_` + [id]) give them in km/h.
 *
 * @property id stored with every diary entry that is made from the activity. Never change one, and never give the
 * id of an activity that was taken out to another one.
 * @property met how many times the energy of resting the activity takes.
 * @property words more words that the search finds the activity by, as for [TrainingGroup.words].
 */
enum class TrainingActivity(val id: String, val group: TrainingGroup, val met: Double, val words: String = "") {
    WALK_SLOW("walk_slow", WALKING, 3.0), // 17170 walking, 2.5 mph, firm, level surface
    WALK("walk", WALKING, 3.8), // 17190 walking, 2.8 to 3.4 mph, level, moderate pace
    WALK_BRISK("walk_brisk", WALKING, 4.8), // 17200 walking, 3.5 to 3.9 mph, level, brisk, walking for exercise
    // 17302 Nordic walking, 4.0 to 5.6 km/h, level, moderate pace
    NORDIC_WALK("nordic_walk", WALKING, 4.3, "stavar poles"),
    // 17304 Nordic walking, 5.8 to 7.1 km/h, level
    NORDIC_WALK_BRISK("nordic_walk_brisk", WALKING, 5.3, "stavar poles"),
    // 17082 hiking or walking at a normal pace through fields and hillsides, no load
    HIKE("hike", WALKING, 5.3, "vandra fjällvandring trekking"),

    JOG("jog", RUNNING, 7.5), // 12020 jogging, general, self-selected pace
    RUN_8("run_8", RUNNING, 8.5), // 12030 running, 5.0 to 5.2 mph
    RUN_10("run_10", RUNNING, 9.3), // 12050 running, 6 to 6.3 mph
    RUN_12("run_12", RUNNING, 11.8), // 12080 running, 7.5 mph
    RUN_14("run_14", RUNNING, 12.5), // 12100 running, 8.6 mph
    ORIENTEERING("orienteering", RUNNING, 9.0, "orientera"), // 15480 orienteering

    BIKE_SLOW("bike_slow", CYCLING, 4.0), // 01010 bicycling, under 10 mph, leisure, to work or for pleasure
    BIKE("bike", CYCLING, 6.8), // 01020 bicycling, 10 to 11.9 mph, leisure, slow, light effort
    BIKE_BRISK("bike_brisk", CYCLING, 8.0), // 01030 bicycling, 12 to 13.9 mph, leisure, moderate effort
    BIKE_FAST("bike_fast", CYCLING, 10.0), // 01040 bicycling, 14 to 15.9 mph, racing or leisure, fast, vigorous effort

    // 01088 e-bike with high electronic support. With light support it is 6.0 (01084); the lower one is used, so
    // that the app does not promise more than the ride gave.
    EBIKE("ebike", CYCLING, 4.0, "elcykla ebike electric"),
    MTB("mtb", CYCLING, 8.5, "terrängcykel terrängcykling mountain bike"), // 01009 bicycling, mountain, general
    EXERCISE_BIKE("exercise_bike", CYCLING, 6.8, "testcykel stationary"), // 01200 bicycling, stationary, general
    SPINNING("spinning", CYCLING, 9.0, "spin indoor cycling"), // 01270 bicycling, stationary, RPM/spin bike class

    // 02054 resistance training, multiple exercises, 8 to 15 reps at varied resistance
    STRENGTH("strength", GYM, 3.5, STRENGTH_WORDS),
    // 02050 resistance, power lifting or body building, vigorous effort
    STRENGTH_HARD("strength_hard", GYM, 6.0, "$STRENGTH_WORDS styrkelyft bodybuilding"),
    // 02040 circuit training, some aerobic movement with minimal rest, vigorous
    CIRCUIT("circuit", GYM, 7.5, "hiit intervaller intervals"),
    AEROBICS_LOW("aerobics_low", GYM, 4.8, "gruppträning friskis"), // 02005 aerobic dance, low impact, moderate effort
    AEROBICS("aerobics", GYM, 7.3, "gruppträning friskis"), // 02000 aerobic, general
    CROSSTRAINER("crosstrainer", GYM, 5.0, "elliptical"), // 02048 elliptical trainer, moderate effort
    CROSSTRAINER_HARD("crosstrainer_hard", GYM, 9.0, "elliptical"), // 02049 elliptical trainer, vigorous effort
    // 02071 rowing, stationary ergometer, under 100 watts, moderate effort
    ROWING_MACHINE("rowing_machine", GYM, 5.0, "ro rodd rower"),
    YOGA("yoga", GYM, 2.3), // 02175 yoga, general
    YOGA_POWER("yoga_power", GYM, 4.0), // 02160 yoga, power
    PILATES("pilates", GYM, 2.8), // 02105 pilates, general

    SWIM_SLOW("swim_slow", WATER, 5.8), // 18240 swimming laps, freestyle, slow, recreational
    SWIM("swim", WATER, 8.0), // 18290 swimming, crawl, medium speed, about 50 yards per minute
    SWIM_FAST("swim_fast", WATER, 9.8), // 18230 swimming laps, freestyle, fast, vigorous effort
    // 18355 water aerobics, water calisthenics, general
    WATER_AEROBICS("water_aerobics", WATER, 5.5, "vattengympa aqua"),

    FLOORBALL("floorball", TEAM_AND_RACKET, 10.5, "bandy"), // 15205 floorball
    FOOTBALL("football", TEAM_AND_RACKET, 7.0, "soccer"), // 15610 soccer, casual, general
    FOOTBALL_MATCH("football_match", TEAM_AND_RACKET, 9.5, "soccer"), // 15605 soccer, competitive
    HANDBALL("handball", TEAM_AND_RACKET, 8.0), // 15330 handball, team
    BASKETBALL("basketball", TEAM_AND_RACKET, 7.5, "basket"), // 15055 basketball, general
    ICE_HOCKEY("ice_hockey", TEAM_AND_RACKET, 8.0, "hockey"), // 15360 hockey, ice, general

    // Padel is not in the Compendium. Estimated from the nearest ones there: paddleball, casual (15500) and
    // tennis, doubles (15680) are both 6.0, badminton, social (15030) is 5.5 and tennis, general (15675) 6.8.
    PADEL("padel", TEAM_AND_RACKET, 6.0),
    TENNIS_SINGLES("tennis_singles", TEAM_AND_RACKET, 8.0), // 15690 tennis, singles
    TENNIS_DOUBLES("tennis_doubles", TEAM_AND_RACKET, 6.0), // 15680 tennis, doubles
    BADMINTON("badminton", TEAM_AND_RACKET, 5.5), // 15030 badminton, social singles and doubles, general
    TABLE_TENNIS("table_tennis", TEAM_AND_RACKET, 4.0, "pingis ping pong"), // 15660 table tennis, ping pong

    // 19080 skiing, cross country, 2.5 mph, slow or light effort
    XC_SKI_SLOW("xc_ski_slow", SNOW_AND_ICE, 6.8, XC_SKI_WORDS),
    // 19090 skiing, cross country, 4.0 to 4.9 mph, moderate speed and effort
    XC_SKI("xc_ski", SNOW_AND_ICE, 8.5, XC_SKI_WORDS),
    // 19100 skiing, cross country, 5.0 to 7.9 mph, brisk, vigorous
    XC_SKI_FAST("xc_ski_fast", SNOW_AND_ICE, 11.3, XC_SKI_WORDS),

    // 19160 skiing, downhill, alpine or snowboarding, moderate effort, active time only. The name says that only
    // the time on the slope counts: lifts and queues are most of a day of skiing.
    DOWNHILL_SKI("downhill_ski", SNOW_AND_ICE, 6.3, "skidor slalom utför alpint skiing"),
    SKATE("skate", SNOW_AND_ICE, 5.5, SKATE_WORDS), // 19020 skating, ice, 9 mph or less
    // 19040 skating, ice, rapidly, more than 9 mph, not competitive
    SKATE_FAST("skate_fast", SNOW_AND_ICE, 9.0, SKATE_WORDS),

    GOLF("golf", OTHER, 4.5), // 15255 golf, general; walking and pulling clubs (15285) is the same
    RIDING("riding", OTHER, 5.5, "rida häst horse"), // 15370 horseback riding, general
    DANCE_SLOW("dance_slow", OTHER, 3.0, "dansa"), // 03040 ballroom, slow, for example waltz, foxtrot
    DANCE_FAST("dance_fast", OTHER, 5.5, "dansa"), // 03030 ballroom dancing, fast
    // 15425 martial arts, different types, slower pace, novices, practice
    MARTIAL_ARTS("martial_arts", OTHER, 5.3, "judo karate taekwondo"),

    // 08245 gardening, general, moderate effort
    GARDENING("gardening", HOME, 3.8, "trädgård rabatt ogräs garden weeding"),
    // 08125 mowing lawn, power mower, light or moderate effort
    LAWN_MOWING("lawn_mowing", HOME, 4.5, "klippa gräs gräsmatta"),
    SNOW_SHOVELLING("snow_shovelling", HOME, 5.3, "skotta snö"), // 08195 shoveling snow, by hand, moderate effort
    ;

    /**
     * Calories per minute that the activity adds to resting, for somebody who weighs [weightKg], or
     * [STANDARD_WEIGHT_KG] while no weight is logged: (MET - 1) x kg / 60, to one decimal. One MET is resting, about
     * 1 kcal per kg and hour. It is left out because the daily goal already holds what the body uses at rest.
     */
    fun kcalPerMinute(weightKg: Double?): Double =
        BigDecimal.valueOf(met)
            .subtract(BigDecimal.ONE)
            .multiply(BigDecimal.valueOf(weightKg ?: STANDARD_WEIGHT_KG))
            .divide(MINUTES_PER_HOUR, 1, RoundingMode.HALF_UP)
            .toDouble()

    companion object {
        /** The activity that a diary entry was made from, or null when it has none or the app does not know the id. */
        fun byId(id: String?): TrainingActivity? = entries.firstOrNull { it.id == id }
    }
}

private val MINUTES_PER_HOUR = BigDecimal(60)

private const val STRENGTH_WORDS = "styrka vikter lyfta weights lifting"
private const val XC_SKI_WORDS = "skidor längdskidor längdåkning skiing"
private const val SKATE_WORDS = "skridskor långfärdsskridskor skating"

/**
 * The calories of [minutes] at [kcalPerMinute], which is the rate as the user sees it, with one decimal. Counted in
 * decimals and rounded half up, as on paper: 9.7 x 45 is 436.5 and gives 437, where binary fractions make it 436.
 */
fun exerciseKcal(kcalPerMinute: Double, minutes: Int): Int =
    BigDecimal.valueOf(kcalPerMinute).multiply(BigDecimal(minutes)).setScale(0, RoundingMode.HALF_UP).toInt()

/**
 * The activities that every word of [query] is found in, best first: the name starts with the first word, then
 * every word starts a word of the name, then the rest that have every word in the name, and last those that are
 * found by their search words ([TrainingActivity.words], [TrainingGroup.words]) alone or together with the name:
 * "springa 10" finds running at 10 km/h. All of them when [query] is blank. Case, accents and punctuation make no
 * difference, as in the food search.
 *
 * @param names an activity's name in every language of the app. The names are string resources, so the caller has
 * them. With both languages, "innebandy" finds floorball on an English phone too.
 */
fun searchActivities(query: String, names: (TrainingActivity) -> List<String>): List<TrainingActivity> {
    val words = query.searchKey().split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return TrainingActivity.entries
    return TrainingActivity.entries
        .mapNotNull { activity ->
            val more = "${activity.words} ${activity.group.words}".searchKey()
            names(activity).mapNotNull { rank(it.searchKey(), more, words) }.minOrNull()?.let { it to activity }
        }
        .sortedBy { (rank, _) -> rank } // equal ones stay in the order of the list
        .map { (_, activity) -> activity }
}

/** True when every word of [query] is in [text], compared as the search compares: for names the user typed. */
fun matchesSearch(query: String, text: String): Boolean {
    val key = text.searchKey()
    return query.searchKey().split(' ').all { it in key }
}

/** Null without a match on every word; otherwise lower is better. */
private fun rank(name: String, more: String, words: List<String>): Int? {
    if (words.any { it !in name }) return if (words.all { it in name || it in more }) 3 else null
    val names = name.split(' ')
    return when {
        name.startsWith(words.first()) -> 0
        words.all { word -> names.any { it.startsWith(word) } } -> 1
        else -> 2
    }
}
