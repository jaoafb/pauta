package app.pauta.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pauta.R
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalCalendarMeta
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.RecurrenceEditScope
import app.pauta.domain.model.ScheduleConflict
import app.pauta.domain.model.UfrnCampus
import app.pauta.domain.rules.StudyScheduleRules
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.PautaIconButton
import app.pauta.ui.components.PautaModalSheet
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaSheetExitMode
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.components.PautaTextField
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

enum class NewCalendarItemChoice {
    ASSESSMENT,
    STUDY,
    MAKEUP,
    COMMITMENT,
}

/** Seletor inicial "+ Novo compromisso" conforme prancha 09 do Figma. */
@Composable
fun NewItemTypeChooserSheet(
    selectedDate: LocalDate,
    onSelect: (NewCalendarItemChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    PautaModalSheet(
        title = "Novo compromisso",
        subtitle = PautaFormatters.formatWeekdayDate(selectedDate),
        onDismiss = onDismiss,
    ) { sheetController ->
        listOf(
            Triple(NewCalendarItemChoice.ASSESSMENT, "Avaliação", "Prova ou trabalho"),
            Triple(NewCalendarItemChoice.STUDY, "Horário de estudo", "Pontual ou recorrente"),
            Triple(NewCalendarItemChoice.MAKEUP, "Aula de reposição", "Excepcional, inclusive fim de semana"),
            Triple(NewCalendarItemChoice.COMMITMENT, "Compromisso acadêmico", "Outro compromisso"),
        ).forEachIndexed { idx, (choice, label, sub) ->
            if (idx > 0) Spacer(modifier = Modifier.height(PautaDimens.Space12))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .clip(RoundedCornerShape(PautaDimens.Radius20))
                    .background(colors.surfaceElevated)
                    .clickable(role = Role.Button) {
                        sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                            onDismiss()
                            onSelect(choice)
                        }
                    }
                    .padding(horizontal = PautaDimens.Space16, vertical = PautaDimens.Space12),
            ) {
                Text(
                    text = label,
                    style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                )
                Text(
                    text = sub,
                    style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                )
            }
        }
    }
}

/**
 * Sheet de criação e edição de horário de estudo (pontual ou recorrente semanalmente, seg–dom),
 * com detecção clara de conflitos sem reorganizar automaticamente a agenda.
 */
