// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.editing

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.PlanEntry
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the plan editor holds and checks before it writes a file (SPEC 6.4, 4.6, 4.9). */
class PlanFormTest {
    private fun ex(id: String, seconds: Int = 300, switch: Boolean = false) =
        Exercise(id, id, Category.TECHNIQUE, Duration(seconds), playerSwitch = switch)

    private val exercises = listOf(ex("a"), ex("b", 600, switch = true), ex("c")).associateBy { it.id }
    private val form =
        PlanForm(id = "grundlagen", name = "Grundlagen", entries = listOf(PlanEntry("a"), PlanEntry("b")))

    private fun ids(f: PlanForm) = f.entries.map { it.exercise }
    private fun errors(f: PlanForm, taken: Set<String> = emptySet()) =
        assertIs<PlanFormResult.Invalid>(f.validate(taken)).errors

    private fun codes(f: PlanForm, taken: Set<String> = emptySet()) = errors(f, taken).map { it.field to it.code }

    // Entries

    @Test
    fun addsAnExerciseAtTheEnd_alsoTheSameOneTwice() {
        assertEquals(listOf("a", "b", "c"), ids(form.add("c")))
        assertEquals(listOf("a", "b", "a"), ids(form.add("a")))
    }

    @Test
    fun removesAnEntry_anIndexThatDoesNotExistChangesNothing() {
        assertEquals(listOf("b"), ids(form.removeAt(0)))
        assertEquals(form, form.removeAt(5))
        assertEquals(form, form.removeAt(-1))
    }

    @Test
    fun movesAnEntryToItsNewPlace_withItsOverrides() {
        val three = form.add("c").withPauseAfter(0, Duration(60))
        assertEquals(listOf("b", "c", "a"), ids(three.move(0, 2)))
        assertEquals(Duration(60), three.move(0, 2).entries.last().pauseAfter)
        assertEquals(listOf("c", "a", "b"), ids(three.move(2, 0)))
        assertEquals(three, three.move(1, 1))
        assertEquals(three, three.move(0, 7))
    }

    // Overrides fall back to "from the exercise" when they equal its value

    @Test
    fun anOverrideThatEqualsTheExerciseIsNoOverride() {
        val changed = form.withDuration(0, Duration(420), exercises)
        assertEquals(Duration(420), changed.entries[0].duration)
        assertNull(changed.withDuration(0, Duration(300), exercises).entries[0].duration)
        assertNull(changed.withDuration(0, null, exercises).entries[0].duration)
    }

    @Test
    fun aSwitchOverrideThatEqualsTheExerciseIsNoOverride() {
        assertEquals(true, form.withPlayerSwitch(0, true, exercises).entries[0].playerSwitch)
        assertNull(form.withPlayerSwitch(0, false, exercises).entries[0].playerSwitch)
        // "b" switches by itself, so false is a real override there.
        assertEquals(false, form.withPlayerSwitch(1, false, exercises).entries[1].playerSwitch)
        assertNull(form.withPlayerSwitch(1, true, exercises).entries[1].playerSwitch)
    }

    @Test
    fun anOverrideOfAnUnknownExerciseIsKept() {
        val lost = PlanForm("p", "P", entries = listOf(PlanEntry("gone")))
        assertEquals(Duration(300), lost.withDuration(0, Duration(300), exercises).entries[0].duration)
    }

    @Test
    fun setsAndClearsThePause() {
        assertEquals(Duration(90), form.withPauseAfter(0, Duration(90)).entries[0].pauseAfter)
        assertNull(form.withPauseAfter(0, Duration(90)).withPauseAfter(0, null).entries[0].pauseAfter)
    }

    @Test
    fun stepsTheDurationOfAnEntryFromTheExercise() {
        assertEquals(Duration(330), form.stepDuration(0, 30, exercises).entries[0].duration)
        assertEquals(Duration(570), form.stepDuration(1, -30, exercises).entries[1].duration)
        // Stepping back to the value of the exercise removes the override again.
        assertNull(form.stepDuration(0, 30, exercises).stepDuration(0, -30, exercises).entries[0].duration)
    }

    @Test
    fun aPauseAtTheEndIsShownAsIgnored_butKept() {
        assertNull(form.ignoredPause)
        val moved = form.withPauseAfter(0, Duration(60)).move(0, 1)
        assertEquals(1, moved.ignoredPause)
        assertEquals(Duration(60), moved.entries[1].pauseAfter)
    }

    // Validation

    @Test
    fun aValidFormGivesThePlan() {
        val plan = assertIs<PlanFormResult.Valid>(
            form.copy(name = "  Grundlagen ", description = " Text ").withPauseAfter(0, Duration(60)).validate(),
        ).plan
        assertEquals("Grundlagen", plan.name)
        assertEquals("Text", plan.description)
        assertEquals(listOf("a", "b"), plan.entries.map { it.exercise })
        assertEquals(Duration(60), plan.entries[0].pauseAfter)
    }

