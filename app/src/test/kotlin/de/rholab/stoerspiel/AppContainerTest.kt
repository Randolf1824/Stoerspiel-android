// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

@RunWith(AndroidJUnit4::class)
class AppContainerTest {
    /** The library cleans up in the folder while the log may be exported to it; one store keeps the two apart. */
    @Test
    fun thereIsOneStorePerFolder() {
        val container = ApplicationProvider.getApplicationContext<StoerspielApp>().container
        val first = container.storeFor(Uri.parse("content://tree/a"))

        assertNotSame(first, container.storeFor(Uri.parse("content://tree/b")))
        assertSame(first, container.storeFor(Uri.parse("content://tree/a")))
    }
}
