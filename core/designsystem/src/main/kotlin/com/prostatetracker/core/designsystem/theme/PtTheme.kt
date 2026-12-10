package com.prostatetracker.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Modos de aparência suportados pela v1 (paridade total Claro, Escuro e Sistema).
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/**
 * Tema raiz do Prostate Tracker.
 * Fornece `LocalPtColors`, `LocalPtTypography`, `LocalPtShapes` e `LocalPtSpacing`,
 * além da ponte oficial para `MaterialTheme` (sem Dynamic Color de papel de parede).
 */
@Composable
fun PtTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val ptColors = if (useDark) PtDarkColorScheme else PtLightColorScheme
    val ptTypography = DefaultPtTypography
    val ptShapes = DefaultPtShapes
    val ptSpacing = DefaultPtSpacing

    CompositionLocalProvider(
        LocalPtColors provides ptColors,
        LocalPtTypography provides ptTypography,
        LocalPtShapes provides ptShapes,
        LocalPtSpacing provides ptSpacing,
    ) {
        MaterialTheme(
            colorScheme = ptColors.toMaterialColorScheme(),
            typography = ptTypography.toMaterialTypography(),
            shapes = ptShapes.toMaterialShapes(),
            content = content,
        )
    }
}

object PtTheme {
    val colors: PtColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalPtColors.current

    val typography: PtTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalPtTypography.current

    val shapes: PtShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalPtShapes.current

    val spacing: PtSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalPtSpacing.current
}