@Composable
fun StudyScheduleSheet(
    initialEvent: AcademicEvent?,
    defaultDate: LocalDate,
    availableCourses: List<CourseOffering>,
    officialBounds: OfficialTermBounds?,
    onPreviewConflicts: (
        startDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        repeatWeekly: Boolean,
        daysOfWeek: Set<DayOfWeek>,
        untilDate: LocalDate?,
        ignoreEventIds: Set<Long>,
    ) -> List<ScheduleConflict>,
    onSaveCreate: (
        title: String?,
        courseId: Long?,
        startDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        repeatWeekly: Boolean,
        daysOfWeek: Set<DayOfWeek>,
        untilDate: LocalDate?,
        skipConflicts: Boolean,
        onDone: (List<Long>) -> Unit,
        onErr: (String, List<ScheduleConflict>) -> Unit,
    ) -> Unit,
    onSaveUpdate: (
        scope: RecurrenceEditScope,
        title: String?,
        courseId: Long?,
        date: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        status: EventStatus,
        repeatWeekly: Boolean,
        daysOfWeek: Set<DayOfWeek>,
        untilDate: LocalDate?,
        skipConflicts: Boolean,
        onDone: () -> Unit,
        onErr: (String, List<ScheduleConflict>) -> Unit,
    ) -> Unit,
    onRequestDelete: ((RecurrenceEditScope) -> Unit)? = null,
    onOpenCourse: ((Long) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val isEditing = initialEvent != null
    val isRecurringEvent = initialEvent?.recurrenceGroupId != null

    var scope by remember(initialEvent?.id) {
        mutableStateOf(RecurrenceEditScope.SINGLE_OCCURRENCE)
    }
    var selectedCourseId by remember(initialEvent?.id) { mutableStateOf(initialEvent?.courseId) }
    var title by remember(initialEvent?.id) { mutableStateOf(initialEvent?.title.orEmpty()) }
    var startDate by remember(initialEvent?.id) { mutableStateOf(initialEvent?.date ?: defaultDate) }
    var startRaw by remember(initialEvent?.id) {
        mutableStateOf(initialEvent?.startTime?.let(PautaFormatters::formatTime) ?: "16:00")
    }
    var endRaw by remember(initialEvent?.id) {
        mutableStateOf(initialEvent?.endTime?.let(PautaFormatters::formatTime) ?: "17:00")
    }
    var location by remember(initialEvent?.id) { mutableStateOf(initialEvent?.location.orEmpty()) }
    var isDone by remember(initialEvent?.id) { mutableStateOf(initialEvent?.status == EventStatus.DONE) }
    var repeatWeekly by remember(initialEvent?.id) { mutableStateOf(isRecurringEvent) }
    var selectedDays by remember(initialEvent?.id) {
        mutableStateOf(
            StudyScheduleRules.parseDaysMask(initialEvent?.recurrenceDaysMask)
                .ifEmpty { setOf(initialEvent?.date?.dayOfWeek ?: defaultDate.dayOfWeek) },
        )
    }
    var untilDate by remember(initialEvent?.id) {
        val suggested = initialEvent?.recurrenceUntil
            ?: officialBounds?.endDate?.takeIf { !it.isBefore(defaultDate) }
            ?: defaultDate.plusWeeks(8)
        mutableStateOf(suggested)
    }
    var skipConflictingDates by remember(initialEvent?.id) { mutableStateOf(false) }
    var formError by remember(initialEvent?.id) { mutableStateOf<String?>(null) }

    val parsedStart = runCatching { LocalTime.parse(startRaw.trim()) }.getOrNull()
    val parsedEnd = runCatching { LocalTime.parse(endRaw.trim()) }.getOrNull()
    val effectiveRepeat = if (isEditing && isRecurringEvent && scope == RecurrenceEditScope.SINGLE_OCCURRENCE) {
        false
    } else {
        repeatWeekly
    }
    val liveConflicts = remember(
        startDate,
        parsedStart,
        parsedEnd,
        effectiveRepeat,
        selectedDays,
        untilDate,
        initialEvent?.id,
        scope,
    ) {
        if (parsedStart != null && parsedEnd != null && parsedEnd.isAfter(parsedStart)) {
            val ignore = if (initialEvent == null) {
                emptySet()
            } else if (isRecurringEvent && scope == RecurrenceEditScope.ENTIRE_SERIES) {
                // O ViewModel/Service ignora toda a série no save; para prévia local ignoramos ao menos este ID.
                setOf(initialEvent.id)
            } else {
                setOf(initialEvent.id)
            }
            onPreviewConflicts(
                startDate,
                parsedStart,
                parsedEnd,
                effectiveRepeat,
                selectedDays,
                if (effectiveRepeat) untilDate else null,
                ignore,
            )
        } else {
            emptyList()
        }
    }

    PautaModalSheet(
        title = if (isEditing) "Editar horário de estudo" else "Horário de estudo",
        subtitle = if (isEditing && isRecurringEvent) "Parte de uma série recorrente" else PautaFormatters.formatWeekdayDate(startDate),
        onDismiss = onDismiss,
    ) { sheetController ->
        // Seletor de escopo para série recorrente
        if (isEditing && isRecurringEvent) {
            Text(
                text = "Aplicar alterações em",
                style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8)) {
                listOf(
                    RecurrenceEditScope.SINGLE_OCCURRENCE to "Só esta data",
                    RecurrenceEditScope.ENTIRE_SERIES to "Toda a série",
                ).forEach { (itemScope, label) ->
                    val isSelected = scope == itemScope
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = PautaDimens.TouchTarget)
                            .clip(RoundedCornerShape(PautaDimens.Radius16))
                            .background(if (isSelected) colors.actionPrimary else colors.surfaceElevated)
                            .semantics { selected = isSelected }
                            .clickable(role = Role.RadioButton) { scope = itemScope },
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

        // Associação opcional à disciplina
        if (availableCourses.isNotEmpty()) {
            Text(
                text = "Disciplina (opcional)",
                style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                val noneSelected = selectedCourseId == null
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = PautaDimens.TouchTarget)
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .background(if (noneSelected) colors.categoryStudy else colors.surfaceElevated)
                        .semantics { selected = noneSelected }
                        .clickable(role = Role.RadioButton) { selectedCourseId = null }
                        .padding(horizontal = PautaDimens.Space16),
                ) {
                    Text(
                        text = "Sem disciplina",
                        style = PautaTextStyles.Caption13.copy(color = colors.textPrimary),
                        maxLines = 1,
                    )
                }
                availableCourses.forEach { course ->
                    val isSelected = selectedCourseId == course.id
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = PautaDimens.TouchTarget)
                            .clip(RoundedCornerShape(PautaDimens.Radius16))
                            .background(if (isSelected) colors.categoryStudy else colors.surfaceElevated)
                            .semantics { selected = isSelected }
                            .clickable(role = Role.RadioButton) {
                                selectedCourseId = course.id
                                if (title.isBlank()) {
                                    title = "Estudo · ${course.name}"
                                }
                            }
                            .padding(horizontal = PautaDimens.Space16),
                    ) {
                        Text(
                            text = course.name,
                            style = PautaTextStyles.Caption13.copy(color = colors.textPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
        }

        PautaTextField(
            label = "Título (opcional)",
            value = title,
            onValueChange = { title = it; formError = null },
            placeholder = "Ex.: Revisão para prova",
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))

        Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12)) {
            PautaTextField(
                label = "Início (HH:mm)",
                value = startRaw,
                onValueChange = { startRaw = it; formError = null },
                placeholder = "16:00",
                modifier = Modifier.weight(1f),
            )
            PautaTextField(
                label = "Término (HH:mm)",
                value = endRaw,
                onValueChange = { endRaw = it; formError = null },
                placeholder = "17:00",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        PautaTextField(
            label = "Local (opcional)",
            value = location,
            onValueChange = { location = it },
            placeholder = "Ex.: Biblioteca",
            imeAction = ImeAction.Done,
        )

        if (!isEditing || !isRecurringEvent || scope == RecurrenceEditScope.ENTIRE_SERIES) {
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = PautaDimens.TouchTarget),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Repetir semanalmente",
                        style = PautaTextStyles.Body16.copy(color = colors.textPrimary),
                    )
                    Text(
                        text = "Inclui fins de semana",
                        style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                    )
                }
                Switch(checked = repeatWeekly, onCheckedChange = {
                    repeatWeekly = it
                    formError = null
                })
            }
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Text(
            text = if (effectiveRepeat) "Data inicial" else "Data",
            style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PautaDimens.Radius18))
                .background(colors.surfaceElevated)
                .padding(horizontal = PautaDimens.Space8, vertical = PautaDimens.Space4),
        ) {
            PautaIconButton(
                iconRes = R.drawable.ic_chevron_left,
                contentDescription = "Dia anterior",
                onClick = { startDate = startDate.minusDays(1) },
            )
            Text(
                text = PautaFormatters.formatWeekdayDate(startDate),
                style = PautaTextStyles.Label14.copy(color = colors.textPrimary),
            )
            PautaIconButton(
                iconRes = R.drawable.ic_chevron_right,
                contentDescription = "Próximo dia",
                onClick = {
                    startDate = startDate.plusDays(1)
                    if (untilDate.isBefore(startDate)) untilDate = startDate
                },
            )
        }

        if (effectiveRepeat) {
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            Text(
                text = "Dias da semana (segunda a domingo)",
                style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                DayOfWeek.entries.forEach { day ->
                    val isSelected = day in selectedDays
                    val fullDay = PautaFormatters.formatShortDayOfWeek(day)
                    val chipLabel = if (fontScale > 1.35f) fullDay.take(1) else fullDay
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = PautaDimens.TouchTarget)
                            .clip(RoundedCornerShape(PautaDimens.Radius12))
                            .background(if (isSelected) colors.actionPrimary else colors.surfaceElevated)
                            .semantics {
                                selected = isSelected
                                contentDescription = fullDay
                            }
                            .clickable(role = Role.Checkbox) {
                                selectedDays = if (isSelected) selectedDays - day else selectedDays + day
                                formError = null
                            },
                    ) {
                        Text(
                            text = chipLabel,
                            style = PautaTextStyles.Caption13.copy(
                                color = if (isSelected) colors.actionOnPrimary else colors.textPrimary,
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Repetir até",
                    style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
                )
                if (officialBounds != null && !officialBounds.endDate.isBefore(startDate)) {
                    PautaTextButton(
                        text = "Fim de ${officialBounds.termCode}",
                        onClick = { untilDate = officialBounds.endDate },
                        color = colors.actionAccent,
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PautaDimens.Radius18))
                    .background(colors.surfaceElevated)
                    .padding(horizontal = PautaDimens.Space8, vertical = PautaDimens.Space4),
            ) {
                PautaIconButton(
                    iconRes = R.drawable.ic_chevron_left,
                    contentDescription = "Semana anterior",
                    onClick = {
                        val candidate = untilDate.minusWeeks(1)
                        untilDate = if (candidate.isBefore(startDate)) startDate else candidate
                    },
                )
                Text(
                    text = PautaFormatters.formatShortDate(untilDate),
                    style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                )
                PautaIconButton(
                    iconRes = R.drawable.ic_chevron_right,
                    contentDescription = "Próxima semana",
                    onClick = { untilDate = untilDate.plusWeeks(1) },
                )
            }
        }

        // Toggle explícito "Marcar como realizado" (sem cronômetro)
        if (isEditing && (!isRecurringEvent || scope == RecurrenceEditScope.SINGLE_OCCURRENCE)) {
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = PautaDimens.TouchTarget),
            ) {
                Text(
                    text = "Marcar como realizado",
                    style = PautaTextStyles.Body16.copy(color = colors.textPrimary),
                )
                Switch(checked = isDone, onCheckedChange = { isDone = it })
            }
        }

        // Bloco transparente de conflitos (sem reorganizar automaticamente a agenda)
        if (liveConflicts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PautaDimens.Radius18))
                    .background(colors.categoryAssessment)
                    .padding(PautaDimens.Space12),
            ) {
                val countLabel = if (liveConflicts.size == 1) {
                    "1 conflito encontrado"
                } else {
                    "${liveConflicts.size} conflitos encontrados"
                }
                Text(
                    text = countLabel,
                    style = PautaTextStyles.Label14.copy(color = colors.textOnPastel),
                )
                Spacer(modifier = Modifier.height(4.dp))
                liveConflicts.take(4).forEach { conflict ->
                    val timeText = buildString {
                        append(PautaFormatters.formatTime(conflict.startTime))
                        conflict.endTime?.let {
                            append("–")
                            append(PautaFormatters.formatTime(it))
                        }
                    }
                    Text(
                        text = "• ${PautaFormatters.formatDayMonth(conflict.date)} · $timeText · ${conflict.title}",
                        style = PautaTextStyles.Caption13.copy(color = colors.textOnPastel),
                    )
                }
                if (liveConflicts.size > 4) {
                    Text(
                        text = "E mais ${liveConflicts.size - 4} conflito(s).",
                        style = PautaTextStyles.Caption13.copy(color = colors.textOnPastel.copy(alpha = 0.85f)),
                    )
                }
                if (effectiveRepeat) {
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Ignorar datas com conflito",
                            style = PautaTextStyles.Caption13.copy(color = colors.textOnPastel),
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = skipConflictingDates,
                            onCheckedChange = { skipConflictingDates = it; formError = null },
                        )
                    }
                }
            }
        }

        if (formError != null) {
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
            Text(
                text = formError!!,
                style = PautaTextStyles.Caption13.copy(color = colors.feedbackError),
            )
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space24))
        PautaPrimaryButton(
            text = if (isEditing) "Salvar alterações" else "Adicionar horário",
            onClick = {
                if (parsedStart == null || parsedEnd == null) {
                    formError = "Use o formato HH:mm para início e término."
                    return@PautaPrimaryButton
                }
                if (!parsedEnd.isAfter(parsedStart)) {
                    formError = "O horário de término deve ser depois do início."
                    return@PautaPrimaryButton
                }
                if (effectiveRepeat && selectedDays.isEmpty()) {
                    formError = "Selecione pelo menos um dia da semana."
                    return@PautaPrimaryButton
                }
                if (effectiveRepeat && untilDate.isBefore(startDate)) {
                    formError = "A data final deve ser igual ou posterior à inicial."
                    return@PautaPrimaryButton
                }
                if (!isEditing) {
                    onSaveCreate(
                        title,
                        selectedCourseId,
                        startDate,
                        parsedStart,
                        parsedEnd,
                        location,
                        effectiveRepeat,
                        selectedDays,
                        if (effectiveRepeat) untilDate else null,
                        skipConflictingDates,
                        { sheetController.dismissWith(PautaSheetExitMode.EVENT_11A, onDismiss) },
                        { msg, _ -> formError = msg },
                    )
                } else {
                    onSaveUpdate(
                        scope,
                        title,
                        selectedCourseId,
                        startDate,
                        parsedStart,
                        parsedEnd,
                        location,
                        if (isDone) EventStatus.DONE else EventStatus.PLANNED,
                        effectiveRepeat,
                        selectedDays,
                        if (effectiveRepeat) untilDate else null,
                        skipConflictingDates,
                        { sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A, onDismiss) },
                        { msg, _ -> formError = msg },
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (isEditing && initialEvent?.courseId != null && onOpenCourse != null) {
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
            PautaTextButton(
                text = "Abrir disciplina",
                onClick = {
                    sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                        onDismiss()
                        onOpenCourse(initialEvent.courseId)
                    }
                },
                color = colors.actionAccent,
                fullWidth = true,
            )
        }

        if (isEditing && onRequestDelete != null) {
            Spacer(modifier = Modifier.height(PautaDimens.Space4))
            PautaTextButton(
                text = if (isRecurringEvent && scope == RecurrenceEditScope.ENTIRE_SERIES) {
                    "Excluir toda a série"
                } else {
                    "Excluir horário"
                },
                onClick = {
                    sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                        onDismiss()
                        onRequestDelete(scope)
                    }
                },
                color = colors.feedbackError,
                fullWidth = true,
            )
        }
    }
}

