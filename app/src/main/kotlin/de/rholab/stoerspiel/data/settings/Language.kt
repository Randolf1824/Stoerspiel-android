// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.settings

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import de.rholab.stoerspiel.StoerspielApp
import de.rholab.stoerspiel.ui.screens.settings.AppLanguage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Locale

/** The chosen language, read at once: a context needs it before anything is shown; the file is tiny. */
fun Context.chosenLanguage(): AppLanguage =
    runBlocking { (applicationContext as StoerspielApp).container.settings.language.first() }

/**
 * This context in [language] (SPEC 6.10). It also sets the default locale of the process, which the texts of `:ui`
 * and the dates follow. Android keeps no choice of its own, so there is one place that knows it, on every version.
 */
fun Context.inLanguage(language: AppLanguage): Context {
    val locales = language.tag?.let { LocaleList(Locale.forLanguageTag(it)) }
        ?: Resources.getSystem().configuration.locales
    LocaleList.setDefault(locales)
    // Nothing but the locales: a new configuration would also reset the font size.
    val configuration = Configuration().apply {
        fontScale = 0f
        setLocales(locales)
    }
    return createConfigurationContext(configuration)
}
