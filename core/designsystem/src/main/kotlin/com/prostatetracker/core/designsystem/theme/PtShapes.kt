package com.prostatetracker.core.designsystem.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Raios oficiais do Prostate Tracker (refinamento sobre os protótipos Stitch):
 * 4dp (badges), 8dp (botões/inputs/tabs), 12dp (cards/banners), 16dp (sheets/modais).
 */
object PtCornerRadius {
    val extraSmall: Dp = 4.dp
    val small: Dp = 8.dp
    val medium: Dp = 12.dp
    val large: Dp = 16.dp
}

@Immutable
data class PtShapes(
    val extraSmall: CornerBasedShape = RoundedCornerShape(PtCornerRadius.extraSmall),
    val small: CornerBasedShape = RoundedCornerShape(PtCornerRadius.small),
    val medium: CornerBasedShape = RoundedCornerShape(PtCornerRadius.medium),
    val large: CornerBasedShape = RoundedCornerShape(PtCornerRadius.large),
    val full: CornerBasedShape = CircleShape,
) {
    fun toMaterialShapes(): Shapes = Shapes(
        extraSmall = extraSmall,
        small = small,
        medium = medium,
        large = large,
        extraLarge = large,
    )
}

val DefaultPtShapes = PtShapes()

val LocalPtShapes = staticCompositionLocalOf { DefaultPtShapes }
