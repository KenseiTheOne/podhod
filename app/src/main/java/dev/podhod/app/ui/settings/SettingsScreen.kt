package dev.podhod.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.podhod.app.R
import dev.podhod.app.domain.Format
import dev.podhod.app.ui.system.Exo2
import dev.podhod.app.ui.system.PanelRadius
import dev.podhod.app.ui.system.SystemConfirmDialog
import dev.podhod.app.ui.system.SystemIcons
import dev.podhod.app.ui.system.SystemLabel
import dev.podhod.app.ui.system.SystemSegmented
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.ThemeMode
import dev.podhod.app.ui.system.TouchTarget
import dev.podhod.app.ui.system.caps
import dev.podhod.app.ui.system.glowing
import dev.podhod.app.ui.system.systemGlow
import dev.podhod.app.ui.system.systemPanel

class SettingsActions(
    val onTheme: (ThemeMode) -> Unit = {},
    val onWeightStep: (Double) -> Unit = {},
    val onExport: () -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onConfirmSignOut: () -> Unit = {},
    val onDismissSignOut: () -> Unit = {},
)

private val Shape = RoundedCornerShape(PanelRadius)

/** "НАСТРОЙКИ": profile and sync, theme, weight step, export, sign-out and the version. */
@Composable
fun SettingsScreen(
    state: SettingsState,
    versionName: String,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val c = SystemTheme.colors
    BoxWithConstraints(modifier.fillMaxSize()) {
        // The footer sits at the bottom of the screen (CSS `margin-top: auto`) and scrolls with the rest when it does not fit.
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = caps(stringResource(R.string.settings_title)),
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .semantics { heading() },
                    style = SystemTheme.type.screenTitle.glowing(),
                    color = c.text,
                )
                ProfilePanel(state)
                ThemeSection(state.theme, actions.onTheme)
                WeightStepSection(state.weightStepKg, actions.onWeightStep)
                ExportPanel(state.export, actions.onExport)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .defaultMinSize(minHeight = TouchTarget)
                        .clip(Shape)
                        .clickable(role = Role.Button, onClick = actions.onSignOut),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(stringResource(R.string.settings_sign_out), style = SystemTheme.type.body.copy(fontWeight = FontWeight.Bold), color = c.danger)
                }
                Box(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.settings_version, versionName),
                    style = SystemTheme.type.label.copy(fontWeight = FontWeight.Normal, letterSpacing = 0.1.em),
                    color = c.muted,
                )
            }
        }
    }
    if (state.confirmSignOut) {
        SystemConfirmDialog(
            title = stringResource(R.string.calendar_confirm_title),
            text = stringResource(R.string.settings_sign_out_question),
            confirmLabel = stringResource(R.string.settings_sign_out_confirm),
            dismissLabel = stringResource(R.string.calendar_cancel),
            onConfirm = actions.onConfirmSignOut,
            onDismiss = actions.onDismissSignOut,
        )
    }
}

@Composable
private fun ProfilePanel(state: SettingsState) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    val user = state.user
    val name = user?.displayName?.takeIf { it.isNotBlank() }
        ?: user?.email?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.settings_profile_unknown)
    val email = user?.email?.takeIf { it.isNotBlank() && it != name }
    Column(
        Modifier
            .fillMaxWidth()
            .systemPanel()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(44.dp)
                    .systemGlow(c.iconGlow)
                    .border(1.5.dp, c.accentText, Shape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(SystemIcons.Person, contentDescription = null, modifier = Modifier.size(22.dp), tint = c.accentText)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_profile), style = t.labelSmall, color = c.accentText)
                Text(name, Modifier.padding(top = 2.dp), style = t.body.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = c.text)
                if (email != null) Text(email, style = t.caption, color = c.muted)
            }
        }
        Row(
            Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (state.pendingWrites) SystemIcons.Clock else SystemIcons.Check,
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp),
                tint = if (state.pendingWrites) c.muted else c.accentText,
            )
            Text(
                text = stringResource(if (state.pendingWrites) R.string.settings_pending else R.string.settings_synced),
                style = t.bodySmall,
                color = c.text,
            )
        }
        Text(
            text = stringResource(R.string.settings_sync_explained),
            style = t.caption.copy(lineHeight = 13.sp * 1.45f),
            color = c.muted,
        )
    }
}

@Composable
private fun ThemeSection(theme: ThemeMode, onTheme: (ThemeMode) -> Unit) {
    val modes = listOf(ThemeMode.System, ThemeMode.Dark, ThemeMode.Light)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SystemLabel(stringResource(R.string.settings_theme))
        SystemSegmented(
            options = listOf(
                stringResource(R.string.settings_theme_system),
                stringResource(R.string.settings_theme_dark),
                stringResource(R.string.settings_theme_light),
            ),
            selectedIndex = modes.indexOf(theme),
            onSelect = { onTheme(modes[it]) },
        )
    }
}

@Composable
private fun WeightStepSection(stepKg: Double, onWeightStep: (Double) -> Unit) {
    val c = SystemTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SystemLabel(stringResource(R.string.settings_weight_step))
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsViewModel.WEIGHT_STEPS.forEach { step ->
                val on = step == stepKg
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .systemGlow(if (on) c.checkGlow else null)
                        .clip(Shape)
                        .background(if (on) c.soft else c.field)
                        .border(1.dp, if (on) c.accent else c.fieldBorder, Shape)
                        .selectable(selected = on, role = Role.RadioButton, onClick = { onWeightStep(step) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.settings_weight_step_value, Format.kg(step)),
                        style = SystemTheme.type.number.copy(fontFamily = Exo2, fontSize = 16.sp),
                        color = if (on) c.accentText else c.text,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportPanel(status: ExportStatus, onExport: () -> Unit) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    val busy = status == ExportStatus.Busy
    Column(
        Modifier
            .fillMaxWidth()
            .systemPanel(active = false, brackets = false)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.settings_export_title), style = t.body.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = c.text)
        Text(stringResource(R.string.settings_export_text), style = t.caption.copy(lineHeight = 13.sp * 1.45f), color = c.muted)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(Shape)
                .background(c.field)
                .border(1.dp, c.fieldBorder, Shape)
                .clickable(enabled = !busy, role = Role.Button, onClick = onExport),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(DownloadIcon, contentDescription = null, modifier = Modifier.size(18.dp), tint = c.text)
            Text(
                text = stringResource(if (busy) R.string.settings_export_busy else R.string.settings_export_button),
                style = t.body.copy(fontWeight = FontWeight.Bold),
                color = c.text,
            )
        }
        val message = when (status) {
            ExportStatus.Done -> R.string.settings_export_done to c.accentText
            ExportStatus.Failed -> R.string.settings_export_failed to c.danger
            else -> null
        }
        if (message != null) {
            Text(
                text = stringResource(message.first),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = t.caption,
                color = message.second,
            )
        }
    }
}

/** Arrow into a tray, from the prototype's export button. */
private val DownloadIcon: ImageVector =
    ImageVector.Builder(name = "Download", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = addPathNodes("M12 4v11M7 10l5 5 5-5M5 20h14"),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()
