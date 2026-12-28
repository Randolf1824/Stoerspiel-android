// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector

// The tools of the diagram builder, as drawn in the design system.

val SelectIcon: ImageVector by lazy { svgIcon("Select", "M6 4l12 7-5.5 1.5L10 18z") }
val ArrowToolIcon: ImageVector by lazy { svgIcon("ArrowTool", "M5 19L19 5M11 5h8v8") }
val BinIcon: ImageVector by lazy { svgIcon("Bin", "M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13") }
val CopyIcon: ImageVector by lazy { svgIcon("Copy", "M9 9h11v11H9zM5 15H4V4h11v1") }
val InfoIcon: ImageVector by lazy { svgIcon("Info", "M12 21a9 9 0 1 0 0-18a9 9 0 0 0 0 18zM12 11v6M12 7.5v.01") }
val UndoIcon: ImageVector by lazy { svgIcon("Undo", "M9 14L4 9l5-5M4 9h10a6 6 0 0 1 0 12h-3") }
val RedoIcon: ImageVector by lazy { svgIcon("Redo", "M15 14l5-5-5-5M20 9H10a6 6 0 0 0 0 12h3") }

val StrokeToolIcon: ImageVector by lazy { svgIcon("StrokeTool", "M3 7h18v10H3zM7 12h10") }
