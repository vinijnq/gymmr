package com.gymmr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

val ChipShape = RoundedCornerShape(24.dp)

@Composable
fun Chip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false, accent: Color = Colors.White, quiet: Boolean = false, fit: Boolean = false) {
    Box(
        modifier
            .pressable(shape = ChipShape, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .background(if (selected) accent else if (quiet) Color.Transparent else Colors.Card)
            .border(1.dp, if (selected || quiet) Color.Transparent else Colors.Border, ChipShape)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .padding(horizontal = if (fit) 8.dp else 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val style = Type.Strong.copy(textAlign = TextAlign.Center, color = if (selected) Colors.Black else if (quiet) Colors.Gray else Colors.White)
        if (fit) FitText(text, style) else Text(text, style = style)
    }
}

@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.Body,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    action: ImeAction = ImeAction.Done,
    padding: PaddingValues = PaddingValues(18.dp, 14.dp),
    onDone: (() -> Unit)? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.semantics { contentDescription = hint }.background(Colors.Card, ChipShape).border(1.dp, Colors.Border, ChipShape),
        textStyle = style,
        cursorBrush = SolidColor(Colors.White),
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 5,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, keyboardType = keyboard, imeAction = action),
        keyboardActions = KeyboardActions { onDone?.invoke() },
        decorationBox = { field ->
            Box(Modifier.defaultMinSize(minHeight = 52.dp).padding(padding), Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, style = style.copy(color = Colors.Gray))
                field()
            }
        },
    )
}
