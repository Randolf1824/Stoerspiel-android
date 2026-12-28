// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.editing

import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** What the exercise editor checks before it writes a file (SPEC 6.2, 4.4, 4.9). */
class ExerciseFormTest {
    private val valid = ExerciseForm(
        id = "falkenberg",
        name = "Falkenberg",
        category = Category.FOOTWORK,
        duration = "5m",
    )

    private fun exercise(form: ExerciseForm, taken: Set<String> = emptySet()) =
        assertIs<FormResult.Valid>(form.validate(taken)).exercise

    private fun errors(form: ExerciseForm, taken: Set<String> = emptySet()) =
        assertIs<FormResult.Invalid>(form.validate(taken)).errors

    private fun codes(form: ExerciseForm) = errors(form).map { it.field to it.code }

    @Test
    fun buildsTheExerciseFromTheFields() {
        val form = valid.copy(
            playStyles = setOf(PlayStyle.DEFENDER, PlayStyle.ATTACKER),
            rubbers = setOf(Rubber.ANTI, Rubber.INVERTED),
            playerSwitch = true,
            language = Language.DE,
            description = "Klassisch.\nZwei Zeilen.",
        )

        assertEquals(
            Exercise(
                id = "falkenberg",
                name = "Falkenberg",
                category = Category.FOOTWORK,
                duration = Duration(300),
                // In the order of the tables in SPEC 4.3, whatever the order of the choice.
                playStyles = listOf(PlayStyle.ATTACKER, PlayStyle.DEFENDER),
                rubbers = listOf(Rubber.INVERTED, Rubber.ANTI),
                playerSwitch = true,
                language = Language.DE,
                description = "Klassisch.\nZwei Zeilen.",
            ),
            exercise(form),
        )
    }

    @Test
    fun anEmptyDescriptionIsNoDescription() {
        assertNull(exercise(valid.copy(description = "   \n ")).description)
    }

    @Test
    fun cutsWhitespaceAtTheEdgesOfTheTexts() {
        val built = exercise(valid.copy(name = "  Falkenberg\t", description = "\n Text \n", duration = " 5m "))

        assertEquals("Falkenberg", built.name)
        assertEquals("Text", built.description)
        assertEquals(Duration(300), built.duration)
    }

    @Test
    fun keepsTheDiagramOfTheExercise() {
        val diagram = Diagram(arrows = listOf(Arrow(from = Point(-40, -150), to = Point(50, 90))))

        assertEquals(diagram, exercise(valid.copy(diagram = diagram)).diagram)
    }

    @Test
    fun takesTheFieldsOfAnExistingExercise() {
        val original = Exercise(
            "x", "Name", Category.WARMUP, Duration(90), listOf(PlayStyle.ALLROUNDER), listOf(Rubber.ANTI),
            playerSwitch = true, language = Language.EN, description = "d",
        )

        val form = ExerciseForm.of(original)

        assertEquals("1m30s", form.duration)
        assertEquals(original, exercise(form))
    }

    @Test
    fun theDurationMayBeWrittenAsMinutesAndSeconds() {
        assertEquals(Duration(90), exercise(valid.copy(duration = "1:30")).duration)
        assertEquals(Duration(300), exercise(valid.copy(duration = "05:00")).duration)
        assertEquals(Duration(90), exercise(valid.copy(duration = "1m30s")).duration)
        assertEquals(Duration(90), exercise(valid.copy(duration = "90s")).duration)
    }

    @Test
    fun rejectsADurationThatIsNotOne() {
        for (text in listOf("", "abc", "1:60", "1:5", "5 m", "-5s", "1.5m", "1:30:00")) {
            assertEquals(listOf(ExerciseField.DURATION to "duration.syntax"), codes(valid.copy(duration = text)), text)
        }
    }

    @Test
    fun rejectsADurationOutsideTheRange() {
        val tooShort = errors(valid.copy(duration = "4s")).single()
        assertEquals(ExerciseField.DURATION to "duration.out_of_range", tooShort.field to tooShort.code)
        assertEquals(mapOf("min" to "5s", "max" to "60m"), tooShort.args)
        assertEquals(listOf(ExerciseField.DURATION to "duration.out_of_range"), codes(valid.copy(duration = "61m")))
        assertEquals(listOf(ExerciseField.DURATION to "duration.out_of_range"), codes(valid.copy(duration = "0:04")))
        exercise(valid.copy(duration = "60m"))
        exercise(valid.copy(duration = "5s"))
    }

