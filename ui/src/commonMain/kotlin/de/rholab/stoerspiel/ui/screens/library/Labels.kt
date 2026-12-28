// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.library

import androidx.compose.ui.graphics.vector.ImageVector
import de.rholab.stoerspiel.core.library.LibrarySort
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.ui.icons.AllrounderIcon
import de.rholab.stoerspiel.ui.icons.AntiIcon
import de.rholab.stoerspiel.ui.icons.AttackerIcon
import de.rholab.stoerspiel.ui.icons.DefenderIcon
import de.rholab.stoerspiel.ui.icons.DisruptorIcon
import de.rholab.stoerspiel.ui.icons.FootworkIcon
import de.rholab.stoerspiel.ui.icons.InvertedIcon
import de.rholab.stoerspiel.ui.icons.LongPipsIcon
import de.rholab.stoerspiel.ui.icons.MediumPipsIcon
import de.rholab.stoerspiel.ui.icons.ServeReturnIcon
import de.rholab.stoerspiel.ui.icons.ShortPipsIcon
import de.rholab.stoerspiel.ui.icons.TechniqueIcon
import de.rholab.stoerspiel.ui.icons.WarmupIcon
import de.rholab.stoerspiel.ui.resources.*
import org.jetbrains.compose.resources.StringResource

internal val Category.label: StringResource
    get() = when (this) {
        Category.WARMUP -> Res.string.category_warmup
        Category.FOOTWORK -> Res.string.category_footwork
        Category.TECHNIQUE -> Res.string.category_technique
        Category.SERVE_RETURN -> Res.string.category_serve_return
    }

internal val PlayStyle.label: StringResource
    get() = when (this) {
        PlayStyle.ATTACKER -> Res.string.play_style_attacker
        PlayStyle.DEFENDER -> Res.string.play_style_defender
        PlayStyle.DISRUPTOR -> Res.string.play_style_disruptor
        PlayStyle.ALLROUNDER -> Res.string.play_style_allrounder
    }

internal val Rubber.label: StringResource
    get() = when (this) {
        Rubber.INVERTED -> Res.string.rubber_inverted
        Rubber.SHORT_PIPS -> Res.string.rubber_short_pips
        Rubber.MEDIUM_PIPS -> Res.string.rubber_medium_pips
        Rubber.LONG_PIPS -> Res.string.rubber_long_pips
        Rubber.ANTI -> Res.string.rubber_anti
    }

internal val LibrarySort.label: StringResource
    get() = when (this) {
        LibrarySort.NAME -> Res.string.sort_name
        LibrarySort.CATEGORY -> Res.string.sort_category
        LibrarySort.MODIFIED -> Res.string.sort_modified
    }

internal val Category.icon: ImageVector
    get() = when (this) {
        Category.WARMUP -> WarmupIcon
        Category.FOOTWORK -> FootworkIcon
        Category.TECHNIQUE -> TechniqueIcon
        Category.SERVE_RETURN -> ServeReturnIcon
    }

internal val PlayStyle.icon: ImageVector
    get() = when (this) {
        PlayStyle.ATTACKER -> AttackerIcon
        PlayStyle.DEFENDER -> DefenderIcon
        PlayStyle.DISRUPTOR -> DisruptorIcon
        PlayStyle.ALLROUNDER -> AllrounderIcon
    }

internal val Rubber.icon: ImageVector
    get() = when (this) {
        Rubber.INVERTED -> InvertedIcon
        Rubber.SHORT_PIPS -> ShortPipsIcon
        Rubber.MEDIUM_PIPS -> MediumPipsIcon
        Rubber.LONG_PIPS -> LongPipsIcon
        Rubber.ANTI -> AntiIcon
    }
