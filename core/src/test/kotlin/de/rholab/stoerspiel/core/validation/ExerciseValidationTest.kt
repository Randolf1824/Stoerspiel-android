// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.DocumentKind.EXERCISE
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.Marker
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Exercises and diagrams, SPEC 4.4, 4.5 and the content rules of 4.9. */
class ExerciseValidationTest {
    private fun codes(json: String) = validate(json, EXERCISE).codes()

    private fun withArrow(extra: String) =
        exercise("diagram" to """{"arrows": [{"from": [0, 0], "to": [1, 1]$extra}]}""")

    @Test
    fun `maps a minimal exercise with defaults`() {
        val expected = Exercise(id = "x", name = "X", category = Category.WARMUP, duration = Duration(60))

        assertEquals(expected, model<Exercise>(exercise(), EXERCISE))
    }

    @Test
    fun `maps every field`() {
        val json = exercise(
            "play_styles" to """["attacker", "allrounder"]""",
            "rubbers" to """["short_pips", "anti"]""",
            "player_switch" to "true",
            "language" to str("de"),
            "description" to """"a\n\tb"""",
            "diagram" to """{
                "players": {"a": [-30, -180], "b": [30, 180]},
                "arrows": [{"from": [-40, -150], "to": [50, 90], "n": 1, "hand": "fh", "stroke": "topspin",
                            "spin": ["top", "side"], "bend": -20}],
                "markers": [{"pos": [60, 100], "label": "3"}]
            }""",
        )

        val expected = Exercise(
            id = "x",
            name = "X",
            category = Category.WARMUP,
            duration = Duration(60),
            playStyles = listOf(PlayStyle.ATTACKER, PlayStyle.ALLROUNDER),
            rubbers = listOf(Rubber.SHORT_PIPS, Rubber.ANTI),
            playerSwitch = true,
            language = Language.DE,
            description = "a\n\tb",
            diagram = Diagram(
                playerA = Point(-30, -180),
                playerB = Point(30, 180),
                arrows = listOf(
                    Arrow(
                        from = Point(-40, -150),
                        to = Point(50, 90),
                        n = 1,
                        hand = Hand.FH,
                        stroke = Stroke.TOPSPIN,
                        spin = listOf(Spin.TOP, Spin.SIDE),
                        bend = -20,
                    ),
                ),
                markers = listOf(Marker(Point(60, 100), "3")),
            ),
        )
        assertEquals(expected, model<Exercise>(json, EXERCISE))
    }

    @Test
    fun `puts enum lists into table order`() {
        val json = exercise(
            "play_styles" to """["allrounder", "attacker"]""",
            "rubbers" to """["anti", "inverted"]""",
            "diagram" to """{"arrows": [{"from": [0, 0], "to": [1, 1], "spin": ["side", "back"]}]}""",
        )

        val result = model<Exercise>(json, EXERCISE)

        assertEquals(listOf(PlayStyle.ATTACKER, PlayStyle.ALLROUNDER), result.playStyles)
        assertEquals(listOf(Rubber.INVERTED, Rubber.ANTI), result.rubbers)
        assertEquals(listOf(Spin.BACK, Spin.SIDE), assertNotNull(result.diagram).arrows.single().spin)
    }

    @Test
    fun `treats empty optional content like a missing field`() {
        val json = exercise("description" to str(""), "diagram" to """{"players": {}, "arrows": [], "markers": []}""")

        val result = model<Exercise>(json, EXERCISE)

        assertNull(result.description)
        assertNull(result.diagram)
    }

    @Test
    fun `counts string lengths in code points`() {
        assertEquals(emptyList(), codes(exercise("name" to str("😀".repeat(80)))))
        assertEquals(listOf("string.length name"), codes(exercise("name" to str("😀".repeat(81)))))
        assertEquals(emptyList(), codes(exercise("description" to str("😀".repeat(2000)))))
        assertEquals(listOf("string.length description"), codes(exercise("description" to str("a".repeat(2001)))))
        val marker = { label: String -> exercise("diagram" to """{"markers": [{"pos": [0, 0], "label": "$label"}]}""") }
        assertEquals(emptyList(), codes(marker("😀😀😀")))
        assertEquals(listOf("string.length diagram.markers[0].label"), codes(marker("abcd")))
        assertEquals(listOf("string.length diagram.markers[0].label"), codes(marker("")))
    }

