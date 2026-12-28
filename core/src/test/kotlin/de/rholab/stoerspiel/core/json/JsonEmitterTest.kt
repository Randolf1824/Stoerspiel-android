// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.json

import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.Marker
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Weekday
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/**
 * Writing rules of SPEC 4.1. The models are built by hand, not by the validator, because the editors will do the
 * same: the emitter alone has to apply ordering and omission rules.
 */
class JsonEmitterTest {
    private val minimal = Exercise(id = "x", name = "X Y", category = Category.WARMUP, duration = Duration(60))

    private fun file(vararg lines: String) = lines.joinToString("\n", postfix = "\n")

    private fun compact(exercise: Exercise) = JsonEmitter.write(exercise, JsonStyle.COMPACT)

    private val minimalCompact =
        """{"format":1,"kind":"exercise","id":"x","name":"X Y","category":"warmup","duration":"1m"}"""

    @Test
    fun `writes the file style`() {
        val expected = file(
            "{",
            """  "format": 1,""",
            """  "kind": "exercise",""",
            """  "id": "x",""",
            """  "name": "X Y",""",
            """  "category": "warmup",""",
            """  "duration": "1m"""",
            "}",
        )

        assertEquals(expected, JsonEmitter.write(minimal, JsonStyle.FILE))
    }

    @Test
    fun `writes the compact style without whitespace or final newline`() {
        assertEquals(minimalCompact, compact(minimal))
    }

    @Test
    fun `writes all fields in table order`() {
        val exercise = minimal.copy(
            playStyles = listOf(PlayStyle.DEFENDER),
            rubbers = listOf(Rubber.ANTI),
            playerSwitch = true,
            language = Language.DE,
            description = "d",
            diagram = Diagram(
                playerA = Point(1, 2),
                playerB = Point(3, 4),
                arrows = listOf(Arrow(Point(0, 0), Point(5, 5), n = 2, spin = listOf(Spin.TOP), bend = -3)),
                markers = listOf(Marker(Point(6, 7), "M")),
            ),
        )

        assertEquals(
            """{"format":1,"kind":"exercise","id":"x","name":"X Y","category":"warmup","play_styles":["defender"],""" +
                """"rubbers":["anti"],"duration":"1m","player_switch":true,"language":"de","description":"d",""" +
                """"diagram":{"players":{"a":[1,2],"b":[3,4]},""" +
                """"arrows":[{"from":[0,0],"to":[5,5],"n":2,"spin":["top"],"bend":-3}],""" +
                """"markers":[{"pos":[6,7],"label":"M"}]}}""",
            compact(exercise),
        )
    }

    @Test
    fun `keeps scalar arrays on one line and spreads arrays of objects`() {
        val exercise = minimal.copy(
            diagram = Diagram(
                playerB = Point(0, 180),
                arrows = listOf(
                    Arrow(Point(0, 0), Point(1, 1), spin = listOf(Spin.TOP, Spin.SIDE)),
                    Arrow(Point(2, 2), Point(3, 3)),
                ),
            ),
        )

        val expected = file(
            "{",
            """  "format": 1,""",
            """  "kind": "exercise",""",
            """  "id": "x",""",
            """  "name": "X Y",""",
            """  "category": "warmup",""",
            """  "duration": "1m",""",
            """  "diagram": {""",
            """    "players": {""",
            """      "b": [0, 180]""",
            """    },""",
            """    "arrows": [""",
            """      {""",
            """        "from": [0, 0],""",
            """        "to": [1, 1],""",
            """        "spin": ["top", "side"]""",
            """      },""",
            """      {""",
            """        "from": [2, 2],""",
            """        "to": [3, 3]""",
            """      }""",
            """    ]""",
            """  }""",
            "}",
        )
        assertEquals(expected, JsonEmitter.write(exercise, JsonStyle.FILE))
    }

