// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * SPEC 6.10: the chosen appearance holds from the first picture. Before Android 12 the window that the system shows
 * while the app starts cannot know the choice, so there is none. From Android 12 on the app tells the system.
 */
@RunWith(AndroidJUnit4::class)
class StartWindowTest {
    private fun withoutStartWindow(): Boolean {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.setTheme(R.style.Theme_Stoerspiel)
        val values = context.theme.obtainStyledAttributes(intArrayOf(android.R.attr.windowDisablePreview))
        return values.getBoolean(0, false).also { values.recycle() }
    }

    @Test
    @Config(sdk = [30], qualifiers = "notnight")
    fun noneBeforeAndroid12InLight() = assertEquals(true, withoutStartWindow())

    @Test
    @Config(sdk = [30], qualifiers = "night")
    fun noneBeforeAndroid12InDark() = assertEquals(true, withoutStartWindow())

    @Test
    @Config(sdk = [31], qualifiers = "notnight")
    fun thereFromAndroid12OnInLight() = assertEquals(false, withoutStartWindow())

    @Test
    @Config(sdk = [31], qualifiers = "night")
    fun thereFromAndroid12OnInDark() = assertEquals(false, withoutStartWindow())
}
