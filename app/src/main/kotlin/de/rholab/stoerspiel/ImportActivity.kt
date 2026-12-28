// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import de.rholab.stoerspiel.data.importing.offerFile
import kotlinx.coroutines.launch

/**
 * Takes a plan file another app shares or opens (SPEC 6.6). It shows nothing itself: it reads the file while it may
 * (the permission ends with this activity), hands the result of the `SafeImporter` on and brings the app to the front.
 */
class ImportActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = sharedUri(intent)
        val resolver: ContentResolver = contentResolver
        lifecycleScope.launch {
            if (uri != null) {
                (application as StoerspielApp).container.imports.offerFile(resolver, uri)
                startActivity(
                    Intent(this@ImportActivity, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    ),
                )
            }
            finish()
        }
    }

    private fun sharedUri(intent: Intent): Uri? = when (intent.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        else -> null
    }
}
