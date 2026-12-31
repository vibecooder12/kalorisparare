package com.kalorisparare.app

import com.kalorisparare.app.domain.STANDARD_WEIGHT_KG
import com.kalorisparare.app.domain.TrainingActivity
import com.kalorisparare.app.domain.TrainingActivity.AEROBICS
import com.kalorisparare.app.domain.TrainingActivity.AEROBICS_LOW
import com.kalorisparare.app.domain.TrainingActivity.BIKE_FAST
import com.kalorisparare.app.domain.TrainingActivity.DANCE_SLOW
import com.kalorisparare.app.domain.TrainingActivity.DOWNHILL_SKI
import com.kalorisparare.app.domain.TrainingActivity.EBIKE
import com.kalorisparare.app.domain.TrainingActivity.EXERCISE_BIKE
import com.kalorisparare.app.domain.TrainingActivity.FLOORBALL
import com.kalorisparare.app.domain.TrainingActivity.PADEL
import com.kalorisparare.app.domain.TrainingActivity.PILATES
import com.kalorisparare.app.domain.TrainingActivity.RUN_10
import com.kalorisparare.app.domain.TrainingActivity.RUN_12
import com.kalorisparare.app.domain.TrainingActivity.RUN_14
import com.kalorisparare.app.domain.TrainingActivity.RUN_8
import com.kalorisparare.app.domain.TrainingActivity.TABLE_TENNIS
import com.kalorisparare.app.domain.TrainingActivity.TENNIS_DOUBLES
import com.kalorisparare.app.domain.TrainingActivity.TENNIS_SINGLES
import com.kalorisparare.app.domain.TrainingActivity.WALK
import com.kalorisparare.app.domain.TrainingActivity.WALK_BRISK
import com.kalorisparare.app.domain.TrainingActivity.WATER_AEROBICS
import com.kalorisparare.app.domain.TrainingActivity.XC_SKI
import com.kalorisparare.app.domain.TrainingActivity.XC_SKI_FAST
import com.kalorisparare.app.domain.TrainingActivity.XC_SKI_SLOW
import com.kalorisparare.app.domain.TrainingActivity.YOGA
import com.kalorisparare.app.domain.TrainingGroup
import com.kalorisparare.app.domain.exerciseKcal
import com.kalorisparare.app.domain.matchesSearch
import com.kalorisparare.app.domain.searchActivities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

class ActivitiesTest {
    private val english = strings("values")
    private val swedish = strings("values-sv")

