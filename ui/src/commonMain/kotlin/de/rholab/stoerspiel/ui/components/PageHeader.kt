// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import de.rholab.stoerspiel.ui.resources.Res
import de.rholab.stoerspiel.ui.resources.editor_back
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The heading of a page with "Back" at the top right, level with it (design-projekt.md). Where a word of the heading
 * would not fit beside the button, which large type brings about, the button keeps its place on a line of its own and
 * the heading follows below.
 */
@Composable
fun PageHeader(title: String, onBack: () -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val style = StoerspielTheme.typography.title
    val measurer = rememberTextMeasurer()
    val heading = @Composable {
        // One line per word at most: a word that would be broken makes the heading smaller instead.
        Text(
            title,
            Modifier.asHeading(),
            style = style,
            maxLines = title.count { it == ' ' } + 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = style.fontSize),
        )
    }
    val back = @Composable { BackButton(stringResource(Res.string.editor_back), onBack) }
    Layout(listOf(heading, back), Modifier.fillMaxWidth()) { (headings, backs), constraints ->
        val start = dimensions.space6.roundToPx()
        val end = dimensions.space4.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val button = backs.single().measure(loose)
        val width = constraints.maxWidth
        val beside = width - start - end - dimensions.space2.roundToPx() - button.width
        val longestWord = title.split(' ').maxOf { measurer.measure(it, style, softWrap = false).size.width }
        if (longestWord <= beside) {
            val text = headings.single().measure(loose.copy(maxWidth = beside))
            val height = maxOf(text.height, button.height)
            layout(width, height) {
                text.placeRelative(start, (height - text.height) / 2)
                button.placeRelative(width - end - button.width, (height - button.height) / 2)
            }
        } else {
            val text = headings.single().measure(loose.copy(maxWidth = width - 2 * start))
            layout(width, button.height + text.height) {
                button.placeRelative(width - end - button.width, 0)
                text.placeRelative(start, button.height)
            }
        }
    }
}
