// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {
    @Test
    fun startsOnDevice() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { assertEquals("Störspiel", it.title.toString()) }
        }
    }
}
