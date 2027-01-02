package app.pauta.ui.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.R
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.LocalPautaBottomBarPadding
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaRootHeader
import app.pauta.ui.components.PautaSecondaryButton
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.motion.capturePautaOrigin
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

@Composable
fun CoursesRoute(
    viewModel: CoursesViewModel,
    onOpenCourse: (Long) -> Unit,
    onAddCourse: () -> Unit,
    onCloseSemester: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = PautaTheme.colors
    val bottomPadding = LocalPautaBottomBarPadding.current

    val countText = when (state.courses.size) {
        0 -> "${state.activeTermCode} · Nenhuma disciplina cadastrada"
        1 -> "${state.activeTermCode} · 1 disciplina em curso"
        else -> "${state.activeTermCode} · ${state.courses.size} disciplinas em curso"
    }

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
                contextLabel = "Direito · UFRN",
                title = "Disciplinas",
            )
            Text(
                text = countText,
                style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                modifier = Modifier
                    .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                    .padding(top = PautaDimens.Space4),
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
        }

        if (state.courses.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .clip(RoundedCornerShape(PautaDimens.Radius28))
                        .background(colors.surfaceElevated)
                        .padding(PautaDimens.Space24),
                ) {
                    Text(
                        text = "Nenhuma disciplina ainda",
                        style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                    Text(
                        text = "Adicione suas matérias de ${state.activeTermCode} para acompanhar notas, faltas e avaliações.",
                        style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space24))
                    PautaPrimaryButton(
                        text = "+ Nova disciplina",
                        onClick = onAddCourse,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            items(state.courses, key = { it.course.id }) { item ->
                CourseCard(
                    model = item,
                    onClick = { onOpenCourse(item.course.id) },
                    modifier = Modifier
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .padding(bottom = PautaDimens.Space16)
                        .capturePautaOrigin("course_${item.course.id}"),
                )
            }
            item {
                PautaSecondaryButton(
                    text = "+ Nova disciplina",
                    onClick = onAddCourse,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .padding(top = PautaDimens.Space4),
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space8))
                PautaTextButton(
                    text = "Encerrar semestre ${state.activeTermCode}",
                    onClick = onCloseSemester,
                    color = colors.actionAccent,
                    fullWidth = true,
                    modifier = Modifier.padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                )
            }
        }
    }
}

@Composable
private fun CourseCard(
    model: CourseCardUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val scheduleSummary = if (model.schedules.isEmpty()) {
        "Horário não informado"
    } else {
        val grouped = model.schedules
            .sortedBy { it.dayOfWeek.value }
            .groupBy { it.startTime }
        val first = grouped.entries.first()
        val days = first.value.map { PautaFormatters.formatShortDayOfWeek(it.dayOfWeek) }.joinToString(" e ")
        "$days · ${PautaFormatters.formatTime(first.key)}"
    }

    val attendanceText = when {
        !model.attendance.isLimitKnown -> "Não informado"
        model.attendance.isExceeded -> "Excedido (${model.attendance.exceededHours}h)"
        else -> "${model.attendance.remainingHours} de ${model.attendance.limitHours}"
    }
    val attendanceColor = if (model.attendance.isExceeded) colors.feedbackError else colors.textPrimary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = PautaDimens.CourseCardMinHeight)
            .clip(RoundedCornerShape(PautaDimens.Radius24))
            .background(colors.surfaceElevated)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(PautaDimens.Space16),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.course.name,
                    style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = scheduleSummary,
                    style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = "Abrir ${model.course.name}",
                tint = colors.textSecondary,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(24.dp),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space16))
        // Regra de adaptação: empilha indicadores se fonte ampliada ou largura estreita.
        val displayAverage = model.gradeSummary.partialAverage ?: model.course.finalGrade
        val averageLabel = if (model.gradeSummary.partialAverage == null && model.course.finalGrade != null) {
            "Média final"
        } else {
            "Média parcial"
        }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val shouldStack = fontScale > 1.35f || maxWidth < 260.dp
            if (shouldStack) {
                Column(verticalArrangement = Arrangement.spacedBy(PautaDimens.Space8)) {
                    MetricBlock(
                        label = averageLabel,
                        value = PautaFormatters.formatGrade(displayAverage),
                        valueColor = colors.textPrimary,
                    )
                    MetricBlock(
                        label = "Faltas restantes",
                        value = attendanceText,
                        valueColor = attendanceColor,
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MetricBlock(
                        label = averageLabel,
                        value = PautaFormatters.formatGrade(displayAverage),
                        valueColor = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    MetricBlock(
                        label = "Faltas restantes",
                        value = attendanceText,
                        valueColor = attendanceColor,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricBlock(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val colors = PautaTheme.colors
    Column(modifier = modifier) {
        Text(
            text = label,
            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
        )
        Text(
            text = value,
            style = PautaTextStyles.Label16.copy(color = valueColor),
        )
    }
}