/**
 * Sheet de detalhe de um evento ou marco institucional (prancha 23), exibindo o nome completo,
 * categoria/fonte UFRN, abertura, encerramento e intervalo integral, sem alterar o evento.
 */
@Composable
fun InstitutionalEventDetailSheet(
    event: InstitutionalCalendarEvent,
    meta: InstitutionalCalendarMeta?,
    onOpenFullCalendar: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    val endDate = event.endDate?.takeIf { it.isAfter(event.startDate) }

    PautaModalSheet(
        title = event.title,
        subtitle = "${event.category.label} · UFRN",
        onDismiss = onDismiss,
    ) { sheetController ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PautaDimens.Radius20))
                .background(colors.surfaceElevated)
                .padding(PautaDimens.Space16),
        ) {
            if (endDate != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space16),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Abertura",
                            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = PautaFormatters.formatCompactDateRange(event.startDate, null),
                            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Encerramento",
                            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = PautaFormatters.formatCompactDateRange(endDate, null),
                            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Text(
                    text = PautaFormatters.formatFullDateRange(event.startDate, endDate),
                    style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                )
            } else {
                Text(
                    text = "Data",
                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = PautaFormatters.formatFullDateRange(event.startDate, null),
                    style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                )
            }

            if (!event.description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Text(
                    text = event.description,
                    style = PautaTextStyles.Body14.copy(color = colors.textPrimary),
                )
            }
            if (event.suspendsClasses) {
                Spacer(modifier = Modifier.height(PautaDimens.Space8))
                Text(
                    text = "Suspende aulas regulares neste período.",
                    style = PautaTextStyles.Caption13.copy(color = colors.actionAccent),
                )
            }
            if (meta != null) {
                Spacer(modifier = Modifier.height(PautaDimens.Space8))
                Text(
                    text = "${meta.sourceResolution} · ${meta.sourcePublication}",
                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        PautaPrimaryButton(
            text = "Fechar",
            onClick = { sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A, onDismiss) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space4))
        PautaTextButton(
            text = "Ver calendário UFRN completo",
            onClick = {
                sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                    onDismiss()
                    onOpenFullCalendar()
                }
            },
            color = colors.actionAccent,
            fullWidth = true,
        )
    }
}

