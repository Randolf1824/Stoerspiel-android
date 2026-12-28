// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.slug

import de.rholab.stoerspiel.core.model.Ids
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The id suggested from a name (SPEC 6.2). */
class SlugTest {
    @Test
    fun lowercasesAndJoinsWordsWithHyphens() {
        assertEquals("falkenberg", Slug.of("Falkenberg"))
        assertEquals("schupf-auf-schupf", Slug.of("Schupf auf Schupf"))
    }

    @Test
    fun spellsOutUmlautsAndSharpS() {
        assertEquals("aufschlag-rueckschlag", Slug.of("Aufschlag/Rückschlag"))
        assertEquals("aeoeue", Slug.of("äöü"))
        assertEquals("aeoeue", Slug.of("ÄÖÜ"))
        assertEquals("fussball", Slug.of("Fußball"))
        assertEquals("grosse-uebung", Slug.of("GROẞE Übung"))
    }

    @Test
    fun dropsAccentsAndFoldsLettersWithoutDecomposition() {
        assertEquals("cafe-creme", Slug.of("Café Crème"))
        assertEquals("lodz-aeo", Slug.of("Łódź æø"))
    }

    @Test
    fun collapsesAndTrimsEverythingThatIsNotALetterOrDigit() {
        assertEquals("vorhand-3-1", Slug.of("  --Vorhand (3:1)!!  "))
        assertEquals("a-b", Slug.of("a___b"))
        assertEquals("100", Slug.of("100"))
    }

    @Test
    fun ignoresTheLanguageOfTheDevice() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"))
            // Turkish would turn "I" into a dotless "ı".
            assertEquals("ii", Slug.of("II"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun aNameWithoutUsableCharactersGetsAFallback() {
        assertEquals("untitled", Slug.of("???"))
        assertEquals("untitled", Slug.of(""))
        assertEquals("untitled", Slug.of("日本語"))
    }

    @Test
    fun everyResultIsAValidId() {
        val names = listOf("Falkenberg", "Ä", "!!!", "x".repeat(200), "a-".repeat(100), "Ünï cödé ✓ 1")
        for (name in names) assertTrue(Ids.isValid(Slug.of(name)), name)
    }

    @Test
    fun cutsLongNamesWithoutLeavingAHyphenAtTheEnd() {
        assertEquals(64, Slug.of("x".repeat(200)).length)
        // The 64th character would be the hyphen.
        val name = "a".repeat(63) + " b"
        assertEquals("a".repeat(63), Slug.of(name))
    }

    @Test
    fun aFreeIdIsKept() {
        assertEquals("falkenberg", Slug.unique("Falkenberg", taken = setOf("andere")))
    }

    @Test
    fun aTakenIdGetsTheNextFreeNumber() {
        assertEquals("falkenberg-2", Slug.unique("Falkenberg", setOf("falkenberg")))
        assertEquals("falkenberg-3", Slug.unique("Falkenberg", setOf("falkenberg", "falkenberg-2")))
        // A gap is filled.
        assertEquals("falkenberg-2", Slug.unique("Falkenberg", setOf("falkenberg", "falkenberg-3")))
    }

    @Test
    fun theNumberStillFitsIntoTheLengthLimit() {
        val full = "x".repeat(64)
        val result = Slug.unique(full, setOf(full))

        assertEquals(64, result.length)
        assertTrue(result.endsWith("-2"))
        assertTrue(Ids.isValid(result))
    }

    @Test
    fun theTrimmedBaseDoesNotLeaveADoubleHyphen() {
        val base = "a".repeat(61) + "-b"
        val result = Slug.unique(base, setOf(Slug.of(base)))

        assertTrue(Ids.isValid(result), result)
        assertTrue(result.endsWith("-2"))
    }
}
