// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.ui.theme.DarkColors
import de.rholab.stoerspiel.ui.theme.LightColors
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The window is drawn before the first screen; it must not flash in another colour. */
@RunWith(AndroidJUnit4::class)
class WindowBackgroundTest {
    private fun background() =
        ApplicationProvider.getApplicationContext<Context>().getColor(R.color.window_background)

    @Test
    @Config(qualifiers = "notnight")
    fun matchesTheLightBackground() = assertEquals(LightColors.bg.toArgb(), background())

    @Test
    @Config(qualifiers = "night")
    fun matchesTheDarkBackground() = assertEquals(DarkColors.bg.toArgb(), background())
}
