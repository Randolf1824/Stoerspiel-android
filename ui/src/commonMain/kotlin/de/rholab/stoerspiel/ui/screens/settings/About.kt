// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.PlanRow
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/** Shown as text only: the app cannot open it (SPEC §9). */
internal const val REPOSITORY = "https://github.com/Randolf1824/Stoerspiel-android"

/** Names and licences are not translated. */
private const val LICENCE_AND_AUTHOR = "GPL-3.0-or-later · Randy Bartels"

/** Something that comes with the app, or with its source code, and the licence it is under. */
internal class Shipped(val name: String, val licence: String, licenceFile: String) {
    val file = "files/licenses/$licenceFile"
}

private fun apache(name: String) = Shipped(name, "Apache-2.0", "Apache-2.0.txt")

/**
 * What `:app:releaseRuntimeClasspath` puts into the app, grouped, with the font and the test cases. A new dependency
 * gets its entry here and in NOTICE.
 */
internal val SHIPPED = listOf(
    Shipped("Störspiel", "GPL-3.0-or-later", "GPL-3.0.txt"),
    apache("AndroidX (Compose, CameraX, Room, DataStore, Media3 …)"),
    apache("Compose Multiplatform (JetBrains)"),
    apache("Kotlin, kotlinx.coroutines, kotlinx.serialization"),
    apache("ZXing"),
    apache("Okio (Square)"),
    apache("Guava, Dagger, AutoValue, Error Prone, J2ObjC (Google)"),
    apache("JSpecify, JSR-305, javax.inject, jakarta.inject, JetBrains Annotations"),
    Shipped("Protocol Buffers, libyuv", "BSD-3-Clause", "BSD-3-Clause.txt"),
    Shipped("Checker Framework (checker-qual)", "MIT", "checker-qual-MIT.txt"),
    Shipped("Archivo", "OFL-1.1", "Archivo-OFL.txt"),
    Shipped("JSONTestSuite", "MIT", "JSONTestSuite-MIT.txt"),
)

/** SPEC 6.10 "Über". */
@Composable
internal fun About(version: String) {
    val dimensions = StoerspielTheme.dimensions
    Column(Modifier.padding(vertical = dimensions.space2), Arrangement.spacedBy(dimensions.space1)) {
        Text("Störspiel $version".trim(), style = StoerspielTheme.typography.body)
        for (line in listOf(LICENCE_AND_AUTHOR, REPOSITORY)) {
            Text(line, style = StoerspielTheme.typography.bodySmall, color = StoerspielTheme.colors.mute)
        }
    }
    var open by rememberSaveable { mutableStateOf(false) }
    PlanRow(
        title = stringResource(Res.string.settings_licences),
        meta = stringResource(Res.string.settings_licences_meta),
        onClick = { open = true },
    )
    if (open) Licences { open = false }
}

/** The list, and behind each entry the text of its licence. */
@Composable
private fun Licences(close: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    AppSheet(onDismiss = close) {
        val component = chosen?.let(SHIPPED::get)
        if (component == null) {
            SheetHeader(stringResource(Res.string.settings_licences))
            SHIPPED.forEachIndexed { index, entry ->
                PlanRow(title = entry.name, meta = entry.licence, onClick = { chosen = index })
            }
        } else {
            SheetHeader(component.name, meta = component.licence)
            val text by produceState("", component) { value = Res.readBytes(component.file).decodeToString() }
            Text(text, style = StoerspielTheme.typography.bodySmall)
            PrimaryButton(
                stringResource(Res.string.run_done),
                { chosen = null },
                Modifier.fillMaxWidth().padding(top = StoerspielTheme.dimensions.space4),
            )
        }
    }
}
