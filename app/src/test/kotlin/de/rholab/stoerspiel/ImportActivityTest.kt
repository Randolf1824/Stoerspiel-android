// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.data.importing.Incoming
import de.rholab.stoerspiel.data.importing.SharedFile
import de.rholab.stoerspiel.data.importing.shareIntent
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class ImportActivityTest {
    private val context = ApplicationProvider.getApplicationContext<StoerspielApp>()

    @Test
    fun aSharedFileGoesToThePreview() {
        val uri = Uri.parse("content://other/plan.json")
        val bundle = File(System.getProperty("testdata.dir"), "qr/single-part.json").readBytes()
        shadowOf(context.contentResolver).registerInputStream(uri, bundle.inputStream())
        val intent = Intent(context, ImportActivity::class.java).setAction(Intent.ACTION_SEND)
            .putExtra(Intent.EXTRA_STREAM, uri)

        val activity = Robolectric.buildActivity(ImportActivity::class.java, intent).setup().get()
        // The file is read on another thread.
        repeat(500) {
            if (activity.isFinishing) return@repeat
            Thread.sleep(10)
            shadowOf(Looper.getMainLooper()).idle()
        }

        assertTrue(activity.isFinishing)
        assertIs<Incoming.Documents>(context.container.imports.state.value)
        assertEquals(MainActivity::class.java.name, shadowOf(context).nextStartedActivity.component?.className)
    }

    /** SPEC 4.9: nothing else of the app can be started from outside. */
    @Test
    fun onlyTheLauncherAndTheImportAreExported() {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or
                PackageManager.GET_PROVIDERS,
        )
        val exported = listOf(info.activities, info.services, info.receivers, info.providers)
            .flatMap { it.orEmpty().toList() }
            .filter { it.exported && it.name.startsWith("de.rholab") }
            .map { it.name.substringAfterLast('.') }

        assertEquals(setOf("MainActivity", "ImportActivity"), exported.toSet())
        assertTrue(info.providers.orEmpty().none { it.name.endsWith("FileProvider") && it.exported })
    }

    @Test
    fun theOutgoingFileIsReadableThroughTheProvider() {
        val chooser = shareIntent(context, SharedFile("abend.json", "{}".toByteArray()))
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        @Suppress("DEPRECATION")
        val uri = send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!

        assertEquals("content", uri.scheme)
        assertEquals("application/json", send.type)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertContentEquals("{}".toByteArray(), File(context.cacheDir, "share/abend.json").readBytes())
    }
}