/**
 * Sheet informativo offline do Calendário Institucional oficial da UFRN (2027.1 e 2027.2),
 * exibindo fonte, resolução, versão, seletor de campus e navegação rápida para qualquer data.
 */
@Composable
fun InstitutionalCalendarSheet(
    meta: InstitutionalCalendarMeta?,
    events: List<InstitutionalCalendarEvent>,
    onSelectCampus: (UfrnCampus) -> Unit,
    onJumpToDate: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    var selectedTerm by remember { mutableStateOf("2027.1") }
    val filtered = remember(events, selectedTerm) {
        events.filter { it.termCode == null || it.termCode == selectedTerm }
    }

    PautaModalSheet(
        title = "Calendário UFRN",
        subtitle = meta?.referencePeriod ?: "Sem catálogo sincronizado",
        onDismiss = onDismiss,
    ) { sheetController ->
        if (meta == null) {
            Text(
                text = "Os dados oficiais do calendário institucional estão sendo carregados localmente.",
                style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
            )
            return@PautaModalSheet
        }

        // Metadados da fonte oficial
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PautaDimens.Radius20))
                .background(colors.surfaceElevated)
                .padding(PautaDimens.Space16),
        ) {
            Text(
                text = meta.sourceTitle,
                style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = meta.sourceResolution,
                style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
            )
            Text(
                text = meta.sourcePublication,
                style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Versão local: ${meta.calendarVersion} · conferido em ${PautaFormatters.formatShortDate(meta.verifiedAt)}",
                style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
            )
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space16))

        // Seletor de Campus
        Text(
            text = "Campus (para feriados municipais)",
            style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            UfrnCampus.entries.forEach { campus ->
                val isSelected = meta.campus == campus
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = PautaDimens.TouchTarget)
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .background(if (isSelected) colors.actionPrimary else colors.surfaceElevated)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.RadioButton) { onSelectCampus(campus) }
                        .padding(horizontal = PautaDimens.Space16),
                ) {
                    Text(
                        text = campus.label,
                        style = PautaTextStyles.Caption13.copy(
                            color = if (isSelected) colors.actionOnPrimary else colors.textPrimary,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space16))

        // Filtro 2027.1 / 2027.2
        Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8)) {
            listOf("2027.1", "2027.2").forEach { code ->
                val isSelected = selectedTerm == code
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = PautaDimens.TouchTarget)
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .background(if (isSelected) colors.navSelection else colors.surfaceElevated)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.Tab) { selectedTerm = code },
                ) {
                    Text(
                        text = code,
                        style = PautaTextStyles.Label14.copy(
                            color = if (isSelected) colors.textOnPastel else colors.textPrimary,
                        ),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space16))

        filtered.forEach { ev ->
            val dateLabel = if (ev.endDate != null && ev.endDate != ev.startDate) {
                "${PautaFormatters.formatDayMonth(ev.startDate)} – ${PautaFormatters.formatDayMonth(ev.endDate)}"
            } else {
                PautaFormatters.formatShortDate(ev.startDate)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = PautaDimens.Space8)
                    .clip(RoundedCornerShape(PautaDimens.Radius16))
                    .background(colors.surfaceBackground)
                    .border(1.dp, colors.borderControl, RoundedCornerShape(PautaDimens.Radius16))
                    .clickable(role = Role.Button) {
                        sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                            onDismiss()
                            onJumpToDate(ev.startDate)
                        }
                    }
                    .padding(horizontal = PautaDimens.Space12, vertical = PautaDimens.Space12),
            ) {
                Text(
                    text = "$dateLabel · ${ev.category.label}",
                    style = PautaTextStyles.Caption13.copy(color = colors.actionAccent),
                )
                Text(
                    text = ev.title,
                    style = PautaTextStyles.Label14.copy(color = colors.textPrimary),
                )
                if (!ev.description.isNullOrBlank()) {
                    Text(
                        text = ev.description,
                        style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                    )
                }
            }
        }
    }
}

