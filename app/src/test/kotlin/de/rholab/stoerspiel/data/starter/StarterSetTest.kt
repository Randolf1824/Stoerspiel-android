// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.starter

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The documents shipped with the app (SPEC 6.9). */
@RunWith(AndroidJUnit4::class)
class StarterSetTest {
    private val assets = ApplicationProvider.getApplicationContext<Context>().assets

    @Test
    fun loadsExercisesBeforeThePlansThatUseThem() = runTest {
        val documents = StarterSet(assets, Dispatchers.Unconfined).load()

        val exercises = documents.takeWhile { it is Exercise }.filterIsInstance<Exercise>()
        val plans = documents.drop(exercises.size).filterIsInstance<Plan>()
        assertEquals(12, exercises.size)
        assertEquals(3, plans.size)
        assertEquals(documents.size, exercises.size + plans.size)
        val ids = exercises.map { it.id }
        assertTrue(plans.flatMap { it.entries }.all { it.exercise in ids })
    }
}
