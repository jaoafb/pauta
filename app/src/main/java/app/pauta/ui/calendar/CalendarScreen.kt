package app.pauta.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.CalendarCategoryFilter
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.DayScheduleItem
import app.pauta.domain.model.EventType
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.RecurrenceEditScope
import app.pauta.domain.model.WeeklyTimetableDay
import app.pauta.domain.model.WeeklyTimetableEntry
import app.pauta.domain.rules.AgendaResolver
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.LocalPautaBottomBarPadding
import app.pauta.ui.components.PautaConfirmDialog
import app.pauta.ui.components.PautaIconButton
import app.pauta.ui.components.PautaModalSheet
import app.pauta.ui.components.PautaRootHeader
import app.pauta.ui.components.PautaSheetExitMode
import app.pauta.ui.components.PautaSnackbarHost
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.courses.AssessmentFormSheet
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

private data class ClassOverrideTarget(
    val courseName: String,
    val courseId: Long,
    val scheduleId: Long?,
    val existingOverride: ClassSessionOverride?,
    val occurrenceDate: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val location: String?,
)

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
    val snackbarHostState = remember { SnackbarHostState() }

    var showTypeChooserSheet by remember { mutableStateOf(false) }
    var showInstitutionalSheet by remember { mutableStateOf(false) }
    var selectedInstitutionalEvent by remember { mutableStateOf<InstitutionalCalendarEvent?>(null) }
    var showStudyCreateSheet by remember { mutableStateOf(false) }
    var showMakeupCreateSheet by remember { mutableStateOf(false) }
    var showCommitmentCreateSheet by remember { mutableStateOf(false) }
    var showAssessmentCoursePicker by remember { mutableStateOf(false) }
    var assessmentTargetCourse by remember { mutableStateOf<CourseOffering?>(null) }

    var editingEvent by remember { mutableStateOf<AcademicEvent?>(null) }
    var selectedClassTarget by remember { mutableStateOf<ClassOverrideTarget?>(null) }
    var pendingDeleteEvent by remember { mutableStateOf<Pair<AcademicEvent, RecurrenceEditScope>?>(null) }
    var pendingDeleteOverride by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var recentlyAddedEventId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        viewModel.feedback.collect { event ->
            when (event) {
                is CalendarFeedback.EventsDeleted -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = "Desfazer",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.restoreEvents(event.snapshots)
                    }
                }
                is CalendarFeedback.ClassOverrideDeleted -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = "Desfazer",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.restoreClassOverride(event.snapshot)
                    }
                }
                is CalendarFeedback.Message -> {
                    snackbarHostState.showSnackbar(
                        message = event.text,
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    // Cenas 12A · Semana fixa (340 ms), 13A · Restituir (320 ms) e transição suave para Grade
    var lastMode by remember { mutableStateOf(state.mode) }
    var modeTransitionProgress by remember { mutableFloatStateOf(state.mode.ordinal.toFloat()) }
    var periodAlpha by remember { mutableFloatStateOf(1f) }
    var segmentWidthPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state.mode) {
        if (state.mode == lastMode) return@LaunchedEffect
        val prevMode = lastMode
        val nextMode = state.mode
        val startVal = modeTransitionProgress
        val endVal = nextMode.ordinal.toFloat()
        lastMode = nextMode
        if (policyState.value.reduced) {
            modeTransitionProgress = endVal
            periodAlpha = 1f
            return@LaunchedEffect
        }
        val monthToWeek = prevMode == CalendarMode.MONTH && nextMode == CalendarMode.WEEK
        val weekToMonth = prevMode == CalendarMode.WEEK && nextMode == CalendarMode.MONTH
        val duration = when {
            monthToWeek -> PautaMotionTokens.S12_MONTH_TO_WEEK_MS
            weekToMonth -> PautaMotionTokens.S13_WEEK_TO_MONTH_MS
            else -> PautaMotionTokens.S14_SELECT_DATE_MS
        }
        pautaMotionClock(duration, { policyState.value }) { t ->
            when {
                monthToWeek -> {
                    val s12 = PautaMotionMath.evaluateScene12(t)
                    modeTransitionProgress = s12.segmentFraction
                    periodAlpha = s12.periodFade
                }
                weekToMonth -> {
                    val s13 = PautaMotionMath.evaluateScene13(t)
                    modeTransitionProgress = 1f - s13.segmentFraction
                    periodAlpha = s13.periodFade
                }
                else -> {
                    val p = PautaMotionMath.trackProgress(t, 0, duration, PautaMotionTokens.CriticalSpring)
                    modeTransitionProgress = PautaMotionMath.lerp(startVal, endVal, p)
                    periodAlpha = if (prevMode == CalendarMode.MONTH || nextMode == CalendarMode.MONTH) {
                        0.5f + 0.5f * kotlin.math.abs(2f * p - 1f)
                    } else {
                        1f
                    }
                }
            }
        }
        modeTransitionProgress = endVal
        periodAlpha = 1f
    }
    val weekCollapseProgress = modeTransitionProgress.coerceIn(0f, 1f)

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

    val totalGridRows = state.monthGrid?.weeks?.size ?: 5
    val selectedWeekRowIndex = state.monthGrid?.weeks
        ?.indexOfFirst { week -> state.selectedDate in week }
        ?.coerceAtLeast(0) ?: 0
    val dynamicWeekOffsetPx = PautaMotionMath.weekRowOffsetPx(selectedWeekRowIndex, rowHeightPx)
    val dynamicAgendaShiftPx = PautaMotionMath.calendarGridCollapseDeltaPx(totalGridRows, rowHeightPx)

    val handleItemClick: (DayScheduleItem) -> Unit = { item ->
        when {
            item.kind == AgendaItemKind.INSTITUTIONAL -> {
                val found = item.institutionalEventId?.let { id ->
                    state.institutionalEvents.firstOrNull { it.id == id }
                }
                if (found != null) {
                    selectedInstitutionalEvent = found
                } else {
                    showInstitutionalSheet = true
                }
            }
            item.kind == AgendaItemKind.CLASS && item.courseId != null && item.startTime != null && item.endTime != null -> {
                val existing = item.classOverrideId?.let { id ->
                    state.classOverrides.firstOrNull { it.id == id }
                }
                selectedClassTarget = ClassOverrideTarget(
                    courseName = item.title,
                    courseId = item.courseId,
                    scheduleId = item.scheduleId,
                    existingOverride = existing,
                    occurrenceDate = item.date,
                    startTime = item.startTime,
                    endTime = item.endTime,
                    location = item.location,
                )
            }
            item.eventId != null -> {
                val found = state.allEvents.firstOrNull { it.id == item.eventId }
                if (found != null) {
                    editingEvent = found
                } else {
                    item.courseId?.let(onOpenCourse)
                }
            }
            item.courseId != null -> onOpenCourse(item.courseId)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = bottomPadding + PautaDimens.Space24),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .clipToBounds(),
        ) {
            item {
                PautaRootHeader(
                    contextLabel = state.activeTermCode ?: "Agenda",
                    title = "Calendário",
                    topTrailing = {
                        PautaTextButton(
                            text = "UFRN 2027",
                            onClick = { showInstitutionalSheet = true },
                            color = colors.actionAccent,
                        )
                    },
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space16))
            }

            // Segmentação Mês/Semana/Grade com cápsula deslizante sincronizada
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .clip(RoundedCornerShape(PautaDimens.Radius20))
                        .background(colors.surfaceElevated)
                        .border(0.75.dp, colors.borderSubtle.copy(alpha = 0.6f), RoundedCornerShape(PautaDimens.Radius20))
                        .padding(4.dp)
                        .onSizeChanged { segmentWidthPx = it.width.toFloat() },
                ) {
                    if (segmentWidthPx > 0f) {
                        val thirdWidthDp = with(density) { (segmentWidthPx / 3f).toDp() }
                        Box(
                            modifier = Modifier
                                .width(thirdWidthDp)
                                .height(PautaDimens.TouchTarget)
                                .graphicsLayer {
                                    translationX = modeTransitionProgress * (segmentWidthPx / 3f)
                                }
                                .clip(RoundedCornerShape(PautaDimens.Radius16))
                                .background(colors.navSelection),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            CalendarMode.MONTH to "Mês",
                            CalendarMode.WEEK to "Semana",
                            CalendarMode.TIMETABLE to "Grade",
                        ).forEach { (itemMode, label) ->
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
                                        color = if (isSelected) colors.textOnPastel else colors.textPrimary,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
            }

            // Filtros compactos (Mês e Semana)
            if (state.mode != CalendarMode.TIMETABLE) {
                item {
                    CalendarFilterBar(
                        activeFilters = state.activeFilters,
                        onSelectAll = viewModel::selectAllFilters,
                        onToggleFilter = viewModel::toggleFilter,
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space12))
                }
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
                                    translationY = -dynamicWeekOffsetPx * weekCollapseProgress * 0.25f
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
                                translationY = -dynamicAgendaShiftPx * weekCollapseProgress * 0.15f
                            },
                    ) {
                        Text(
                            text = PautaFormatters.formatWeekdayDate(state.selectedDate),
                            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                        )
                        PautaIconButton(
                            iconRes = R.drawable.ic_add,
                            contentDescription = "Adicionar compromisso",
                            onClick = { showTypeChooserSheet = true },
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
                                onClick = { handleItemClick(item) },
                            )
                        }
                    }
                }
            } else if (state.mode == CalendarMode.WEEK) {
                // Modo Semana: cursor deslizante contínuo (14A) + deslocamento real (12A)
                item {
                    val weekDates = AgendaResolver.weekDatesFor(state.selectedDate)
                    val slotGapPx = with(density) { 4.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                            .graphicsLayer {
                                translationY = dynamicWeekOffsetPx * (1f - weekCollapseProgress) * 0.35f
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
                            onClick = { showTypeChooserSheet = true },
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
                                translationY = dynamicAgendaShiftPx * (1f - weekCollapseProgress) * 0.25f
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
                                        onClick = { handleItemClick(item) },
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Modo Grade: visualização semanal compacta de aulas e intervalos livres
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                    ) {
                        Text(
                            text = "Aulas e intervalos livres",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                            modifier = Modifier.weight(1f),
                        )
                        PautaTextButton(
                            text = "+ Reposição",
                            onClick = { showMakeupCreateSheet = true },
                            color = colors.actionAccent,
                        )
                    }
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                }

                items(state.weeklyTimetable, key = { "tt_${it.date}" }) { day ->
                    WeeklyTimetableDaySection(
                        day = day,
                        onSlotClick = { slot ->
                            val existing = slot.overrideId?.let { id ->
                                state.classOverrides.firstOrNull { it.id == id }
                            }
                            selectedClassTarget = ClassOverrideTarget(
                                courseName = slot.courseName,
                                courseId = slot.courseId,
                                scheduleId = slot.scheduleId,
                                existingOverride = existing,
                                occurrenceDate = slot.date,
                                startTime = slot.startTime,
                                endTime = slot.endTime,
                                location = slot.location,
                            )
                        },
                        onRestoreCanceled = { canceled ->
                            viewModel.deleteClassOverride(canceled.overrideId, "Aula restaurada na grade")
                        },
                        modifier = Modifier
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                            .padding(bottom = PautaDimens.Space16),
                    )
                }
            }
        }

        PautaSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomPadding),
        )
    }

    // Seletor "+ Novo compromisso" (Avaliação | Horário de estudo | Compromisso acadêmico)
    if (showTypeChooserSheet) {
        NewItemTypeChooserSheet(
            selectedDate = state.selectedDate,
            onSelect = { choice ->
                when (choice) {
                    NewCalendarItemChoice.ASSESSMENT -> {
                        if (state.availableCourses.size == 1) {
                            assessmentTargetCourse = state.availableCourses.first()
                        } else if (state.availableCourses.isEmpty()) {
                            showCommitmentCreateSheet = true
                        } else {
                            showAssessmentCoursePicker = true
                        }
                    }
                    NewCalendarItemChoice.STUDY -> showStudyCreateSheet = true
                    NewCalendarItemChoice.MAKEUP -> showMakeupCreateSheet = true
                    NewCalendarItemChoice.COMMITMENT -> showCommitmentCreateSheet = true
                }
            },
            onDismiss = { showTypeChooserSheet = false },
        )
    }

    // Escolher disciplina antes de criar avaliação a partir do Calendário
    if (showAssessmentCoursePicker) {
        PautaModalSheet(
            title = "Escolher disciplina",
            subtitle = "Para qual disciplina é esta avaliação?",
            onDismiss = { showAssessmentCoursePicker = false },
        ) { sheetController ->
            state.availableCourses.forEachIndexed { idx, course ->
                if (idx > 0) Spacer(modifier = Modifier.height(PautaDimens.Space8))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = PautaDimens.TouchTarget)
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .background(colors.surfaceElevated)
                        .clickable(role = Role.Button) {
                            sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                                showAssessmentCoursePicker = false
                                assessmentTargetCourse = course
                            }
                        }
                        .padding(horizontal = PautaDimens.Space16, vertical = PautaDimens.Space12),
                ) {
                    Text(
                        text = course.name,
                        style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                    )
                }
            }
        }
    }

    // Criar avaliação vinculada à disciplina selecionada
    assessmentTargetCourse?.let { course ->
        AssessmentFormSheet(
            titleLabel = "Nova avaliação",
            subtitle = course.name,
            initialEvent = null,
            defaultDate = state.selectedDate,
            isSaving = false,
            submitLabel = "Adicionar avaliação",
            exitMode = PautaSheetExitMode.EVENT_11A,
            onSubmit = { type, title, date, start, end, location, unitNumber, description, onDone, onErr ->
                viewModel.createEvent(
                    type = type,
                    title = title,
                    date = date,
                    isAllDay = start == null,
                    startTime = start,
                    endTime = end ?: start?.plusMinutes(100),
                    location = location,
                    courseId = course.id,
                    description = description,
                    unitNumber = unitNumber,
                    onSuccess = { createdId ->
                        haptic(PautaHapticKind.Confirm)
                        recentlyAddedEventId = createdId
                        viewModel.selectDate(date)
                        onDone()
                    },
                    onError = onErr,
                )
            },
            onDismiss = { assessmentTargetCourse = null },
        )
    }

    // Criar horário de estudo (pontual ou recorrente)
    if (showStudyCreateSheet) {
        StudyScheduleSheet(
            initialEvent = null,
            defaultDate = state.selectedDate,
            availableCourses = state.availableCourses,
            officialBounds = state.officialBounds,
            onPreviewConflicts = viewModel::previewStudyConflicts,
            onSaveCreate = { title, courseId, startDate, startTime, endTime, location, repeat, days, until, skipConflicts, onDone, onErr ->
                viewModel.createStudySchedule(
                    title = title,
                    courseId = courseId,
                    startDate = startDate,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                    repeatWeekly = repeat,
                    daysOfWeek = days,
                    untilDate = until,
                    skipConflictingDates = skipConflicts,
                    onSuccess = { createdIds ->
                        haptic(PautaHapticKind.Confirm)
                        recentlyAddedEventId = createdIds.firstOrNull()
                        viewModel.selectDate(startDate)
                        onDone(createdIds)
                    },
                    onError = onErr,
                )
            },
            onSaveUpdate = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
            onDismiss = { showStudyCreateSheet = false },
        )
    }

    // Criar compromisso acadêmico genérico
    if (showCommitmentCreateSheet) {
        CommitmentFormSheet(
            initialEvent = null,
            defaultDate = state.selectedDate,
            onSubmit = { title, date, isAllDay, start, end, location, onDone, onErr ->
                viewModel.createEvent(
                    type = EventType.ACADEMIC_COMMITMENT,
                    title = title,
                    date = date,
                    isAllDay = isAllDay,
                    startTime = start,
                    endTime = end,
                    location = location,
                    courseId = null,
                    onSuccess = { createdId ->
                        haptic(PautaHapticKind.Confirm)
                        recentlyAddedEventId = createdId
                        viewModel.selectDate(date)
                        onDone()
                    },
                    onError = onErr,
                )
            },
            onDismiss = { showCommitmentCreateSheet = false },
        )
    }

    // Edição contextual ao tocar um item do Calendário
    editingEvent?.let { ev ->
        when (ev.type) {
            EventType.STUDY -> {
                StudyScheduleSheet(
                    initialEvent = ev,
                    defaultDate = ev.date,
                    availableCourses = state.availableCourses,
                    officialBounds = state.officialBounds,
                    onPreviewConflicts = viewModel::previewStudyConflicts,
                    onSaveCreate = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSaveUpdate = { scope, title, courseId, date, start, end, location, status, repeat, days, until, skipConflicts, onDone, onErr ->
                        viewModel.updateStudyEvent(
                            eventId = ev.id,
                            scope = scope,
                            title = title,
                            courseId = courseId,
                            date = date,
                            startTime = start,
                            endTime = end,
                            location = location,
                            status = status,
                            repeatWeekly = repeat,
                            daysOfWeek = days,
                            untilDate = until,
                            skipConflictingDates = skipConflicts,
                            onSuccess = {
                                haptic(PautaHapticKind.Confirm)
                                onDone()
                            },
                            onError = onErr,
                        )
                    },
                    onRequestDelete = { scope -> pendingDeleteEvent = ev to scope },
                    onOpenCourse = onOpenCourse,
                    onDismiss = { editingEvent = null },
                )
            }
            EventType.ASSESSMENT_EXAM, EventType.ASSESSMENT_WORK -> {
                val courseName = ev.courseId?.let { id ->
                    state.availableCourses.firstOrNull { it.id == id }?.name
                } ?: "Avaliação"
                AssessmentFormSheet(
                    titleLabel = "Editar avaliação",
                    subtitle = courseName,
                    initialEvent = ev,
                    defaultDate = ev.date,
                    isSaving = false,
                    submitLabel = "Salvar alterações",
                    exitMode = PautaSheetExitMode.RELEASE_07A,
                    onSubmit = { type, title, date, start, end, location, unitNumber, description, onDone, onErr ->
                        viewModel.updateEvent(
                            eventId = ev.id,
                            type = type,
                            title = title,
                            date = date,
                            isAllDay = start == null,
                            startTime = start,
                            endTime = if (start != null) end ?: start.plusMinutes(100) else null,
                            location = location,
                            courseId = ev.courseId,
                            description = description,
                            unitNumber = unitNumber,
                            onSuccess = {
                                haptic(PautaHapticKind.Confirm)
                                onDone()
                            },
                            onError = onErr,
                        )
                    },
                    onRequestDelete = { pendingDeleteEvent = ev to RecurrenceEditScope.SINGLE_OCCURRENCE },
                    onDismiss = { editingEvent = null },
                )
            }
            else -> {
                CommitmentFormSheet(
                    initialEvent = ev,
                    defaultDate = ev.date,
                    onSubmit = { title, date, isAllDay, start, end, location, onDone, onErr ->
                        viewModel.updateEvent(
                            eventId = ev.id,
                            type = ev.type,
                            title = title,
                            date = date,
                            isAllDay = isAllDay,
                            startTime = start,
                            endTime = end,
                            location = location,
                            courseId = ev.courseId,
                            onSuccess = {
                                haptic(PautaHapticKind.Confirm)
                                onDone()
                            },
                            onError = onErr,
                        )
                    },
                    onRequestDelete = { pendingDeleteEvent = ev to RecurrenceEditScope.SINGLE_OCCURRENCE },
                    onDismiss = { editingEvent = null },
                )
            }
        }
    }

    // Confirmação de exclusão com Desfazer via Snackbar
    pendingDeleteEvent?.let { (ev, scope) ->
        val isSeries = ev.type == EventType.STUDY && ev.recurrenceGroupId != null && scope == RecurrenceEditScope.ENTIRE_SERIES
        PautaConfirmDialog(
            title = if (isSeries) "Excluir toda a série?" else "Excluir registro?",
            message = if (isSeries) {
                "Todas as ocorrências de \"${ev.title}\" serão removidas. Você poderá desfazer logo em seguida."
            } else {
                "\"${ev.title}\" (${PautaFormatters.formatShortDate(ev.date)}) será removido. Você poderá desfazer logo em seguida."
            },
            confirmLabel = "Excluir",
            isDestructive = true,
            onConfirm = {
                pendingDeleteEvent = null
                if (ev.type == EventType.STUDY) {
                    viewModel.deleteStudyEvent(ev.id, scope)
                } else {
                    viewModel.deleteEvent(ev.id)
                }
            },
            onDismiss = { pendingDeleteEvent = null },
        )
    }

    // Sheet de aula de reposição (inclusive fins de semana)
    if (showMakeupCreateSheet) {
        MakeupClassSheet(
            availableCourses = state.availableCourses,
            defaultDate = state.selectedDate,
            onSave = { courseId, date, start, end, location, note, onDone, onErr ->
                viewModel.createMakeupClass(
                    courseId = courseId,
                    date = date,
                    startTime = start,
                    endTime = end,
                    location = location,
                    note = note,
                    onSuccess = {
                        haptic(PautaHapticKind.Confirm)
                        onDone()
                    },
                    onError = onErr,
                )
            },
            onDismiss = { showMakeupCreateSheet = false },
        )
    }

    // Sheet de alteração pontual de aula (cancelar, alterar horário/local, remarcar, reverter)
    selectedClassTarget?.let { target ->
        ClassOverrideSheet(
            courseName = target.courseName,
            courseId = target.courseId,
            scheduleId = target.scheduleId,
            existingOverride = target.existingOverride,
            occurrenceDate = target.occurrenceDate,
            initialStartTime = target.startTime,
            initialEndTime = target.endTime,
            initialLocation = target.location,
            onCancelOccurrence = { courseId, scheduleId, origDate, note, onDone, onErr ->
                viewModel.cancelClassOccurrence(
                    courseId = courseId,
                    scheduleId = scheduleId,
                    originalDate = origDate,
                    note = note,
                    onSuccess = {
                        haptic(PautaHapticKind.Confirm)
                        onDone()
                    },
                    onError = onErr,
                )
            },
            onModifyOccurrence = { courseId, scheduleId, origDate, newDate, start, end, location, note, onDone, onErr ->
                viewModel.modifyClassOccurrence(
                    courseId = courseId,
                    scheduleId = scheduleId,
                    originalDate = origDate,
                    newDate = newDate,
                    startTime = start,
                    endTime = end,
                    location = location,
                    note = note,
                    onSuccess = {
                        haptic(PautaHapticKind.Confirm)
                        onDone()
                    },
                    onError = onErr,
                )
            },
            onUpdateOverride = { overrideId, newDate, start, end, location, note, onDone, onErr ->
                viewModel.updateClassOverride(
                    overrideId = overrideId,
                    newDate = newDate,
                    startTime = start,
                    endTime = end,
                    location = location,
                    note = note,
                    onSuccess = {
                        haptic(PautaHapticKind.Confirm)
                        onDone()
                    },
                    onError = onErr,
                )
            },
            onRequestDeleteOverride = { overrideId, message ->
                pendingDeleteOverride = overrideId to message
            },
            onOpenCourse = onOpenCourse,
            onDismiss = { selectedClassTarget = null },
        )
    }

    // Confirmação de reversão/exclusão de alteração pontual de aula com Desfazer
    pendingDeleteOverride?.let { (overrideId, msg) ->
        PautaConfirmDialog(
            title = "Confirmar remoção?",
            message = "A alteração pontual será desfeita. Você poderá restaurá-la logo em seguida.",
            confirmLabel = "Confirmar",
            isDestructive = true,
            onConfirm = {
                pendingDeleteOverride = null
                viewModel.deleteClassOverride(overrideId, msg)
            },
            onDismiss = { pendingDeleteOverride = null },
        )
    }

    // Sheet de detalhe de marco/evento institucional (prancha 23)
    selectedInstitutionalEvent?.let { instEv ->
        InstitutionalEventDetailSheet(
            event = instEv,
            meta = state.institutionalMeta,
            onOpenFullCalendar = { showInstitutionalSheet = true },
            onDismiss = { selectedInstitutionalEvent = null },
        )
    }

    // Sheet do Calendário Institucional Oficial UFRN
    if (showInstitutionalSheet) {
        InstitutionalCalendarSheet(
            meta = state.institutionalMeta,
            events = state.institutionalEvents,
            onSelectCampus = viewModel::updateInstitutionalCampus,
            onJumpToDate = { targetDate -> viewModel.selectDate(targetDate) },
            onDismiss = { showInstitutionalSheet = false },
        )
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
                    AgendaItemKind.INSTITUTIONAL -> colors.borderControl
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
    val isInstitutional = item.kind == AgendaItemKind.INSTITUTIONAL
    val container = when (item.kind) {
        AgendaItemKind.CLASS -> colors.categoryClass
        AgendaItemKind.STUDY -> colors.categoryStudy
        AgendaItemKind.ASSESSMENT_EXAM, AgendaItemKind.ASSESSMENT_WORK -> colors.categoryAssessment
        AgendaItemKind.INSTITUTIONAL -> colors.surfaceBackground
        else -> colors.surfaceElevated
    }
    val content = when (item.kind) {
        AgendaItemKind.ASSESSMENT_EXAM, AgendaItemKind.ASSESSMENT_WORK -> colors.textOnPastel
        else -> colors.textPrimary
    }
    val borderMod = if (isInstitutional) {
        Modifier.border(1.dp, colors.borderControl, RoundedCornerShape(PautaDimens.Radius20))
    } else {
        Modifier
    }
    val kindLabel = when (item.kind) {
        AgendaItemKind.CLASS -> when (item.classOverrideType) {
            ClassOverrideType.MODIFIED -> "Aula · alterada"
            ClassOverrideType.RESCHEDULED -> "Aula · remarcada"
            ClassOverrideType.MAKEUP -> "Aula · reposição"
            else -> "Aula"
        }
        AgendaItemKind.STUDY -> if (item.recurrenceGroupId != null) {
            if (item.isRecurrenceException) "Estudo (ajustado)" else "Estudo recorrente"
        } else {
            "Estudo"
        }
        AgendaItemKind.ASSESSMENT_EXAM -> "Prova"
        AgendaItemKind.ASSESSMENT_WORK -> "Trabalho"
        AgendaItemKind.ACADEMIC_COMMITMENT -> "Compromisso"
        AgendaItemKind.INSTITUTIONAL -> {
            val range = item.institutionalStartDate?.let { start ->
                PautaFormatters.formatCompactDateRange(start, item.institutionalEndDate)
            }
            listOfNotNull(range, "Institucional").joinToString(" · ")
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius20))
            .background(container)
            .then(borderMod)
            .clickable(role = Role.Button, onClick = onClick)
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

@Composable
private fun CalendarFilterBar(
    activeFilters: Set<CalendarCategoryFilter>,
    onSelectAll: () -> Unit,
    onToggleFilter: (CalendarCategoryFilter) -> Unit,
) {
    val colors = PautaTheme.colors
    val allActive = activeFilters.size == CalendarCategoryFilter.entries.size

    Row(
        horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
    ) {
        FilterChipPill(
            label = "Todos",
            isSelected = allActive,
            onClick = onSelectAll,
        )
        CalendarCategoryFilter.entries.forEach { filter ->
            val isSelected = !allActive && filter in activeFilters
            FilterChipPill(
                label = filter.label,
                isSelected = isSelected,
                onClick = { onToggleFilter(filter) },
            )
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colors = PautaTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = PautaDimens.TouchTarget)
            .clip(RoundedCornerShape(PautaDimens.Radius16))
            .background(if (isSelected) colors.actionPrimary else colors.surfaceElevated)
            .semantics { selected = isSelected }
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = PautaDimens.Space16),
    ) {
        Text(
            text = label,
            style = PautaTextStyles.Caption13.copy(
                color = if (isSelected) colors.actionOnPrimary else colors.textPrimary,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun WeeklyTimetableDaySection(
    day: WeeklyTimetableDay,
    onSlotClick: (WeeklyTimetableEntry.ClassSlot) -> Unit,
    onRestoreCanceled: (app.pauta.domain.model.CanceledClassSlot) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = PautaFormatters.formatWeekdayDate(day.date),
                style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
            )
            if (day.holidayLabel != null) {
                Text(
                    text = day.holidayLabel,
                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                )
            }
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space8))

        if (day.entries.isEmpty() && day.canceledClasses.isEmpty()) {
            Text(
                text = if (day.holidayLabel != null) "Sem aulas (suspensão institucional)" else "Sem aulas neste dia.",
                style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
            )
        } else {
            day.entries.forEach { entry ->
                when (entry) {
                    is WeeklyTimetableEntry.ClassSlot -> {
                        val badge = when (entry.overrideType) {
                            ClassOverrideType.MODIFIED -> "Alterada"
                            ClassOverrideType.RESCHEDULED -> "Remarcada"
                            ClassOverrideType.MAKEUP -> "Reposição"
                            else -> null
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = PautaDimens.Space8)
                                .clip(RoundedCornerShape(PautaDimens.Radius18))
                                .background(colors.categoryClass)
                                .border(0.75.dp, colors.borderSubtle.copy(alpha = 0.5f), RoundedCornerShape(PautaDimens.Radius18))
                                .clickable(role = Role.Button) { onSlotClick(entry) }
                                .padding(horizontal = PautaDimens.Space16, vertical = PautaDimens.Space12),
                        ) {
                            Column(modifier = Modifier.width(62.dp)) {
                                Text(
                                    text = "${PautaFormatters.formatHeaderDayOfWeek(day.date.dayOfWeek)} ${day.date.dayOfMonth}",
                                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                                )
                                Text(
                                    text = PautaFormatters.formatTime(entry.startTime),
                                    style = PautaTextStyles.Label14.copy(color = colors.textPrimary),
                                )
                                Text(
                                    text = PautaFormatters.formatTime(entry.endTime),
                                    style = PautaTextStyles.Caption13.copy(color = colors.textPrimary.copy(alpha = 0.78f)),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(colors.actionAccent),
                            )
                            Spacer(modifier = Modifier.width(PautaDimens.Space12))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.courseName,
                                    style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                                )
                                val locationLine = listOfNotNull(entry.location, entry.note).joinToString(" · ")
                                if (locationLine.isNotEmpty()) {
                                    Text(
                                        text = locationLine,
                                        style = PautaTextStyles.Caption13.copy(color = colors.textPrimary.copy(alpha = 0.82f)),
                                    )
                                }
                                if (badge != null) {
                                    Text(
                                        text = badge,
                                        style = PautaTextStyles.Caption13.copy(color = colors.actionAccent),
                                    )
                                }
                            }
                        }
                    }
                    is WeeklyTimetableEntry.FreeGap -> {
                        val h = entry.durationMinutes / 60
                        val m = entry.durationMinutes % 60
                        val durLabel = when {
                            h > 0 && m > 0 -> "${h}h ${m.toString().padStart(2, '0')}min livres"
                            h > 0 -> "${h}h livres"
                            else -> "${m} min livres"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = PautaDimens.Space8, top = 2.dp),
                        ) {
                            Text(
                                text = "$durLabel · ${PautaFormatters.formatTime(entry.startTime)}–${PautaFormatters.formatTime(entry.endTime)}",
                                style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                            )
                        }
                    }
                }
            }

            day.canceledClasses.forEach { canceled ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = PautaDimens.Space8)
                        .clip(RoundedCornerShape(PautaDimens.Radius18))
                        .background(colors.surfaceBackground)
                        .border(1.dp, colors.borderControl, RoundedCornerShape(PautaDimens.Radius18))
                        .padding(start = PautaDimens.Space16, end = PautaDimens.Space8, top = PautaDimens.Space8, bottom = PautaDimens.Space8),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = canceled.courseName,
                            style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
                        )
                        val timeText = if (canceled.originalStartTime != null && canceled.originalEndTime != null) {
                            "${PautaFormatters.formatTime(canceled.originalStartTime)}–${PautaFormatters.formatTime(canceled.originalEndTime)}"
                        } else {
                            null
                        }
                        val meta = listOfNotNull("Cancelada", timeText, canceled.note).joinToString(" · ")
                        Text(
                            text = meta,
                            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                        )
                    }
                    PautaTextButton(
                        text = "Restaurar",
                        onClick = { onRestoreCanceled(canceled) },
                        color = colors.actionAccent,
                    )
                }
            }
        }
    }
}