    /** The texts in a strings file of the activities, by name, as the app shows them. */
    private fun strings(folder: String): Map<String, String> {
        val file = File("src/main/res/$folder/strings_activities.xml")
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) }.associate {
            val text = it.textContent.replace("\\u00A0", "\u00A0").replace("\\'", "'")
            it.attributes.getNamedItem("name").nodeValue to text
        }
    }

    /** The search as the app does it, with the names of both languages. */
    private fun search(query: String) =
        searchActivities(query) { listOf(swedish.getValue("activity_${it.id}"), english.getValue("activity_${it.id}")) }

    @Test fun `calories per minute are what the activity adds to resting, to one decimal`() {
        // 3 MET is three times resting, so two of them are added: 2 * 60 / 60
        assertEquals(2.0, DANCE_SLOW.kcalPerMinute(60.0), 0.0)
        // (9.3 - 1) * 60 / 60
        assertEquals(8.3, RUN_10.kcalPerMinute(60.0), 0.0)
        // (4.8 - 1) * 82.5 / 60 = 5.225
        assertEquals(5.2, WALK_BRISK.kcalPerMinute(82.5), 0.0)
        // (2.3 - 1) * 100 / 60 = 2.1667
        assertEquals(2.2, YOGA.kcalPerMinute(100.0), 0.0)
    }

    @Test fun `a rate that ends on a half is rounded up, as by hand`() {
        // (4.8 - 1) * 75 / 60 = 4.75
        assertEquals(4.8, WALK_BRISK.kcalPerMinute(75.0), 0.0)
        // (3.8 - 1) * 82.5 / 60 = 3.85
        assertEquals(3.9, WALK.kcalPerMinute(82.5), 0.0)
        // (8.5 - 1) * 70 / 60 = 8.75
        assertEquals(8.8, XC_SKI.kcalPerMinute(70.0), 0.0)
        // (2.3 - 1) * 90 / 60 = 1.95 and (2.8 - 1) * 65 / 60 = 1.95, which binary fractions make 1.9499999999999997
        assertEquals(2.0, YOGA.kcalPerMinute(90.0), 0.0)
        assertEquals(2.0, PILATES.kcalPerMinute(65.0), 0.0)
    }

    @Test fun `70 kg is used while no weight is logged`() {
        assertEquals(70.0, STANDARD_WEIGHT_KG, 0.0)
        // (9.3 - 1) * 70 / 60 = 9.683
        assertEquals(9.7, RUN_10.kcalPerMinute(null), 0.0)
        TrainingActivity.entries.forEach { assertEquals(it.id, it.kcalPerMinute(70.0), it.kcalPerMinute(null), 0.0) }
    }

    @Test fun `calories are the rate times the minutes, with a half rounded up`() {
        assertEquals(144, exerciseKcal(4.8, 30))
        // 0.7 * 15 = 10.5
        assertEquals(11, exerciseKcal(0.7, 15))
        // 9.7 * 45 = 436.5 and 2.3 * 25 = 57.5, which binary fractions make 436.49999999999994 and 57.49999999999999
        assertEquals(437, exerciseKcal(9.7, 45))
        assertEquals(58, exerciseKcal(2.3, 25))
        assertEquals(2, exerciseKcal(1.5, 1))
        assertEquals(0, exerciseKcal(5.2, 0))
    }

    @Test fun `the figures add up by hand for every activity, weight and length`() {
        // The same sums in whole numbers: MET and weight in tenths, the rate in tenths of a calorie.
        for (activity in TrainingActivity.entries) {
            val metTenths = (activity.met * 10).roundToInt()
            for (weightTenths in 300..2000) {
                val rate = activity.kcalPerMinute(weightTenths / 10.0)
                val rateTenths = ((metTenths - 10) * weightTenths * 2 + 600) / 1200
                assertEquals("${activity.id} at ${weightTenths / 10.0} kg", rateTenths / 10.0, rate, 0.0)
                for (minutes in listOf(1, 5, 15, 25, 45, 90, 185)) {
                    val kcal = (rateTenths * minutes + 5) / 10
                    assertEquals("$minutes min at $rate kcal", kcal, exerciseKcal(rate, minutes))
                }
            }
        }
    }

    @Test fun `ids are unique and spelled like their constants`() {
        val ids = TrainingActivity.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        TrainingActivity.entries.forEach { assertEquals(it.name.lowercase(), it.id) }
        assertEquals(PADEL, TrainingActivity.byId("padel"))
        assertNull(TrainingActivity.byId("curling"))
        assertNull(TrainingActivity.byId(null))
    }

    @Test fun `an id that diaries may hold is never lost`() {
        // The ids of version 0.3.0. Diary entries point at them, so this list only ever grows.
        val released = """
        walk_slow walk walk_brisk nordic_walk nordic_walk_brisk hike jog run_8 run_10 run_12 run_14 orienteering
        bike_slow bike bike_brisk bike_fast ebike mtb exercise_bike spinning strength strength_hard circuit
        aerobics_low aerobics crosstrainer crosstrainer_hard rowing_machine yoga yoga_power pilates swim_slow
        swim swim_fast water_aerobics floorball football football_match handball basketball ice_hockey padel
        tennis_singles tennis_doubles badminton table_tennis xc_ski_slow xc_ski xc_ski_fast downhill_ski skate
        skate_fast golf riding dance_slow dance_fast martial_arts gardening lawn_mowing snow_shovelling
        """.trim().split(Regex("\\s+"))
        assertEquals(emptyList<String>(), released.filter { TrainingActivity.byId(it) == null })
    }

    @Test fun `intensities are believable and every heading has its activities together`() {
        TrainingActivity.entries.forEach { assertTrue("${it.id}: ${it.met} MET", it.met in 2.0..13.0) }
        val headings = TrainingActivity.entries.map { it.group }
        assertEquals(TrainingGroup.entries.toList(), headings.distinct())
        assertEquals(headings.sorted(), headings)
    }

    @Test fun `every activity and heading has a name in both languages, and nothing else has`() {
        val expected = TrainingActivity.entries.map { "activity_${it.id}" } +
            TrainingGroup.entries.map { "activity_group_${it.name.lowercase()}" }
        for (texts in listOf(english, swedish)) {
            assertEquals(expected.toSet(), texts.keys.filter { it.startsWith("activity_") }.toSet())
            val names = expected.map { texts.getValue(it) }
            assertTrue(names.none { it.isBlank() })
            assertEquals("two with the same name could not be told apart", names.size, names.toSet().size)
        }
        assertEquals(english.keys, swedish.keys)
    }

    @Test fun `the search ignores case and accents`() {
        val running = listOf(RUN_8, RUN_10, RUN_12, RUN_14)
        assertEquals(running, search("löpning"))
        assertEquals(running, search("LÖPNING"))
        assertEquals(running, search("lopning"))
        assertEquals(listOf(DOWNHILL_SKI), search("Utforsakning"))
    }

    @Test fun `the search finds a name in either language`() {
        assertEquals(listOf(RUN_8, RUN_10, RUN_12, RUN_14), search("running"))
        assertEquals(listOf(FLOORBALL), search("innebandy"))
        assertEquals(listOf(FLOORBALL), search("floorball"))
        assertEquals(listOf(TABLE_TENNIS), search("pingis"))
        // Only one language is known to the search when the caller gives only one.
        assertTrue(searchActivities("innebandy") { listOf(english.getValue("activity_${it.id}")) }.isEmpty())
    }

    @Test fun `the search wants every word, also inside a longer one, and puts names that start with it first`() {
        val cycling = TrainingActivity.entries.filter { it.group == TrainingGroup.CYCLING }
        assertEquals(listOf(BIKE_FAST), search("cykling snabb"))
        assertEquals(listOf(RUN_12), search("löpning 12"))
        // The three have the word in their names. Downhill skiing is found by its search words, and comes last.
        assertEquals(listOf(XC_SKI_SLOW, XC_SKI, XC_SKI_FAST, DOWNHILL_SKI), search("skidor"))
        // The two with the word in their names, then the rest of the cycling, which has it as a search word.
        assertEquals(
            listOf(EBIKE, EXERCISE_BIKE) + (cycling - EBIKE - EXERCISE_BIKE),
            search("cykel"),
        )
        assertEquals(listOf(TENNIS_SINGLES, TENNIS_DOUBLES, TABLE_TENNIS), search("tennis"))
        assertEquals(listOf(AEROBICS_LOW, AEROBICS, WATER_AEROBICS), search("gympa"))
    }

    @Test fun `an empty search gives the whole list in its order, and an unknown word nothing`() {
        assertEquals(TrainingActivity.entries.toList(), search(""))
        assertEquals(TrainingActivity.entries.toList(), search("  "))
        assertTrue(search("curling").isEmpty())
    }

    @Test fun `everyday words find what the names call something else`() {
        assertEquals(TrainingActivity.entries.filter { it.group == TrainingGroup.RUNNING }, search("springa"))
        assertEquals(search("springa").toSet(), search("run").toSet())
        assertEquals(TrainingActivity.entries.filter { it.group == TrainingGroup.CYCLING }, search("cykla"))
        assertEquals(TrainingActivity.entries.filter { it.group == TrainingGroup.WATER }, search("simma"))
        assertEquals(listOf(TrainingActivity.TABLE_TENNIS), search("pingis"))
        assertEquals(listOf(TrainingActivity.SNOW_SHOVELLING), search("skotta"))
        assertTrue(TrainingActivity.STRENGTH in search("gym"))
        assertTrue(TrainingActivity.XC_SKI in search("längdskidor"))
    }

    @Test fun `a word and a part of the name together find the one activity`() {
        assertEquals(listOf(TrainingActivity.RUN_10), search("springa 10"))
        assertEquals(emptyList<TrainingActivity>(), search("springa cykel"))
    }

    @Test fun `a match in the name goes before a match in the words`() {
        // "gym" starts the name "Gympa och aerobics", and is a word for everything under the gym heading.
        val found = search("gym")
        assertEquals(listOf(TrainingActivity.AEROBICS_LOW, TrainingActivity.AEROBICS), found.take(2))
        assertTrue(found.containsAll(TrainingActivity.entries.filter { it.group == TrainingGroup.GYM }))
    }

    @Test fun `the search words are plain words`() {
        val words = TrainingActivity.entries.map { it.words } + TrainingGroup.entries.map { it.words }
        words.filter { it.isNotEmpty() }.forEach { assertTrue(it, Regex("[a-zåäö]+( [a-zåäö]+)*").matches(it)) }
    }

    @Test fun `a typed name is matched the way the search matches`() {
        assertTrue(matchesSearch("klatt", "Klättring inne"))
        assertTrue(matchesSearch("inne KLÄTT", "Klättring inne"))
        assertFalse(matchesSearch("klättring ute", "Klättring inne"))
    }
}
