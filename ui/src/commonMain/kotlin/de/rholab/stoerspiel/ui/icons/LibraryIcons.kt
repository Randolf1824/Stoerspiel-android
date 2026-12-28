// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

// Line icons of the design system, taken over as SVG paths on the 24 dp grid.
internal fun svgIcon(name: String, pathData: String): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).addPath(
    pathData = addPathNodes(pathData),
    stroke = SolidColor(Color.Black),
    strokeLineWidth = 1.6f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
).build()

val GripIcon: ImageVector by lazy { svgIcon("Grip", "M9 6v.01M15 6v.01M9 12v.01M15 12v.01M9 18v.01M15 18v.01") }
val PencilIcon: ImageVector by lazy { svgIcon("Pencil", "M4 20l1-4L16.5 4.5l3 3L8 19zM14 7l3 3") }
val ShareIcon: ImageVector by lazy { svgIcon("Share", "M12 15V3M8 7l4-4 4 4M5 12v8h14v-8") }
val ChevronLeftIcon: ImageVector by lazy { svgIcon("ChevronLeft", "M15 5l-7 7 7 7") }
val ChevronRightIcon: ImageVector by lazy { svgIcon("ChevronRight", "M9 5l7 7-7 7") }
val ReceiveIcon: ImageVector by lazy { svgIcon("Receive", "M12 3v12M8 11l4 4 4-4M4 20h16") }
val ExportIcon: ImageVector by lazy { svgIcon("Export", "M12 4v11M8 11l4 4 4-4M5 20h14") }
val ImportIcon: ImageVector by lazy { svgIcon("Import", "M12 15V4M8 8l4-4 4 4M5 20h14") }
val MoreIcon: ImageVector by lazy { svgIcon("More", "M12 5.5v.01M12 12v.01M12 18.5v.01") }
val PlusIcon: ImageVector by lazy { svgIcon("Plus", "M5 12h14M12 5v14") }
val SearchIcon: ImageVector by lazy { svgIcon("Search", "M11 18a7 7 0 1 0 0-14a7 7 0 1 0 0 14zM20 20l-4-4") }
val FilterIcon: ImageVector by lazy { svgIcon("Filter", "M4 6h16M7 12h10M10 18h4") }
val CloseIcon: ImageVector by lazy { svgIcon("Close", "M6 6l12 12M18 6L6 18") }
val SortIcon: ImageVector by lazy { svgIcon("Sort", "M7 4v16M3 16l4 4 4-4M17 20V4M13 8l4-4 4 4") }
