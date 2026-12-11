package dev.podhod.app.ui.update

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.podhod.app.R
import dev.podhod.app.update.AndroidUpdatePlatform
import dev.podhod.app.update.InstallResult
import dev.podhod.app.update.UpdateError
import dev.podhod.app.update.UpdateManager
import dev.podhod.app.update.UpdateState
import dev.podhod.app.update.UpdateStatus
import dev.podhod.app.ui.system.AlertSquare
import dev.podhod.app.ui.system.GlowButton
import dev.podhod.app.ui.system.PanelButton
import dev.podhod.app.ui.system.SystemConfirmDialog
import dev.podhod.app.ui.system.SystemTextButton
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.caps
import dev.podhod.app.ui.system.systemPanel

/** "[ СИСТЕМА ] Доступна версия X" at the top of the "Today" screen, with "ОБНОВИТЬ" and "СКРЫТЬ". */
@Composable
fun UpdateNotice(state: UpdateState, onUpdate: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val update = state.available ?: return
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Column(
        modifier = modifier
            .fillMaxWidth()
            .systemPanel()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlertSquare()
            Column(Modifier.weight(1f)) {
                Text(caps(stringResource(R.string.update_notice_title)), style = t.labelSmall, color = c.accentText)
                Text(
                    text = stringResource(R.string.update_notice_text, update.versionName),
                    modifier = Modifier.padding(top = 2.dp),
                    style = t.title,
                    color = c.text,
                )
            }
        }
        if (update.notes.isNotBlank()) {
            Text(update.notes, style = t.caption, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        (state.status as? UpdateStatus.Failed)?.let { failed ->
            Text(
                text = errorText(failed.error),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = t.caption,
                color = c.danger,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val label = when (val status = state.status) {
                is UpdateStatus.Downloading -> stringResource(R.string.update_notice_progress, status.percent)
                UpdateStatus.Installing -> stringResource(R.string.update_notice_installing)
                else -> stringResource(R.string.update_notice_install)
            }
            GlowButton(text = label, onClick = onUpdate, modifier = Modifier.weight(1f), enabled = !state.busy)
            SystemTextButton(text = stringResource(R.string.update_notice_hide), onClick = onDismiss, color = c.muted)
        }
    }
}

/** "Обновления" panel of the settings: the version, the state of the updater, and its two buttons. */
@Composable
fun UpdatesPanel(state: UpdateState, onCheck: () -> Unit, onUpdate: () -> Unit, modifier: Modifier = Modifier) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    val available = state.available
    Column(
        modifier
            .fillMaxWidth()
            .systemPanel(active = false, brackets = false)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text(stringResource(R.string.update_section_title), style = t.body.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = c.text)
            Text(stringResource(R.string.update_current, state.currentVersion), Modifier.padding(top = 2.dp), style = t.caption, color = c.muted)
        }
        val status = statusLine(state)
        if (status != null) {
            Text(
                text = status.first,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = t.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = status.second,
            )
        }
        if (state.enabled && available != null) {
            if (available.notes.isNotBlank()) {
                Text(
                    text = available.notes,
                    style = t.caption.copy(lineHeight = 13.sp * 1.45f),
                    color = c.muted,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GlowButton(
                text = stringResource(R.string.update_install, available.versionName),
                onClick = onUpdate,
                enabled = !state.busy,
            )
        }
        if (state.enabled) {
            Row { PanelButton(stringResource(R.string.update_check), onClick = { if (!state.busy) onCheck() }, color = c.text, filled = true) }
        }
    }
}

/** The status line of [UpdatesPanel] and its color, or `null` when there is nothing to say. */
@Composable
private fun statusLine(state: UpdateState): Pair<String, Color>? {
    val c = SystemTheme.colors
    if (!state.enabled) return stringResource(R.string.update_status_debug) to c.muted
    return when (val status = state.status) {
        UpdateStatus.Checking -> stringResource(R.string.update_status_checking) to c.muted
        is UpdateStatus.Downloading -> stringResource(R.string.update_status_downloading, status.percent) to c.accentText
        UpdateStatus.Installing -> stringResource(R.string.update_status_installing) to c.accentText
        is UpdateStatus.Failed -> errorText(status.error) to c.danger
        UpdateStatus.UpToDate, UpdateStatus.Idle -> when {
            state.available != null -> stringResource(R.string.update_status_available, state.available.versionName) to c.accentText
            status == UpdateStatus.UpToDate -> stringResource(R.string.update_status_up_to_date) to c.text
            else -> null
        }
    }
}

@Composable
private fun errorText(error: UpdateError): String = stringResource(
    when (error) {
        UpdateError.Network -> R.string.update_error_network
        UpdateError.Incomplete -> R.string.update_error_incomplete
        UpdateError.Signature -> R.string.update_error_signature
        UpdateError.WrongPackage -> R.string.update_error_wrong_package
        UpdateError.Storage -> R.string.update_error_storage
        UpdateError.Permission -> R.string.update_error_permission
        UpdateError.Install -> R.string.update_error_install
    },
)

/**
 * The "update" action of a screen. When Android does not yet let the app install packages, it first explains why
 * in a System dialog, opens the "install unknown apps" setting for this app, and goes on once the user is back
 * with the permission granted. Draws that dialog where it is called.
 */
@Composable
fun rememberUpdateAction(manager: UpdateManager): () -> Unit {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf(false) }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) manager.install() else manager.onPermissionDenied()
    }
    if (asking) {
        SystemConfirmDialog(
            title = stringResource(R.string.update_permission_title),
            text = stringResource(R.string.update_permission_text),
            confirmLabel = stringResource(R.string.update_permission_open),
            destructive = false,
            onConfirm = {
                asking = false
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                try {
                    settings.launch(intent)
                } catch (_: ActivityNotFoundException) {
                    manager.onPermissionDenied()
                }
            },
            onDismiss = { asking = false },
        )
    }
    return remember(manager, context) {
        { if (context.packageManager.canRequestPackageInstalls()) manager.install() else asking = true }
    }
}

/**
 * Starts the system's install confirmation once the app is in front: the installer hands it over through
 * [AndroidUpdatePlatform.confirmations], possibly while the user is elsewhere. Place once, at the root.
 */
@Composable
fun UpdateConfirmations(platform: AndroidUpdatePlatform, manager: UpdateManager) {
    val context = LocalContext.current
    val confirm by platform.confirmations.collectAsStateWithLifecycle()
    LaunchedEffect(confirm) {
        val intent = confirm ?: return@LaunchedEffect
        platform.confirmations.value = null
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            manager.onInstallResult(InstallResult.Failed)
        }
    }
}
