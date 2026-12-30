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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.components.PautaTextField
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
    val bottomPadding = LocalPautaBottomBarPadding.current
    var showNewEventSheet by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = bottomPadding + PautaDimens.Space24),
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground),
    ) {
        item {
            PautaRootHeader(
                contextLabel = state.activeTermCode ?: "Agenda",
                title = "Calendário",
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
        }

        // Segmentação Mês/Semana única
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                    .clip(RoundedCornerShape(PautaDimens.Radius20))
                    .background(colors.surfaceElevated)
                    .padding(4.dp),
            ) {
                listOf(CalendarMode.MONTH to "Mês", CalendarMode.WEEK to "Semana").forEach { (itemMode, label) ->
                    val isSelected = state.mode == itemMode
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = PautaDimens.TouchTarget)
                            .clip(RoundedCornerShape(PautaDimens.Radius16))
                            .background(if (isSelected) colors.actionPrimary else colors.surfaceElevated)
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
                    .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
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
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                    ) {
                        // Cabeçalho Seg a Dom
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
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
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
                        modifier = Modifier.padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                    )
                }
            } else {
                items(state.selectedDayItems, key = { it.key }) { item ->
                    CalendarEventRow(
                        item = item,
                        onClick = { item.courseId?.let(onOpenCourse) },
                        modifier = Modifier
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                            .padding(bottom = PautaDimens.Space8),
                    )
                }
            }
        } else {
            // Modo Semana: cabeçalho 7 dias + grupos por dia
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                ) {
                    AgendaResolver.weekDatesFor(state.selectedDate).forEach { date ->
                        val isSelected = date == state.selectedDate
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 60.dp)
                                .clip(RoundedCornerShape(PautaDimens.Radius16))
                                .background(if (isSelected) colors.navSelection else colors.surfaceElevated)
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
                        .padding(bottom = PautaDimens.Space16),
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
                            CalendarEventRow(
                                item = item,
                                onClick = { item.courseId?.let(onOpenCourse) },
                                modifier = Modifier.padding(bottom = PautaDimens.Space8),
                            )
                        }
                    }
                }
            }
        }
    }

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
        ) {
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
                        onSuccess = { showNewEventSheet = false },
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
