// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import android.content.res.AssetManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The packaged sample set is the same as `testdata/valid/starter/` (SPEC 6.9). */
@RunWith(AndroidJUnit4::class)
class StarterAssetsTest {
    private val assets: AssetManager
        get() = ApplicationProvider.getApplicationContext<android.content.Context>().assets

    private val testdata = File(checkNotNull(System.getProperty("testdata.dir")), "valid/starter")

    private val folders = mapOf("exercises" to DocumentKind.EXERCISE, "plans" to DocumentKind.PLAN)

    @Test
    fun containsExercisesAndPlansOnly() {
        // Robolectric also lists nested paths, a device only the direct entries.
        assertEquals(folders.keys, assets.list("starter").orEmpty().map { it.substringBefore('/') }.toSet())
    }

    @Test
    fun equalsTheTestData() {
        for (folder in folders.keys) {
            val expected = File(testdata, folder).listFiles().orEmpty().map { it.name }.sorted()
            assertEquals(expected, assets.list("starter/$folder").orEmpty().sorted(), folder)
            for (name in expected) {
                val packaged = assets.open("starter/$folder/$name").use { it.readBytes() }
                assertContentEquals(File(testdata, "$folder/$name").readBytes(), packaged, name)
            }
        }
    }

    @Test
    fun isAcceptedByTheImporter() {
        for ((folder, kind) in folders) {
            for (name in assets.list("starter/$folder").orEmpty()) {
                val result = assets.open("starter/$folder/$name").use { SafeImporter.read(it, kind, name) }

                assertEquals(emptyList(), assertIs<ImportResult.Accepted>(result, name).warnings, name)
            }
        }
    }
}
