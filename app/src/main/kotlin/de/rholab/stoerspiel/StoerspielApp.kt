// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import android.app.Application

class StoerspielApp : Application() {
    val container by lazy { AppContainer(this) }
}