/**
 * Sheet para criar ou editar compromisso acadêmico genérico no Calendário.
 */
@Composable
fun CommitmentFormSheet(
    initialEvent: AcademicEvent?,
    defaultDate: LocalDate,
    onSubmit: (
        title: String,
        date: LocalDate,
        isAllDay: Boolean,
        startTime: LocalTime?,
        endTime: LocalTime?,
        location: String?,
        onDone: () -> Unit,
        onErr: (String) -> Unit,
    ) -> Unit,
    onRequestDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    val isEditing = initialEvent != null
    var title by remember(initialEvent?.id) { mutableStateOf(initialEvent?.title.orEmpty()) }
    var date by remember(initialEvent?.id) { mutableStateOf(initialEvent?.date ?: defaultDate) }
    var isAllDay by remember(initialEvent?.id) { mutableStateOf(initialEvent?.isAllDay ?: false) }
    var startRaw by remember(initialEvent?.id) {
        mutableStateOf(initialEvent?.startTime?.let(PautaFormatters::formatTime) ?: "14:00")
    }
    var endRaw by remember(initialEvent?.id) {
        mutableStateOf(initialEvent?.endTime?.let(PautaFormatters::formatTime) ?: "15:00")
    }
    var location by remember(initialEvent?.id) { mutableStateOf(initialEvent?.location.orEmpty()) }
    var error by remember(initialEvent?.id) { mutableStateOf<String?>(null) }

    PautaModalSheet(
        title = if (isEditing) "Editar compromisso" else "Compromisso acadêmico",
        subtitle = PautaFormatters.formatWeekdayDate(date),
        onDismiss = onDismiss,
    ) { sheetController ->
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
                .clip(RoundedCornerShape(PautaDimens.Radius18))
                .background(colors.surfaceElevated)
                .padding(horizontal = PautaDimens.Space8, vertical = PautaDimens.Space4),
        ) {
            PautaIconButton(
                iconRes = R.drawable.ic_chevron_left,
                contentDescription = "Dia anterior",
                onClick = { date = date.minusDays(1) },
            )
            Text(
                text = PautaFormatters.formatShortDate(date),
                style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
            )
            PautaIconButton(
                iconRes = R.drawable.ic_chevron_right,
                contentDescription = "Próximo dia",
                onClick = { date = date.plusDays(1) },
            )
        }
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
            text = if (isEditing) "Salvar alterações" else "Salvar compromisso",
            onClick = {
                val start = if (isAllDay) null else runCatching { LocalTime.parse(startRaw.trim()) }.getOrNull()
                val end = if (isAllDay) null else runCatching { LocalTime.parse(endRaw.trim()) }.getOrNull()
                if (!isAllDay && (start == null || end == null)) {
                    error = "Use o formato HH:mm para início e fim."
                    return@PautaPrimaryButton
                }
                val exitMode = if (isEditing) PautaSheetExitMode.RELEASE_07A else PautaSheetExitMode.EVENT_11A
                onSubmit(
                    title,
                    date,
                    isAllDay,
                    start,
                    end,
                    location,
                    { sheetController.dismissWith(exitMode, onDismiss) },
                    { error = it },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (isEditing && onRequestDelete != null) {
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
            PautaTextButton(
                text = "Excluir compromisso",
                onClick = {
                    sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                        onDismiss()
                        onRequestDelete()
                    }
                },
                color = colors.feedbackError,
                fullWidth = true,
            )
        }
    }
}

