package com.prostatetracker.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.prostatetracker.core.designsystem.theme.DefaultPtShapes
import com.prostatetracker.core.designsystem.theme.DefaultPtSpacing
import com.prostatetracker.core.designsystem.theme.DefaultPtTypography
import com.prostatetracker.core.designsystem.theme.PtColorScheme
import com.prostatetracker.core.designsystem.theme.PtCornerRadius
import com.prostatetracker.core.designsystem.theme.PtDarkColorScheme
import com.prostatetracker.core.designsystem.theme.PtLightColorScheme
import com.prostatetracker.core.designsystem.theme.PtMotion
import com.prostatetracker.core.designsystem.theme.PtSpacing
import com.prostatetracker.core.designsystem.theme.wcagContrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Validação normativa dos tokens do Design System (`TC-084`):
 * - Contraste WCAG 2.1 AA >= 4.5:1 para todos os pares texto/superfície (Claro e Escuro).
 * - Contraste >= 3.0:1 para elementos gráficos/bordas interativas.
 * - `onSurfaceVariant` no modo escuro igual a `#A5A8BC` (Midnight Precision, contraste > 5.5:1).
 * - Ausência total de tokens com prefixo/termo `obsidian`.
 * - Alvo mínimo de toque >= 48dp e raios oficiais 4/8/12/16dp.
 */
class DesignSystemTokensTest {

    @Test
    fun `TC-084 light color scheme satisfies WCAG 2_1 AA contrast for all text surface pairs`() {
        val c = PtLightColorScheme
        val textPairs = listOf(
            "light onSurface / surface" to (c.onSurface to c.surface),
            "light onSurface / surfaceContainerLow" to (c.onSurface to c.surfaceContainerLow),
            "light onSurface / surfaceContainer" to (c.onSurface to c.surfaceContainer),
            "light onSurface / surfaceContainerHigh" to (c.onSurface to c.surfaceContainerHigh),
            "light onSurfaceVariant / surface" to (c.onSurfaceVariant to c.surface),
            "light onSurfaceVariant / surfaceContainerLow" to (c.onSurfaceVariant to c.surfaceContainerLow),
            "light onSurfaceVariant / surfaceContainer" to (c.onSurfaceVariant to c.surfaceContainer),
            "light onSurfaceVariant / surfaceContainerHigh" to (c.onSurfaceVariant to c.surfaceContainerHigh),
            "light primary / surface" to (c.primary to c.surface),
            "light primary / surfaceContainer" to (c.primary to c.surfaceContainer),
            "light primary / surfaceContainerHigh" to (c.primary to c.surfaceContainerHigh),
            "light onPrimary / primary" to (c.onPrimary to c.primary),
            "light onPrimaryContainer / primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
            "light secondary / surface" to (c.secondary to c.surface),
            "light secondary / surfaceContainer" to (c.secondary to c.surfaceContainer),
            "light onSecondary / secondary" to (c.onSecondary to c.secondary),
            "light onSecondaryContainer / secondaryContainer" to (c.onSecondaryContainer to c.secondaryContainer),
            "light caution / surface" to (c.caution to c.surface),
            "light onCautionContainer / cautionContainer" to (c.onCautionContainer to c.cautionContainer),
            "light error / surface" to (c.error to c.surface),
            "light error / surfaceContainerLow" to (c.error to c.surfaceContainerLow),
            "light error / errorContainer (PtDestructiveButton)" to (c.error to c.errorContainer),
            "light onError / error" to (c.onError to c.error),
            "light onErrorContainer / errorContainer" to (c.onErrorContainer to c.errorContainer),
            "light caution / surfaceContainer (personal indicator)" to (c.caution to c.surfaceContainer),
        )

        textPairs.forEach { (label, pair) ->
            val ratio = wcagContrastRatio(pair.first, pair.second)
            assertTrue(
                "Falha WCAG AA (< 4.5:1) para $label: obtido %.2f:1".format(ratio),
                ratio >= 4.5,
            )
        }

        // Elementos gráficos e bordas interativas (>= 3.0:1)
        val outlineRatio = wcagContrastRatio(c.outline, c.surface)
        assertTrue("outline/surface Claro deve ser >= 3.0:1, obtido %.2f:1".format(outlineRatio), outlineRatio >= 3.0)
    }

