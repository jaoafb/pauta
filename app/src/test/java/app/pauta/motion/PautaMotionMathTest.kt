package app.pauta.motion

import app.pauta.ui.motion.PautaHapticKind
import app.pauta.ui.motion.PautaHapticThrottle
import app.pauta.ui.motion.PautaMotionMath
import app.pauta.ui.motion.PautaMotionTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PautaMotionMathTest {

    @Test
    fun criticalSpringStartsAtZeroEndsAtOneAndHasNoOvershoot() {
        assertEquals(0f, PautaMotionMath.criticalSpring(0f), 0.0001f)
        assertEquals(1f, PautaMotionMath.criticalSpring(1f), 0.0001f)

        var previous = 0f
        for (step in 1..20) {
            val t = step / 20f
            val value = PautaMotionMath.criticalSpring(t)
            assertTrue("Should be monotonic at t=$t: $value < $previous", value >= previous - 0.0001f)
            assertTrue("Should not overshoot at t=$t: $value", value <= 1.0001f)
            previous = value
        }
    }

    @Test
    fun scene01_controlledClockMatchesEncontroWindowsAndReducedMode() {
        val t0 = PautaMotionMath.evaluateScene01(0f)
        assertEquals(0f, t0.topBlockFraction, 0.001f)
        assertEquals(1f, t0.splashOpacity, 0.001f)

        val tMid = PautaMotionMath.evaluateScene01(270f)
        assertTrue(tMid.topBlockFraction > 0.5f && tMid.topBlockFraction < 1f)
        assertEquals(1f, tMid.splashOpacity, 0.001f) // fade só começa em 351 ms

        val tExit = PautaMotionMath.evaluateScene01(450f)
        assertEquals(1f, tExit.topBlockFraction, 0.001f)
        assertTrue(tExit.splashOpacity < 1f && tExit.splashOpacity > 0f)

        val tEnd = PautaMotionMath.evaluateScene01(PautaMotionTokens.S01_ENCONTRO_MS.toFloat())
        assertEquals(1f, tEnd.topBlockFraction, 0.001f)
        assertEquals(0f, tEnd.splashOpacity, 0.001f)

        val reduced = PautaMotionMath.evaluateScene01(0f, reduced = true)
        assertEquals(1f, reduced.topBlockFraction, 0.001f)
        assertEquals(0f, reduced.splashOpacity, 0.001f)
    }

    @Test
    fun scene08B_matchesDefaultLimiteTimeline() {
        val d = PautaMotionTokens.S08B_ABSENCE_MS.toFloat()
        assertEquals(250, PautaMotionTokens.S08B_ABSENCE_MS)

        val at0 = PautaMotionMath.evaluateScene08B(0f)
        assertEquals(0f, at0.sheetExitFraction, 0.001f)
        assertEquals(1f, at0.prevOpacity, 0.001f)
        assertEquals(0f, at0.newOpacity, 0.001f)
        assertEquals(0f, at0.toastOpacity, 0.001f)

        val at100 = PautaMotionMath.evaluateScene08B(100f)
        assertTrue(at100.prevOpacity < 1f && at100.prevOpacity > 0f)
        assertTrue(at100.newOpacity > 0f && at100.newOpacity < 1f)
        assertEquals(0f, at100.barFraction, 0.001f)
        assertEquals(0f, at100.toastOpacity, 0.001f)

        val at180 = PautaMotionMath.evaluateScene08B(180f)
        assertEquals(1f, at180.sheetExitFraction, 0.001f)
        assertEquals(0f, at180.prevOpacity, 0.001f)
        assertTrue(at180.toastOpacity > 0f)

        val atEnd = PautaMotionMath.evaluateScene08B(d)
        assertEquals(1f, atEnd.sheetExitFraction, 0.001f)
        assertEquals(0f, atEnd.prevOpacity, 0.001f)
        assertEquals(1f, atEnd.newOpacity, 0.001f)
        assertEquals(1f, atEnd.barFraction, 0.001f)
        assertEquals(1f, atEnd.toastOpacity, 0.001f)
    }

    @Test
    fun scene09_averageStartsExactly60msAfterUnit() {
        assertEquals(60, PautaMotionTokens.S09_NEW_AVG_START - PautaMotionTokens.S09_NEW_UNIT_START)
        assertEquals(60, PautaMotionTokens.S09_PREV_AVG_START - PautaMotionTokens.S09_PREV_UNIT_START)

        val at130 = PautaMotionMath.evaluateScene09(130f)
        assertTrue(at130.newUnitFraction > 0f)
        assertEquals(0f, at130.newAvgFraction, 0.001f)

        val atEnd = PautaMotionMath.evaluateScene09(PautaMotionTokens.S09_GRADE_MS.toFloat())
        assertEquals(1f, atEnd.newUnitFraction, 0.001f)
        assertEquals(1f, atEnd.newAvgFraction, 0.001f)
        assertEquals(0f, atEnd.prevUnitOpacity, 0.001f)
        assertEquals(0f, atEnd.prevAvgOpacity, 0.001f)
    }

    @Test
    fun scene12_13_handlesFourFiveAndSixRowMonths() {
        val rowH = 48f
        assertEquals(0f, PautaMotionMath.weekRowOffsetPx(0, rowH), 0.001f)
        assertEquals(144f, PautaMotionMath.weekRowOffsetPx(3, rowH), 0.001f)
        assertEquals(240f, PautaMotionMath.weekRowOffsetPx(5, rowH), 0.001f)

        assertEquals(144f, PautaMotionMath.calendarGridCollapseDeltaPx(4, rowH), 0.001f)
        assertEquals(192f, PautaMotionMath.calendarGridCollapseDeltaPx(5, rowH), 0.001f)
        assertEquals(240f, PautaMotionMath.calendarGridCollapseDeltaPx(6, rowH), 0.001f)

        val mid12 = PautaMotionMath.evaluateScene12(170f)
        assertTrue(mid12.daysCollapseFraction > 0f && mid12.daysCollapseFraction < 1f)
        val end13 = PautaMotionMath.evaluateScene13(320f)
        assertEquals(1f, end13.daysExpandFraction, 0.001f)
        assertEquals(1f, end13.periodFade, 0.001f)
    }

    @Test
    fun scene18_readingTrackWrapsAndScene21PressReturnsToOne() {
        val width = 300f
        assertEquals(0f, PautaMotionMath.readingSegmentOffsetPx(0f, width), 0.1f)
        assertEquals(width, PautaMotionMath.readingSegmentOffsetPx(PautaMotionTokens.ReadingWrapEnd, width), 0.5f)
        val wrapped = PautaMotionMath.readingSegmentOffsetPx(PautaMotionTokens.ReadingWrapRestart, width)
        assertTrue("Expected negative restart offset, got $wrapped", wrapped < 0f)
        assertEquals(0f, PautaMotionMath.readingSegmentOffsetPx(1f, width), 0.1f)

        assertEquals(1f, PautaMotionMath.pressScale(0f), 0.001f)
        assertEquals(0.96f, PautaMotionMath.pressScale(PautaMotionTokens.S21_PRESS_MS / 2f), 0.002f)
        assertEquals(1f, PautaMotionMath.pressScale(PautaMotionTokens.S21_PRESS_MS.toFloat()), 0.001f)
    }

    @Test
    fun hapticThrottlePreventsDuplicateRapidSelectionsButAllowsConfirmAndError() {
        val throttle = PautaHapticThrottle(minSelectionIntervalMs = 55L)
        assertTrue(throttle.shouldEmit(PautaHapticKind.Selection, 1000L))
        assertFalse(throttle.shouldEmit(PautaHapticKind.Selection, 1020L))
        assertTrue(throttle.shouldEmit(PautaHapticKind.Selection, 1060L))
        assertTrue(throttle.shouldEmit(PautaHapticKind.Confirm, 1061L))
        assertTrue(throttle.shouldEmit(PautaHapticKind.Error, 1062L))
    }
}