    @Test
    fun theCategoryIsRequired() {
        assertEquals(listOf(ExerciseField.CATEGORY to "schema.missing_field"), codes(valid.copy(category = null)))
    }

    @Test
    fun checksTheNameLikeAFile() {
        assertEquals(listOf(ExerciseField.NAME to "string.length"), codes(valid.copy(name = "")))
        assertEquals(listOf(ExerciseField.NAME to "string.length"), codes(valid.copy(name = "   ")))
        assertEquals(listOf(ExerciseField.NAME to "string.length"), codes(valid.copy(name = "x".repeat(81))))
        assertEquals(listOf(ExerciseField.NAME to "security.control_char"), codes(valid.copy(name = "a\u0007b")))
        assertEquals(listOf(ExerciseField.NAME to "security.bidi_char"), codes(valid.copy(name = "a‮b")))
        // A line break is not allowed in a name, but in a description.
        assertEquals(listOf(ExerciseField.NAME to "security.control_char"), codes(valid.copy(name = "a\nb")))
        exercise(valid.copy(name = "x".repeat(80)))
        // The length counts characters, not UTF-16 units.
        exercise(valid.copy(name = "🏓".repeat(80)))
    }

    @Test
    fun checksTheDescriptionLikeAFile() {
        assertEquals(listOf(ExerciseField.DESCRIPTION to "string.length"), codes(valid.copy(description = "x".repeat(2001))))
        assertEquals(
            listOf(ExerciseField.DESCRIPTION to "security.control_char"),
            codes(valid.copy(description = "a\u0000b")),
        )
        exercise(valid.copy(description = "x".repeat(2000)))
        exercise(valid.copy(description = "a\tb\nc"))
    }

    @Test
    fun theIdMustBeValid() {
        for (id in listOf("", "Falkenberg", "a b", "a/b", "../x", "a--b", "-a", "a-", "x".repeat(65))) {
            assertEquals(listOf(ExerciseField.ID to "id.invalid"), codes(valid.copy(id = id)), id)
        }
        exercise(valid.copy(id = "x".repeat(64)))
    }

    /** A new exercise must not replace the file of another one. */
    @Test
    fun aNameThatIsTakenIsRefusedAtTheNameAlsoWithAnotherId() {
        val result = valid.copy(id = "anders", name = " FALKENBERG ")
            .validate(takenNames = setOf("falkenberg"))

        assertEquals(
            listOf(ExerciseField.NAME to "name.taken"),
            (result as FormResult.Invalid).errors.map { it.field to it.code },
        )
    }

    /** The name is what the user sees; the id follows from it. */
    @Test
    fun aTakenNameIsSaidOnceAndNotAlsoTheId() {
        val result = valid.validate(takenIds = setOf("falkenberg"), takenNames = setOf("falkenberg"))

        assertEquals(listOf("name.taken"), (result as FormResult.Invalid).errors.map { it.code })
    }

    @Test
    fun aCopyGetsAFreeName() {
        val copy = valid.asCopy("(Kopie)", emptySet(), setOf("falkenberg (kopie)", "falkenberg (kopie 2)"))

        assertEquals("Falkenberg (Kopie 3)", copy.name)
        assertEquals("falkenberg-kopie-3", copy.id)
    }

    @Test
    fun anIdThatIsTakenIsRefused() {
        assertEquals(
            listOf(ExerciseField.ID to "id.taken"),
            errors(valid, taken = setOf("falkenberg")).map { it.field to it.code },
        )
        exercise(valid, taken = setOf("other"))
    }

    @Test
    fun reportsEveryFieldThatIsWrong() {
        val form = valid.copy(id = "A", name = "", category = null, duration = "x", description = "x".repeat(2001))

        assertEquals(
            setOf(ExerciseField.ID, ExerciseField.NAME, ExerciseField.CATEGORY, ExerciseField.DURATION, ExerciseField.DESCRIPTION),
            errors(form).map { it.field }.toSet(),
        )
    }

    @Test
    fun aDiagramThatMakesTheFileTooLargeIsRefused() {
        // 50 arrows is the limit; ten times as many make more than 64 KB.
        val arrows = List(2000) { Arrow(from = Point(-40, -150), to = Point(50, 90), n = 1) }
        val form = valid.copy(diagram = Diagram(arrows = arrows))

        assertEquals(listOf(ExerciseField.FILE to "security.too_large"), codes(form))
        assertEquals(mapOf("limit" to "65536"), errors(form).single().args)
    }