    @ParameterizedTest
    @ValueSource(ints = [0x20, 0xA0, 0x1680, 0x2000, 0x200A, 0x2028, 0x2029, 0x202F, 0x205F, 0x3000])
    fun `treats every White_Space character as blank`(code: Int) {
        assertEquals(listOf("string.blank name"), codes(exercise("name" to str(code.toChar().toString()))))
    }

    @Test
    fun `does not treat a zero width space as blank`() {
        assertEquals(emptyList(), codes(exercise("name" to str("​"))))
    }

    @Test
    fun `reports blank and content rules independently`() {
        assertEquals(listOf("security.control_char name", "string.blank name"), codes(exercise("name" to """"\t"""")))
    }

    @ParameterizedTest
    @ValueSource(strings = ["0000", "0009", "000a", "000d", "001f", "007f", "0085", "009f"])
    fun `forbids control characters in names`(hex: String) {
        assertEquals(1, codes(exercise("name" to str("a\\u${hex}b"))).count { it == "security.control_char name" })
    }

    @Test
    fun `allows only newline and tab as control characters in descriptions`() {
        assertEquals(emptyList(), codes(exercise("description" to """"a\n\tb"""")))
        assertEquals(listOf("security.control_char description"), codes(exercise("description" to """"a\r"""")))
    }

    @ParameterizedTest
    @ValueSource(ints = [0x202A, 0x202B, 0x202C, 0x202D, 0x202E, 0x2066, 0x2067, 0x2068, 0x2069])
    fun `forbids direction control characters`(code: Int) {
        assertEquals(listOf("security.bidi_char name"), codes(exercise("name" to str("a${code.toChar()}b"))))
    }

    @Test
    fun `reports only the own code for strings with a fixed spelling`() {
        assertEquals(listOf("value.unknown_enum category"), codes(exercise("category" to """"warmup\u0000"""")))
        assertEquals(listOf("id.invalid id"), codes(exercise("id" to """"x‮"""")))
        assertEquals(listOf("duration.syntax duration"), codes(exercise("duration" to """"1m\n"""")))
    }

    @ParameterizedTest
    @ValueSource(strings = ["a", "a1-b2", "0"])
    fun `accepts valid ids`(id: String) {
        assertEquals(emptyList(), codes(exercise("id" to str(id))))
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "A", "-a", "a-", "a--b", "a_b", "a.b", "a/b", "..", "ä", "a "])
    fun `rejects invalid ids`(id: String) {
        assertEquals(listOf("id.invalid id"), codes(exercise("id" to str(id))))
    }

    @Test
    fun `allows ids of 64 characters`() {
        assertEquals(emptyList(), codes(exercise("id" to str("a".repeat(64)))))
    }

    @Test
    fun `checks the file name only when it is given and the id is valid`() {
        assertEquals(emptyList(), validate(exercise(), EXERCISE, "x.json").codes())
        assertEquals(listOf("id.filename_mismatch id"), validate(exercise(), EXERCISE, "y.json").codes())
        assertEquals(listOf("id.filename_mismatch id"), validate(exercise(), EXERCISE, "x.JSON").codes())
        assertEquals(listOf("id.invalid id"), validate(exercise("id" to str("A")), EXERCISE, "y.json").codes())
    }

    @Test
    fun `accepts the coordinate and value limits`() {
        val json = exercise(
            "diagram" to """{"arrows": [{"from": [-250, -400], "to": [250, 400], "n": 99, "bend": 100}]}""",
        )

        assertEquals(emptyList(), codes(json))
        assertEquals(emptyList(), codes(withArrow(""", "n": 1, "bend": -100""")))
    }

    @ParameterizedTest
    @ValueSource(strings = [""", "n": 0""", """, "n": 100""", """, "bend": 101""", """, "bend": -101"""])
    fun `rejects numbers just outside the limits`(extra: String) {
        assertEquals(1, codes(withArrow(extra)).count { it.startsWith("value.out_of_range") })
    }

    @Test
    fun `reports unknown list values once each and not as duplicates`() {
        assertEquals(
            listOf("value.unknown_enum rubbers[0]", "value.unknown_enum rubbers[1]"),
            codes(exercise("rubbers" to """["x", "x"]""")),
        )
    }

    @Test
    fun `reports a wrong element type inside a list`() {
        assertEquals(listOf("schema.wrong_type rubbers[0]"), codes(exercise("rubbers" to "[1]")))
    }

    @Test
    fun `allows exactly fifty arrows and markers`() {
        val arrows = List(50) { """{"from": [0, 0], "to": [1, 1]}""" }.joinToString()
        val markers = List(50) { """{"pos": [0, 0], "label": "1"}""" }.joinToString()

        assertEquals(emptyList(), codes(exercise("diagram" to """{"arrows": [$arrows], "markers": [$markers]}""")))
    }

    @Test
    fun `warns about unknown fields at every level and still builds the model`() {
        val json = exercise(
            "extra" to "{\"name\": 5}",
            "diagram" to """{"x": 1, "players": {"c": 1}, "arrows": [{"from": [0, 0], "to": [1, 1], "w": 2}],
                             "markers": [{"pos": [0, 0], "label": "1", "color": "red"}]}""",
        )

        val result = validate(json, EXERCISE)

        assertEquals(
            listOf(
                "schema.unknown_field diagram.arrows[0].w",
                "schema.unknown_field diagram.markers[0].color",
                "schema.unknown_field diagram.players.c",
                "schema.unknown_field diagram.x",
                "schema.unknown_field extra",
            ),
            result.codes(),
        )
        assertEquals(setOf(Severity.WARNING), result.issues.map { it.severity }.toSet())
        assertNotNull(result.document)
    }

    @Test
    fun `builds no model when there is an error`() {
        assertNull(validate(exercise("name" to str("")), EXERCISE).document)
    }

    @Test
    fun `fills the arguments used for translation`() {
        fun args(json: String) = validate(json, EXERCISE).issues.single().args

        assertEquals(mapOf("field" to "name"), args(exercise("name" to null)))
        assertEquals(mapOf("expected" to "string"), args(exercise("name" to "1")))
        assertEquals(mapOf("expected" to "integer"), args(withArrow(""", "n": "1"""")))
        assertEquals(mapOf("expected" to "boolean"), args(exercise("player_switch" to "1")))
        assertEquals(mapOf("expected" to "array"), args(exercise("rubbers" to "1")))
        assertEquals(mapOf("expected" to "object"), args(exercise("diagram" to "1")))
        assertEquals(mapOf("field" to "extra"), args(exercise("extra" to "1")))
        assertEquals(mapOf("value" to "tactics"), args(exercise("category" to str("tactics"))))
        assertEquals(mapOf("min" to "1", "max" to "80"), args(exercise("name" to str(""))))
        assertEquals(mapOf("min" to "1", "max" to "99"), args(withArrow(""", "n": 0""")))
        assertEquals(mapOf("min" to "5s", "max" to "60m"), args(exercise("duration" to str("4s"))))
    }

    @Test
    fun `masks control and direction characters that are echoed from the input`() {
        val unknownValue = validate(exercise("category" to """"a‮b\u0007""""), EXERCISE).issues.single()
        val unknownKey = validate(exercise("a\\u202Eb" to "1"), EXERCISE).issues.single()

        assertEquals("a\\u202Eb\\u0007", unknownValue.args["value"])
        assertEquals("a\\u202Eb", unknownKey.args["field"])
        assertEquals("a\\u202Eb", unknownKey.path)
    }
}
