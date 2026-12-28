// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.XmlResourceParser
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser
import kotlin.test.assertEquals

/** What the merged manifest asks for and opens to others (SPEC 4.9, §7). */
@RunWith(AndroidJUnit4::class)
class ManifestTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun theAppHasItsOwnIcon() {
        assertEquals(R.mipmap.ic_launcher, context.applicationInfo.icon)
    }

    @Test
    fun onlyTheAllowedPermissions() {
        val asked = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
            // AndroidX guards its own receivers with a permission of the app itself.
            .filterNot { it.startsWith(context.packageName) }
            .map { it.removePrefix("android.permission.") }

        assertEquals(
            setOf("CAMERA", "POST_NOTIFICATIONS", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_MEDIA_PLAYBACK",
                "WAKE_LOCK"),
            asked.toSet(),
        )
    }

    /** SPEC §7: the log with the names of partners leaves the device only as an export. */
    @Test
    fun nothingGoesIntoABackup() {
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)

        val manifest = context.assets.openXmlResourceParser("AndroidManifest.xml")
        val android = "http://schemas.android.com/apk/res/android"
        manifest.use {
            it.elements().first { name -> name == "application" }
            assertEquals(R.xml.data_extraction_rules, it.getAttributeResourceValue(android, "dataExtractionRules", 0))
            assertEquals(false, it.getAttributeBooleanValue(android, "fullBackupContent", true))
        }
    }

    /** From Android 12 on, a transfer to another device ignores allowBackup; a missing rule means "everything". */
    @Test
    fun everyKindOfDataIsExcludedFromCloudAndTransfer() {
        val excluded = mutableMapOf<String, Set<String>>()
        var section = ""
        context.resources.getXml(R.xml.data_extraction_rules).use { xml ->
            for (name in xml.elements()) {
                when (name) {
                    "cloud-backup", "device-transfer" -> section = name
                    "exclude" -> {
                        assertEquals(".", xml.getAttributeValue(null, "path"))
                        excluded[section] = excluded[section].orEmpty() + xml.getAttributeValue(null, "domain")
                    }
                    "include" -> error("nothing may be included")
                }
            }
        }

        val all = setOf("root", "file", "database", "sharedpref", "external", "device_root", "device_file",
            "device_database", "device_sharedpref")
        assertEquals(mapOf("cloud-backup" to all, "device-transfer" to all), excluded)
    }

    /** The names of the elements; the parser stands at the one last given. */
    private fun XmlResourceParser.elements(): Sequence<String> = sequence {
        while (true) {
            when (next()) {
                XmlPullParser.START_TAG -> yield(name)
                XmlPullParser.END_DOCUMENT -> return@sequence
            }
        }
    }
}
