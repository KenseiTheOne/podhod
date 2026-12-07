package dev.podhod.app.ui.system

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle

/** Theme choice; [key] is the value stored in [dev.podhod.app.data.SettingsStore.themeMode]. */
enum class ThemeMode(val key: String) {
    System("system"),
    Dark("dark"),
    Light("light"),
    ;

    companion object {
        /** Unknown or missing keys fall back to the default dark theme. */
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: Dark
    }
}

/** Applies the "System" style: tokens, type and a Material 3 scheme built from the same tokens. */
@Composable
fun SystemTheme(mode: ThemeMode = ThemeMode.Dark, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
    }
    val colors = if (dark) DarkSystemColors else LightSystemColors
    val typography = remember { SystemTypography() }
    val scheme = remember(colors) { colors.toColorScheme() }
    val materialTypography = remember(typography) { typography.toMaterial() }
    CompositionLocalProvider(
        LocalSystemColors provides colors,
        LocalSystemTypography provides typography,
    ) {
        MaterialTheme(colorScheme = scheme, typography = materialTypography) {
            CompositionLocalProvider(LocalContentColor provides colors.text, content = content)
        }
    }
}

/** Shortcuts for the current tokens, in the manner of `MaterialTheme.colorScheme`. */
object SystemTheme {
    val colors: SystemColors
        @Composable @ReadOnlyComposable get() = LocalSystemColors.current
    val type: SystemTypography
        @Composable @ReadOnlyComposable get() = LocalSystemTypography.current
}

private fun SystemColors.toColorScheme() = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = soft.compositeOver(background),
        onPrimaryContainer = accentText,
        secondary = accentText,
        onSecondary = onAccent,
        tertiary = corner,
        background = background,
        onBackground = text,
        surface = panelBottom.compositeOver(background),
        onSurface = text,
        surfaceVariant = panelTop.compositeOver(background),
        onSurfaceVariant = muted,
        surfaceContainer = panelBottom.compositeOver(background),
        surfaceContainerHigh = panelTop.compositeOver(background),
        surfaceContainerLow = bar.compositeOver(background),
        outline = panelBorder.compositeOver(background),
        outlineVariant = fieldBorder.compositeOver(background),
        error = danger,
        onError = onAccent,
        scrim = Color.Black.copy(alpha = 0.6f),
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = soft.compositeOver(background),
        onPrimaryContainer = accentText,
        secondary = accentText,
        onSecondary = onAccent,
        tertiary = corner,
        background = background,
        onBackground = text,
        surface = panelTop.compositeOver(background),
        onSurface = text,
        surfaceVariant = panelBottom.compositeOver(background),
        onSurfaceVariant = muted,
        surfaceContainer = panelBottom.compositeOver(background),
        surfaceContainerHigh = panelTop.compositeOver(background),
        surfaceContainerLow = background,
        outline = panelBorder.compositeOver(background),
        outlineVariant = fieldBorder.compositeOver(background),
        error = danger,
        onError = onAccent,
        scrim = Color.Black.copy(alpha = 0.4f),
    )
}

private fun SystemTypography.toMaterial(): Typography {
    val base = Typography()
    fun TextStyle.exo() = merge(TextStyle(fontFamily = Exo2))
    return base.copy(
        displayLarge = base.displayLarge.exo(),
        displayMedium = base.displayMedium.exo(),
        displaySmall = base.displaySmall.exo(),
        headlineLarge = base.headlineLarge.exo(),
        headlineMedium = screenTitle,
        headlineSmall = heading,
        titleLarge = headingSmall,
        titleMedium = title,
        titleSmall = bodyStrong,
        bodyLarge = body,
        bodyMedium = bodySmall,
        bodySmall = caption,
        labelLarge = textButton,
        labelMedium = label,
        labelSmall = labelSmall,
    )
}
