package app.pauta.ui.home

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.R
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.DayScheduleItem
import app.pauta.domain.rules.RoutineGuardianAlert
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.LocalPautaBottomBarPadding
import app.pauta.ui.components.PautaFichaCard
import app.pauta.ui.components.PautaFichasMark
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaRootHeader
import app.pauta.ui.components.PautaRuleDivider
import app.pauta.ui.components.PautaSecondaryButton
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.motion.capturePautaOrigin
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onOpenCourse: (Long) -> Unit,
    onAddCourse: () -> Unit,
    onOpenPreferences: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenImport: () -> Unit,
    onCloseSemester: () -> Unit,
    onOpenCalendar: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val agenda = state.agenda ?: return
    val colors = PautaTheme.colors
    val bottomPadding = LocalPautaBottomBarPadding.current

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
                contextLabel = PautaFormatters.formatTodayHeader(agenda.date),
                title = "Hoje",
                subtitle = agenda.activeTermCode,
                showPreferencesButton = true,
                onOpenPreferences = onOpenPreferences,
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
        }

        state.guardianAlert?.let { alert ->
            item(key = "guardian_${alert.key}") {
                RoutineGuardianCard(
                    alert = alert,
                    onPrimaryAction = {
                        when (alert) {
                            is RoutineGuardianAlert.AttendanceRisk -> onOpenCourse(alert.courseId)
                            is RoutineGuardianAlert.StudyWindowForAssessment -> viewModel.scheduleSuggestedStudy(alert)
                            is RoutineGuardianAlert.TermEndingSoon -> onCloseSemester()
                        }
                    },
                    onDismiss = { viewModel.dismissGuardianAlert(alert.key) },
                    modifier = Modifier
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .padding(bottom = PautaDimens.Space16),
                )
            }
        }

        if (!agenda.hasAnyCourses) {
            item {
                FirstAccessCard(
                    onAddCourse = onAddCourse,
                    onOpenImport = onOpenImport,
                    onOpenBackup = onOpenBackup,
                    modifier = Modifier.padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                )
            }
        } else if (agenda.nextClass == null && agenda.laterToday.isEmpty()) {
            item {
                FreeDayCard(
                    modifier = Modifier.padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                )
            }
        } else {
            agenda.nextClass?.let { next ->
                item {
                    NextClassCard(
                        item = next,
                        onClick = { next.courseId?.let(onOpenCourse) },
                        modifier = Modifier
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                            .let { m -> if (next.courseId != null) m.capturePautaOrigin("course_${next.courseId}") else m },
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space24))
                }
            }

            if (agenda.laterToday.isNotEmpty()) {
                item {
                    Text(
                        text = if (agenda.nextClass != null) "Depois, hoje" else "Hoje",
                        style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                        modifier = Modifier
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                            .semantics { heading() },
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space12))
                }
                items(agenda.laterToday, key = { it.key }) { item ->
                    TodayAgendaRow(
                        item = item,
                        onClick = {
                            if (item.courseId != null) onOpenCourse(item.courseId) else onOpenCalendar()
                        },
                        modifier = Modifier
                            .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                            .padding(bottom = PautaDimens.Space12)
                            .let { m -> if (item.courseId != null) m.capturePautaOrigin("course_${item.courseId}") else m },
                    )
                }
            }
        }

        if (agenda.upcomingAssessments.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(PautaDimens.Space16))
                Text(
                    text = if (!agenda.hasAnyCourses || (agenda.nextClass == null && agenda.laterToday.isEmpty())) {
                        "Próximos compromissos"
                    } else {
                        "Em breve"
                    },
                    style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                    modifier = Modifier
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .semantics { heading() },
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
            }
            items(agenda.upcomingAssessments, key = { it.key }) { assessment ->
                UpcomingAssessmentCard(
                    item = assessment,
                    onClick = {
                        if (assessment.courseId != null) onOpenCourse(assessment.courseId) else onOpenCalendar()
                    },
                    modifier = Modifier
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .padding(bottom = PautaDimens.Space12),
                )
            }
        }
    }
}

