package com.prostatetracker.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.prostatetracker.core.designsystem.R

/**
 * Famílias tipográficas offline oficiais do Prostate Tracker empacotadas em `res/font/`.
 * Plus Jakarta Sans (display/títulos/métricas), Inter (leitura clínica) e Fira Code (unidades/códigos).
 */
val PtDisplayFontFamily: FontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
)
val PtBodyFontFamily: FontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)
val PtMonoFontFamily: FontFamily = FontFamily(
    Font(R.font.fira_code_regular, FontWeight.Normal),
    Font(R.font.fira_code_medium, FontWeight.Medium),
)

private const val TABULAR_NUMBERS_FEATURE = "tnum"

/**
 * Escala tipográfica oficial do Prostate Tracker.
 *
 * - Todos os estilos numéricos, métricos, display, labels de dados e mono aplicam
 *   obrigatoriamente `fontFeatureSettings = "tnum"` (algarismos tabulares).
 * - Todas as medidas usam `sp` para escalar até `fontScale = 2.0f` sem corte.
 */
@Immutable
data class PtTypography(
    val displayLarge: TextStyle = TextStyle(
        fontFamily = PtDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = TABULAR_NUMBERS_FEATURE,
    ),
    val headlineLarge: TextStyle = TextStyle(
        fontFamily = PtDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
    ),
    val headlineMedium: TextStyle = TextStyle(
        fontFamily = PtDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
    ),
    val titleLarge: TextStyle = TextStyle(
        fontFamily = PtDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp,
    ),
    val metricLarge: TextStyle = TextStyle(
        fontFamily = PtDisplayFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = TABULAR_NUMBERS_FEATURE,
    ),
    val metricMedium: TextStyle = TextStyle(
        fontFamily = PtDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = TABULAR_NUMBERS_FEATURE,
    ),
    val bodyLarge: TextStyle = TextStyle(
        fontFamily = PtBodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),
    val bodyMedium: TextStyle = TextStyle(
        fontFamily = PtBodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.sp,
    ),
    val bodySmall: TextStyle = TextStyle(
        fontFamily = PtBodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    val labelLarge: TextStyle = TextStyle(
        fontFamily = PtBodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    val labelMedium: TextStyle = TextStyle(
        fontFamily = PtBodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = TABULAR_NUMBERS_FEATURE,
    ),
    val labelSmall: TextStyle = TextStyle(
        fontFamily = PtBodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = TABULAR_NUMBERS_FEATURE,
    ),
    val monoSmall: TextStyle = TextStyle(
        fontFamily = PtMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = TABULAR_NUMBERS_FEATURE,
    ),
) {
    fun toMaterialTypography(): Typography = Typography(
        displayLarge = displayLarge,
        displayMedium = metricLarge,
        displaySmall = headlineLarge,
        headlineLarge = headlineLarge,
        headlineMedium = headlineMedium,
        headlineSmall = metricMedium,
        titleLarge = titleLarge,
        titleMedium = titleLarge,
        titleSmall = labelLarge,
        bodyLarge = bodyLarge,
        bodyMedium = bodyMedium,
        bodySmall = bodySmall,
        labelLarge = labelLarge,
        labelMedium = labelMedium,
        labelSmall = labelSmall,
    )
}

val DefaultPtTypography = PtTypography()

val LocalPtTypography = staticCompositionLocalOf { DefaultPtTypography }
