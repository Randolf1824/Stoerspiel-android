// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.DocumentKind.BUNDLE
import de.rholab.stoerspiel.core.model.DocumentKind.PLAN
import de.rholab.stoerspiel.core.model.DocumentKind.SCHEDULE
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.model.Weekday
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Plans, bundles and the weekly schedule, SPEC 4.6, 4.7, 4.10. */
class PlanBundleScheduleValidationTest {
    private val entry = """{"exercise": "a"}"""

    private fun nested(id: String) = obj(
        "id" to str(id),
        "name" to str("A"),
        "category" to str("warmup"),
        "duration" to str("1m"),
    )

    private fun bundle(entries: String, exercises: String?) = obj(
        "format" to "1",
        "kind" to str("bundle"),
        "plan" to """{"id": "p", "name": "P", "entries": $entries}""",
        "exercises" to exercises,
    )

    private fun schedule(days: String?) = obj("format" to "1", "kind" to str("schedule"), "days" to days)

    @Test
    fun `maps a plan and keeps overrides apart from missing values`() {
        val entries = """[
            {"exercise": "a", "duration": "3m", "player_switch": false, "pause_after": "30s"},
            {"exercise": "a"}
        ]"""

        val result = model<Plan>(plan(entries, "language" to str("en"), "description" to str("d")), PLAN)

        assertEquals(
            Plan(
                id = "p",
                name = "P",
                language = Language.EN,
                description = "d",
                entries = listOf(
                    PlanEntry("a", duration = Duration(180), playerSwitch = false, pauseAfter = Duration(30)),
                    PlanEntry("a"),
                ),
            ),
            result,
        )
    }

    @Test
    fun `does not resolve references of a single plan file`() {
        assertEquals(emptyList(), validate(plan("""[{"exercise": "does-not-exist"}]"""), PLAN).codes())
    }

    @Test
    fun `allows exactly one hundred entries`() {
        assertEquals(emptyList(), validate(plan("[${List(100) { entry }.joinToString()}]"), PLAN).codes())
    }

    @Test
    fun `keeps a pause after the last entry and only warns`() {
        val result = validate(plan("""[{"exercise": "a", "pause_after": "30s"}]"""), PLAN)

        assertEquals(listOf("plan.pause_after_last entries[0].pause_after"), result.codes())
        assertEquals(Severity.WARNING, result.issues.single().severity)
        assertNotNull(result.document)
    }

    @Test
    fun `does not warn about an invalid pause after the last entry`() {
        val result = validate(plan("""[{"exercise": "a", "pause_after": "1s"}]"""), PLAN)

        assertEquals(listOf("duration.out_of_range entries[0].pause_after"), result.codes())
    }

    @Test
    fun `maps a bundle`() {
        val result = model<Bundle>(bundle("[$entry]", "[${nested("a")}]"), BUNDLE)

        val expected = Bundle(
            plan = Plan(id = "p", name = "P", entries = listOf(PlanEntry("a"))),
            exercises = listOf(Exercise(id = "a", name = "A", category = Category.WARMUP, duration = Duration(60))),
        )
        assertEquals(expected, result)
    }

    @Test
    fun `prefixes the paths of nested objects`() {
        val json = bundle("""[{"exercise": "a", "duration": "1s"}]""", """[{"id": "a", "name": ""}]""")

        assertEquals(
            listOf(
                "duration.out_of_range plan.entries[0].duration",
                "schema.missing_field exercises[0].category",
                "schema.missing_field exercises[0].duration",
                "string.length exercises[0].name",
            ),
            validate(json, BUNDLE).codes(),
        )
    }

    @Test
    fun `does not report references when the exercises cannot be read`() {
        assertEquals(listOf("schema.missing_field exercises"), validate(bundle("[$entry]", null), BUNDLE).codes())
        assertEquals(listOf("schema.wrong_type exercises"), validate(bundle("[$entry]", "1"), BUNDLE).codes())
    }

    @Test
    fun `reports references into an empty exercise list`() {
        val result = validate(bundle("[$entry]", "[]"), BUNDLE)

        assertEquals(listOf("ref.unresolved plan.entries[0].exercise"), result.codes())
    }

    @Test
    fun `does not report unused exercises when the plan has no readable entries`() {
        assertEquals(listOf("array.empty plan.entries"), validate(bundle("[]", "[${nested("a")}]"), BUNDLE).codes())
    }

    @Test
    fun `reports a duplicate id without also calling it unused`() {
        val json = bundle("[$entry]", "[${nested("a")}, ${nested("b")}, ${nested("b")}]")

        assertEquals(
            listOf("bundle.duplicate_id exercises[2].id", "bundle.unused_exercise exercises[1]"),
            validate(json, BUNDLE).codes(),
        )
    }

    @Test
    fun `allows exactly two hundred exercises`() {
        val entries = "[${List(100) { """{"exercise": "e$it"}""" }.joinToString()}]"
        val exercises = "[${List(200) { nested("e$it") }.joinToString()}]"

        val result = validate(bundle(entries, exercises), BUNDLE)

        assertEquals(0, result.issues.count { it.code == "security.too_many" })
    }

    @Test
    fun `maps a schedule in weekday order`() {
        val result = model<Schedule>(schedule("""{"sun": "b", "tue": "a"}"""), SCHEDULE)

        assertEquals(listOf(Weekday.TUE, Weekday.SUN), result.days.keys.toList())
        assertEquals(mapOf(Weekday.TUE to "a", Weekday.SUN to "b"), result.days)
    }

    @Test
    fun `treats missing days as an empty schedule`() {
        assertEquals(Schedule(emptyMap()), model<Schedule>(schedule(null), SCHEDULE))
    }

    @Test
    fun `checks types in a schedule`() {
        assertEquals(listOf("schema.wrong_type days"), validate(schedule("[]"), SCHEDULE).codes())
        assertEquals(listOf("schema.wrong_type days.mon"), validate(schedule("""{"mon": 1}"""), SCHEDULE).codes())
    }
}