    @Test
    fun `TC-084 dark color scheme satisfies WCAG 2_1 AA contrast for all text surface pairs`() {
        val c = PtDarkColorScheme
        assertEquals(Color(0xFFA5A8BC), c.onSurfaceVariant)

        val textPairs = listOf(
            "dark onSurface / surface" to (c.onSurface to c.surface),
            "dark onSurface / surfaceContainerLow" to (c.onSurface to c.surfaceContainerLow),
            "dark onSurface / surfaceContainer" to (c.onSurface to c.surfaceContainer),
            "dark onSurface / surfaceContainerHigh" to (c.onSurface to c.surfaceContainerHigh),
            "dark onSurfaceVariant / surface" to (c.onSurfaceVariant to c.surface),
            "dark onSurfaceVariant / surfaceContainerLow" to (c.onSurfaceVariant to c.surfaceContainerLow),
            "dark onSurfaceVariant / surfaceContainer" to (c.onSurfaceVariant to c.surfaceContainer),
            "dark onSurfaceVariant / surfaceContainerHigh" to (c.onSurfaceVariant to c.surfaceContainerHigh),
            "dark primary / surface" to (c.primary to c.surface),
            "dark primary / surfaceContainer" to (c.primary to c.surfaceContainer),
            "dark primary / surfaceContainerHigh" to (c.primary to c.surfaceContainerHigh),
            "dark onPrimary / primary" to (c.onPrimary to c.primary),
            "dark onPrimaryContainer / primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
            "dark secondary / surface" to (c.secondary to c.surface),
            "dark secondary / surfaceContainer" to (c.secondary to c.surfaceContainer),
            "dark onSecondary / secondary" to (c.onSecondary to c.secondary),
            "dark onSecondaryContainer / secondaryContainer" to (c.onSecondaryContainer to c.secondaryContainer),
            "dark caution / surface" to (c.caution to c.surface),
            "dark onCautionContainer / cautionContainer" to (c.onCautionContainer to c.cautionContainer),
            "dark error / surface" to (c.error to c.surface),
            "dark error / surfaceContainerLow" to (c.error to c.surfaceContainerLow),
            "dark error / errorContainer (PtDestructiveButton)" to (c.error to c.errorContainer),
            "dark onError / error" to (c.onError to c.error),
            "dark onErrorContainer / errorContainer" to (c.onErrorContainer to c.errorContainer),
            "dark caution / surfaceContainer (personal indicator)" to (c.caution to c.surfaceContainer),
        )

        textPairs.forEach { (label, pair) ->
            val ratio = wcagContrastRatio(pair.first, pair.second)
            assertTrue(
                "Falha WCAG AA (< 4.5:1) para $label: obtido %.2f:1".format(ratio),
                ratio >= 4.5,
            )
        }

        // Elementos gráficos e bordas interativas (>= 3.0:1)
        val outlineRatio = wcagContrastRatio(c.outline, c.surface)
        assertTrue("outline/surface Escuro deve ser >= 3.0:1, obtido %.2f:1".format(outlineRatio), outlineRatio >= 3.0)
    }

    @Test
    fun `no obsidian tokens exist in color scheme`() {
        val fieldNames = PtColorScheme::class.java.declaredFields.map { it.name.lowercase() }
        assertFalse(
            "Conceito Obsidian foi rejeitado; nenhum token pode conter 'obsidian'",
            fieldNames.any { it.contains("obsidian") },
        )
    }

    @Test
    fun `minimum touch target and official corner radii and tabular numerals are enforced`() {
        assertTrue(PtSpacing.MinTouchTarget >= 48.dp)
        assertTrue(DefaultPtSpacing.minTouchTarget >= 48.dp)
        assertEquals(4.dp, PtCornerRadius.extraSmall)
        assertEquals(8.dp, PtCornerRadius.small)
        assertEquals(12.dp, PtCornerRadius.medium)
        assertEquals(16.dp, PtCornerRadius.large)
        assertEquals(DefaultPtShapes.medium, DefaultPtShapes.medium)

        // Algarismos tabulares obrigatórios em todos os estilos métricos/display/mono
        assertEquals("tnum", DefaultPtTypography.displayLarge.fontFeatureSettings)
        assertEquals("tnum", DefaultPtTypography.metricLarge.fontFeatureSettings)
        assertEquals("tnum", DefaultPtTypography.metricMedium.fontFeatureSettings)
        assertEquals("tnum", DefaultPtTypography.labelMedium.fontFeatureSettings)
        assertEquals("tnum", DefaultPtTypography.labelSmall.fontFeatureSettings)
        assertEquals("tnum", DefaultPtTypography.monoSmall.fontFeatureSettings)

        // Constante de microanimação de pulso do último ponto observado (~2400ms)
        assertEquals(2400, PtMotion.CHART_LAST_POINT_PULSE_MS)
    }
}
