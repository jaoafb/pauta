package app.pauta.ui.courses

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.R
import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.EventType
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.PautaConfirmDialog
import app.pauta.ui.components.PautaDetailHeader
import app.pauta.ui.components.PautaIconButton
import app.pauta.ui.components.PautaModalSheet
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaSheetExitMode
import app.pauta.ui.components.PautaSnackbarHost
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.components.PautaTextField
import app.pauta.ui.motion.LocalPautaMotionPolicy
import app.pauta.ui.motion.PautaHapticKind
import app.pauta.ui.motion.PautaHorizontalReveal
import app.pauta.ui.motion.PautaMotionMath
import app.pauta.ui.motion.PautaMotionTokens
import app.pauta.ui.motion.PautaOriginExpandContainer
import app.pauta.ui.motion.pautaMotionClock
import app.pauta.ui.motion.rememberPautaHaptics
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime

@Composable
fun CourseDetailRoute(
    courseId: Long,
    viewModel: CourseDetailViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gradeError by viewModel.gradeError.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = PautaTheme.colors
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    val haptic = rememberPautaHaptics()
    val context = LocalContext.current

    var editingUnit by remember { mutableStateOf<GradeUnit?>(null) }
    var showSimulatorSheet by remember { mutableStateOf(false) }
    var showAbsenceSheet by remember { mutableStateOf(false) }
    var editingAbsence by remember { mutableStateOf<AbsenceRecord?>(null) }
    var pendingDeleteAbsence by remember { mutableStateOf<AbsenceRecord?>(null) }
    var showAssessmentSheet by remember { mutableStateOf(false) }
    var editingAssessment by remember { mutableStateOf<AcademicEvent?>(null) }
    var pendingDeleteEvent by remember { mutableStateOf<AcademicEvent?>(null) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var showMetadataSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // Estado da cena 08B · Limite (padrão aprovado: 250 ms, [0.4, 0, 0.2, 1])
    var absenceAnimTick by remember { mutableIntStateOf(0) }
    var absencePrevBalance by remember { mutableStateOf<String?>(null) }
    var absencePrevSummary by remember { mutableStateOf<String?>(null) }
    var absencePrevFraction by remember { mutableFloatStateOf(0f) }
    var absenceElapsedMs by remember { mutableFloatStateOf(PautaMotionTokens.S08B_ABSENCE_MS.toFloat()) }

    LaunchedEffect(absenceAnimTick) {
        if (absenceAnimTick == 0) return@LaunchedEffect
        if (policyState.value.reduced) {
            absenceElapsedMs = PautaMotionTokens.S08B_ABSENCE_MS.toFloat()
            absencePrevBalance = null
            absencePrevSummary = null
            return@LaunchedEffect
        }
        pautaMotionClock(PautaMotionTokens.S08B_ABSENCE_MS, { policyState.value }) { t ->
            absenceElapsedMs = t
        }
        absencePrevBalance = null
        absencePrevSummary = null
    }

    // Estado da cena 09A · Unidade (320 ms, [0.2, 0, 0, 1], atraso de 60 ms na média)
    var gradeAnimTick by remember { mutableIntStateOf(0) }
    var gradeAnimUnitId by remember { mutableStateOf<Long?>(null) }
    var gradePrevUnitText by remember { mutableStateOf<String?>(null) }
    var gradePrevAvgText by remember { mutableStateOf<String?>(null) }
    var gradeElapsedMs by remember { mutableFloatStateOf(PautaMotionTokens.S09_GRADE_MS.toFloat()) }

    LaunchedEffect(gradeAnimTick) {
        if (gradeAnimTick == 0) return@LaunchedEffect
        if (policyState.value.reduced) {
            gradeElapsedMs = PautaMotionTokens.S09_GRADE_MS.toFloat()
            gradePrevUnitText = null
            gradePrevAvgText = null
            return@LaunchedEffect
        }
        pautaMotionClock(PautaMotionTokens.S09_GRADE_MS, { policyState.value }) { t ->
            gradeElapsedMs = t
        }
        gradePrevUnitText = null
        gradePrevAvgText = null
    }

    // Estado da cena 10A · Inserção (revelação esquerda → direita da avaliação recém-salva)
    var recentlyAddedEventId by remember { mutableStateOf<Long?>(null) }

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
                is CourseDetailFeedback.AbsenceDeleted -> {
                    val result = snackbarHostState.showSnackbar(
                        message = "Falta removida",
                        actionLabel = "Desfazer",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.restoreAbsence(event.snapshot)
                    }
                }
                is CourseDetailFeedback.AbsenceUpdated -> {
                    val result = snackbarHostState.showSnackbar(
                        message = "Falta atualizada",
                        actionLabel = "Desfazer",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoAbsenceUpdate(event.previous)
                    }
                }
                is CourseDetailFeedback.EventDeleted -> {
                    val result = snackbarHostState.showSnackbar(
                        message = "Avaliação removida",
                        actionLabel = "Desfazer",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.restoreEvent(event.snapshot)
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
    val originCourseKey = "course_$courseId"

    PautaOriginExpandContainer(
        originKey = originCourseKey,
        openDurationMs = PautaMotionTokens.S04_EXPAND_COURSE_MS,
        openFadeEndMs = PautaMotionTokens.S04_FADE_END,
        closeDurationMs = PautaMotionTokens.S05_COLLAPSE_COURSE_MS,
        closeFadeStartMs = PautaMotionTokens.S05_FADE_START,
        originCornerRadius = PautaDimens.Radius24,
        onDismissComplete = onBack,
    ) { originController, titleOffsetYPx ->
        val handleBack = { originController.close(onBack) }
        BackHandler(onBack = handleBack)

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
                    onBack = handleBack,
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

            val s08State = PautaMotionMath.evaluateScene08B(absenceElapsedMs, policyState.value.reduced)
            val s09State = PautaMotionMath.evaluateScene09(gradeElapsedMs, policyState.value.reduced)

            LazyColumn(
                contentPadding = PaddingValues(
                    top = PautaDimens.Space8,
                    bottom = innerPadding.calculateBottomPadding() + PautaDimens.Space48,
                    start = PautaDimens.ScreenHorizontalPadding,
                    end = PautaDimens.ScreenHorizontalPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(PautaDimens.Space24),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .clipToBounds(),
            ) {
                // Cabeçalho da disciplina (título acompanha 04A/05A sem deformar letras)
                item {
                    Column {
                        Text(
                            text = details.course.name,
                            style = PautaTextStyles.TitleDetail40.copy(color = colors.textPrimary),
                            modifier = Modifier
                                .graphicsLayer { translationY = titleOffsetYPx }
                                .semantics { heading() },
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

                // Seção Notas (Cena 09A · Unidade)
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
                                text = "Notas",
                                style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                                modifier = Modifier.semantics { heading() },
                            )
                            PautaTextButton(
                                text = "Simular média",
                                onClick = { showSimulatorSheet = true },
                                color = colors.actionAccent,
                            )
                        }
                        Spacer(modifier = Modifier.height(PautaDimens.Space12))
                        val displayAverage = details.gradeSummary.partialAverage ?: details.course.finalGrade
                        val isConsolidatedFinal = details.gradeSummary.partialAverage == null && details.course.finalGrade != null
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                Text(
                                    text = if (isConsolidatedFinal) "Média final" else "Média parcial",
                                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                                )
                                Box {
                                    if (gradePrevAvgText != null && s09State.prevAvgOpacity > 0.01f) {
                                        Text(
                                            text = gradePrevAvgText!!,
                                            style = PautaTextStyles.NumberHighlight45.copy(color = colors.textPrimary),
                                            modifier = Modifier.graphicsLayer { alpha = s09State.prevAvgOpacity },
                                        )
                                    }
                                    Text(
                                        text = PautaFormatters.formatGrade(displayAverage),
                                        style = PautaTextStyles.NumberHighlight45.copy(color = colors.textPrimary),
                                        modifier = Modifier.graphicsLayer {
                                            if (gradeAnimTick > 0) {
                                                alpha = s09State.newAvgFraction
                                                translationY = PautaMotionMath.lerp(
                                                    PautaMotionTokens.GradeValueShiftY.toPx(),
                                                    0f,
                                                    s09State.newAvgFraction,
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                            val statusNote = when {
                                isConsolidatedFinal -> "Consolidada (Histórico)"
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
                            val isAnimatedUnit = gradeAnimTick > 0 && gradeAnimUnitId == unit.id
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = unit.label,
                                        style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                                    )
                                    unit.weight?.let { w ->
                                        Text(
                                            text = "Peso ${w.stripTrailingZeros().toPlainString().replace('.', ',')}",
                                            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
                                ) {
                                    Box {
                                        if (isAnimatedUnit && gradePrevUnitText != null && s09State.prevUnitOpacity > 0.01f) {
                                            Text(
                                                text = gradePrevUnitText!!,
                                                style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                                                modifier = Modifier.graphicsLayer { alpha = s09State.prevUnitOpacity },
                                            )
                                        }
                                        Text(
                                            text = PautaFormatters.formatGrade(unit.score),
                                            style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                                            modifier = Modifier.graphicsLayer {
                                                if (isAnimatedUnit) {
                                                    alpha = s09State.newUnitFraction
                                                    translationY = PautaMotionMath.lerp(
                                                        PautaMotionTokens.GradeValueShiftY.toPx(),
                                                        0f,
                                                        s09State.newUnitFraction,
                                                    )
                                                }
                                            },
                                        )
                                    }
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

                // Seção Faltas (Cena 08B · Limite — padrão aprovado)
                item {
                    val attendance = details.attendance
                    val currentBalanceLabel = if (attendance.isExceeded) {
                        "+${attendance.exceededHours}"
                    } else {
                        attendance.remainingHours.toString()
                    }
                    val currentSummaryLabel = "${attendance.registeredHours} registradas · limite de ${attendance.limitHours} horas-aula"
                    val targetFraction = if (attendance.isLimitKnown && (attendance.limitHours ?: 0) > 0) {
                        (attendance.registeredHours.toFloat() / attendance.limitHours!!.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val displayedFraction = if (absenceAnimTick > 0) {
                        PautaMotionMath.lerp(absencePrevFraction, targetFraction, s08State.barFraction)
                    } else {
                        targetFraction
                    }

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
                                Box {
                                    if (absencePrevBalance != null && s08State.prevOpacity > 0.01f) {
                                        Text(
                                            text = absencePrevBalance!!,
                                            style = PautaTextStyles.NumberHighlight45.copy(color = colors.textPrimary),
                                            modifier = Modifier.graphicsLayer { alpha = s08State.prevOpacity },
                                        )
                                    }
                                    Text(
                                        text = currentBalanceLabel,
                                        style = PautaTextStyles.NumberHighlight45.copy(
                                            color = if (attendance.isExceeded) colors.feedbackError else colors.textPrimary,
                                        ),
                                        modifier = Modifier.graphicsLayer {
                                            if (absenceAnimTick > 0) alpha = s08State.newOpacity
                                        },
                                    )
                                }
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
                            Box {
                                if (absencePrevSummary != null && s08State.prevOpacity > 0.01f) {
                                    Text(
                                        text = absencePrevSummary!!,
                                        style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                                        modifier = Modifier.graphicsLayer { alpha = s08State.prevOpacity },
                                    )
                                }
                                Text(
                                    text = currentSummaryLabel,
                                    style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                                    modifier = Modifier.graphicsLayer {
                                        if (absenceAnimTick > 0) alpha = s08State.newOpacity
                                    },
                                )
                            }
                            Spacer(modifier = Modifier.height(PautaDimens.Space12))
                            // Barra proporcional do limite de faltas (cena 08B: scaleX sem deformar texto)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.borderSubtle),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight()
                                        .graphicsLayer {
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                            scaleX = displayedFraction
                                        }
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            if (attendance.isExceeded) colors.feedbackError else colors.actionAccent,
                                        ),
                                )
                            }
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
                                        .heightIn(min = PautaDimens.TouchTarget)
                                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                                        .clickable(role = Role.Button) { editingAbsence = record }
                                        .padding(horizontal = PautaDimens.Space4),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${PautaFormatters.formatShortDate(record.date)} · ${record.hoursCount} h-aula",
                                            style = PautaTextStyles.Body14.copy(color = colors.textPrimary),
                                        )
                                        if (!record.note.isNullOrBlank()) {
                                            Text(
                                                text = record.note,
                                                style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    PautaIconButton(
                                        iconRes = R.drawable.ic_close,
                                        contentDescription = "Remover falta de ${PautaFormatters.formatShortDate(record.date)}",
                                        onClick = { pendingDeleteAbsence = record },
                                        tint = colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                // Seção Avaliações (Cena 10A · Inserção)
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
                                PautaHorizontalReveal(
                                    animate = recentlyAddedEventId == event.id,
                                    startDelayMs = PautaMotionTokens.S10_CARD_START,
                                    endMs = PautaMotionTokens.S10_CARD_END,
                                    modifier = Modifier.padding(vertical = PautaDimens.Space8),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(PautaDimens.Radius16))
                                            .background(colors.categoryAssessment)
                                            .clickable(role = Role.Button) { editingAssessment = event }
                                            .padding(horizontal = PautaDimens.Space16, vertical = PautaDimens.Space12),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = event.title,
                                                style = PautaTextStyles.Label16.copy(color = colors.textOnPastel),
                                            )
                                            val sub = buildString {
                                                append(if (event.type == EventType.ASSESSMENT_WORK) "Trabalho" else "Prova")
                                                event.unitNumber?.let { append(" · U$it") }
                                                append(" · ")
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
                                            onClick = { pendingDeleteEvent = event },
                                            tint = colors.textOnPastel,
                                        )
                                    }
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
    }

    // Sheet: Atualizar nota + peso opcional (saída 09A sem repetir 07A)
    editingUnit?.let { unit ->
        var rawScore by remember(unit.id) {
            mutableStateOf(unit.score?.let(PautaFormatters::formatGrade) ?: "")
        }
        var rawWeight by remember(unit.id) {
            mutableStateOf(unit.weight?.stripTrailingZeros()?.toPlainString()?.replace('.', ',').orEmpty())
        }
        PautaModalSheet(
            title = "Atualizar nota",
            subtitle = "${details?.course?.name.orEmpty()} · ${unit.label}",
            onDismiss = {
                viewModel.clearGradeError()
                editingUnit = null
            },
        ) { sheetController ->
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
                imeAction = ImeAction.Next,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            PautaTextField(
                label = "Peso da unidade (opcional)",
                value = rawWeight,
                onValueChange = {
                    rawWeight = it
                    viewModel.clearGradeError()
                },
                placeholder = "Em branco = pesos iguais",
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
                onImeAction = {
                    val prevUnit = PautaFormatters.formatGrade(unit.score)
                    val prevAvg = PautaFormatters.formatGrade(details?.gradeSummary?.partialAverage)
                    viewModel.saveGrade(unit.id, rawScore, rawWeight) {
                        haptic(PautaHapticKind.Confirm)
                        gradeAnimUnitId = unit.id
                        gradePrevUnitText = prevUnit
                        gradePrevAvgText = prevAvg
                        gradeAnimTick++
                        sheetController.dismissWith(PautaSheetExitMode.GRADE_09A) { editingUnit = null }
                    }
                },
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            PautaPrimaryButton(
                text = "Salvar nota",
                onClick = {
                    val prevUnit = PautaFormatters.formatGrade(unit.score)
                    val prevAvg = PautaFormatters.formatGrade(details?.gradeSummary?.partialAverage)
                    viewModel.saveGrade(unit.id, rawScore, rawWeight) {
                        haptic(PautaHapticKind.Confirm)
                        gradeAnimUnitId = unit.id
                        gradePrevUnitText = prevUnit
                        gradePrevAvgText = prevAvg
                        gradeAnimTick++
                        sheetController.dismissWith(PautaSheetExitMode.GRADE_09A) { editingUnit = null }
                    }
                },
                isLoading = isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            if (unit.score != null) {
                Spacer(modifier = Modifier.height(PautaDimens.Space8))
                PautaTextButton(
                    text = "Remover nota (deixar sem registro)",
                    onClick = {
                        val prevUnit = PautaFormatters.formatGrade(unit.score)
                        val prevAvg = PautaFormatters.formatGrade(details?.gradeSummary?.partialAverage)
                        viewModel.clearGrade(unit.id) {
                            haptic(PautaHapticKind.Confirm)
                            gradeAnimUnitId = unit.id
                            gradePrevUnitText = prevUnit
                            gradePrevAvgText = prevAvg
                            gradeAnimTick++
                            sheetController.dismissWith(PautaSheetExitMode.GRADE_09A) { editingUnit = null }
                        }
                    },
                    color = colors.feedbackError,
                    fullWidth = true,
                )
            }
        }
    }

    // Sheet: Simular média (efêmero, nunca grava)
    if (showSimulatorSheet && details != null) {
        GradeSimulatorSheet(
            details = details,
            onDismiss = { showSimulatorSheet = false },
        )
    }

    // Sheet: Registrar falta (saída 08B padrão sem repetir 07A)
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
        ) { sheetController ->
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
                    val att = details.attendance
                    val prevBal = if (att.isExceeded) "+${att.exceededHours}" else att.remainingHours?.toString()
                    val prevSum = if (att.isLimitKnown) "${att.registeredHours} registradas · limite de ${att.limitHours} horas-aula" else null
                    val prevFrac = if (att.isLimitKnown && (att.limitHours ?: 0) > 0) {
                        (att.registeredHours.toFloat() / att.limitHours!!.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    viewModel.registerAbsence(selectedDate, hoursCount) {
                        haptic(PautaHapticKind.Confirm)
                        absencePrevBalance = prevBal
                        absencePrevSummary = prevSum
                        absencePrevFraction = prevFrac
                        absenceAnimTick++
                        sheetController.dismissWith(PautaSheetExitMode.ABSENCE_08B) { showAbsenceSheet = false }
                    }
                },
                isLoading = isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // Sheet: Editar falta registrada
    editingAbsence?.let { record ->
        if (details != null) {
            EditAbsenceSheet(
                record = record,
                details = details,
                isSaving = isSaving,
                onSave = { date, hours, note, onDone, onErr ->
                    viewModel.updateAbsence(
                        absenceId = record.id,
                        date = date,
                        hoursCount = hours,
                        note = note,
                        onSuccess = {
                            haptic(PautaHapticKind.Confirm)
                            onDone()
                        },
                        onError = onErr,
                    )
                },
                onRequestDelete = { pendingDeleteAbsence = record },
                onDismiss = { editingAbsence = null },
            )
        }
    }

    // Sheet: Adicionar avaliação (saída 10A sem repetir 07A)
    if (showAssessmentSheet && details != null) {
        AssessmentFormSheet(
            titleLabel = "Nova avaliação",
            subtitle = details.course.name,
            initialEvent = null,
            defaultDate = state.today.plusDays(7),
            isSaving = isSaving,
            submitLabel = "Adicionar avaliação",
            exitMode = PautaSheetExitMode.ASSESSMENT_10A,
            onSubmit = { type, title, date, start, end, location, unitNumber, description, onDone, onErr ->
                viewModel.addAssessment(
                    type = type,
                    title = title,
                    date = date,
                    startTime = start,
                    endTime = end,
                    location = location,
                    unitNumber = unitNumber,
                    description = description,
                    onSuccess = { createdId ->
                        haptic(PautaHapticKind.Confirm)
                        recentlyAddedEventId = createdId
                        onDone()
                    },
                    onError = onErr,
                )
            },
            onDismiss = { showAssessmentSheet = false },
        )
    }

    // Sheet: Editar avaliação existente
    editingAssessment?.let { event ->
        if (details != null) {
            AssessmentFormSheet(
                titleLabel = "Editar avaliação",
                subtitle = details.course.name,
                initialEvent = event,
                defaultDate = event.date,
                isSaving = isSaving,
                submitLabel = "Salvar alterações",
                exitMode = PautaSheetExitMode.RELEASE_07A,
                onSubmit = { type, title, date, start, end, location, unitNumber, description, onDone, onErr ->
                    viewModel.updateAssessment(
                        eventId = event.id,
                        type = type,
                        title = title,
                        date = date,
                        startTime = start,
                        endTime = end,
                        location = location,
                        unitNumber = unitNumber,
                        description = description,
                        onSuccess = {
                            haptic(PautaHapticKind.Confirm)
                            onDone()
                        },
                        onError = onErr,
                    )
                },
                onRequestDelete = { pendingDeleteEvent = event },
                onDismiss = { editingAssessment = null },
            )
        }
    }

    // Sheet: Adicionar horário de aula (Seg–Sex em linha única com seleção múltipla)
    if (showScheduleSheet && details != null) {
        val weekdays = remember {
            listOf(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
            )
        }
        var selectedDays by remember { mutableStateOf(emptySet<DayOfWeek>()) }
        var startRaw by remember { mutableStateOf("08:00") }
        var endRaw by remember { mutableStateOf("09:50") }
        var location by remember { mutableStateOf("") }
        var daysError by remember { mutableStateOf<String?>(null) }
        var formError by remember { mutableStateOf<String?>(null) }

        PautaModalSheet(
            title = "Novo horário",
            subtitle = details.course.name,
            onDismiss = { showScheduleSheet = false },
        ) { sheetController ->
            Text(
                text = "Dias da semana (segunda a sexta)",
                style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                weekdays.forEach { day ->
                    val isSelected = day in selectedDays
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = PautaDimens.TouchTarget)
                            .clip(RoundedCornerShape(PautaDimens.Radius16))
                            .background(if (isSelected) colors.actionPrimary else colors.surfaceElevated)
                            .border(
                                width = if (isSelected) 0.dp else 1.dp,
                                color = if (daysError != null) colors.feedbackError else colors.borderControl.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(PautaDimens.Radius16),
                            )
                            .semantics { selected = isSelected }
                            .clickable(role = Role.Checkbox) {
                                selectedDays = if (isSelected) selectedDays - day else selectedDays + day
                                daysError = null
                                formError = null
                            }
                            .padding(horizontal = 4.dp),
                    ) {
                        Text(
                            text = PautaFormatters.formatShortDayOfWeek(day),
                            style = PautaTextStyles.Label14.copy(
                                color = if (isSelected) colors.actionOnPrimary else colors.textPrimary,
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
            }
            if (daysError != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = daysError!!,
                    style = PautaTextStyles.Caption13.copy(color = colors.feedbackError),
                    modifier = Modifier.padding(horizontal = PautaDimens.Space8),
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Selecione um ou mais dias para cadastrar o mesmo horário e local.",
                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                    modifier = Modifier.padding(horizontal = PautaDimens.Space4),
                )
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12)) {
                PautaTextField(
                    label = "Início",
                    value = startRaw,
                    onValueChange = { startRaw = it; formError = null },
                    placeholder = "08:00",
                    modifier = Modifier.weight(1f),
                )
                PautaTextField(
                    label = "Término",
                    value = endRaw,
                    onValueChange = { endRaw = it; formError = null },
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
                errorMessage = formError,
                imeAction = ImeAction.Done,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
            val submitLabel = when (selectedDays.size) {
                0, 1 -> "Adicionar horário"
                else -> "Adicionar ${selectedDays.size} horários"
            }
            PautaPrimaryButton(
                text = submitLabel,
                onClick = {
                    if (selectedDays.isEmpty()) {
                        daysError = "Selecione pelo menos um dia da semana."
                        return@PautaPrimaryButton
                    }
                    val start = runCatching { LocalTime.parse(startRaw.trim()) }.getOrNull()
                    val end = runCatching { LocalTime.parse(endRaw.trim()) }.getOrNull()
                    if (start == null || end == null) {
                        formError = "Use o formato HH:mm (ex.: 08:00)."
                        return@PautaPrimaryButton
                    }
                    viewModel.addSchedules(
                        daysOfWeek = selectedDays,
                        startTime = start,
                        endTime = end,
                        location = location,
                        onSuccess = {
                            haptic(PautaHapticKind.Confirm)
                            sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                                showScheduleSheet = false
                            }
                        },
                        onError = { formError = it },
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
        ) { sheetController ->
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
                        onSuccess = {
                            haptic(PautaHapticKind.Confirm)
                            sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A) {
                                showMetadataSheet = false
                            }
                        },
                        onError = { error = it },
                    )
                },
                isLoading = isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    pendingDeleteAbsence?.let { record ->
        PautaConfirmDialog(
            title = "Excluir falta?",
            message = "O registro de ${record.hoursCount} h-aula em ${PautaFormatters.formatShortDate(record.date)} será removido. Você poderá desfazer logo em seguida.",
            confirmLabel = "Excluir",
            isDestructive = true,
            onConfirm = {
                pendingDeleteAbsence = null
                viewModel.deleteAbsence(record.id)
            },
            onDismiss = { pendingDeleteAbsence = null },
        )
    }

    pendingDeleteEvent?.let { event ->
        PautaConfirmDialog(
            title = "Excluir avaliação?",
            message = "\"${event.title}\" (${PautaFormatters.formatShortDate(event.date)}) será removida da disciplina e do calendário. Você poderá desfazer logo em seguida.",
            confirmLabel = "Excluir",
            isDestructive = true,
            onConfirm = {
                pendingDeleteEvent = null
                viewModel.deleteEvent(event.id)
            },
            onDismiss = { pendingDeleteEvent = null },
        )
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
