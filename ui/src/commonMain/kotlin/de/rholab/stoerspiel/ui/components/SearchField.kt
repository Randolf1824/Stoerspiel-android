// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.icons.SearchIcon
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/** The search above a list: 48 dp, magnifier and hint inside the field, border 1.5 dp `ink` in focus. */
@Composable
fun SearchField(value: String, hint: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = StoerspielTheme.colors
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.onFocusChanged { focused = it.isFocused }.semantics { contentDescription = hint },
        textStyle = StoerspielTheme.typography.body.copy(color = colors.ink),
        cursorBrush = SolidColor(colors.ink),
        singleLine = true,
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = StoerspielTheme.dimensions.touchMin)
                    .border(if (focused) 1.5.dp else 1.dp, if (focused) colors.ink else colors.rule, StoerspielTheme.shape)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(SearchIcon, contentDescription = null, Modifier.size(20.dp), tint = colors.mute)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(hint, style = StoerspielTheme.typography.body, color = colors.mute)
                    field()
                }
            }
        },
    )
}