    @Test
    fun aPauseAfterTheLastEntryIsNoError() {
        assertIs<PlanFormResult.Valid>(form.withPauseAfter(1, Duration(60)).validate())
    }

    @Test
    fun anEmptyDescriptionIsLeftOut() {
        assertNull(assertIs<PlanFormResult.Valid>(form.validate()).plan.description)
    }

    @Test
    fun aNameThatIsTakenIsRefusedAtTheName() {
        val result = form.copy(id = "anders", name = " GRUNDLAGEN ").validate(takenNames = setOf("grundlagen"))

        assertEquals(
            listOf(PlanField.NAME to "name.taken"),
            (result as PlanFormResult.Invalid).errors.map { it.field to it.code },
        )
    }

    @Test
    fun reportsTheIdAndTheName() {
        assertEquals(listOf(PlanField.ID to "id.invalid"), codes(form.copy(id = "Bad Id")))
        assertEquals(listOf(PlanField.ID to "id.taken"), codes(form, setOf("grundlagen")))
        assertEquals(listOf(PlanField.NAME to "string.length"), codes(form.copy(name = "")))
        // Only blanks are checked after trimming: an empty name is a length error, not a blank one (SPEC 4.8).
        assertEquals(listOf(PlanField.NAME to "string.length"), codes(form.copy(name = "   ")))
    }

    @Test
    fun aPlanNeedsAtLeastOneEntry() {
        assertEquals(listOf(PlanField.ENTRIES to "array.empty"), codes(form.copy(entries = emptyList())))
    }

    @Test
    fun tooManyEntriesAreRejectedLikeInAFile() {
        val many = form.copy(entries = List(101) { PlanEntry("a") })
        assertEquals(listOf(PlanField.ENTRIES to "security.too_many"), errors(many).map { it.field to it.code })
        assertTrue(errors(many).single().args.containsKey("limit"))
    }

    @Test
    fun aPauseOutOfRangeNamesTheEntry() {
        val bad = form.withPauseAfter(1, Duration(3))
        val error = errors(bad).single()
        assertEquals(PlanField.ENTRIES, error.field)
        assertEquals("duration.out_of_range", error.code)
        assertEquals(1, error.entry)
    }

    @Test
    fun aTooLongDescriptionIsReported() {
        assertEquals(PlanField.DESCRIPTION, errors(form.copy(description = "x".repeat(2001))).single().field)
    }

    @Test
    fun theLimitOfEntriesIsTheOneOfTheFile() {
        fun form(count: Int) = PlanForm("p", "P", entries = List(count) { PlanEntry("a") })

        assertIs<PlanFormResult.Valid>(form(PlanForm.MAX_ENTRIES).validate())
        assertIs<PlanFormResult.Invalid>(form(PlanForm.MAX_ENTRIES + 1).validate())
    }

    @Test
    fun aTypedDurationIsTakenOverAndTextThatIsNoneIsNot() {
        val exercises = mapOf("a" to Exercise("a", "A", Category.TECHNIQUE, Duration(300)))
        val form = PlanForm("p", "P", entries = listOf(PlanEntry("a")))

        assertEquals(Duration(90), form.typeDuration(0, "1:30", exercises)?.entries?.single()?.duration)
        assertEquals(Duration(90), form.typeDuration(0, " 90s ", exercises)?.entries?.single()?.duration)
        // The value of the exercise is no override.
        assertNull(form.typeDuration(0, "5m", exercises)?.entries?.single()?.duration)
        assertNull(form.typeDuration(0, "soon", exercises))
        assertNull(form.typeDuration(0, "61m", exercises))
    }

    @Test
    fun thePauseCounterStartsAtNothingAndReturnsThere() {
        fun form(seconds: Int?) =
            PlanForm("p", "P", entries = listOf(PlanEntry("a", pauseAfter = seconds?.let(::Duration))))
        fun pause(seconds: Int?, step: Int) = form(seconds).stepPause(0, step).entries.single().pauseAfter?.seconds

        assertEquals(30, pause(null, 30))
        assertNull(pause(null, -30))
        assertNull(pause(30, -30))
        assertEquals(330, pause(300, 30))
        // Shorter values from a file (SPEC 6.2).
        assertEquals(30, pause(10, 30))
        assertNull(pause(10, -30))
        assertEquals(3600, pause(3600, 30))
    }

    @Test
    fun aTypedPauseIsTakenOverAndNothingIsNoPause() {
        val form = PlanForm("p", "P", entries = listOf(PlanEntry("a", pauseAfter = Duration(60))))

        assertEquals(Duration(90), form.typePause(0, "1:30")?.entries?.single()?.pauseAfter)
        assertNull(form.typePause(0, " ")?.entries?.single()?.pauseAfter)
        assertNull(form.typePause(0, "0")?.entries?.single()?.pauseAfter)
        assertNull(form.typePause(0, "2s"))
        assertEquals("duration.syntax", PlanForm.typingError("later"))
        assertEquals("duration.out_of_range", PlanForm.typingError("61m"))
        assertNull(PlanForm.typingError("0:20"))
    }
}
