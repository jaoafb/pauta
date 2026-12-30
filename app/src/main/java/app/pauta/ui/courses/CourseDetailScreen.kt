package app.pauta.ui.courses

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.R
import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.EventType
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.PautaConfirmDialog
import app.pauta.ui.components.PautaDetailHeader
import app.pauta.ui.components.PautaIconButton
import app.pauta.ui.components.PautaModalSheet
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaSecondaryButton
import app.pauta.ui.components.PautaSnackbarHost
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.components.PautaTextField
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun CourseDetailRoute(
    viewModel: CourseDetailViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gradeError by viewModel.gradeError.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = PautaTheme.colors
    val context = LocalContext.current

    var editingUnit by remember { mutableStateOf<GradeUnit?>(null) }
    var showAbsenceSheet by remember { mutableStateOf(false) }
    var showAssessmentSheet by remember { mutableStateOf(false) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var showMetadataSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.feedback.collect { event ->
            when (event) {
                is CourseDetailFeedback.AbsenceRegistered -> {
                    val result = snackbarHostState.showSnackbar(
                        message = "Falta registrada (${event.hoursCount}h)",
                        actionLabel = "Desfazer",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoAbsence(event.absenceId)
                    }
                }
                is CourseDetailFeedback.Message -> {
                    snackbarHostState.showSnackbar(
                        message = event.text,
                        duration = SnackbarDuration.Short,
                    )
                }
                CourseDetailFeedback.CourseDeleted -> onBack()
            }
        }
    }

    val details = state.details

    Scaffold(
        containerColor = colors.surfaceBackground,
        snackbarHost = {
            PautaSnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            PautaDetailHeader(
                contextLabel = if (details != null) "Disciplina · ${details.term.code}" else "Disciplina",
                onBack = onBack,
                trailing = if (details != null) {
                    {
                        PautaTextButton(
                            text = "Editar",
                            onClick = { showMetadataSheet = true },
                            color = colors.actionAccent,
                        )
                    }
                } else null,
            )
        },
    ) { innerPadding ->
        if (details == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                Text(
                    text = if (state.isLoading) "Carregando…" else "Disciplina não encontrada.",
                    style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
                )
            }
            return@Scaffold
        }

        LazyColumn(
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + PautaDimens.Space8,
                bottom = innerPadding.calculateBottomPadding() + PautaDimens.Space48,
                start = PautaDimens.ScreenHorizontalPadding,
                end = PautaDimens.ScreenHorizontalPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(PautaDimens.Space24),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Cabeçalho da disciplina
            item {
                Column {
                    Text(
                        text = details.course.name,
                        style = PautaTextStyles.TitleDetail40.copy(color = colors.textPrimary),
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                    if (details.schedules.isNotEmpty()) {
                        details.schedules.forEach { schedule ->
                            val line = buildString {
                                append(PautaFormatters.formatShortDayOfWeek(schedule.dayOfWeek))
                                append(" · ")
                                append(PautaFormatters.formatTime(schedule.startTime))
                                append("–")
                                append(PautaFormatters.formatTime(schedule.endTime))
                                schedule.location?.let {
                                    append(" · ")
                                    append(it)
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = line,
                                    style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                                    modifier = Modifier.weight(1f),
                                )
                                PautaIconButton(
                                    iconRes = R.drawable.ic_close,
                                    contentDescription = "Remover horário $line",
                                    onClick = { viewModel.deleteSchedule(schedule.id) },
                                    tint = colors.textSecondary,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Nenhum horário cadastrado",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                    }
                    PautaTextButton(
                        text = "+ Adicionar horário de aula",
                        onClick = { showScheduleSheet = true },
                        color = colors.actionAccent,
                    )
                }
            }

            // Seção Notas
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(PautaDimens.Radius28))
                        .background(colors.surfaceElevated)
                        .padding(PautaDimens.Space24),
                ) {
                    Text(
                        text = "Notas",
                        style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space12))
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            Text(
                                text = "Média parcial",
                                style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                            )
                            Text(
                                text = PautaFormatters.formatGrade(details.gradeSummary.partialAverage),
                                style = PautaTextStyles.NumberHighlight45.copy(color = colors.textPrimary),
                            )
                        }
                        val statusNote = when {
                            details.gradeSummary.gradedCount == 0 -> "Nenhuma nota lançada"
                            details.gradeSummary.meetsDirectApproval == true -> "Rendimento suficiente"
                            details.gradeSummary.eligibleForMakeup == true -> "Elegível à reposição"
                            details.gradeSummary.usesEqualWeightEstimate -> "Pesos iguais (estim.)"
                            else -> "${details.gradeSummary.gradedCount}/${details.gradeSummary.totalUnits} unidades"
                        }
                        Text(
                            text = statusNote,
                            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                            modifier = Modifier.padding(bottom = PautaDimens.Space8),
                        )
                    }
                    Spacer(modifier = Modifier.height(PautaDimens.Space16))
                    details.units.forEachIndexed { idx, unit ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(PautaDimens.Radius16))
                                .clickable(role = Role.Button) {
                                    viewModel.clearGradeError()
                                    editingUnit = unit
                                }
                                .padding(horizontal = PautaDimens.Space8),
                        ) {
                            Text(
                                text = unit.label,
                                style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
                            ) {
                                Text(
                                    text = PautaFormatters.formatGrade(unit.score),
                                    style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                                )
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = "Editar nota ${unit.label}",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (idx < details.units.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.borderSubtle),
                            )
                        }
                    }
                }
            }

            // Seção Faltas
            item {
                val attendance = details.attendance
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(PautaDimens.Radius28))
                        .background(colors.surfaceElevated)
                        .padding(PautaDimens.Space24),
                ) {
                    Text(
                        text = "Faltas",
                        style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space12))
                    if (attendance.isLimitKnown) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
                        ) {
                            Text(
                                text = if (attendance.isExceeded) {
                                    "+${attendance.exceededHours}"
                                } else {
                                    attendance.remainingHours.toString()
                                },
                                style = PautaTextStyles.NumberHighlight45.copy(
                                    color = if (attendance.isExceeded) colors.feedbackError else colors.textPrimary,
                                ),
                            )
                            Text(
                                text = if (attendance.isExceeded) {
                                    "horas acima do limite"
                                } else {
                                    "faltas restantes"
                                },
                                style = PautaTextStyles.Body16.copy(
                                    color = if (attendance.isExceeded) colors.feedbackError else colors.textSecondary,
                                ),
                                modifier = Modifier.padding(bottom = PautaDimens.Space8),
                            )
                        }
                        Text(
                            text = "${attendance.registeredHours} registradas · limite de ${attendance.limitHours} horas-aula",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                    } else {
                        Text(
                            text = "Limite não informado",
                            style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${attendance.registeredHours} horas-aula registradas. Informe a carga horária ou o limite em Editar.",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                    }
                    Spacer(modifier = Modifier.height(PautaDimens.Space16))
                    PautaPrimaryButton(
                        text = "+ Registrar falta",
                        onClick = { showAbsenceSheet = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (details.absences.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(PautaDimens.Space16))
                        Text(
                            text = "Registros recentes",
                            style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space8))
                        details.absences.forEach { record ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = PautaDimens.TouchTarget),
                            ) {
                                Text(
                                    text = "${PautaFormatters.formatShortDate(record.date)} · ${record.hoursCount} h-aula",
                                    style = PautaTextStyles.Body14.copy(color = colors.textPrimary),
                                    modifier = Modifier.weight(1f),
                                )
                                PautaIconButton(
                                    iconRes = R.drawable.ic_close,
                                    contentDescription = "Remover falta de ${PautaFormatters.formatShortDate(record.date)}",
                                    onClick = { viewModel.deleteAbsence(record.id) },
                                    tint = colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }

            // Seção Avaliações
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(PautaDimens.Radius28))
                        .background(colors.surfaceElevated)
                        .padding(PautaDimens.Space24),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Avaliações",
                            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                            modifier = Modifier.semantics { heading() },
                        )
                        PautaTextButton(
                            text = "+ Adicionar",
                            onClick = { showAssessmentSheet = true },
                            color = colors.actionAccent,
                        )
                    }
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                    if (details.events.isEmpty()) {
                        Text(
                            text = "Nenhuma prova ou trabalho agendado.",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                    } else {
                        details.events.forEach { event ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = PautaDimens.Space8)
                                    .clip(RoundedCornerShape(PautaDimens.Radius16))
                                    .background(colors.categoryAssessment)
                                    .padding(horizontal = PautaDimens.Space16, vertical = PautaDimens.Space12),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = event.title,
                                        style = PautaTextStyles.Label16.copy(color = colors.textOnPastel),
                                    )
                                    val sub = buildString {
                                        append(PautaFormatters.formatShortDate(event.date))
                                        event.startTime?.let {
                                            append(" · ")
                                            append(PautaFormatters.formatTime(it))
                                        }
                                    }
                                    Text(
                                        text = sub,
                                        style = PautaTextStyles.Body14.copy(color = colors.textOnPastel.copy(alpha = 0.85f)),
                                    )
                                }
                                PautaIconButton(
                                    iconRes = R.drawable.ic_close,
                                    contentDescription = "Remover ${event.title}",
                                    onClick = { viewModel.deleteEvent(event.id) },
                                    tint = colors.textOnPastel,
                                )
                            }
                        }
                    }
                }
            }

            // Seção Docente
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(PautaDimens.Radius28))
                        .background(colors.surfaceElevated)
                        .padding(PautaDimens.Space24),
                ) {
                    Text(
                        text = "Docente",
                        style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                    Text(
                        text = details.course.professorName ?: "Não informado",
                        style = PautaTextStyles.Body16.copy(color = colors.textPrimary),
                    )
                    val email = details.course.professorEmail
                    if (!email.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(PautaDimens.Space8))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = PautaDimens.TouchTarget)
                                .clip(RoundedCornerShape(PautaDimens.Radius16))
                                .clickable(role = Role.Button) {
                                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("mailto:$email")
                                    }
                                    runCatching { context.startActivity(intent) }
                                }
                                .padding(horizontal = PautaDimens.Space4),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_mail),
                                contentDescription = null,
                                tint = colors.actionAccent,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = email,
                                style = PautaTextStyles.Body14.copy(color = colors.actionAccent),
                            )
                        }
                    }
                }
            }

            item {
                PautaTextButton(
                    text = "Excluir disciplina",
                    onClick = { showDeleteConfirm = true },
                    color = colors.feedbackError,
                    fullWidth = true,
                )
            }
        }
    }

    // Sheet: Atualizar nota
    editingUnit?.let { unit ->
        var rawScore by remember(unit.id) {
            mutableStateOf(unit.score?.let(PautaFormatters::formatGrade) ?: "")
        }
        PautaModalSheet(
            title = "Atualizar nota",
            subtitle = "${details?.course?.name.orEmpty()} · ${unit.label}",
            onDismiss = {
                viewModel.clearGradeError()
                editingUnit = null
            },
        ) {
            PautaTextField(
                label = "Nota (0,0 a 10,0)",
                value = rawScore,
                onValueChange = {
                    rawScore = it
                    viewModel.clearGradeError()
                },
                placeholder = "Ex.: 8,7",
                errorMessage = gradeError,
                supportingText = "Aceita vírgula ou ponto. Zero é válido e diferente de ausência.",
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
                onImeAction = {
                    viewModel.saveGrade(unit.id, rawScore) { editingUnit = null }
                },
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            PautaPrimaryButton(
                text = "Salvar nota",
                onClick = { viewModel.saveGrade(unit.id, rawScore) { editingUnit = null } },
                isLoading = isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            if (unit.score != null) {
                Spacer(modifier = Modifier.height(PautaDimens.Space8))
                PautaTextButton(
                    text = "Remover nota (deixar sem registro)",
                    onClick = { viewModel.clearGrade(unit.id) { editingUnit = null } },
                    color = colors.feedbackError,
                    fullWidth = true,
                )
            }
        }
    }

    // Sheet: Registrar falta
    if (showAbsenceSheet && details != null) {
        var hoursCount by remember { mutableIntStateOf(1) }
        var selectedDate by remember { mutableStateOf(state.today) }
        val previewAttendance = AcademicCalculator.calculateAttendance(
            workloadHours = details.course.workloadHours,
            customLimit = details.course.customAbsenceLimit,
            absences = details.absences + AbsenceRecord(
                id = -1L,
                courseId = details.course.id,
                date = selectedDate,
                hoursCount = hoursCount,
                createdAt = Instant.EPOCH,
            ),
        )
        PautaModalSheet(
            title = "Registrar falta",
            subtitle = details.course.name,
            onDismiss = { showAbsenceSheet = false },
        ) {
            Text(
                text = "Data",
                style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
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
                    onClick = { selectedDate = selectedDate.minusDays(1) },
                )
                Text(
                    text = PautaFormatters.formatWeekdayDate(selectedDate),
                    style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                )
                PautaIconButton(
                    iconRes = R.drawable.ic_chevron_right,
                    contentDescription = "Próximo dia",
                    onClick = { selectedDate = selectedDate.plusDays(1) },
                )
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            Text(
                text = "Quantidade de horas-aula",
                style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PautaDimens.Radius18))
                    .background(colors.surfaceElevated)
                    .padding(horizontal = PautaDimens.Space8, vertical = PautaDimens.Space8),
            ) {
                PautaIconButton(
                    iconRes = R.drawable.ic_remove,
                    contentDescription = "Diminuir quantidade",
                    enabled = hoursCount > 1,
                    onClick = { if (hoursCount > 1) hoursCount-- },
                )
                Text(
                    text = "$hoursCount",
                    style = PautaTextStyles.TitleSection28.copy(color = colors.textPrimary),
                )
                PautaIconButton(
                    iconRes = R.drawable.ic_add,
                    contentDescription = "Aumentar quantidade",
                    onClick = { hoursCount++ },
                )
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            val previewText = when {
                !previewAttendance.isLimitKnown -> "Após salvar: ${previewAttendance.registeredHours} horas-aula registradas."
                previewAttendance.isExceeded -> "Atenção: após salvar, o limite será excedido em ${previewAttendance.exceededHours} horas-aula."
                else -> "Após salvar: ${previewAttendance.remainingHours} de ${previewAttendance.limitHours} faltas restantes."
            }
            Text(
                text = previewText,
                style = PautaTextStyles.Body14.copy(
                    color = if (previewAttendance.isExceeded) colors.feedbackError else colors.textSecondary,
                ),
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            PautaPrimaryButton(
                text = "Confirmar falta",
                onClick = {
                    viewModel.registerAbsence(selectedDate, hoursCount) { showAbsenceSheet = false }
                },
                isLoading = isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // Sheet: Adicionar avaliação
    if (showAssessmentSheet && details != null) {
        var type by remember { mutableStateOf(EventType.ASSESSMENT_EXAM) }
        var title by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(state.today.plusDays(7)) }
        var timeRaw by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        PautaModalSheet(
            title = "Nova avaliação",
            subtitle = details.course.name,
            onDismiss = { showAssessmentSheet = false },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8)) {
                listOf(EventType.ASSESSMENT_EXAM to "Prova", EventType.ASSESSMENT_WORK to "Trabalho").forEach { (itemType, label) ->
                    val selected = type == itemType
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = PautaDimens.TouchTarget)
                            .clip(RoundedCornerShape(PautaDimens.Radius16))
                            .background(if (selected) colors.categoryAssessment else colors.surfaceElevated)
                            .clickable(role = Role.RadioButton) { type = itemType },
                    ) {
                        Text(
                            text = label,
                            style = PautaTextStyles.Label14.copy(
                                color = if (selected) colors.textOnPastel else colors.textPrimary,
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
                placeholder = if (type == EventType.ASSESSMENT_EXAM) "Ex.: Prova · Unidade 1" else "Ex.: Seminário",
                errorMessage = error,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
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
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            PautaTextField(
                label = "Horário opcional (HH:mm)",
                value = timeRaw,
                onValueChange = { timeRaw = it; error = null },
                placeholder = "Ex.: 08:00",
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            PautaPrimaryButton(
                text = "Adicionar avaliação",
                onClick = {
                    val parsedTime = timeRaw.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                        runCatching { LocalTime.parse(raw) }.getOrNull() ?: run {
                            error = "Use o formato HH:mm (ex.: 08:00)."
                            return@PautaPrimaryButton
                        }
                    }
                    viewModel.addAssessment(
                        type = type,
                        title = title,
                        date = date,
                        startTime = parsedTime,
                        description = null,
                        onSuccess = { showAssessmentSheet = false },
                        onError = { error = it },
                    )
                },
                isLoading = isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // Sheet: Adicionar horário de aula
    if (showScheduleSheet && details != null) {
        var selectedDay by remember { mutableStateOf(DayOfWeek.MONDAY) }
        var startRaw by remember { mutableStateOf("08:00") }
        var endRaw by remember { mutableStateOf("09:50") }
        var location by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        PautaModalSheet(
            title = "Novo horário",
            subtitle = details.course.name,
            onDismiss = { showScheduleSheet = false },
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                DayOfWeek.entries.forEach { day ->
                    val selected = day == selectedDay
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(width = 56.dp, height = PautaDimens.TouchTarget)
                            .clip(RoundedCornerShape(PautaDimens.Radius16))
                            .background(if (selected) colors.actionPrimary else colors.surfaceElevated)
                            .clickable(role = Role.RadioButton) { selectedDay = day },
                    ) {
                        Text(
                            text = PautaFormatters.formatShortDayOfWeek(day),
                            style = PautaTextStyles.Label14.copy(
                                color = if (selected) colors.actionOnPrimary else colors.textPrimary,
                            ),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12)) {
                PautaTextField(
                    label = "Início",
                    value = startRaw,
                    onValueChange = { startRaw = it; error = null },
                    placeholder = "08:00",
                    modifier = Modifier.weight(1f),
                )
                PautaTextField(
                    label = "Término",
                    value = endRaw,
                    onValueChange = { endRaw = it; error = null },
                    placeholder = "09:50",
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            PautaTextField(
                label = "Sala ou local (opcional)",
                value = location,
                onValueChange = { location = it },
                placeholder = "Ex.: Setor I · Sala 06",
                errorMessage = error,
                imeAction = ImeAction.Done,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            PautaPrimaryButton(
                text = "Adicionar horário",
                onClick = {
                    val start = runCatching { LocalTime.parse(startRaw.trim()) }.getOrNull()
                    val end = runCatching { LocalTime.parse(endRaw.trim()) }.getOrNull()
                    if (start == null || end == null) {
                        error = "Use o formato HH:mm (ex.: 08:00)."
                        return@PautaPrimaryButton
                    }
                    viewModel.addSchedule(
                        dayOfWeek = selectedDay,
                        startTime = start,
                        endTime = end,
                        location = location,
                        onSuccess = { showScheduleSheet = false },
                        onError = { error = it },
                    )
                },
                isLoading = isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // Sheet: Editar metadados da disciplina
    if (showMetadataSheet && details != null) {
        var name by remember { mutableStateOf(details.course.name) }
        var workloadRaw by remember { mutableStateOf(details.course.workloadHours?.toString().orEmpty()) }
        var limitRaw by remember { mutableStateOf(details.course.customAbsenceLimit?.toString().orEmpty()) }
        var professor by remember { mutableStateOf(details.course.professorName.orEmpty()) }
        var email by remember { mutableStateOf(details.course.professorEmail.orEmpty()) }
        var error by remember { mutableStateOf<String?>(null) }

        PautaModalSheet(
            title = "Editar disciplina",
            onDismiss = { showMetadataSheet = false },
        ) {
            PautaTextField(
                label = "Nome da disciplina",
                value = name,
                onValueChange = { name = it; error = null },
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12)) {
                PautaTextField(
                    label = "Carga (h)",
                    value = workloadRaw,
                    onValueChange = { workloadRaw = it; error = null },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                )
                PautaTextField(
                    label = "Limite faltas",
                    value = limitRaw,
                    onValueChange = { limitRaw = it; error = null },
                    placeholder = "Auto",
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            PautaTextField(
                label = "Professor(a) (opcional)",
                value = professor,
                onValueChange = { professor = it },
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            PautaTextField(
                label = "E-mail do docente (opcional)",
                value = email,
                onValueChange = { email = it },
                keyboardType = KeyboardType.Email,
                errorMessage = error,
                imeAction = ImeAction.Done,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            PautaPrimaryButton(
                text = "Salvar alterações",
                onClick = {
                    val wl = workloadRaw.trim().takeIf { it.isNotEmpty() }?.let {
                        it.toIntOrNull() ?: run {
                            error = "Carga horária inválida."
                            return@PautaPrimaryButton
                        }
                    }
                    val lim = limitRaw.trim().takeIf { it.isNotEmpty() }?.let {
                        it.toIntOrNull() ?: run {
                            error = "Limite de faltas inválido."
                            return@PautaPrimaryButton
                        }
                    }
                    viewModel.updateMetadata(
                        name = name,
                        workloadHours = wl,
                        customLimit = lim,
                        professorName = professor,
                        professorEmail = email,
                        onSuccess = { showMetadataSheet = false },
                        onError = { error = it },
                    )
                },
                isLoading = isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showDeleteConfirm && details != null) {
        PautaConfirmDialog(
            title = "Excluir disciplina?",
            message = "Notas, horários e faltas de \"${details.course.name}\" serão removidos deste dispositivo.",
            confirmLabel = "Excluir",
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteCourse()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
