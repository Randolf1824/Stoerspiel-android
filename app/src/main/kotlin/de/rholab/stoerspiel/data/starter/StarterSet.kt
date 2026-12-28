// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.starter

import android.content.res.AssetManager
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.data.storage.Folder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ROOT = "starter"

private val KINDS = listOf(Folder.EXERCISES to DocumentKind.EXERCISE, Folder.PLANS to DocumentKind.PLAN)

/** The example exercises and plans in the assets. Like all data they pass the [SafeImporter] (SPEC 4.9, 6.9). */
class StarterSet(private val assets: AssetManager, private val dispatcher: CoroutineDispatcher = Dispatchers.IO) {
    /**
     * Exercises first, so that no plan is there before its exercises.
     *
     * @throws java.io.IOException if an asset cannot be read
     */
    suspend fun load(): List<Document> = withContext(dispatcher) {
        KINDS.flatMap { (folder, kind) ->
            val directory = "$ROOT/${folder.directory}"
            assets.list(directory).orEmpty().sorted().mapNotNull { name ->
                val result = assets.open("$directory/$name").use { SafeImporter.read(it, kind, name) }
                (result as? ImportResult.Accepted)?.document
            }
        }
    }
}
