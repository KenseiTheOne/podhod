package dev.podhod.app.ui.system

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.podhod.app.R

/**
 * A yes/no question in a "System" window over a dimmed screen. When [destructive], the confirm action is drawn
 * as dangerous.
 */
@Composable
fun SystemConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    dismissLabel: String = stringResource(R.string.dialog_cancel),
    destructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ConfirmPanel(
            title = title,
            text = text,
            confirmLabel = confirmLabel,
            dismissLabel = dismissLabel,
            destructive = destructive,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

/** The window of [SystemConfirmDialog]; separate so screenshot tests can draw it in place. */
@Composable
fun ConfirmPanel(
    title: String,
    text: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = true,
) {
    val c = SystemTheme.colors
    Column(
        modifier = modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            // Opaque base: the panel's own fill is translucent, and the screen must not show through a dialog.
            .background(SystemTheme.colors.background, RoundedCornerShape(PanelRadius))
            .systemPanel()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SystemAlertHeader(title)
        Text(
            text = text,
            modifier = Modifier.fillMaxWidth(),
            style = SystemTheme.type.body,
            color = c.text,
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelButton(dismissLabel, onDismiss, color = c.text, filled = true)
            PanelButton(confirmLabel, onConfirm, color = if (destructive) c.danger else c.accentText, filled = false)
        }
    }
}

private val ButtonShape = RoundedCornerShape(PanelRadius)

/** Flat bordered button of a panel ("Изменить", "Удалить"): field fill when [filled], else transparent. */
@Composable
fun RowScope.PanelButton(text: String, onClick: () -> Unit, color: Color, filled: Boolean) {
    val c = SystemTheme.colors
    Box(
        modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = TouchTarget)
            .clip(ButtonShape)
            .background(if (filled) c.field else Color.Transparent)
            .border(1.dp, c.fieldBorder, ButtonShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = SystemTheme.type.bodyStrong, color = color, textAlign = TextAlign.Center)
    }
}

/**
 * A one-button notice in a "System" window over a dimmed screen ("Задание выполнено"). Back and a tap outside close it
 * the same way as the button: [onDismiss].
 */
@Composable
fun SystemNoticeDialog(title: String, text: String, buttonLabel: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        NoticePanel(title, text, buttonLabel, onDismiss, Modifier.padding(horizontal = 24.dp))
    }
}

/** The window of [SystemNoticeDialog]; separate so screenshot tests can draw it in place. */
@Composable
fun NoticePanel(title: String, text: String, buttonLabel: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            // Opaque base: the panel's own fill is translucent, and the screen must not show through a dialog.
            .background(SystemTheme.colors.background, RoundedCornerShape(PanelRadius))
            .systemPanel()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SystemAlertHeader(title)
        Text(
            text = text,
            modifier = Modifier.fillMaxWidth(),
            style = SystemTheme.type.body,
            color = SystemTheme.colors.text,
            textAlign = TextAlign.Center,
        )
        GlowButton(buttonLabel, onClick = onDismiss)
    }
}
