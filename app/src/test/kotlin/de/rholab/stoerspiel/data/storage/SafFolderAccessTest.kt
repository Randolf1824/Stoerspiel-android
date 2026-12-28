// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The permission for the data folder (SPEC 5.1). */
@RunWith(AndroidJUnit4::class)
class SafFolderAccessTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var root: File
    private lateinit var access: FolderAccess
    private val tree = FakeDocumentsProvider.treeUri

    private val resolver: ContentResolver
        get() = ApplicationProvider.getApplicationContext<Context>().contentResolver

    @Before
    fun setUp() {
        root = temporary.newFolder("data")
        FakeDocumentsProvider.install(root)
        access = SafFolderAccess(resolver, Dispatchers.Unconfined)
    }

    @Test
    fun aFolderIsAccessibleOnceItsPermissionIsKept() = runTest {
        assertFalse(access.isAccessible(tree))

        access.keep(tree)

        assertTrue(access.isAccessible(tree))
        val permission = resolver.persistedUriPermissions.single()
        assertTrue(permission.isReadPermission && permission.isWritePermission)
    }

    @Test
    fun releasingGivesThePermissionBack() = runTest {
        access.keep(tree)

        access.release(tree)

        assertEquals(emptyList(), resolver.persistedUriPermissions)
        assertFalse(access.isAccessible(tree))
    }

    @Test
    fun readPermissionAloneIsNotEnough() = runTest {
        resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)

        assertFalse(access.isAccessible(tree))
    }

    @Test
    fun aDeletedFolderIsNotAccessible() = runTest {
        access.keep(tree)
        assertTrue(root.deleteRecursively())

        assertFalse(access.isAccessible(tree))
    }

    @Test
    fun releasingAnUnknownFolderDoesNothing() = runTest {
        access.release(tree)
    }
}
