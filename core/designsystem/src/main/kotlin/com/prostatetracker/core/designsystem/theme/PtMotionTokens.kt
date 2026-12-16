package com.prostatetracker.core.designsystem.theme

import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Camada centralizada de tokens de movimento do Prostate Tracker.
 *
 * Princípios:
 * - Durações curtas (140–220 ms), sem bounce ou overshoot perceptível.
 * - Respeita integralmente `ANIMATOR_DURATION_SCALE == 0f` (movimento reduzido / animações desativadas).
 * - Sem números mágicos espalhados nas telas.
 */
object PtMotionTokens {
    // Durações padronizadas (ms)
    const val CONTROL_FEEDBACK_MS: Int = 140
    const val SELECTION_MS: Int = 170
    const val CARD_CONTENT_MS: Int = 200
    const val VISIBILITY_ENTER_MS: Int = 200
    const val VISIBILITY_EXIT_MS: Int = 180
    const val NAVIGATION_MS: Int = 220
    const val NAVIGATION_TAB_MS: Int = 200

    // Animações contínuas específicas já homologadas (desligadas automaticamente em movimento reduzido)
    const val SKELETON_PULSE_MS: Int = 900
    const val CHART_LAST_POINT_PULSE_MS: Int = 2400

    // Curvas de aceleração/desaceleração suaves (sem overshoot)
    val StandardEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val EnterEasing: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val ExitEasing: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    // Fator discreto de deslocamento horizontal para transições de detalhe (4% da largura)
    private const val NAV_SLIDE_FRACTION: Int = 25

    fun controlColorSpec(reducedMotion: Boolean): FiniteAnimationSpec<Color> =
        if (reducedMotion) snap() else tween(durationMillis = CONTROL_FEEDBACK_MS, easing = StandardEasing)

    fun selectionColorSpec(reducedMotion: Boolean): FiniteAnimationSpec<Color> =
        if (reducedMotion) snap() else tween(durationMillis = SELECTION_MS, easing = StandardEasing)

    fun selectionFloatSpec(reducedMotion: Boolean): FiniteAnimationSpec<Float> =
        if (reducedMotion) snap() else tween(durationMillis = SELECTION_MS, easing = StandardEasing)

    fun cardFloatSpec(reducedMotion: Boolean): FiniteAnimationSpec<Float> =
        if (reducedMotion) snap() else tween(durationMillis = CARD_CONTENT_MS, easing = StandardEasing)

    fun cardSizeSpec(reducedMotion: Boolean): FiniteAnimationSpec<IntSize> =
        if (reducedMotion) snap() else tween(durationMillis = CARD_CONTENT_MS, easing = StandardEasing)

    fun expandFadeEnter(reducedMotion: Boolean): EnterTransition =
        if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(animationSpec = tween(durationMillis = VISIBILITY_ENTER_MS, easing = EnterEasing)) +
                expandVertically(
                    animationSpec = tween(durationMillis = VISIBILITY_ENTER_MS, easing = StandardEasing),
                    expandFrom = Alignment.Top,
                )
        }

    fun shrinkFadeExit(reducedMotion: Boolean): ExitTransition =
        if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(animationSpec = tween(durationMillis = VISIBILITY_EXIT_MS, easing = ExitEasing)) +
                shrinkVertically(
                    animationSpec = tween(durationMillis = VISIBILITY_EXIT_MS, easing = StandardEasing),
                    shrinkTowards = Alignment.Top,
                )
        }

    fun fadeEnter(reducedMotion: Boolean): EnterTransition =
        if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(animationSpec = tween(durationMillis = VISIBILITY_ENTER_MS, easing = EnterEasing))
        }

    fun fadeExit(reducedMotion: Boolean): ExitTransition =
        if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(animationSpec = tween(durationMillis = VISIBILITY_EXIT_MS, easing = ExitEasing))
        }

    fun navTabEnter(reducedMotion: Boolean): EnterTransition =
        if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(animationSpec = tween(durationMillis = NAVIGATION_TAB_MS, easing = StandardEasing))
        }

    fun navTabExit(reducedMotion: Boolean): ExitTransition =
        if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(animationSpec = tween(durationMillis = NAVIGATION_TAB_MS, easing = StandardEasing))
        }

    fun navDetailEnter(reducedMotion: Boolean): EnterTransition =
        if (reducedMotion) {
            EnterTransition.None
        } else {
            val slideSpec: FiniteAnimationSpec<IntOffset> = tween(
                durationMillis = NAVIGATION_MS,
                easing = StandardEasing,
            )
            fadeIn(animationSpec = tween(durationMillis = NAVIGATION_MS, easing = EnterEasing)) +
                slideInHorizontally(animationSpec = slideSpec) { fullWidth -> fullWidth / NAV_SLIDE_FRACTION }
        }

    fun navDetailExit(reducedMotion: Boolean): ExitTransition =
        if (reducedMotion) {
            ExitTransition.None
        } else {
            val slideSpec: FiniteAnimationSpec<IntOffset> = tween(
                durationMillis = NAVIGATION_MS,
                easing = StandardEasing,
            )
            fadeOut(animationSpec = tween(durationMillis = NAVIGATION_MS, easing = ExitEasing)) +
                slideOutHorizontally(animationSpec = slideSpec) { fullWidth -> -fullWidth / NAV_SLIDE_FRACTION }
        }

    fun navDetailPopEnter(reducedMotion: Boolean): EnterTransition =
        if (reducedMotion) {
            EnterTransition.None
        } else {
            val slideSpec: FiniteAnimationSpec<IntOffset> = tween(
                durationMillis = NAVIGATION_MS,
                easing = StandardEasing,
            )
            fadeIn(animationSpec = tween(durationMillis = NAVIGATION_MS, easing = EnterEasing)) +
                slideInHorizontally(animationSpec = slideSpec) { fullWidth -> -fullWidth / NAV_SLIDE_FRACTION }
        }

    fun navDetailPopExit(reducedMotion: Boolean): ExitTransition =
        if (reducedMotion) {
            ExitTransition.None
        } else {
            val slideSpec: FiniteAnimationSpec<IntOffset> = tween(
                durationMillis = NAVIGATION_MS,
                easing = StandardEasing,
            )
            fadeOut(animationSpec = tween(durationMillis = NAVIGATION_MS, easing = ExitEasing)) +
                slideOutHorizontally(animationSpec = slideSpec) { fullWidth -> fullWidth / NAV_SLIDE_FRACTION }
        }
}

/**
 * Resolve se o dispositivo está com animações desativadas (`ANIMATOR_DURATION_SCALE == 0f`).
 * Permite sobrescrita explícita em testes instrumentados.
 */
@Composable
fun rememberReducedMotion(reducedMotionOverride: Boolean? = null): Boolean {
    if (reducedMotionOverride != null) return reducedMotionOverride
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        scale == 0f
    }
}