@Composable
private fun RoutineGuardianCard(
    alert: RoutineGuardianAlert,
    onPrimaryAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    val tabLabel = when (alert) {
        is RoutineGuardianAlert.AttendanceRisk -> "Frequência"
        is RoutineGuardianAlert.StudyWindowForAssessment -> "Sugestão de estudo"
        is RoutineGuardianAlert.TermEndingSoon -> "Fim do período"
    }
    val container = when (alert) {
        is RoutineGuardianAlert.AttendanceRisk -> colors.categoryAssessment
        is RoutineGuardianAlert.StudyWindowForAssessment -> colors.categoryStudy
        is RoutineGuardianAlert.TermEndingSoon -> colors.categoryClass
    }
    val contentColor = when (alert) {
        is RoutineGuardianAlert.AttendanceRisk -> colors.textOnPastel
        else -> colors.textPrimary
    }
    val title = when (alert) {
        is RoutineGuardianAlert.AttendanceRisk -> if (alert.isExceeded) {
            "Limite de faltas excedido em ${alert.courseName}"
        } else {
            "Restam ${alert.remainingHours}h de falta em ${alert.courseName}"
        }
        is RoutineGuardianAlert.StudyWindowForAssessment -> {
            val whenLabel = when (alert.daysUntil) {
                0L -> "hoje"
                1L -> "amanhã"
                else -> "em ${alert.daysUntil} dias"
            }
            "${alert.assessmentTitle} $whenLabel"
        }
        is RoutineGuardianAlert.TermEndingSoon -> when {
            alert.daysRemaining > 1L -> "${alert.termCode} encerra em ${alert.daysRemaining} dias"
            alert.daysRemaining == 1L -> "${alert.termCode} encerra amanhã"
            alert.daysRemaining == 0L -> "${alert.termCode} encerra hoje"
            else -> "${alert.termCode} já chegou ao fim"
        }
    }
    val body = when (alert) {
        is RoutineGuardianAlert.AttendanceRisk ->
            "Limite calculado de ${alert.limitHours}h. Confira seus registros para manter a frequência acima de 75%."
        is RoutineGuardianAlert.StudyWindowForAssessment -> {
            val dayText = PautaFormatters.formatCompactDateRange(alert.suggestedDate, null)
            "Você tem ${alert.durationMinutes} min livres em $dayText (${PautaFormatters.formatTime(alert.startTime)}–${PautaFormatters.formatTime(alert.endTime)})."
        }
        is RoutineGuardianAlert.TermEndingSoon ->
            "Quando concluir as avaliações, você pode consolidar as notas no Histórico e abrir o próximo semestre."
    }
    val actionLabel = when (alert) {
        is RoutineGuardianAlert.AttendanceRisk -> "Abrir disciplina"
        is RoutineGuardianAlert.StudyWindowForAssessment -> "Agendar estudo"
        is RoutineGuardianAlert.TermEndingSoon -> "Encerrar semestre"
    }

    PautaFichaCard(
        modifier = modifier,
        containerColor = container,
        borderColor = contentColor.copy(alpha = 0.14f),
        cornerRadius = PautaDimens.Radius24,
        contentPadding = PaddingValues(PautaDimens.Space16),
        tabLabel = tabLabel,
    ) {
        Text(
            text = title,
            style = PautaTextStyles.Label16.copy(color = contentColor),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = body,
            style = PautaTextStyles.Body14.copy(color = contentColor.copy(alpha = 0.85f)),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
        ) {
            PautaTextButton(
                text = actionLabel,
                onClick = onPrimaryAction,
                color = if (alert is RoutineGuardianAlert.AttendanceRisk) colors.textOnPastel else colors.actionAccent,
            )
            PautaTextButton(
                text = "Dispensar",
                onClick = onDismiss,
                color = contentColor.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
private fun FirstAccessCard(
    onAddCourse: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    PautaFichaCard(
        modifier = modifier,
        containerColor = colors.surfaceElevated,
        cornerRadius = PautaDimens.Radius28,
        contentPadding = PaddingValues(PautaDimens.Space24),
        tabLabel = "Início",
    ) {
        PautaFichasMark(
            size = 34.dp,
            cardColor = colors.textPrimary,
            tabColor = colors.navSelection,
            gapColor = colors.surfaceElevated,
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Text(
            text = "Comece seu\nsemestre",
            style = PautaTextStyles.TitleSection28.copy(color = colors.textPrimary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Text(
            text = "Cadastre suas disciplinas, importe um PDF do SIGAA ou restaure um backup local para organizar o período.",
            style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space16))
        PautaRuleDivider()
        Spacer(modifier = Modifier.height(PautaDimens.Space16))
        PautaPrimaryButton(
            text = "Cadastrar disciplina",
            onClick = onAddCourse,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        PautaSecondaryButton(
            text = "Importar documento (PDF)",
            onClick = onOpenImport,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        PautaTextButton(
            text = "Backup e restauração",
            onClick = onOpenBackup,
            color = colors.actionAccent,
            fullWidth = true,
        )
    }
}

@Composable
private fun FreeDayCard(modifier: Modifier = Modifier) {
    val colors = PautaTheme.colors
    PautaFichaCard(
        modifier = modifier,
        containerColor = colors.surfaceElevated,
        cornerRadius = PautaDimens.Radius28,
        contentPadding = PaddingValues(PautaDimens.Space24),
        tabLabel = "Agenda livre",
    ) {
        PautaFichasMark(
            size = 32.dp,
            cardColor = colors.textPrimary,
            tabColor = colors.navSelection,
            gapColor = colors.surfaceElevated,
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Text(
            text = "Seu dia está livre",
            style = PautaTextStyles.TitleSection28.copy(color = colors.textPrimary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        Text(
            text = "Nenhuma aula, estudo ou compromisso agendado para hoje.",
            style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
        )
    }
}

/**
 * Cartão de destaque "Próxima aula" em `highlightPeach` com texto `textOnPastel` (#173134)
 * em ambos os temas claro e escuro, conforme regra crítica de contraste do Figma.
 */
@Composable
private fun NextClassCard(
    item: DayScheduleItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    val timeRange = buildString {
        item.startTime?.let { append(PautaFormatters.formatTime(it)) }
        item.endTime?.let {
            append("–")
            append(PautaFormatters.formatTime(it))
        }
    }.ifBlank { "Hoje" }
    val nextClassLabel = when (item.classOverrideType) {
        ClassOverrideType.MODIFIED -> "Próxima aula · alterada"
        ClassOverrideType.RESCHEDULED -> "Próxima aula · remarcada"
        ClassOverrideType.MAKEUP -> "Próxima aula · reposição"
        else -> "Próxima aula"
    }

    PautaFichaCard(
        modifier = modifier,
        containerColor = colors.highlightPeach,
        borderColor = colors.textOnPastel.copy(alpha = 0.12f),
        cornerRadius = PautaDimens.Radius28,
        contentPadding = PaddingValues(PautaDimens.Space24),
        tabLabel = timeRange,
        tabContainerColor = colors.navBackground,
        tabContentColor = colors.navContent,
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_schedule),
                contentDescription = null,
                tint = colors.textOnPastel.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = nextClassLabel,
                style = PautaTextStyles.Label14.copy(color = colors.textOnPastel.copy(alpha = 0.85f)),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        Text(
            text = item.title,
            style = PautaTextStyles.TitleSection28.copy(color = colors.textOnPastel),
        )
        if (!item.location.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            PautaRuleDivider(color = colors.textOnPastel.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            Text(
                text = item.location,
                style = PautaTextStyles.Body16.copy(color = colors.textOnPastel.copy(alpha = 0.9f)),
            )
        }
    }
}

@Composable
private fun TodayAgendaRow(
    item: DayScheduleItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    val isInstitutional = item.kind == AgendaItemKind.INSTITUTIONAL
    val containerColor = when (item.kind) {
        AgendaItemKind.CLASS -> colors.categoryClass
        AgendaItemKind.STUDY -> colors.categoryStudy
        AgendaItemKind.ASSESSMENT_EXAM, AgendaItemKind.ASSESSMENT_WORK -> colors.categoryAssessment
        AgendaItemKind.INSTITUTIONAL -> colors.surfaceBackground
        else -> colors.surfaceElevated
    }
    val contentColor = when (item.kind) {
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
        AgendaItemKind.STUDY -> "Estudo"
        AgendaItemKind.ASSESSMENT_EXAM -> "Prova"
        AgendaItemKind.ASSESSMENT_WORK -> "Trabalho"
        AgendaItemKind.ACADEMIC_COMMITMENT -> "Compromisso"
        AgendaItemKind.INSTITUTIONAL -> item.institutionalCategory?.let { "UFRN · ${it.label}" } ?: "UFRN"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius20))
            .background(containerColor)
            .then(borderMod)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(PautaDimens.Space16),
    ) {
        Column(modifier = Modifier.width(64.dp)) {
            if (item.isAllDay) {
                Text(
                    text = "Dia\ninteiro",
                    style = PautaTextStyles.Label14.copy(color = contentColor),
                )
            } else {
                item.startTime?.let {
                    Text(
                        text = PautaFormatters.formatTime(it),
                        style = PautaTextStyles.Label16.copy(color = contentColor),
                    )
                }
                item.endTime?.let {
                    Text(
                        text = PautaFormatters.formatTime(it),
                        style = PautaTextStyles.Caption13.copy(color = contentColor.copy(alpha = 0.78f)),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(PautaDimens.Space12))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = PautaTextStyles.Label16.copy(color = contentColor),
            )
            val meta = listOfNotNull(kindLabel, item.location).joinToString(" · ")
            Text(
                text = meta,
                style = PautaTextStyles.Body14.copy(color = contentColor.copy(alpha = 0.82f)),
            )
        }
    }
}

@Composable
private fun UpcomingAssessmentCard(
    item: DayScheduleItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius24))
            .background(colors.categoryAssessment)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(PautaDimens.Space16),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(56.dp),
        ) {
            Text(
                text = item.date.dayOfMonth.toString().padStart(2, '0'),
                style = PautaTextStyles.TitleCard24.copy(color = colors.textOnPastel),
            )
            Text(
                text = PautaFormatters.formatMonthAbbrev(item.date),
                style = PautaTextStyles.Caption13.copy(color = colors.textOnPastel.copy(alpha = 0.85f)),
            )
        }
        Spacer(modifier = Modifier.width(PautaDimens.Space12))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = PautaTextStyles.Label16.copy(color = colors.textOnPastel),
            )
            val secondary = listOfNotNull(
                item.subtitle,
                item.startTime?.let(PautaFormatters::formatTime),
            ).joinToString(" · ")
            if (secondary.isNotBlank()) {
                Text(
                    text = secondary,
                    style = PautaTextStyles.Body14.copy(color = colors.textOnPastel.copy(alpha = 0.85f)),
                )
            }
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textOnPastel,
            modifier = Modifier.size(22.dp),
        )
    }
}
