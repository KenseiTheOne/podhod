package dev.podhod.app.ui.system

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// Small controls shared by the programs list, the program editor and the exercise picker.

val FieldShape = RoundedCornerShape(PanelRadius)

/** Text input in the "System" field style: dark field, thin accent border, 16sp bold text. */
@Composable
fun SystemTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    description: String? = null,
    minHeight: Dp = 48.dp,
    textStyle: TextStyle = SystemTheme.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
    leading: (@Composable () -> Unit)? = null,
) {
    val c = SystemTheme.colors
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        singleLine = true,
        textStyle = textStyle.copy(color = c.text),
        cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        keyboardActions = KeyboardActions(onAny = { onImeAction() }),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = minHeight)
                    .clip(FieldShape)
                    .background(c.field)
                    .border(1.dp, c.fieldBorder, FieldShape)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leading?.invoke()
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(placeholder, style = textStyle.copy(fontWeight = FontWeight.Normal), color = c.muted, maxLines = 1)
                    }
                    inner()
                }
            }
        },
    )
}

/** Caps accent action in a dashed frame ("+ НОВАЯ ПРОГРАММА", "+ ТРЕНИРОВКА D"). */
@Composable
fun DashedButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = SystemTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(FieldShape)
            .drawBehind {
                val w = 1.dp.toPx()
                drawRoundRect(
                    color = c.fieldBorder,
                    topLeft = Offset(w / 2, w / 2),
                    size = Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(PanelRadius.toPx()),
                    style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(caps(text), style = DashedButtonText, color = c.accentText, textAlign = TextAlign.Center)
    }
}

private val DashedButtonText = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.12.em)

/** Top bar of a pushed screen: back arrow, caps title, optional trailing content. */
@Composable
fun SystemTopBar(
    title: String,
    backDescription: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val c = SystemTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(TouchTarget)
                .clip(FieldShape)
                .clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = backDescription },
            contentAlignment = Alignment.Center,
        ) {
            Icon(SystemIcons.Back, contentDescription = null, modifier = Modifier.size(24.dp), tint = c.text)
        }
        Text(
            text = caps(title),
            modifier = Modifier.weight(1f),
            style = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.14.em),
            color = c.text,
            maxLines = 1,
        )
        trailing()
    }
}
