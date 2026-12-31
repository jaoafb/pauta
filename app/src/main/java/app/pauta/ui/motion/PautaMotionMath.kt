package app.pauta.ui.motion

import androidx.compose.animation.core.Easing
import kotlin.math.exp

/**
 * Funções puras de interpolação e avaliação das trilhas do **pauta · Motion Design 1.0**.
 * Separadas da UI para testes determinísticos em JVM com relógio controlado.
 */
object PautaMotionMath {

    fun lerp(start: Float, end: Float, fraction: Float): Float =
        start + (end - start) * fraction

    /**
     * Mola criticamente amortecida normalizada do laboratório:
     *   (1 - (1 + 8t) * exp(-8t)) / (1 - 9 * exp(-8))
     * Garante f(0) = 0, f(1) = 1, monotonicidade e ausência de overshoot.
     */
    fun criticalSpring(rawT: Float): Float {
        val t = rawT.coerceIn(0f, 1f).toDouble()
        if (t <= 0.0) return 0f
        if (t >= 1.0) return 1f
        val value = (1.0 - (1.0 + 8.0 * t) * exp(-8.0 * t)) / CRITICAL_SPRING_NORM
        return value.toFloat().coerceIn(0f, 1f)
    }

    /** Progresso normalizado [0..1] de uma sub-trilha absoluta `[startMs, endMs]`. */
    fun trackProgress(
        elapsedMs: Float,
        startMs: Int,
        endMs: Int,
        easing: Easing = PautaMotionTokens.Linear,
    ): Float {
        if (endMs <= startMs) return if (elapsedMs >= endMs) 1f else 0f
        val raw = ((elapsedMs - startMs) / (endMs - startMs).toFloat()).coerceIn(0f, 1f)
        return when {
            raw <= 0f -> 0f
            raw >= 1f -> 1f
            else -> easing.transform(raw)
        }
    }

    /**
     * Cena 18A (Percurso): calcula o deslocamento horizontal da barra de 34% no trilho.
     * - `[0, 0.745]`: percorre `0 -> +trackWidth`
     * - `[0.746, 1.0]`: reinicia em `-segmentWidth -> 0`
     */
    fun readingSegmentOffsetPx(
        rawFraction: Float,
        trackWidthPx: Float,
        segmentFraction: Float = PautaMotionTokens.ReadingSegmentFraction,
    ): Float {
        val t = rawFraction.coerceIn(0f, 1f)
        val segmentWidth = trackWidthPx * segmentFraction
        return if (t <= PautaMotionTokens.ReadingWrapEnd) {
            val local = PautaMotionTokens.Standard.transform(
                (t / PautaMotionTokens.ReadingWrapEnd).coerceIn(0f, 1f),
            )
            lerp(0f, trackWidthPx, local)
        } else {
            val span = (1f - PautaMotionTokens.ReadingWrapRestart).coerceAtLeast(0.001f)
            val local = PautaMotionTokens.Standard.transform(
                ((t - PautaMotionTokens.ReadingWrapRestart) / span).coerceIn(0f, 1f),
            )
            lerp(-segmentWidth, 0f, local)
        }
    }

    /**
     * Cena 21A (Pressão): escala `1f -> 0.96f -> 1f` em 140 ms com curva `Standard`.
     */
    fun pressScale(elapsedMs: Float): Float {
        val half = PautaMotionTokens.S21_PRESS_MS / 2f
        return if (elapsedMs <= half) {
            val p = PautaMotionTokens.Standard.transform((elapsedMs / half).coerceIn(0f, 1f))
            lerp(1f, PautaMotionTokens.PressTargetScale, p)
        } else {
            val p = PautaMotionTokens.Standard.transform(((elapsedMs - half) / half).coerceIn(0f, 1f))
            lerp(PautaMotionTokens.PressTargetScale, 1f, p)
        }
    }

    /**
     * Cena 12A/13A: deslocamento vertical real da linha da semana selecionada
     * (compatível com meses de 4, 5 ou 6 linhas).
     */
    fun weekRowOffsetPx(selectedRowIndex: Int, rowHeightPx: Float): Float =
        selectedRowIndex.coerceAtLeast(0) * rowHeightPx

    /** Diferença total de altura entre grade mensal e faixa semanal única. */
    fun calendarGridCollapseDeltaPx(totalRows: Int, rowHeightPx: Float): Float =
        (totalRows - 1).coerceAtLeast(0) * rowHeightPx

    // ---- Avaliadores completos de cena para testes com relógio controlado --------------

    data class Scene01State(
        val topBlockFraction: Float,
        val bottomBlockFraction: Float,
        val splashOpacity: Float,
    )

    fun evaluateScene01(elapsedMs: Float, reduced: Boolean = false): Scene01State {
        if (reduced) return Scene01State(1f, 1f, 0f)
        val e = PautaMotionTokens.EmphasizedDecelerate
        val blocks = trackProgress(elapsedMs, PautaMotionTokens.S01_BLOCKS_START, PautaMotionTokens.S01_BLOCKS_END, e)
        val exit = trackProgress(elapsedMs, PautaMotionTokens.S01_EXIT_START, PautaMotionTokens.S01_EXIT_END, e)
        return Scene01State(
            topBlockFraction = blocks,
            bottomBlockFraction = blocks,
            splashOpacity = 1f - exit,
        )
    }