    @Test
    fun `writes enum lists in table order and without repetitions`() {
        val exercise = minimal.copy(
            playStyles = listOf(PlayStyle.ALLROUNDER, PlayStyle.ATTACKER, PlayStyle.ALLROUNDER),
            rubbers = listOf(Rubber.ANTI, Rubber.INVERTED),
            diagram = Diagram(arrows = listOf(Arrow(Point(0, 0), Point(1, 1), spin = listOf(Spin.SIDE, Spin.BACK)))),
        )

        assertEquals(
            """{"format":1,"kind":"exercise","id":"x","name":"X Y","category":"warmup",""" +
                """"play_styles":["attacker","allrounder"],"rubbers":["inverted","anti"],"duration":"1m",""" +
                """"diagram":{"arrows":[{"from":[0,0],"to":[1,1],"spin":["back","side"]}]}}""",
            compact(exercise),
        )
    }

    @Test
    fun `omits defaults and empty content`() {
        val exercise = minimal.copy(
            playStyles = emptyList(),
            playerSwitch = false,
            description = "",
            diagram = Diagram(playerA = null, playerB = null),
        )

        assertEquals(minimalCompact, compact(exercise))
    }

    @Test
    fun `omits a bend of zero and missing arrow values`() {
        val exercise = minimal.copy(diagram = Diagram(arrows = listOf(Arrow(Point(0, 0), Point(1, 1), bend = 0))))

        assertFalse("bend" in compact(exercise))
        assertFalse("spin" in compact(exercise))
        assertFalse("markers" in compact(exercise))
    }

    @Test
    fun `writes durations as short as possible`() {
        assertEquals(minimalCompact.replace("\"1m\"", "\"1m30s\""), compact(minimal.copy(duration = Duration(90))))
    }

    @Test
    fun `writes a player_switch override even when it is false`() {
        val plan = Plan(
            id = "p",
            name = "P",
            entries = listOf(PlanEntry("a", playerSwitch = false), PlanEntry("b", playerSwitch = null)),
        )

        assertEquals(
            """{"format":1,"kind":"plan","id":"p","name":"P",""" +
                """"entries":[{"exercise":"a","player_switch":false},{"exercise":"b"}]}""",
            JsonEmitter.write(plan, JsonStyle.COMPACT),
        )
    }

    @Test
    fun `writes nested objects of a bundle without format and kind`() {
        val bundle = Bundle(
            plan = Plan(
                id = "p",
                name = "P",
                entries = listOf(PlanEntry("x", Duration(30), true, Duration(5))),
                language = Language.EN,
                description = "",
            ),
            exercises = listOf(minimal),
        )

        assertEquals(
            """{"format":1,"kind":"bundle","plan":{"id":"p","name":"P","language":"en",""" +
                """"entries":[{"exercise":"x","duration":"30s","player_switch":true,"pause_after":"5s"}]},""" +
                """"exercises":[{"id":"x","name":"X Y","category":"warmup","duration":"1m"}]}""",
            JsonEmitter.write(bundle, JsonStyle.COMPACT),
        )
    }

    @Test
    fun `writes schedule days from Monday to Sunday`() {
        val schedule = Schedule(mapOf(Weekday.SUN to "b", Weekday.MON to "a"))

        assertEquals(
            """{"format":1,"kind":"schedule","days":{"mon":"a","sun":"b"}}""",
            JsonEmitter.write(schedule, JsonStyle.COMPACT),
        )
    }

    @Test
    fun `omits the days of an empty schedule`() {
        assertEquals(
            file("{", """  "format": 1,""", """  "kind": "schedule"""", "}"),
            JsonEmitter.write(Schedule(emptyMap()), JsonStyle.FILE),
        )
    }

    @Test
    fun `escapes only quote, backslash, newline and tab`() {
        val exercise = minimal.copy(name = "q\" b\\ s/ ä 😀  ", description = "1\n\t2")

        val written = compact(exercise)

        val expectedName = "\"name\":\"q\\\" b\\\\ s/ ä 😀  \""
        val expectedDescription = """"description":"1\n\t2""""
        assertEquals(
            """{"format":1,"kind":"exercise","id":"x",$expectedName,"category":"warmup","duration":"1m",""" +
                "$expectedDescription}",
            written,
        )
    }

    /** Such a model never passes validation. Writing it would produce a broken or silently altered file. */
    @ParameterizedTest
    @ValueSource(ints = [0x00, 0x08, 0x0C, 0x0D, 0x1F, 0xD800, 0xDC00])
    fun `refuses characters it cannot write`(code: Int) {
        assertFailsWith<IllegalArgumentException> { compact(minimal.copy(name = "a${code.toChar()}b")) }
    }
}
