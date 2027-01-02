package app.pauta.ui.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.rules.SemesterClosingSummary
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.PautaBackButton
import app.pauta.ui.components.PautaConfirmDialog
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaTextField
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

private val ClosingStatusOptions = listOf(
    CourseStatus.APPROVED to "Aprovada",
    CourseStatus.FAILED to "Reprovada",
    CourseStatus.WITHDRAWN to "Trancada",
    CourseStatus.EXEMPT to "Dispensada",
    CourseStatus.CANCELED to "Cancelada",
)

@Composable
fun CloseSemesterRoute(
    viewModel: CloseSemesterViewModel,
    onBack: () -> Unit,
    onFinished: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = PautaTheme.colors
    var showConfirmDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Cabeçalho fixo
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PautaDimens.Space12, vertical = PautaDimens.Space8),
        ) {
            PautaBackButton(onClick = if (state.completedSummary != null) onFinished else onBack)
            Spacer(modifier = Modifier.width(PautaDimens.Space4))
            Text(
                text = state.term?.code ?: "Semestre",
                style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
        ) {
            Text(
                text = if (state.completedSummary != null) "Semestre encerrado" else "Encerrar semestre",
                style = PautaTextStyles.TitleSection28.copy(color = colors.textPrimary),
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space16))

            when {
                state.completedSummary != null -> {
                    CloseSemesterCompletedBody(summary = state.completedSummary!!)
                }
                state.isLoading -> {
                    Text(
                        text = "Carregando disciplinas…",
                        style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
                    )
                }
                state.term == null -> {
                    Text(
                        text = "Nenhum semestre ativo disponível para encerrar.",
                        style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
                    )
                }
                else -> {
                    // Resumo projetado em tempo real
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PautaDimens.Radius24))
                            .background(colors.categoryClass)
                            .padding(20.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space16),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Média de ${state.term!!.code}",
                                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                                )
                                Text(
                                    text = PautaFormatters.formatIndicator(state.projectedSemesterAverage),
                                    style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MC projetada",
                                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                                )
                                Text(
                                    text = PautaFormatters.formatIndicator(state.projectedMc),
                                    style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(PautaDimens.Space8))
                        val breakdown = buildList {
                            if (state.approvedCount > 0) add("${state.approvedCount} aprovada${if (state.approvedCount == 1) "" else "s"}")
                            if (state.failedCount > 0) add("${state.failedCount} reprovada${if (state.failedCount == 1) "" else "s"}")
                            if (state.otherCount > 0) add("${state.otherCount} outra${if (state.otherCount == 1) "" else "s"}")
                        }.ifEmpty { listOf("Sem disciplinas cadastradas") }.joinToString(" · ")
                        Text(
                            text = breakdown,
                            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                        )
                    }

                    Spacer(modifier = Modifier.height(PautaDimens.Space24))
                    if (state.rows.isNotEmpty()) {
                        Text(
                            text = "Conferir disciplinas",
                            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space12))
                        state.rows.forEach { row ->
                            CourseClosingRowCard(
                                row = row,
                                onSelectStatus = { viewModel.updateCourseStatus(row.course.id, it) },
                                onChangeGrade = { viewModel.updateCourseGrade(row.course.id, it) },
                            )
                            Spacer(modifier = Modifier.height(PautaDimens.Space12))
                        }
                    }

                    // Próximo semestre
                    Spacer(modifier = Modifier.height(PautaDimens.Space12))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PautaDimens.Radius24))
                            .background(colors.surfaceElevated)
                            .padding(20.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = PautaDimens.TouchTarget),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Abrir próximo semestre",
                                    style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                                )
                                Text(
                                    text = "Define o novo período como ativo",
                                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                                )
                            }
                            Switch(
                                checked = state.openNextTerm,
                                onCheckedChange = viewModel::setOpenNextTerm,
                            )
                        }
                        if (state.openNextTerm) {
                            Spacer(modifier = Modifier.height(PautaDimens.Space12))
                            PautaTextField(
                                label = "Código do próximo semestre",
                                value = state.nextTermCode,
                                onValueChange = viewModel::updateNextTermCode,
                                placeholder = "2027.1",
                                errorMessage = state.nextTermError,
                                imeAction = ImeAction.Done,
                            )
                        }
                    }

                    if (state.formError != null) {
                        Spacer(modifier = Modifier.height(PautaDimens.Space12))
                        Text(
                            text = state.formError!!,
                            style = PautaTextStyles.Caption13.copy(color = colors.feedbackError),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(PautaDimens.Space24))
        }

        // Rodapé fixo
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PautaDimens.ScreenHorizontalPadding, vertical = PautaDimens.Space16),
        ) {
            if (state.completedSummary != null) {
                PautaPrimaryButton(
                    text = "Concluir",
                    onClick = onFinished,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (state.term != null) {
                PautaPrimaryButton(
                    text = "Encerrar ${state.term!!.code}",
                    isLoading = state.isSaving,
                    enabled = !state.isSaving,
                    onClick = { showConfirmDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showConfirmDialog && state.term != null) {
        val nextNote = if (state.openNextTerm && state.nextTermCode.isNotBlank()) {
            " O período ${state.nextTermCode.trim()} será aberto como semestre ativo."
        } else {
            ""
        }
        PautaConfirmDialog(
            title = "Encerrar ${state.term!!.code}?",
            message = "O semestre será movido para o Histórico com as notas e situações conferidas.$nextNote Você poderá reabri-lo depois se precisar.",
            confirmLabel = "Encerrar",
            onConfirm = {
                showConfirmDialog = false
                viewModel.confirmCloseSemester()
            },
            onDismiss = { showConfirmDialog = false },
        )
    }
}

@Composable
private fun CourseClosingRowCard(
    row: CourseClosingRowState,
    onSelectStatus: (CourseStatus) -> Unit,
    onChangeGrade: (String) -> Unit,
) {
    val colors = PautaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius20))
            .background(colors.surfaceElevated)
            .padding(PautaDimens.Space16),
    ) {
        Text(
            text = row.course.name,
            style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
        )
        if (row.attendanceExceeded) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Limite de faltas excedido",
                style = PautaTextStyles.Caption13.copy(color = colors.feedbackError),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Row(
            horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            ClosingStatusOptions.forEach { (status, label) ->
                val isSelected = row.status == status
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = PautaDimens.TouchTarget)
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .background(if (isSelected) colors.actionPrimary else colors.surfaceBackground)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.RadioButton) { onSelectStatus(status) }
                        .padding(horizontal = PautaDimens.Space12),
                ) {
                    Text(
                        text = label,
                        style = PautaTextStyles.Caption13.copy(
                            color = if (isSelected) colors.actionOnPrimary else colors.textPrimary,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        if (row.status != CourseStatus.WITHDRAWN && row.status != CourseStatus.CANCELED) {
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            PautaTextField(
                label = "Nota final (0,0–10,0)",
                value = row.gradeInput,
                onValueChange = onChangeGrade,
                placeholder = "Ex.: 8,5",
                errorMessage = row.gradeError,
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
            )
        }
    }
}

@Composable
private fun CloseSemesterCompletedBody(summary: SemesterClosingSummary) {
    val colors = PautaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius24))
            .background(colors.categoryClass)
            .padding(PautaDimens.Space24),
    ) {
        Text(
            text = "✓",
            style = PautaTextStyles.Section20.copy(color = colors.actionAccent),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Text(
            text = "${summary.closedTermCode} movido para o Histórico",
            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        val details = buildList {
            if (summary.approvedCount > 0) add("${summary.approvedCount} aprovada${if (summary.approvedCount == 1) "" else "s"}")
            if (summary.failedCount > 0) add("${summary.failedCount} reprovada${if (summary.failedCount == 1) "" else "s"}")
            summary.semesterAverage?.let { add("Média ${PautaFormatters.formatIndicator(it)}") }
            summary.updatedMc?.let { add("MC ${PautaFormatters.formatIndicator(it)}") }
        }.joinToString(" · ")
        if (details.isNotEmpty()) {
            Text(
                text = details,
                style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
            )
        }
        if (summary.nextTermCode != null) {
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
            Text(
                text = "${summary.nextTermCode} já está ativo em Disciplinas e Calendário.",
                style = PautaTextStyles.Label14.copy(color = colors.textPrimary),
            )
        }
    }
}