    @Test
    fun whatItAcceptsIsWhatTheImporterReadsBack() {
        val built = exercise(valid.copy(description = "Zeile 1\nZeile 2", language = Language.DE, playerSwitch = true))
        val bytes = JsonEmitter.write(built, JsonStyle.FILE).encodeToByteArray()

        val read = SafeImporter.read(bytes.inputStream(), DocumentKind.EXERCISE, "falkenberg.json")

        assertEquals(built, assertIs<ImportResult.Accepted>(read).document)
    }

    @Test
    fun stepsTheDurationInHalfMinutes() {
        assertEquals("5m30s", valid.stepDuration(30).duration)
        assertEquals("4m30s", valid.stepDuration(-30).duration)
        assertEquals("2m", valid.copy(duration = "1:30").stepDuration(30).duration)
    }

    @Test
    fun steppingStaysWithinTheAllowedRange() {
        // SPEC 6.2: the counter goes from 0:30 to 60:00; shorter values from files stay until stepped up.
        assertEquals("30s", valid.copy(duration = "45s").stepDuration(-30).duration)
        assertEquals("30s", valid.copy(duration = "30s").stepDuration(-30).duration)
        assertEquals("20s", valid.copy(duration = "20s").stepDuration(-30).duration)
        assertEquals("30s", valid.copy(duration = "20s").stepDuration(30).duration)
        assertEquals("60m", valid.copy(duration = "59m50s").stepDuration(30).duration)
        assertEquals("60m", valid.copy(duration = "60m").stepDuration(30).duration)
    }

    @Test
    fun steppingStartsAtFiveMinutesFromAnythingThatIsNotATime() {
        assertEquals("5m30s", valid.copy(duration = "abc").stepDuration(30).duration)
        assertEquals("5m30s", valid.copy(duration = "").stepDuration(30).duration)
    }

    @Test
    fun knowsTheTypedDuration() {
        assertEquals(Duration(90), valid.copy(duration = "1:30").parsedDuration())
        assertNull(valid.copy(duration = "abc").parsedDuration())
        assertNull(valid.copy(duration = "4s").parsedDuration())
    }

    // A copy (SPEC 6.2: duplicating)

    @Test
    fun aCopyHasTheSuffixAndAFreeId() {
        val copy = valid.asCopy("(Kopie)", taken = setOf("falkenberg"))

        assertEquals("Falkenberg (Kopie)", copy.name)
        assertEquals("falkenberg-kopie", copy.id)
    }

    @Test
    fun aCopyOfACopyGetsANumberedId() {
        val copy = valid.asCopy("(Kopie)", taken = setOf("falkenberg", "falkenberg-kopie"))

        assertEquals("falkenberg-kopie-2", copy.id)
    }

    @Test
    fun aCopyKeepsEverythingButNameAndId() {
        val full = valid.copy(
            playStyles = setOf(PlayStyle.ATTACKER),
            rubbers = setOf(Rubber.INVERTED),
            playerSwitch = true,
            language = Language.DE,
            description = "text",
            duration = "1:30",
            diagram = Diagram(arrows = listOf(Arrow(from = Point(0, -100), to = Point(10, 50)))),
        )

        assertEquals(full.copy(id = "falkenberg-kopie", name = "Falkenberg (Kopie)"), full.asCopy("(Kopie)", emptySet()))
    }

    @Test
    fun aLongNameIsShortenedAndNotTheSuffix() {
        val long = valid.copy(name = "ä".repeat(80))
        val copy = long.asCopy("(Kopie)", emptySet())

        assertEquals(80, copy.name.codePointCount(0, copy.name.length))
        assertEquals("ä".repeat(72) + " (Kopie)", copy.name)
        // The copy must be a form that can be saved.
        assertIs<FormResult.Valid>(copy.validate())
    }

    @Test
    fun aCopyDoesNotCutInTheMiddleOfACharacter() {
        val long = valid.copy(name = "😀".repeat(80))
        val copy = long.asCopy("(Copy)", emptySet())

        assertEquals("😀".repeat(73) + " (Copy)", copy.name)
        assertIs<FormResult.Valid>(copy.validate())
    }

    @Test
    fun theNameOfACopyIsTrimmedFirst() {
        assertEquals("Falkenberg (Copy)", valid.copy(name = "  Falkenberg  ").asCopy("(Copy)", emptySet()).name)
    }
}
