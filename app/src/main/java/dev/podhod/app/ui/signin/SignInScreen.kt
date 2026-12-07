package dev.podhod.app.ui.signin

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.podhod.app.R
import dev.podhod.app.data.AuthRepository
import dev.podhod.app.ui.common.appViewModel
import dev.podhod.app.ui.system.GlowButton
import dev.podhod.app.ui.system.SystemAlertHeader
import dev.podhod.app.ui.system.SystemIcons
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.caps
import dev.podhod.app.ui.system.glowing
import dev.podhod.app.ui.system.systemGlow
import dev.podhod.app.ui.system.systemPanel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SignInState(
    val busy: Boolean = false,
    @StringRes val error: Int? = null,
)

class SignInViewModel(private val auth: AuthRepository) : ViewModel() {

    private val mutableState = MutableStateFlow(SignInState())
    val state: StateFlow<SignInState> = mutableState.asStateFlow()

    /** Shows the Google account picker over [activity]. Success switches the app to the main screens by itself. */
    fun signIn(activity: Activity) {
        if (mutableState.value.busy) return
        mutableState.value = SignInState(busy = true)
        viewModelScope.launch {
            val error = auth.signIn(activity).exceptionOrNull()
            mutableState.update { SignInState(busy = false, error = error?.let(::messageOf)) }
        }
    }

    private fun messageOf(error: Throwable): Int? = when (error) {
        is GetCredentialCancellationException -> null // the user closed the picker
        is NoCredentialException -> R.string.signin_error_no_account
        else -> R.string.signin_error_generic
    }
}

/** Sign-in screen wired to [AuthRepository.signIn]. */
@Composable
fun SignInRoute() {
    val vm = appViewModel { SignInViewModel(it.authRepository) }
    val state by vm.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    SignInScreen(
        onSignIn = { activity?.let(vm::signIn) },
        busy = state.busy,
        error = state.error?.let { stringResource(it) },
    )
}

private val LogoShape = RoundedCornerShape(6.dp)

/** Logo, "[ УВЕДОМЛЕНИЕ ]" window with what the app does, and the Google button (SignInSys). */
@Composable
fun SignInScreen(onSignIn: () -> Unit, busy: Boolean, error: String?, modifier: Modifier = Modifier) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    // Scrolls only when the content does not fit (large font); otherwise the window is centered as in the prototype.
    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 36.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .systemGlow(c.buttonGlow, 6.dp)
                            .background(c.field, LogoShape)
                            .border(1.5.dp, c.accentText, LogoShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(SystemIcons.Logo, contentDescription = null, modifier = Modifier.size(40.dp), tint = c.accentText)
                    }
                    Text(
                        text = caps(stringResource(R.string.signin_title)),
                        modifier = Modifier.semantics { heading() },
                        style = t.screenTitle.copy(fontSize = 40.sp, letterSpacing = 0.18.em).glowing(),
                        color = c.text,
                    )
                }
                NoticeWindow(error)
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlowButton(
                    text = stringResource(if (busy) R.string.signin_busy else R.string.signin_button),
                    onClick = onSignIn,
                    enabled = !busy,
                    icon = SystemIcons.Person,
                    modifier = Modifier.heightIn(min = 56.dp),
                )
                Text(
                    text = stringResource(R.string.signin_note),
                    modifier = Modifier.fillMaxWidth(),
                    style = t.small.copy(lineHeight = 18.sp),
                    color = c.muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun NoticeWindow(error: String?) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .systemPanel()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SystemAlertHeader(stringResource(R.string.signin_window_title))
        Text(
            text = stringResource(R.string.signin_text),
            modifier = Modifier.fillMaxWidth(),
            style = t.body.copy(fontSize = 16.sp, lineHeight = 24.sp),
            color = c.text,
            textAlign = TextAlign.Center,
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Bullet(stringResource(R.string.signin_point_queue))
            Bullet(stringResource(R.string.signin_point_prefill))
            Bullet(stringResource(R.string.signin_point_offline))
        }
        if (error != null) {
            Text(
                text = error,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = t.bodySmall,
                color = c.danger,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Bullet(text: String) {
    val c = SystemTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(6.dp)
                .rotate(45f)
                .background(c.accentText),
        )
        Text(text, style = SystemTheme.type.bodySmall, color = c.text)
    }
}