private enum class ClassOverrideActionMode {
    MENU,
    MODIFY_TIME,
    RESCHEDULE,
    CANCEL,
}

/**
 * Sheet para gerenciar alteração pontual de uma aula específica (cancelar, alterar horário/local,
 * remarcar ou editar/reverter alteração/reposição) sem modificar a grade semanal recorrente.
 */
@Composable
fun ClassOverrideSheet(
    courseName: String,
    courseId: Long,
    scheduleId: Long?,
    existingOverride: ClassSessionOverride?,
    occurrenceDate: LocalDate,
    initialStartTime: LocalTime,
    initialEndTime: LocalTime,
    initialLocation: String?,
    onCancelOccurrence: (
        courseId: Long,
        scheduleId: Long,
        originalDate: LocalDate,
        note: String?,
        onDone: () -> Unit,
        onErr: (String) -> Unit,
    ) -> Unit,
    onModifyOccurrence: (
        courseId: Long,
        scheduleId: Long,
        originalDate: LocalDate,
        newDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        note: String?,
        onDone: () -> Unit,
        onErr: (String) -> Unit,
    ) -> Unit,
    onUpdateOverride: (
        overrideId: Long,
        newDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        note: String?,
        onDone: () -> Unit,
        onErr: (String) -> Unit,
    ) -> Unit,
    onRequestDeleteOverride: (overrideId: Long, message: String) -> Unit,
    onOpenCourse: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    val isOverride = existingOverride != null
    val isMakeup = existingOverride?.type == ClassOverrideType.MAKEUP
    val originalDate = existingOverride?.originalDate ?: occurrenceDate

    var actionMode by remember(existingOverride?.id, scheduleId, occurrenceDate) {
        mutableStateOf(
            if (isOverride) {
                if (isMakeup || existingOverride?.type == ClassOverrideType.RESCHEDULED) {
                    ClassOverrideActionMode.RESCHEDULE
                } else {
                    ClassOverrideActionMode.MODIFY_TIME
                }
            } else {
                ClassOverrideActionMode.MENU
            },
        )
    }
    var targetDate by remember(existingOverride?.id, occurrenceDate) {
        mutableStateOf(existingOverride?.newDate ?: occurrenceDate)
    }
    var startRaw by remember(existingOverride?.id, initialStartTime) {
        mutableStateOf(PautaFormatters.formatTime(existingOverride?.startTime ?: initialStartTime))
    }
    var endRaw by remember(existingOverride?.id, initialEndTime) {
        mutableStateOf(PautaFormatters.formatTime(existingOverride?.endTime ?: initialEndTime))
    }
    var location by remember(existingOverride?.id, initialLocation) {
        mutableStateOf(existingOverride?.location ?: initialLocation.orEmpty())
    }
    var note by remember(existingOverride?.id) {
        mutableStateOf(existingOverride?.note.orEmpty())
    }
    var formError by remember(existingOverride?.id, actionMode) { mutableStateOf<String?>(null) }

    val subtitleText = when {
        isMakeup -> "Aula de reposição · ${PautaFormatters.formatWeekdayDate(occurrenceDate)}"
        existingOverride?.type == ClassOverrideType.RESCHEDULED ->
            "Remarcada de ${PautaFormatters.formatDayMonth(originalDate)}"
        existingOverride?.type == ClassOverrideType.MODIFIED ->
            "Alterada só nesta data · ${PautaFormatters.formatWeekdayDate(occurrenceDate)}"
        else -> "${PautaFormatters.formatWeekdayDate(occurrenceDate)} · ${PautaFormatters.formatTime(initialStartTime)}–${PautaFormatters.formatTime(initialEndTime)}"
    }

    PautaModalSheet(
        title = courseName,
        subtitle = subtitleText,
        onDismiss = onDismiss,
    ) { sheetController ->
        if (!isOverride && actionMode == ClassOverrideActionMode.MENU && scheduleId != null) {
            listOf(
                Triple(ClassOverrideActionMode.MODIFY_TIME, "Alterar horário/local", "Vale apenas para ${PautaFormatters.formatDayMonth(occurrenceDate)}"),
                Triple(ClassOverrideActionMode.RESCHEDULE, "Remarcar data", "Move só esta aula para outro dia"),
                Triple(ClassOverrideActionMode.CANCEL, "Cancelar só esta aula", "A grade semanal não é alterada"),
            ).forEachIndexed { idx, (mode, label, sub) ->
                if (idx > 0) Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(PautaDimens.Radius20))
                        .background(colors.surfaceElevated)
                        .clickable(role = Role.Button) { actionMode = mode }
                        .padding(horizontal = PautaDimens.Space16, vertical = PautaDimens.Space12),
                ) {
                    Text(
                        text = label,
                        style = PautaTextStyles.Label16.copy(
                            color = if (mode == ClassOverrideActionMode.CANCEL) colors.feedbackError else colors.textPrimary,
                        ),
                    )
                    Text(
                        text = sub,
                        style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                    )
                }
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            PautaTextButton(
                text = "Abrir disciplina",
                onClick = {
                    sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                        onDismiss()
                        onOpenCourse(courseId)
                    }
                },
                color = colors.actionAccent,
                fullWidth = true,
            )
            return@PautaModalSheet
        }

        if (actionMode == ClassOverrideActionMode.CANCEL && scheduleId != null) {
            Text(
                text = "Esta aula de ${PautaFormatters.formatWeekdayDate(occurrenceDate)} será marcada como cancelada. As demais aulas da semana permanecem inalteradas.",
                style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            PautaTextField(
                label = "Observação (opcional)",
                value = note,
                onValueChange = { note = it; formError = null },
                placeholder = "Ex.: Professor ausente",
                imeAction = ImeAction.Done,
            )
            if (formError != null) {
                Spacer(modifier = Modifier.height(PautaDimens.Space8))
                Text(
                    text = formError!!,
                    style = PautaTextStyles.Caption13.copy(color = colors.feedbackError),
                )
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            PautaPrimaryButton(
                text = "Cancelar só esta aula",
                onClick = {
                    onCancelOccurrence(
                        courseId,
                        scheduleId,
                        occurrenceDate,
                        note,
                        { sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A, onDismiss) },
                        { formError = it },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
            PautaTextButton(
                text = "Voltar às opções",
                onClick = { actionMode = ClassOverrideActionMode.MENU },
                color = colors.textSecondary,
                fullWidth = true,
            )
            return@PautaModalSheet
        }

        // MODIFY_TIME, RESCHEDULE, or editing an existing override/makeup
        if (actionMode == ClassOverrideActionMode.RESCHEDULE || isMakeup) {
            Text(
                text = "Nova data (inclui fins de semana)",
                style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PautaDimens.Radius18))
                    .background(colors.surfaceElevated)
                    .padding(horizontal = PautaDimens.Space8, vertical = PautaDimens.Space4),
            ) {
                PautaIconButton(
                    iconRes = R.drawable.ic_chevron_left,
                    contentDescription = "Dia anterior",
                    onClick = { targetDate = targetDate.minusDays(1) },
                )
                Text(
                    text = PautaFormatters.formatWeekdayDate(targetDate),
                    style = PautaTextStyles.Label14.copy(color = colors.textPrimary),
                )
                PautaIconButton(
                    iconRes = R.drawable.ic_chevron_right,
                    contentDescription = "Próximo dia",
                    onClick = { targetDate = targetDate.plusDays(1) },
                )
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12)) {
            PautaTextField(
                label = "Início (HH:mm)",
                value = startRaw,
                onValueChange = { startRaw = it; formError = null },
                placeholder = "08:00",
                modifier = Modifier.weight(1f),
            )
            PautaTextField(
                label = "Término (HH:mm)",
                value = endRaw,
                onValueChange = { endRaw = it; formError = null },
                placeholder = "09:40",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        PautaTextField(
            label = "Local (opcional)",
            value = location,
            onValueChange = { location = it },
            placeholder = "Ex.: Sala 08",
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        PautaTextField(
            label = "Observação (opcional)",
            value = note,
            onValueChange = { note = it },
            placeholder = "Ex.: Troca de sala combinada",
            imeAction = ImeAction.Done,
        )

        if (formError != null) {
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
            Text(
                text = formError!!,
                style = PautaTextStyles.Caption13.copy(color = colors.feedbackError),
            )
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space24))
        PautaPrimaryButton(
            text = when {
                isOverride -> "Salvar alteração"
                actionMode == ClassOverrideActionMode.RESCHEDULE -> "Remarcar aula"
                else -> "Salvar só nesta data"
            },
            onClick = {
                val parsedStart = runCatching { LocalTime.parse(startRaw.trim()) }.getOrNull()
                val parsedEnd = runCatching { LocalTime.parse(endRaw.trim()) }.getOrNull()
                if (parsedStart == null || parsedEnd == null) {
                    formError = "Use o formato HH:mm para início e término."
                    return@PautaPrimaryButton
                }
                if (!parsedEnd.isAfter(parsedStart)) {
                    formError = "O horário de término deve ser depois do início."
                    return@PautaPrimaryButton
                }
                if (existingOverride != null) {
                    onUpdateOverride(
                        existingOverride.id,
                        if (actionMode == ClassOverrideActionMode.RESCHEDULE || isMakeup) targetDate else (existingOverride.newDate ?: occurrenceDate),
                        parsedStart,
                        parsedEnd,
                        location,
                        note,
                        { sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A, onDismiss) },
                        { formError = it },
                    )
                } else if (scheduleId != null) {
                    val chosenDate = if (actionMode == ClassOverrideActionMode.RESCHEDULE) targetDate else occurrenceDate
                    onModifyOccurrence(
                        courseId,
                        scheduleId,
                        occurrenceDate,
                        chosenDate,
                        parsedStart,
                        parsedEnd,
                        location,
                        note,
                        { sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A, onDismiss) },
                        { formError = it },
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        if (existingOverride != null) {
            PautaTextButton(
                text = if (isMakeup) "Excluir reposição" else "Reverter para horário original",
                onClick = {
                    val msg = if (isMakeup) "Aula de reposição removida" else "Aula revertida ao horário original"
                    sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                        onDismiss()
                        onRequestDeleteOverride(existingOverride.id, msg)
                    }
                },
                color = colors.feedbackError,
                fullWidth = true,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space4))
        } else {
            PautaTextButton(
                text = "Voltar às opções",
                onClick = { actionMode = ClassOverrideActionMode.MENU },
                color = colors.textSecondary,
                fullWidth = true,
            )
        }
        PautaTextButton(
            text = "Abrir disciplina",
            onClick = {
                sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                    onDismiss()
                    onOpenCourse(courseId)
                }
            },
            color = colors.actionAccent,
            fullWidth = true,
        )
    }
}

/**
 * Sheet para cadastro de aula de reposição pontual (inclusive sábados e domingos),
 * sem alterar a grade semanal recorrente.
 */
@Composable
fun MakeupClassSheet(
    availableCourses: List<CourseOffering>,
    defaultDate: LocalDate,
    onSave: (
        courseId: Long,
        date: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        location: String?,
        note: String?,
        onDone: () -> Unit,
        onErr: (String) -> Unit,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    var selectedCourseId by remember { mutableStateOf(availableCourses.firstOrNull()?.id) }
    var date by remember { mutableStateOf(defaultDate) }
    var startRaw by remember { mutableStateOf("08:00") }
    var endRaw by remember { mutableStateOf("09:40") }
    var location by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    PautaModalSheet(
        title = "Aula de reposição",
        subtitle = "Excepcional, inclusive fim de semana",
        onDismiss = onDismiss,
    ) { sheetController ->
        if (availableCourses.isEmpty()) {
            Text(
                text = "Cadastre uma disciplina no semestre ativo antes de adicionar uma aula de reposição.",
                style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
            )
            return@PautaModalSheet
        }

        Text(
            text = "Disciplina",
            style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            availableCourses.forEach { course ->
                val isSelected = selectedCourseId == course.id
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = PautaDimens.TouchTarget)
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .background(if (isSelected) colors.categoryClass else colors.surfaceElevated)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.RadioButton) {
                            selectedCourseId = course.id
                            formError = null
                        }
                        .padding(horizontal = PautaDimens.Space16),
                ) {
                    Text(
                        text = course.name,
                        style = PautaTextStyles.Caption13.copy(color = colors.textPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Text(
            text = "Data",
            style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PautaDimens.Radius18))
                .background(colors.surfaceElevated)
                .padding(horizontal = PautaDimens.Space8, vertical = PautaDimens.Space4),
        ) {
            PautaIconButton(
                iconRes = R.drawable.ic_chevron_left,
                contentDescription = "Dia anterior",
                onClick = { date = date.minusDays(1) },
            )
            Text(
                text = PautaFormatters.formatWeekdayDate(date),
                style = PautaTextStyles.Label14.copy(color = colors.textPrimary),
            )
            PautaIconButton(
                iconRes = R.drawable.ic_chevron_right,
                contentDescription = "Próximo dia",
                onClick = { date = date.plusDays(1) },
            )
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12)) {
            PautaTextField(
                label = "Início (HH:mm)",
                value = startRaw,
                onValueChange = { startRaw = it; formError = null },
                placeholder = "08:00",
                modifier = Modifier.weight(1f),
            )
            PautaTextField(
                label = "Término (HH:mm)",
                value = endRaw,
                onValueChange = { endRaw = it; formError = null },
                placeholder = "09:40",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        PautaTextField(
            label = "Local (opcional)",
            value = location,
            onValueChange = { location = it },
            placeholder = "Ex.: Auditório B",
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        PautaTextField(
            label = "Observação (opcional)",
            value = note,
            onValueChange = { note = it },
            placeholder = "Ex.: Reposição do feriado",
            imeAction = ImeAction.Done,
        )

        if (formError != null) {
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
            Text(
                text = formError!!,
                style = PautaTextStyles.Caption13.copy(color = colors.feedbackError),
            )
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space24))
        PautaPrimaryButton(
            text = "Adicionar reposição",
            onClick = {
                val courseId = selectedCourseId
                if (courseId == null) {
                    formError = "Selecione uma disciplina."
                    return@PautaPrimaryButton
                }
                val parsedStart = runCatching { LocalTime.parse(startRaw.trim()) }.getOrNull()
                val parsedEnd = runCatching { LocalTime.parse(endRaw.trim()) }.getOrNull()
                if (parsedStart == null || parsedEnd == null) {
                    formError = "Use o formato HH:mm para início e término."
                    return@PautaPrimaryButton
                }
                if (!parsedEnd.isAfter(parsedStart)) {
                    formError = "O horário de término deve ser depois do início."
                    return@PautaPrimaryButton
                }
                onSave(
                    courseId,
                    date,
                    parsedStart,
                    parsedEnd,
                    location,
                    note,
                    { sheetController.dismissWith(PautaSheetExitMode.EVENT_11A, onDismiss) },
                    { formError = it },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
