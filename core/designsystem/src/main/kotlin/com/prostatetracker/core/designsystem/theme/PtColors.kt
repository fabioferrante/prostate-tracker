package com.prostatetracker.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Paleta semântica oficial do Prostate Tracker (1º design Google Stitch refinado).
 *
 * Política clínica e visual inegociável:
 * - Zero tokens `obsidian-*` (conceito formalmente rejeitado).
 * - Política anti-semáforo oncológico: `primary` representa dados Observados,
 *   `secondary` representa dados Derivados/Calculados, `caution` é exclusivo para
 *   avisos metodológicos/preparo (nunca gravidade oncológica), e `error` é exclusivo
 *   para falhas técnicas ou validação de entrada.
 * - Contraste WCAG 2.1 AA (>= 4.5:1 para texto normal, >= 3.0:1 para elementos gráficos)
 *   em todos os pares texto/superfície nos modos Claro e Escuro.
 */
@Immutable
data class PtColorScheme(
    val isDark: Boolean,
    val surface: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    /** Exclusivo para avisos metodológicos/preparo — NUNCA gravidade oncológica. */
    val caution: Color,
    val cautionContainer: Color,
    val onCautionContainer: Color,
    /** Exclusivo para erros técnicos (falha de sync ou validação de formulário). */
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
) {
    fun toMaterialColorScheme(): ColorScheme = if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = caution,
            onTertiary = onCautionContainer,
            tertiaryContainer = cautionContainer,
            onTertiaryContainer = onCautionContainer,
            background = surface,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceContainer,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainerLowest = surface,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHigh,
            outline = outline,
            outlineVariant = outlineVariant,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = caution,
            onTertiary = onCautionContainer,
            tertiaryContainer = cautionContainer,
            onTertiaryContainer = onCautionContainer,
            background = surface,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceContainer,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainerLowest = surface,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHigh,
            outline = outline,
            outlineVariant = outlineVariant,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
        )
    }
}

val PtLightColorScheme = PtColorScheme(
    isDark = false,
    surface = Color(0xFFF5F6FA),
    surfaceContainerLow = Color(0xFFEEF0F6),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFAF9FF),
    onSurface = Color(0xFF11131C),
    onSurfaceVariant = Color(0xFF4D5166),
    outline = Color(0xFF6B7088),
    outlineVariant = Color(0xFFE3E6F0),
    primary = Color(0xFF5236A8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFECE7FD),
    onPrimaryContainer = Color(0xFF211052),
    secondary = Color(0xFF006E63),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5F4EE),
    onSecondaryContainer = Color(0xFF00201C),
    caution = Color(0xFF8A5400),
    cautionContainer = Color(0xFFFFF4E0),
    onCautionContainer = Color(0xFF3D2400),
    error = Color(0xFFB81D24),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE5E5),
    onErrorContainer = Color(0xFF410004),
)

val PtDarkColorScheme = PtColorScheme(
    isDark = true,
    surface = Color(0xFF0D0F14),
    surfaceContainerLow = Color(0xFF141822),
    surfaceContainer = Color(0xFF191D29),
    surfaceContainerHigh = Color(0xFF212636),
    onSurface = Color(0xFFF5F4FA),
    onSurfaceVariant = Color(0xFFA5A8BC),
    outline = Color(0xFF6E738B),
    outlineVariant = Color(0xFF2A3044),
    primary = Color(0xFFB5A3FF),
    onPrimary = Color(0xFF140D2E),
    primaryContainer = Color(0xFF2B224D),
    onPrimaryContainer = Color(0xFFF3EEFF),
    secondary = Color(0xFF4AD9C8),
    onSecondary = Color(0xFF00201C),
    secondaryContainer = Color(0xFF10312E),
    onSecondaryContainer = Color(0xFFD6F5F0),
    caution = Color(0xFFF2BE63),
    cautionContainer = Color(0xFF332611),
    onCautionContainer = Color(0xFFFFE7B8),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF410002),
    errorContainer = Color(0xFF4A181B),
    onErrorContainer = Color(0xFFFFDAD6),
)

val LocalPtColors = staticCompositionLocalOf { PtLightColorScheme }

/**
 * Calcula a luminância relativa WCAG 2.1 (0.0 a 1.0) de uma cor sRGB opaca.
 */
fun Color.wcagRelativeLuminance(): Double {
    fun linearize(channel: Float): Double {
        val c = channel.toDouble()
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    val r = linearize(red)
    val g = linearize(green)
    val b = linearize(blue)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

/**
 * Calcula a razão de contraste WCAG 2.1 entre primeiro plano e fundo (1.0 a 21.0).
 */
fun wcagContrastRatio(foreground: Color, background: Color): Double {
    val l1 = foreground.wcagRelativeLuminance()
    val l2 = background.wcagRelativeLuminance()
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}
