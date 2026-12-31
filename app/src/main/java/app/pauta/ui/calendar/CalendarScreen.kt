package app.pauta.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.R
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.DayScheduleItem
import app.pauta.domain.model.EventType
import app.pauta.domain.rules.AgendaResolver
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.LocalPautaBottomBarPadding
import app.pauta.ui.components.PautaIconButton
import app.pauta.ui.components.PautaModalSheet
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaRootHeader
import app.pauta.ui.components.PautaSheetExitMode
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.components.PautaTextField
import app.pauta.ui.motion.LocalPautaMotionPolicy
import app.pauta.ui.motion.PautaHapticKind
import app.pauta.ui.motion.PautaHorizontalReveal
import app.pauta.ui.motion.PautaMotionMath
import app.pauta.ui.motion.PautaMotionTokens
import app.pauta.ui.motion.pautaMotionClock
import app.pauta.ui.motion.rememberPautaHaptics
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun CalendarRoute(
    viewModel: CalendarViewModel,
    onOpenCourse: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = PautaTheme.colors
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    val haptic = rememberPautaHaptics()
    val density = LocalDensity.current
    val bottomPadding = LocalPautaBottomBarPadding.current

    var showNewEventSheet by remember { mutableStateOf(false) }
    var recentlyAddedEventId by remember { mutableStateOf<Long?>(null) }

    // Cenas 12A · Semana fixa (340 ms) e 13A · Restituir (320 ms)
    var lastMode by remember { mutableStateOf(state.mode) }
    var modeTransitionProgress by remember { mutableFloatStateOf(if (state.mode == CalendarMode.WEEK) 1f else 0f) }
    var periodAlpha by remember { mutableFloatStateOf(1f) }
    var segmentWidthPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state.mode) {
        if (state.mode == lastMode) return@LaunchedEffect
        val toWeek = state.mode == CalendarMode.WEEK
        lastMode = state.mode
        if (policyState.value.reduced) {
            modeTransitionProgress = if (toWeek) 1f else 0f
            periodAlpha = 1f
            return@LaunchedEffect
        }
        val duration = if (toWeek) PautaMotionTokens.S12_MONTH_TO_WEEK_MS else PautaMotionTokens.S13_WEEK_TO_MONTH_MS
        pautaMotionClock(duration, { policyState.value }) { t ->
            if (toWeek) {
                val s12 = PautaMotionMath.evaluateScene12(t)
                modeTransitionProgress = s12.segmentFraction
                periodAlpha = s12.periodFade
            } else {
                val s13 = PautaMotionMath.evaluateScene13(t)
                modeTransitionProgress = 1f - s13.segmentFraction
                periodAlpha = s13.periodFade
            }
        }
        modeTransitionProgress = if (toWeek) 1f else 0f
        periodAlpha = 1f
    }

    // Cena 14A · Passo (200 ms, mola crítica normalizada, cursor + lista 12 dp)
    var lastSelectedDate by remember { mutableStateOf(state.selectedDate) }
    var dayCursorIndex by remember { mutableFloatStateOf((state.selectedDate.dayOfWeek.value - 1).toFloat()) }
    var daySlideDir by remember { mutableIntStateOf(1) }
    var dayListProgress by remember { mutableFloatStateOf(1f) }
    var weekStripWidthPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state.selectedDate) {
        val prev = lastSelectedDate
        if (state.selectedDate == prev) return@LaunchedEffect
        val startCol = dayCursorIndex
        val targetCol = (state.selectedDate.dayOfWeek.value - 1).toFloat()
        daySlideDir = if (state.selectedDate.isAfter(prev)) 1 else -1
        lastSelectedDate = state.selectedDate
        haptic(PautaHapticKind.Selection)
        if (policyState.value.reduced) {
            dayCursorIndex = targetCol
            dayListProgress = 1f
            return@LaunchedEffect
        }
        pautaMotionClock(PautaMotionTokens.S14_SELECT_DATE_MS, { policyState.value }) { t ->
            val p = PautaMotionMath.trackProgress(
                t,
                0,
                PautaMotionTokens.S14_SELECT_DATE_MS,
                PautaMotionTokens.CriticalSpring,
            )
            dayCursorIndex = PautaMotionMath.lerp(startCol, targetCol, p)
            dayListProgress = p
        }
        dayCursorIndex = targetCol
        dayListProgress = 1f
    }

    val dayShiftPx = with(density) { PautaMotionTokens.CalendarDayListShiftX.toPx() }
    val rowHeightPx = with(density) { PautaDimens.TouchTarget.toPx() }

    // Calcula posição real da semana selecionada (funciona para meses com 4, 5 ou 6 linhas).
    val totalGridRows = state.monthGrid?.weeks?.size ?: 5
    val selectedWeekRowIndex = state.monthGrid?.weeks
        ?.indexOfFirst { week -> state.selectedDate in week }
        ?.coerceAtLeast(0) ?: 0
    val dynamicWeekOffsetPx = PautaMotionMath.weekRowOffsetPx(selectedWeekRowIndex, rowHeightPx)
    val dynamicAgendaShiftPx = PautaMotionMath.calendarGridCollapseDeltaPx(totalGridRows, rowHeightPx)

    LazyColumn(
        contentPadding = PaddingValues(bottom = bottomPadding + PautaDimens.Space24),
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .clipToBounds(),
    ) {
        item {
            PautaRootHeader(
                contextLabel = state.activeTermCode ?: "Agenda",
                title = "Calendário",
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
        }

        // Segmentação Mês/Semana com cápsula deslizante sincronizada (12A/13A)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                    .clip(RoundedCornerShape(PautaDimens.Radius20))
                    .background(colors.surfaceElevated)
                    .padding(4.dp)
                    .onSizeChanged { segmentWidthPx = it.width.toFloat() },
            ) {
                if (segmentWidthPx > 0f) {
                    val halfWidthDp = with(density) { (segmentWidthPx / 2f).toDp() }
                    Box(
                        modifier = Modifier
                            .width(halfWidthDp)
                            .height(PautaDimens.TouchTarget)
                            .graphicsLayer {
                                translationX = modeTransitionProgress * (segmentWidthPx / 2f)
                            }
                            .clip(RoundedCornerShape(PautaDimens.Radius16))
                            .background(colors.actionPrimary),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf(CalendarMode.MONTH to "Mês", CalendarMode.WEEK to "Semana").forEach { (itemMode, label) ->
                        val isSelected = state.mode == itemMode
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = PautaDimens.TouchTarget)
                                .clip(RoundedCornerShape(PautaDimens.Radius16))
                                .semantics { selected = isSelected }
                                .clickable(role = Role.Tab) { viewModel.setMode(itemMode) },
                        ) {
                            Text(
                                text = label,
                                style = PautaTextStyles.Label14.copy(
                                    color = if (isSelected) colors.actionOnPrimary else colors.textPrimary,
                                ),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
        }

        // Navegação de período separada da segmentação
        item {
            val periodTitle = if (state.mode == CalendarMode.MONTH) {
                PautaFormatters.formatMonthYear(state.displayedMonth)
            } else {
                val dates = AgendaResolver.weekDatesFor(state.selectedDate)
                PautaFormatters.formatWeekRange(dates.first(), dates.last())
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                    .graphicsLayer { alpha = periodAlpha },
            ) {
                Text(
                    text = periodTitle,
                    style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space4)) {
                    PautaIconButton(
                        iconRes = R.drawable.ic_chevron_left,
                        contentDescription = if (state.mode == CalendarMode.MONTH) "Mês anterior" else "Semana anterior",
                        onClick = viewModel::navigatePrevious,
                    )
                    PautaIconButton(
                        iconRes = R.drawable.ic_chevron_right,
                        contentDescription = if (state.mode == CalendarMode.MONTH) "Próximo mês" else "Próxima semana",
                        onClick = viewModel::navigateNext,
                    )
                }
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
        }

        if (state.mode == CalendarMode.MONTH) {
            item {
                val grid = state.monthGrid
                if (grid != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                            .graphicsLayer {
                                // 13A: desloca de volta suavemente quando saindo de Semana → Mês
                                translationY = -dynamicWeekOffsetPx * modeTransitionProgress * 0.25f
                            },
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            DayOfWeek.entries.forEach { day ->
                                Text(
                                    text = PautaFormatters.formatHeaderDayOfWeek(day),
                                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(PautaDimens.Space8))
                        grid.weeks.forEach { week ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                week.forEach { date ->
                                    val inMonth = date.month == grid.month.month
                                    val isSelected = date == state.selectedDate
                                    val isToday = date == state.today
                                    val markers = grid.markersByDate[date].orEmpty()
                                    CalendarDayCell(
                                        date = date,
                                        inMonth = inMonth,
                                        isSelected = isSelected,
                                        isToday = isToday,
                                        markers = markers,
                                        onClick = { viewModel.selectDate(date) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(PautaDimens.Space24))
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .graphicsLayer {
                            alpha = dayListProgress
                            translationX = daySlideDir * dayShiftPx * (1f - dayListProgress)
                            translationY = -dynamicAgendaShiftPx * modeTransitionProgress * 0.15f
                        },
                ) {
                    Text(
                        text = PautaFormatters.formatWeekdayDate(state.selectedDate),
                        style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                    )
                    PautaIconButton(
                        iconRes = R.drawable.ic_add,
                        contentDescription = "Adicionar compromisso",
                        onClick = { showNewEventSheet = true },
                    )
                }
                Spacer(modifier = Modifier.height(PautaDimens.Space8))
            }

            if (state.selectedDayItems.isEmpty()) {
                item {
                    Text(
                        text = "Nenhum evento neste dia.",
                        style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        modifier = Modifier
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                            .graphicsLayer {
                                alpha = dayListProgress
                                translationX = daySlideDir * dayShiftPx * (1f - dayListProgress)
                            },
                    )
                }
            } else {
                items(state.selectedDayItems, key = { it.key }) { item ->
                    PautaHorizontalReveal(
                        animate = item.eventId != null && item.eventId == recentlyAddedEventId,
                        startDelayMs = PautaMotionTokens.S11_ROW_START,
                        endMs = PautaMotionTokens.S11_ROW_END,
                        modifier = Modifier
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                            .padding(bottom = PautaDimens.Space8)
                            .graphicsLayer {
                                alpha = dayListProgress
                                translationX = daySlideDir * dayShiftPx * (1f - dayListProgress)
                            },
                    ) {
                        CalendarEventRow(
                            item = item,
                            onClick = { item.courseId?.let(onOpenCourse) },
                        )
                    }
                }
            }
        } else {
            // Modo Semana: cursor deslizante contínuo (14A) + deslocamento real (12A)
            item {
                val weekDates = AgendaResolver.weekDatesFor(state.selectedDate)
                val slotGapPx = with(density) { 4.dp.toPx() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .graphicsLayer {
                            translationY = dynamicWeekOffsetPx * (1f - modeTransitionProgress) * 0.35f
                        }
                        .onSizeChanged { weekStripWidthPx = it.width.toFloat() },
                ) {
                    if (weekStripWidthPx > 0f) {
                        val slotWidthPx = (weekStripWidthPx - slotGapPx * 6f) / 7f
                        val slotWidthDp = with(density) { slotWidthPx.toDp() }
                        Box(
                            modifier = Modifier
                                .width(slotWidthDp)
                                .height(60.dp)
                                .graphicsLayer {
                                    translationX = dayCursorIndex * (slotWidthPx + slotGapPx)
                                }
                                .clip(RoundedCornerShape(PautaDimens.Radius16))
                                .background(colors.navSelection),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        weekDates.forEach { date ->
                            val isSelected = date == state.selectedDate
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 60.dp)
                                    .clip(RoundedCornerShape(PautaDimens.Radius16))
                                    .background(
                                        if (isSelected) androidx.compose.ui.graphics.Color.Transparent
                                        else colors.surfaceElevated.copy(alpha = 0.72f),
                                    )
                                    .semantics { selected = isSelected }
                                    .clickable(role = Role.Button) { viewModel.selectDate(date) }
                                    .padding(vertical = 6.dp),
                            ) {
                                Text(
                                    text = PautaFormatters.formatHeaderDayOfWeek(date.dayOfWeek),
                                    style = PautaTextStyles.Caption13.copy(
                                        color = if (isSelected) colors.textOnPastel else colors.textSecondary,
                                    ),
                                )
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    style = PautaTextStyles.Label16.copy(
                                        color = if (isSelected) colors.textOnPastel else colors.textPrimary,
                                    ),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(PautaDimens.Space16))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                ) {
                    PautaTextButton(
                        text = "+ Novo compromisso",
                        onClick = { showNewEventSheet = true },
                        color = colors.actionAccent,
                    )
                }
            }

            items(state.weekGroups, key = { it.date.toString() }) { group ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .padding(bottom = PautaDimens.Space16)
                        .graphicsLayer {
                            translationY = dynamicAgendaShiftPx * (1f - modeTransitionProgress) * 0.25f
                        },
                ) {
                    Text(
                        text = PautaFormatters.formatWeekdayDate(group.date),
                        style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                    if (group.items.isEmpty()) {
                        Text(
                            text = "Livre",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                    } else {
                        group.items.forEach { item ->
                            PautaHorizontalReveal(
                                animate = item.eventId != null && item.eventId == recentlyAddedEventId,
                                startDelayMs = PautaMotionTokens.S11_ROW_START,
                                endMs = PautaMotionTokens.S11_ROW_END,
                                modifier = Modifier.padding(bottom = PautaDimens.Space8),
                            ) {
                                CalendarEventRow(
                                    item = item,
                                    onClick = { item.courseId?.let(onOpenCourse) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Sheet: Novo compromisso (saída 11A sem repetir 07A)
    if (showNewEventSheet) {
        var eventType by remember { mutableStateOf(EventType.ACADEMIC_COMMITMENT) }
        var title by remember { mutableStateOf("") }
        var isAllDay by remember { mutableStateOf(false) }
        var startRaw by remember { mutableStateOf("14:00") }
        var endRaw by remember { mutableStateOf("15:00") }
        var location by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        PautaModalSheet(
            title = "Novo compromisso",
            subtitle = PautaFormatters.formatWeekdayDate(state.selectedDate),
            onDismiss = { showNewEventSheet = false },
        ) { sheetController ->
            Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8)) {
                listOf(
                    EventType.ASSESSMENT_EXAM to "Prova",
                    EventType.STUDY to "Estudo",
                    EventType.ACADEMIC_COMMITMENT to "Outro",
                ).forEach { (type, label) ->
                    val selected = eventType == type
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = PautaDimens.TouchTarget)
                            .clip(RoundedCornerShape(PautaDimens.Radius16))
                            .background(if (selected) colors.actionPrimary else colors.surfaceElevated)
                            .clickable(role = Role.RadioButton) { eventType = type },
                    ) {
                        Text(
                            text = label,
                            style = PautaTextStyles.Label14.copy(
                                color = if (selected) colors.actionOnPrimary else colors.textPrimary,
                            ),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            PautaTextField(
                label = "Título",
                value = title,
                onValueChange = { title = it; error = null },
                placeholder = "Ex.: Reunião do grupo de pesquisa",
                errorMessage = error,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = PautaDimens.TouchTarget),
            ) {
                Text(
                    text = "Dia inteiro",
                    style = PautaTextStyles.Body16.copy(color = colors.textPrimary),
                )
                Switch(checked = isAllDay, onCheckedChange = { isAllDay = it })
            }
            if (!isAllDay) {
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12)) {
                    PautaTextField(
                        label = "Início",
                        value = startRaw,
                        onValueChange = { startRaw = it; error = null },
                        placeholder = "14:00",
                        modifier = Modifier.weight(1f),
                    )
                    PautaTextField(
                        label = "Fim",
                        value = endRaw,
                        onValueChange = { endRaw = it; error = null },
                        placeholder = "15:00",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            PautaTextField(
                label = "Local (opcional)",
                value = location,
                onValueChange = { location = it },
                placeholder = "Ex.: Setor de aulas",
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            PautaPrimaryButton(
                text = "Salvar compromisso",
                onClick = {
                    val start = if (isAllDay) null else runCatching { LocalTime.parse(startRaw.trim()) }.getOrNull()
                    val end = if (isAllDay) null else runCatching { LocalTime.parse(endRaw.trim()) }.getOrNull()
                    if (!isAllDay && (start == null || end == null)) {
                        error = "Use o formato HH:mm para início e fim."
                        return@PautaPrimaryButton
                    }
                    viewModel.createEvent(
                        type = eventType,
                        title = title,
                        date = state.selectedDate,
                        isAllDay = isAllDay,
                        startTime = start,
                        endTime = end,
                        location = location,
                        courseId = null,
                        onSuccess = { createdId ->
                            haptic(PautaHapticKind.Confirm)
                            recentlyAddedEventId = createdId
                            sheetController.dismissWith(PautaSheetExitMode.EVENT_11A) {
                                showNewEventSheet = false
                            }
                        },
                        onError = { error = it },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    inMonth: Boolean,
    isSelected: Boolean,
    isToday: Boolean,
    markers: Set<AgendaItemKind>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    val bgColor = when {
        isSelected -> colors.navSelection
        else -> colors.surfaceBackground
    }
    val textColor = when {
        isSelected -> colors.textOnPastel
        inMonth -> colors.textPrimary
        else -> colors.textSecondary.copy(alpha = 0.45f)
    }
    val borderMod = if (isToday && !isSelected) {
        Modifier.border(1.5.dp, colors.actionAccent, RoundedCornerShape(PautaDimens.Radius16))
    } else {
        Modifier
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = PautaDimens.TouchTarget)
            .clip(RoundedCornerShape(PautaDimens.Radius16))
            .background(bgColor)
            .then(borderMod)
            .semantics { selected = isSelected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = PautaTextStyles.Label14.copy(color = textColor),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            markers.take(3).forEach { kind ->
                val dotColor = when (kind) {
                    AgendaItemKind.CLASS -> colors.actionAccent
                    AgendaItemKind.STUDY -> colors.categoryStudyMarker
                    AgendaItemKind.ASSESSMENT_EXAM, AgendaItemKind.ASSESSMENT_WORK -> colors.feedbackError
                    else -> colors.borderControl
                }
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) colors.textOnPastel else dotColor),
                )
            }
        }
    }
}

@Composable
private fun CalendarEventRow(
    item: DayScheduleItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    val container = when (item.kind) {
        AgendaItemKind.CLASS -> colors.categoryClass
        AgendaItemKind.STUDY -> colors.categoryStudy
        AgendaItemKind.ASSESSMENT_EXAM, AgendaItemKind.ASSESSMENT_WORK -> colors.categoryAssessment
        else -> colors.surfaceElevated
    }
    val content = when (item.kind) {
        AgendaItemKind.ASSESSMENT_EXAM, AgendaItemKind.ASSESSMENT_WORK -> colors.textOnPastel
        else -> colors.textPrimary
    }
    val kindLabel = when (item.kind) {
        AgendaItemKind.CLASS -> "Aula"
        AgendaItemKind.STUDY -> "Estudo"
        AgendaItemKind.ASSESSMENT_EXAM -> "Prova"
        AgendaItemKind.ASSESSMENT_WORK -> "Trabalho"
        AgendaItemKind.ACADEMIC_COMMITMENT -> "Compromisso"
        AgendaItemKind.INSTITUTIONAL -> "Institucional"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius20))
            .background(container)
            .clickable(enabled = item.courseId != null, role = Role.Button, onClick = onClick)
            .padding(PautaDimens.Space16),
    ) {
        Column(modifier = Modifier.width(64.dp)) {
            if (item.isAllDay) {
                Text(
                    text = "Dia\ninteiro",
                    style = PautaTextStyles.Caption13.copy(color = content),
                )
            } else {
                item.startTime?.let {
                    Text(text = PautaFormatters.formatTime(it), style = PautaTextStyles.Label14.copy(color = content))
                }
                item.endTime?.let {
                    Text(
                        text = PautaFormatters.formatTime(it),
                        style = PautaTextStyles.Caption13.copy(color = content.copy(alpha = 0.78f)),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(PautaDimens.Space12))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = item.title, style = PautaTextStyles.Label16.copy(color = content))
            val meta = listOfNotNull(kindLabel, item.location).joinToString(" · ")
            Text(text = meta, style = PautaTextStyles.Body14.copy(color = content.copy(alpha = 0.82f)))
        }
    }
}
