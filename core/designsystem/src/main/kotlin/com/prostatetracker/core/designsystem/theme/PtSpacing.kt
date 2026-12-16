package com.prostatetracker.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Grade rígida de 4dp e constantes estruturais de acessibilidade e motion.
 */
@Immutable
data class PtSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val base: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val minTouchTarget: Dp = 48.dp,
    val borderWidth: Dp = 1.dp,
    val focusBorderWidth: Dp = 1.5.dp,
    val dockMinHeight: Dp = 64.dp,
    val maxReadableWidth: Dp = 840.dp,
) {
    companion object {
        val MinTouchTarget: Dp = 48.dp
    }
}

object PtMotion {
    const val STATE_CHANGE_MS: Int = PtMotionTokens.CONTROL_FEEDBACK_MS
    const val SURFACE_ENTER_MS: Int = PtMotionTokens.NAVIGATION_MS
    const val SURFACE_EXIT_MS: Int = PtMotionTokens.VISIBILITY_EXIT_MS
    const val CHART_REVEAL_MS: Int = PtMotionTokens.CARD_CONTENT_MS
    const val SKELETON_PULSE_MS: Int = PtMotionTokens.SKELETON_PULSE_MS
    const val CHART_LAST_POINT_PULSE_MS: Int = PtMotionTokens.CHART_LAST_POINT_PULSE_MS
}

val DefaultPtSpacing = PtSpacing()

val LocalPtSpacing = staticCompositionLocalOf { DefaultPtSpacing }
