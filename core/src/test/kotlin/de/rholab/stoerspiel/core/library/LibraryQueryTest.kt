// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.library

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals

/** Search, filter and sort of the library (SPEC 6.1). */
class LibraryQueryTest {
    private fun exercise(
        name: String,
        category: Category = Category.TECHNIQUE,
        playStyles: List<PlayStyle> = emptyList(),
        rubbers: List<Rubber> = emptyList(),
        modified: Long = 0,
        fileName: String = "$name.json",
    ) = Listed(
        Exercise("x", name, category, Duration(60), playStyles = playStyles, rubbers = rubbers),
        fileName,
        modified,
    )

    private fun names(
        items: List<Listed<Exercise>>,
        filter: ExerciseFilter = ExerciseFilter(),
        sort: LibrarySort = LibrarySort.NAME,
    ) = queryExercises(items, filter, sort, Locale.GERMANY).map { it.item.name }

    @Test
    fun theEffectiveDurationCountsBothPlayers() {
        val exercise = exercise("a").item

        assertEquals(Duration(60), exercise.effectiveDuration)
        assertEquals(Duration(120), exercise.copy(playerSwitch = true).effectiveDuration)
    }

    @Test
    fun showsTimesAsMinutesAndSeconds() {
        assertEquals("00:05", clockTime(Duration(5)))
        assertEquals("03:00", clockTime(Duration(180)))
        assertEquals("01:30", clockTime(Duration(90)))
        assertEquals("120:00", clockTime(Duration(7200)))
    }

    @Test
    fun searchesPartsOfTheNameIgnoringCase() {
        val items = listOf(exercise("Falkenberg"), exercise("Schupf"), exercise("Bergauf"))

        assertEquals(listOf("Bergauf", "Falkenberg"), names(items, ExerciseFilter(query = "BERG")))
        assertEquals(emptyList(), names(items, ExerciseFilter(query = "konter")))
    }

    @Test
    fun oneOfTheSelectedValuesOfAGroupIsEnough() {
        val items = listOf(
            exercise("a", Category.WARMUP),
            exercise("b", Category.FOOTWORK),
            exercise("c", Category.TECHNIQUE),
        )

        val filter = ExerciseFilter(categories = setOf(Category.WARMUP, Category.TECHNIQUE))

        assertEquals(listOf("a", "c"), names(items, filter))
    }

    @Test
    fun everyGroupWithASelectionHasToMatch() {
        val items = listOf(
            exercise("both", playStyles = listOf(PlayStyle.DEFENDER), rubbers = listOf(Rubber.LONG_PIPS)),
            exercise("style only", playStyles = listOf(PlayStyle.DEFENDER), rubbers = listOf(Rubber.INVERTED)),
            exercise("rubber only", playStyles = listOf(PlayStyle.ATTACKER), rubbers = listOf(Rubber.LONG_PIPS)),
        )

        val filter = ExerciseFilter(playStyles = setOf(PlayStyle.DEFENDER), rubbers = setOf(Rubber.LONG_PIPS))

        assertEquals(listOf("both"), names(items, filter))
    }

    /** An empty list means the exercise suits everybody (SPEC 4.3). */
    @Test
    fun anExerciseWithoutValuesMatchesEveryFilterOfThatGroup() {
        val items = listOf(exercise("for all"), exercise("attack", playStyles = listOf(PlayStyle.ATTACKER)))

        val filter = ExerciseFilter(playStyles = setOf(PlayStyle.DEFENDER), rubbers = setOf(Rubber.ANTI))

        assertEquals(listOf("for all"), names(items, filter))
    }

    @Test
    fun sortsByNameAsTheLanguageDoes() {
        val items = listOf(exercise("Zug"), exercise("Übung"), exercise("block"), exercise("Tisch"))

        assertEquals(listOf("block", "Tisch", "Übung", "Zug"), names(items))
    }

    @Test
    fun sortsByCategoryInTheOrderOfTheSpec() {
        val items = listOf(
            exercise("a", Category.SERVE_RETURN),
            exercise("c", Category.WARMUP),
            exercise("b", Category.WARMUP),
            exercise("d", Category.FOOTWORK),
        )

        assertEquals(listOf("b", "c", "d", "a"), names(items, sort = LibrarySort.CATEGORY))
    }

    @Test
    fun sortsTheLastChangedFirst() {
        val items = listOf(exercise("old", modified = 1), exercise("new", modified = 3), exercise("mid", modified = 2))

        assertEquals(listOf("new", "mid", "old"), names(items, sort = LibrarySort.MODIFIED))
    }

    @Test
    fun equalEntriesKeepTheOrderOfTheirFileNames() {
        val items = listOf(exercise("Same", fileName = "b.json"), exercise("Same", fileName = "a.json"))

        for (sort in LibrarySort.entries) {
            val result = queryExercises(items, ExerciseFilter(), sort, Locale.GERMANY)

            assertEquals(listOf("a.json", "b.json"), result.map { it.fileName }, "$sort")
        }
    }

    @Test
    fun searchesAndSortsPlans() {
        fun plan(name: String, modified: Long) =
            Listed(Plan("p", name, listOf(PlanEntry("x"))), "$name.json", modified)
        val items = listOf(plan("Vorhand", 1), plan("Aufschlag", 2), plan("Rückhand", 3))

        fun names(query: String, sort: LibrarySort) =
            queryPlans(items, query, sort, Locale.GERMANY).map { it.item.name }

        assertEquals(listOf("Rückhand", "Vorhand"), names("hand", LibrarySort.NAME))
        assertEquals(listOf("Rückhand", "Aufschlag", "Vorhand"), names("", LibrarySort.MODIFIED))
        // Plans have no category.
        assertEquals(listOf("Aufschlag", "Rückhand", "Vorhand"), names("", LibrarySort.CATEGORY))
    }
}
