package app.pauta.ui.motion

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.ui.unit.dp
import kotlin.math.exp

/**
 * Parâmetros centralizados do **pauta · Motion Design 1.0** (`motion.json` / `ESPECIFICACAO.md`).
 *
 * Usar somente as variantes aprovadas com `padrao == true`.
 * Na cena 08, `B · Limite (250 ms)` é o padrão aprovado; `A · Saldo (300 ms)` fica documentada
 * como alternativa reversível (sem seletor na interface do app).
 */
object PautaMotionTokens {

    // ---- Curvas oficiais ---------------------------------------------------------------
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Standard: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /**
     * Curva temporal normalizada das três molas criticamente amortecidas (cenas 03, 06 e 14).
     * Reproduz exatamente a duração aprovada sem overshoot e sem somar duas curvas:
     *   f(t) = (1 - (1 + 8t) * exp(-8t)) / (1 - 9 * exp(-8))
     */
    val CriticalSpring: Easing = Easing { raw -> PautaMotionMath.criticalSpring(raw) }

    val Linear: Easing = Easing { it }

    // ---- Constantes geométricas nominais (dp / frações) --------------------------------
    val SplashOffsetX = 16.dp
    val SplashOffsetY = 12.dp
    val TabSlideOffset = 18.dp
    val SheetScrimMaxAlpha = 0.47f
    val SheetExit08BOffsetY = 48.dp
    val SheetExitFormOffsetY = 16.dp
    val GradeValueShiftY = 8.dp
    val CalendarDayListShiftX = 12.dp
    val IndicatorValueShiftY = 6.dp
    val ErrorMessageShiftY = 5.dp
    val PressTargetScale = 0.96f
    const val ReadingSegmentFraction = 0.34f
    const val ReadingWrapEnd = 0.745f
    const val ReadingWrapRestart = 0.746f

    // ---- Cena 01A · Encontro (Encaixe) -------------------------------------------------
    const val S01_ENCONTRO_MS = 540
    const val S01_BLOCKS_START = 0
    const val S01_BLOCKS_END = 356
    const val S01_EXIT_START = 351
    const val S01_EXIT_END = 540

    // ---- Cena 02A · Troca de abas (Direção) --------------------------------------------
    const val S02_TAB_SWITCH_MS = 230

    // ---- Cena 03A · Barra inferior (Percurso) ------------------------------------------
    const val S03_BOTTOM_BAR_MS = 210
    const val S03_OLD_ICON_END = 88
    const val S03_NEW_ICON_START = 105

    // ---- Cena 04A · Expandir disciplina (Origem) ---------------------------------------
    const val S04_EXPAND_COURSE_MS = 310
    const val S04_FADE_END = 109

    // ---- Cena 05A · Voltar à lista (Recolher) ------------------------------------------
    const val S05_COLLAPSE_COURSE_MS = 240
    const val S05_FADE_START = 156

    // ---- Cena 06A · Abrir folha (Deslizar) ---------------------------------------------
    const val S06_SHEET_OPEN_MS = 280

    // ---- Cena 07A · Fechar folha (Liberar) ---------------------------------------------
    const val S07_SHEET_CLOSE_MS = 210

    // ---- Cena 08B · Registrar falta (Limite — padrão aprovado) -------------------------
    const val S08B_ABSENCE_MS = 250
    const val S08B_SHEET_END = 180
    const val S08B_PREV_START = 62
    const val S08B_PREV_END = 112
    const val S08B_NEW_START = 85
    const val S08B_NEW_END = 210
    const val S08B_BAR_START = 100
    const val S08B_BAR_END = 250
    const val S08B_TOAST_START = 140
    const val S08B_TOAST_END = 250

    /** Alternativa aprovada documentada (não ativada como padrão). */
    const val S08A_ABSENCE_ALT_MS = 300

    // ---- Cena 09A · Atualizar nota (Unidade) -------------------------------------------
    const val S09_GRADE_MS = 320
    const val S09_SHEET_END = 230
    const val S09_PREV_UNIT_START = 80
    const val S09_PREV_UNIT_END = 144
    const val S09_NEW_UNIT_START = 112
    const val S09_NEW_UNIT_END = 259
    const val S09_PREV_AVG_START = 140
    const val S09_PREV_AVG_END = 204
    const val S09_NEW_AVG_START = 172
    const val S09_NEW_AVG_END = 320

    // ---- Cena 10A · Salvar avaliação (Inserção) ----------------------------------------
    const val S10_SAVE_ASSESSMENT_MS = 310
    const val S10_SHEET_EXIT_END = 171
    const val S10_CARD_START = 109
    const val S10_CARD_END = 310

    // ---- Cena 11A · Novo compromisso (Horário) -----------------------------------------
    const val S11_NEW_EVENT_MS = 300
    const val S11_SHEET_EXIT_END = 165
    const val S11_ROW_START = 105
    const val S11_ROW_END = 300

    // ---- Cena 12A · Mês → semana (Semana fixa) -----------------------------------------
    const val S12_MONTH_TO_WEEK_MS = 340
    const val S12_PAGE_END = 61
    const val S12_PERIOD_END = 221
    const val S12_EVENT_START = 27
    const val S12_EVENT_END = 289

    // ---- Cena 13A · Semana → mês (Restituir) -------------------------------------------
    const val S13_WEEK_TO_MONTH_MS = 320
    const val S13_PAGE_START = 262
    const val S13_PERIOD_START = 112
    const val S13_EVENT_START = 48
    const val S13_EVENT_END = 294

    // ---- Cena 14A · Selecionar data (Passo) --------------------------------------------
    const val S14_SELECT_DATE_MS = 200

    // ---- Cena 15A · Semestre concluído (Da linha) --------------------------------------
    const val S15_TERM_OPEN_MS = 290
    const val S15_FADE_END = 102

    // ---- Cena 16A · Indicadores (Evolução) ---------------------------------------------
    const val S16_INDICATORS_MS = 360
    const val S16_PAGE_END = 115
    const val S16_VALUE_START = 43
    const val S16_VALUE_END = 306
    const val S16_LINES_END = 281
    const val S16_BAR_END = 360

    // ---- Cena 17A · Aceitar estudo (Reservar — reservada para Fase 3) ------------------
    const val S17_ACCEPT_STUDY_MS = 300
    const val S17_STUDY_CLOSE_END = 102
    const val S17_SHEET_START = 72
    const val S17_SHEET_END = 216
    const val S17_TOAST_START = 168
    const val S17_TOAST_END = 300

    // ---- Cena 18A · Ler documento (Percurso) -------------------------------------------
    const val S18_READ_DOCUMENT_MS = 1100

    // ---- Cena 19A · Sucesso (Traço) ----------------------------------------------------
    const val S19_SUCCESS_MS = 260

    // ---- Cena 20A · Nota inválida (Orientar) -------------------------------------------
    const val S20_INVALID_GRADE_MS = 180

    // ---- Cena 21A · Toque (Pressão) ----------------------------------------------------
    const val S21_PRESS_MS = 140
}

/** Denominador pré-computado da mola criticamente amortecida normalizada. */
internal val CRITICAL_SPRING_NORM = 1.0 - 9.0 * exp(-8.0)
