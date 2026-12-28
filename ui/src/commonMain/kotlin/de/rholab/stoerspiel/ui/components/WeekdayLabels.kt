// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.ui.resources.*
import org.jetbrains.compose.resources.StringResource

internal val Weekday.label: StringResource
    get() = when (this) {
        Weekday.MON -> Res.string.weekday_mon
        Weekday.TUE -> Res.string.weekday_tue
        Weekday.WED -> Res.string.weekday_wed
        Weekday.THU -> Res.string.weekday_thu
        Weekday.FRI -> Res.string.weekday_fri
        Weekday.SAT -> Res.string.weekday_sat
        Weekday.SUN -> Res.string.weekday_sun
    }

internal val Weekday.shortLabel: StringResource
    get() = when (this) {
        Weekday.MON -> Res.string.weekday_short_mon
        Weekday.TUE -> Res.string.weekday_short_tue
        Weekday.WED -> Res.string.weekday_short_wed
        Weekday.THU -> Res.string.weekday_short_thu
        Weekday.FRI -> Res.string.weekday_short_fri
        Weekday.SAT -> Res.string.weekday_short_sat
        Weekday.SUN -> Res.string.weekday_short_sun
    }
