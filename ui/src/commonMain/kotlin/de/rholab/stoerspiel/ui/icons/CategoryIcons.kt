// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector

// Own line icons in the style of the design system, for the categories, play styles and rubbers (SPEC 3).

val WarmupIcon: ImageVector by lazy {
    svgIcon("Warmup", "M12 3c1 4 6 6 6 11a6 6 0 0 1-12 0c0-3 2-4 3-6c1 2 2 2 2 2c1-2 0-5 1-7z")
}
val FootworkIcon: ImageVector by lazy {
    svgIcon(
        "Footwork",
        "M7 3c2 0 3 2 3 5s-1 5-3 5s-3-2-3-5s1-5 3-5zM5 16h4a2 2 0 0 1-4 0z" +
            "M17 7c2 0 3 2 3 5s-1 5-3 5s-3-2-3-5s1-5 3-5zM15 20h4a2 2 0 0 1-4 0z",
    )
}

/** A bat with its handle and collar, and a ball. */
val TechniqueIcon: ImageVector by lazy {
    svgIcon(
        "Technique",
        "M14 2.5a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13zM8 11.5L3.5 16a2 2 0 0 0 0 2.8l1.7 1.7a2 2 0 0 0 2.8 0" +
            "L12.5 16zM19 17a2 2 0 1 0 0 4a2 2 0 1 0 0-4z",
    )
}
val ServeReturnIcon: ImageVector by lazy {
    svgIcon("ServeReturn", "M4 8h15M15 4l4 4-4 4M20 16H5M9 12l-4 4 4 4")
}

val AttackerIcon: ImageVector by lazy { svgIcon("Attacker", "M13 3L5 14h6l-1 7l8-11h-6z") }
val DefenderIcon: ImageVector by lazy { svgIcon("Defender", "M12 3l8 3v6c0 5-4 8-8 9c-4-1-8-4-8-9V6z") }
val DisruptorIcon: ImageVector by lazy { svgIcon("Disruptor", "M3 15l4-7l5 10l5-12l4 8") }
val AllrounderIcon: ImageVector by lazy {
    svgIcon("Allrounder", "M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16zM12 4v16M4 12h16")
}

// The rubbers are seen from the side: the wood below, the sheet with its pips above it.
val InvertedIcon: ImageVector by lazy {
    svgIcon("Inverted", "M3 19h18M3 9h18M5 9v6h3V9M10.5 9v6h3V9M16 9v6h3V9")
}
val ShortPipsIcon: ImageVector by lazy { svgIcon("ShortPips", "M3 19h18M3 16h18M6 16v-3M10 16v-3M14 16v-3M18 16v-3") }
val MediumPipsIcon: ImageVector by lazy {
    svgIcon("MediumPips", "M3 19h18M3 16h18M6 16v-7M10 16v-7M14 16v-7M18 16v-7")
}
val LongPipsIcon: ImageVector by lazy { svgIcon("LongPips", "M3 19h18M3 16h18M6 16V4M10 16V4M14 16V4M18 16V4") }
val AntiIcon: ImageVector by lazy { svgIcon("Anti", "M3 19h18M3 9h18v6H3zM7 15l4-6M13 15l4-6") }
