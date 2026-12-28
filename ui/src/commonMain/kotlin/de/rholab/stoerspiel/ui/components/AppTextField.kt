// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Eingabefeld of the design system: the label stands above the field, the border is a hairline and 1.5 dp `ink` in
 * focus or on an error. [modifier] belongs to the field itself, so that a test tag finds the text field.
 */
@Composable
fun AppTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    placeholder: String? = null,
    error: Boolean = false,
) {
    val colors = StoerspielTheme.colors
    var focused by remember { mutableStateOf(false) }
    val invalid = stringResource(Res.string.field_invalid)
    Column(Modifier.fillMaxWidth()) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                .semantics { if (error) error(invalid) },
            textStyle = StoerspielTheme.typography.body.copy(color = colors.ink),
            cursorBrush = SolidColor(colors.ink),
            singleLine = singleLine,
            minLines = minLines,
            decorationBox = { field ->
                val marked = focused || error
                // The label is drawn as part of the field, so that a screen reader reads both together.
                Column {
                    Text(
                        label.uppercase(),
                        Modifier.padding(bottom = StoerspielTheme.dimensions.space2),
                        style = StoerspielTheme.typography.label,
                        color = colors.mute,
                    )
                    Box(
                        Modifier.fillMaxWidth()
                            .heightIn(min = if (minLines > 1) MULTILINE_HEIGHT else FIELD_HEIGHT)
                            .border(
                                if (marked) 1.5.dp else 1.dp,
                                if (marked) colors.ink else colors.rule,
                                StoerspielTheme.shape,
                            )
                            .padding(horizontal = StoerspielTheme.dimensions.space4, vertical = 14.dp),
                        contentAlignment = if (minLines > 1) Alignment.TopStart else Alignment.CenterStart,
                    ) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(placeholder, style = StoerspielTheme.typography.body, color = colors.mute)
                        }
                        field()
                    }
                }
            },
        )
    }
}

private val FIELD_HEIGHT = 52.dp
private val MULTILINE_HEIGHT = 104.dp
