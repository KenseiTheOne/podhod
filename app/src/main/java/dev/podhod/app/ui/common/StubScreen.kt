package dev.podhod.app.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.podhod.app.ui.system.SystemAlertHeader

/** Placeholder for a screen that is not built yet. Delete once no route uses it. */
@Composable
fun StubScreen(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp)) {
        SystemAlertHeader(title)
        content()
    }
}
