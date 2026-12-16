package com.prostatetracker.core.designsystem.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PtMotionTokensTest {

    @Test
    fun `all interactive motion durations respect global standard bounds`() {
        assertTrue(PtMotionTokens.CONTROL_FEEDBACK_MS in 100..150)
        assertTrue(PtMotionTokens.SELECTION_MS in 150..200)
        assertTrue(PtMotionTokens.CARD_CONTENT_MS in 180..220)
        assertTrue(PtMotionTokens.VISIBILITY_ENTER_MS in 180..220)
        assertTrue(PtMotionTokens.VISIBILITY_EXIT_MS in 180..220)
        assertTrue(PtMotionTokens.NAVIGATION_TAB_MS in 200..250)
        assertTrue(PtMotionTokens.NAVIGATION_MS in 200..250)
    }

    @Test
    fun `reduced motion disables transitions and collapses specs to snap`() {
        assertTrue(PtMotionTokens.controlColorSpec(reducedMotion = true) is SnapSpec)
        assertTrue(PtMotionTokens.selectionColorSpec(reducedMotion = true) is SnapSpec)
        assertTrue(PtMotionTokens.selectionFloatSpec(reducedMotion = true) is SnapSpec)
        assertTrue(PtMotionTokens.cardFloatSpec(reducedMotion = true) is SnapSpec)
        assertTrue(PtMotionTokens.cardSizeSpec(reducedMotion = true) is SnapSpec)

        assertEquals(EnterTransition.None, PtMotionTokens.expandFadeEnter(reducedMotion = true))
        assertEquals(ExitTransition.None, PtMotionTokens.shrinkFadeExit(reducedMotion = true))
        assertEquals(EnterTransition.None, PtMotionTokens.fadeEnter(reducedMotion = true))
        assertEquals(ExitTransition.None, PtMotionTokens.fadeExit(reducedMotion = true))
        assertEquals(EnterTransition.None, PtMotionTokens.navTabEnter(reducedMotion = true))
        assertEquals(ExitTransition.None, PtMotionTokens.navTabExit(reducedMotion = true))
        assertEquals(EnterTransition.None, PtMotionTokens.navDetailEnter(reducedMotion = true))
        assertEquals(ExitTransition.None, PtMotionTokens.navDetailExit(reducedMotion = true))
        assertEquals(EnterTransition.None, PtMotionTokens.navDetailPopEnter(reducedMotion = true))
        assertEquals(ExitTransition.None, PtMotionTokens.navDetailPopExit(reducedMotion = true))
    }

    @Test
    fun `standard motion produces tween specs with centralized durations`() {
        val controlSpec = PtMotionTokens.controlColorSpec(reducedMotion = false) as TweenSpec
        assertEquals(PtMotionTokens.CONTROL_FEEDBACK_MS, controlSpec.durationMillis)

        val selectionSpec = PtMotionTokens.selectionFloatSpec(reducedMotion = false) as TweenSpec
        assertEquals(PtMotionTokens.SELECTION_MS, selectionSpec.durationMillis)

        val cardSpec = PtMotionTokens.cardSizeSpec(reducedMotion = false) as TweenSpec
        assertEquals(PtMotionTokens.CARD_CONTENT_MS, cardSpec.durationMillis)

        assertNotEquals(EnterTransition.None, PtMotionTokens.expandFadeEnter(reducedMotion = false))
        assertNotEquals(ExitTransition.None, PtMotionTokens.shrinkFadeExit(reducedMotion = false))
        assertNotEquals(EnterTransition.None, PtMotionTokens.navDetailEnter(reducedMotion = false))
        assertNotEquals(ExitTransition.None, PtMotionTokens.navDetailPopExit(reducedMotion = false))
    }
}