    data class Scene08BState(
        val sheetExitFraction: Float,
        val prevOpacity: Float,
        val newOpacity: Float,
        val barFraction: Float,
        val toastOpacity: Float,
    )

    fun evaluateScene08B(elapsedMs: Float, reduced: Boolean = false): Scene08BState {
        if (reduced) return Scene08BState(1f, 0f, 1f, 1f, 1f)
        val e = PautaMotionTokens.Standard
        return Scene08BState(
            sheetExitFraction = trackProgress(elapsedMs, 0, PautaMotionTokens.S08B_SHEET_END, e),
            prevOpacity = 1f - trackProgress(elapsedMs, PautaMotionTokens.S08B_PREV_START, PautaMotionTokens.S08B_PREV_END, e),
            newOpacity = trackProgress(elapsedMs, PautaMotionTokens.S08B_NEW_START, PautaMotionTokens.S08B_NEW_END, e),
            barFraction = trackProgress(elapsedMs, PautaMotionTokens.S08B_BAR_START, PautaMotionTokens.S08B_BAR_END, e),
            toastOpacity = trackProgress(elapsedMs, PautaMotionTokens.S08B_TOAST_START, PautaMotionTokens.S08B_TOAST_END, e),
        )
    }

    data class Scene09State(
        val sheetExitFraction: Float,
        val prevUnitOpacity: Float,
        val newUnitFraction: Float,
        val prevAvgOpacity: Float,
        val newAvgFraction: Float,
    )

    fun evaluateScene09(elapsedMs: Float, reduced: Boolean = false): Scene09State {
        if (reduced) return Scene09State(1f, 0f, 1f, 0f, 1f)
        val e = PautaMotionTokens.EmphasizedDecelerate
        return Scene09State(
            sheetExitFraction = trackProgress(elapsedMs, 0, PautaMotionTokens.S09_SHEET_END, e),
            prevUnitOpacity = 1f - trackProgress(elapsedMs, PautaMotionTokens.S09_PREV_UNIT_START, PautaMotionTokens.S09_PREV_UNIT_END, e),
            newUnitFraction = trackProgress(elapsedMs, PautaMotionTokens.S09_NEW_UNIT_START, PautaMotionTokens.S09_NEW_UNIT_END, e),
            prevAvgOpacity = 1f - trackProgress(elapsedMs, PautaMotionTokens.S09_PREV_AVG_START, PautaMotionTokens.S09_PREV_AVG_END, e),
            newAvgFraction = trackProgress(elapsedMs, PautaMotionTokens.S09_NEW_AVG_START, PautaMotionTokens.S09_NEW_AVG_END, e),
        )
    }

    data class Scene12State(
        val pageFade: Float,
        val segmentFraction: Float,
        val periodFade: Float,
        val daysCollapseFraction: Float,
        val agendaMoveFraction: Float,
        val eventFade: Float,
    )

    fun evaluateScene12(elapsedMs: Float, reduced: Boolean = false): Scene12State {
        if (reduced) return Scene12State(1f, 1f, 1f, 1f, 1f, 1f)
        val e = PautaMotionTokens.Standard
        val main = trackProgress(elapsedMs, 0, PautaMotionTokens.S12_MONTH_TO_WEEK_MS, e)
        return Scene12State(
            pageFade = trackProgress(elapsedMs, 0, PautaMotionTokens.S12_PAGE_END, e),
            segmentFraction = main,
            periodFade = trackProgress(elapsedMs, 0, PautaMotionTokens.S12_PERIOD_END, e),
            daysCollapseFraction = main,
            agendaMoveFraction = main,
            eventFade = trackProgress(elapsedMs, PautaMotionTokens.S12_EVENT_START, PautaMotionTokens.S12_EVENT_END, e),
        )
    }

    data class Scene13State(
        val segmentFraction: Float,
        val periodFade: Float,
        val daysExpandFraction: Float,
        val agendaMoveFraction: Float,
        val eventFade: Float,
    )

    fun evaluateScene13(elapsedMs: Float, reduced: Boolean = false): Scene13State {
        if (reduced) return Scene13State(1f, 1f, 1f, 1f, 1f)
        val e = PautaMotionTokens.Standard
        val main = trackProgress(elapsedMs, 0, PautaMotionTokens.S13_WEEK_TO_MONTH_MS, e)
        return Scene13State(
            segmentFraction = main,
            periodFade = trackProgress(elapsedMs, PautaMotionTokens.S13_PERIOD_START, PautaMotionTokens.S13_WEEK_TO_MONTH_MS, e),
            daysExpandFraction = main,
            agendaMoveFraction = main,
            eventFade = trackProgress(elapsedMs, PautaMotionTokens.S13_EVENT_START, PautaMotionTokens.S13_EVENT_END, e),
        )
    }
}
