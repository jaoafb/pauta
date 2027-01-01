package app.pauta.ui.importer

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.R
import app.pauta.domain.importer.AcademicImportPlan
import app.pauta.domain.importer.ImportDocumentType
import app.pauta.domain.importer.ImportRecordStatus
import app.pauta.domain.importer.ImportResolution
import app.pauta.domain.importer.PlannedCourseImport
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.PautaBackButton
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaSecondaryButton
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme

/**
 * Fluxo completo de Importação Acadêmica Local (pranchas 24 e 25 — 8 estados em claro/escuro):
 * 1. Selecionar PDF (SAF)
 * 2. Arquivo selecionado
 * 3. Lendo documento (cancelável, progresso indeterminado)
 * 4. Conferir histórico (com resolução individual de divergências)
 * 5. Revisar registros (grupos expansíveis por semestre)
 * 6. Conferir atestado de matrícula
 * 7. Importação concluída
 * 8. Documento não reconhecido / erro recuperável
 */
@Composable
fun ImportDocumentRoute(
    viewModel: ImportDocumentViewModel,
    onBack: () -> Unit,
    onAddCourseManually: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = PautaTheme.colors

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.onFilePicked(uri)
        }
    }

    val handleBack: () -> Unit = {
        when (state) {
            is ImportUiState.ReviewRecords -> viewModel.returnToSummary()
            is ImportUiState.Reading -> viewModel.cancelReading()
            is ImportUiState.ReviewSummary -> {
                val s = state as ImportUiState.ReviewSummary
                if (!s.isCommitting) viewModel.resetToSelectPdf()
            }
            is ImportUiState.Error -> viewModel.resetToSelectPdf()
            else -> onBack()
        }
    }

    BackHandler(onBack = handleBack)

    val topBarLabel = when (state) {
        is ImportUiState.SelectPdf,
        is ImportUiState.FileSelected,
        is ImportUiState.Completed,
        is ImportUiState.Error,
        -> "Dados"
        is ImportUiState.Reading,
        is ImportUiState.ReviewSummary,
        -> "Importar documento"
        is ImportUiState.ReviewRecords -> "Conferir dados"
    }

    val screenTitle = when (state) {
        is ImportUiState.SelectPdf,
        is ImportUiState.FileSelected,
        is ImportUiState.Error,
        -> "Importar\ndocumento"
        is ImportUiState.Reading -> "Lendo documento"
        is ImportUiState.ReviewSummary -> "Conferir dados"
        is ImportUiState.ReviewRecords -> "Registros"
        is ImportUiState.Completed -> "Importação"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Cabeçalho fixo protegido contra invasão de rolagem
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PautaDimens.Space12, vertical = PautaDimens.Space8),
        ) {
            PautaBackButton(onClick = handleBack)
            Spacer(modifier = Modifier.width(PautaDimens.Space4))
            Text(
                text = topBarLabel,
                style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Conteúdo rolável
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PautaDimens.ScreenHorizontalPadding),
        ) {
            Text(
                text = screenTitle,
                style = PautaTextStyles.TitleSection28.copy(color = colors.textPrimary),
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space16))

            when (val s = state) {
                is ImportUiState.SelectPdf -> SelectPdfBody()
                is ImportUiState.FileSelected -> FileSelectedBody(
                    fileName = s.fileName,
                    onChangeFile = { pdfPicker.launch(arrayOf("application/pdf")) },
                )
                is ImportUiState.Reading -> ReadingDocumentBody(fileName = s.fileName)
                is ImportUiState.ReviewSummary -> {
                    if (s.plan.document.type == ImportDocumentType.ATESTADO_MATRICULA) {
                        ReviewAtestadoBody(
                            plan = s.plan,
                            onResolve = viewModel::setCourseResolution,
                        )
                    } else {
                        ReviewHistoricoBody(
                            plan = s.plan,
                            onResolve = viewModel::setCourseResolution,
                            onOpenRecords = viewModel::openRecordsReview,
                        )
                    }
                }
                is ImportUiState.ReviewRecords -> ReviewRecordsBody(
                    plan = s.plan,
                    expandedTerms = s.expandedTerms,
                    onToggleTerm = viewModel::toggleTermExpanded,
                    onResolve = viewModel::setCourseResolution,
                )
                is ImportUiState.Completed -> CompletedBody(s)
                is ImportUiState.Error -> ErrorBody(s)
            }

            Spacer(modifier = Modifier.height(PautaDimens.Space24))
        }

        // Rodapé fixo com ação principal
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = PautaDimens.ScreenHorizontalPadding,
                    vertical = PautaDimens.Space16,
                ),
        ) {
            when (val s = state) {
                is ImportUiState.SelectPdf -> {
                    PautaPrimaryButton(
                        text = "Selecionar PDF",
                        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is ImportUiState.FileSelected -> {
                    PautaPrimaryButton(
                        text = "Conferir dados",
                        onClick = viewModel::startReadingSelectedFile,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is ImportUiState.Reading -> {
                    PautaSecondaryButton(
                        text = "Cancelar leitura",
                        onClick = viewModel::cancelReading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is ImportUiState.ReviewSummary -> {
                    val actionCount = s.plan.actionableCount
                    val buttonText = when {
                        s.plan.document.type == ImportDocumentType.ATESTADO_MATRICULA && actionCount > 0 ->
                            "Importar $actionCount registro${if (actionCount == 1) "" else "s"}"
                        actionCount > 0 -> "Importar registros"
                        s.plan.indicatorItems.any { it.resolution == ImportResolution.USE_PDF } ->
                            "Importar indicadores"
                        else -> "Concluir sem alterações"
                    }
                    PautaPrimaryButton(
                        text = buttonText,
                        isLoading = s.isCommitting,
                        enabled = !s.isCommitting,
                        onClick = {
                            if (actionCount > 0 || s.plan.indicatorItems.any { it.resolution == ImportResolution.USE_PDF }) {
                                viewModel.commitImport()
                            } else {
                                onBack()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is ImportUiState.ReviewRecords -> {
                    PautaPrimaryButton(
                        text = "Voltar à conferência",
                        onClick = viewModel::returnToSummary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is ImportUiState.Completed -> {
                    PautaPrimaryButton(
                        text = "Concluir",
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is ImportUiState.Error -> {
                    PautaPrimaryButton(
                        text = "Selecionar outro PDF",
                        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space12))
                    PautaSecondaryButton(
                        text = "Cadastrar manualmente",
                        onClick = onAddCourseManually,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectPdfBody() {
    val colors = PautaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius24))
            .background(colors.surfaceElevated)
            .padding(PautaDimens.Space24),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_courses),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space16))
        Text(
            text = "Selecione um arquivo PDF",
            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        Text(
            text = "Histórico acadêmico ou atestado de matrícula do SIGAA/UFRN, em PDF pesquisável.",
            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
        )
    }
    Spacer(modifier = Modifier.height(PautaDimens.Space16))
    Text(
        text = "O PDF é lido localmente no dispositivo. Nenhum dado é salvo antes da sua confirmação e nada é enviado pela internet.",
        style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
    )
}

@Composable
private fun FileSelectedBody(
    fileName: String,
    onChangeFile: () -> Unit,
) {
    val colors = PautaTheme.colors
    Text(
        text = "Confira o arquivo selecionado.",
        style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
    )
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
            horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_courses),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "PDF · tipo verificado na leitura",
                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                )
            }
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        PautaTextButton(
            text = "Trocar arquivo",
            onClick = onChangeFile,
            color = colors.actionAccent,
        )
    }
    Spacer(modifier = Modifier.height(20.dp))
    Text(
        text = "Documentos aceitos",
        style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
    )
    Spacer(modifier = Modifier.height(PautaDimens.Space4))
    Text(
        text = "Histórico acadêmico ou atestado de matrícula do SIGAA/UFRN, em PDF pesquisável.",
        style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
    )
}

@Composable
private fun ReadingDocumentBody(fileName: String) {
    val colors = PautaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius24))
            .background(colors.surfaceElevated)
            .padding(PautaDimens.Space24),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_courses),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Text(
            text = "Lendo o PDF localmente",
            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = fileName,
            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space16))
        LinearProgressIndicator(
            color = colors.actionAccent,
            trackColor = colors.borderControl.copy(alpha = 0.35f),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
        )
    }
    Spacer(modifier = Modifier.height(PautaDimens.Space16))
    Text(
        text = "Nenhum registro será importado antes da sua confirmação.",
        style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
    )
}

@Composable
private fun ReviewHistoricoBody(
    plan: AcademicImportPlan,
    onResolve: (String, ImportResolution) -> Unit,
    onOpenRecords: () -> Unit,
) {
    val colors = PautaTheme.colors
    Text(
        text = plan.document.fileName,
        style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
    )
    Spacer(modifier = Modifier.height(PautaDimens.Space12))

    // Card resumo de contagens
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
            Text(
                text = "${plan.termCount} semestre${if (plan.termCount == 1) "" else "s"}",
                style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
            )
            Text(
                text = "${plan.courseCount} disciplina${if (plan.courseCount == 1) "" else "s"}",
                style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        val breakdown = buildList {
            add("${plan.newCount} novo${if (plan.newCount == 1) "" else "s"}")
            add("${plan.identicalCount} iguai${if (plan.identicalCount == 1) "" else "s"}")
            if (plan.divergentCount > 0) {
                add("${plan.divergentCount} divergente${if (plan.divergentCount == 1) "" else "s"}")
            }
            if (plan.invalidCount > 0) {
                add("${plan.invalidCount} inválido${if (plan.invalidCount == 1) "" else "s"}")
            }
        }.joinToString(" · ")
        Text(
            text = breakdown,
            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
        )
        if (plan.indicatorItems.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Indicadores oficiais detectados: ${plan.indicatorItems.joinToString(", ") { it.parsed.type.code }}",
                style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
            )
        }
    }

    val divergences = plan.courseItems.filter { it.status == ImportRecordStatus.DIVERGENT }
    if (divergences.isNotEmpty()) {
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "${divergences.size} divergência${if (divergences.size == 1) "" else "s"}",
            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        divergences.forEach { item ->
            DivergenceCard(
                item = item,
                onSelect = { res -> onResolve(item.itemKey, res) },
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
        }
    }

    val nonDivergentCount = plan.newCount + plan.identicalCount
    Spacer(modifier = Modifier.height(PautaDimens.Space12))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius20))
            .background(colors.surfaceElevated)
            .clickable(role = Role.Button, onClick = onOpenRecords)
            .padding(PautaDimens.Space16),
    ) {
        Text(
            text = "$nonDivergentCount sem divergência",
            style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
        )
        Text(
            text = "${plan.newCount} novos · ${plan.identicalCount} já existentes${if (plan.invalidCount > 0) " · ${plan.invalidCount} inválidos ignorados" else ""}",
            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
        )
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
                    text = "Ver registros",
                    style = PautaTextStyles.Label16.copy(color = colors.actionAccent),
                )
                Text(
                    text = "Notas, períodos e status detectados",
                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ReviewAtestadoBody(
    plan: AcademicImportPlan,
    onResolve: (String, ImportResolution) -> Unit,
) {
    val colors = PautaTheme.colors
    Text(
        text = plan.document.fileName,
        style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
    )
    Spacer(modifier = Modifier.height(PautaDimens.Space12))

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
            Text(
                text = plan.document.referenceTermCode ?: "Semestre",
                style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
            )
            Text(
                text = "${plan.courseCount} disciplina${if (plan.courseCount == 1) "" else "s"}",
                style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        Text(
            text = "Atestado de matrícula · ${plan.newCount} novo${if (plan.newCount == 1) "" else "s"} registro${if (plan.newCount == 1) "" else "s"}",
            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
        )
    }

    val divergences = plan.courseItems.filter { it.status == ImportRecordStatus.DIVERGENT }
    if (divergences.isNotEmpty()) {
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "${divergences.size} divergência${if (divergences.size == 1) "" else "s"}",
            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        divergences.forEach { item ->
            DivergenceCard(
                item = item,
                onSelect = { res -> onResolve(item.itemKey, res) },
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
        }
    }

    Spacer(modifier = Modifier.height(20.dp))
    Text(
        text = "Disciplinas identificadas",
        style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
    )
    Spacer(modifier = Modifier.height(PautaDimens.Space8))

    plan.courseItems.forEach { item ->
        val scheduleLabel = if (item.parsed.schedules.isNotEmpty()) {
            item.parsed.schedules.joinToString(" · ") { slot ->
                "${PautaFormatters.formatShortDayOfWeek(slot.dayOfWeek)} ${PautaFormatters.formatTime(slot.startTime)}–${PautaFormatters.formatTime(slot.endTime)}"
            }
        } else {
            "Horário não identificado no PDF"
        }
        val meta = listOfNotNull(
            item.parsed.code,
            item.parsed.classGroup?.let { "Turma $it" },
            item.parsed.workloadHours?.let { "${it}h" },
            item.status.label,
        ).joinToString(" · ")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = PautaDimens.Space8)
                .clip(RoundedCornerShape(PautaDimens.Radius18))
                .background(colors.surfaceElevated)
                .padding(PautaDimens.Space16),
        ) {
            Text(
                text = item.parsed.name,
                style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = scheduleLabel,
                style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
            )
            if (meta.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = PautaTextStyles.Caption13.copy(color = colors.actionAccent),
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(PautaDimens.Space8))
    Text(
        text = "Confira os horários. O atestado não importa notas nem altera automaticamente o semestre ativo.",
        style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
    )
}

@Composable
private fun ReviewRecordsBody(
    plan: AcademicImportPlan,
    expandedTerms: Set<String>,
    onToggleTerm: (String) -> Unit,
    onResolve: (String, ImportResolution) -> Unit,
) {
    val colors = PautaTheme.colors
    Text(
        text = "${plan.courseCount} disciplina${if (plan.courseCount == 1) "" else "s"} · ${plan.termCount} semestre${if (plan.termCount == 1) "" else "s"}",
        style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
    )
    Spacer(modifier = Modifier.height(PautaDimens.Space16))

    val grouped = plan.courseItems.groupBy { it.parsed.termCode }
    plan.termCodes.forEach { termCode ->
        val items = grouped[termCode].orEmpty()
        val isExpanded = termCode in expandedTerms
        val newInTerm = items.count { it.status == ImportRecordStatus.NEW }
        val sameInTerm = items.count { it.status == ImportRecordStatus.IDENTICAL }
        val divInTerm = items.count { it.status == ImportRecordStatus.DIVERGENT }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = PautaDimens.Space16)
                .clip(RoundedCornerShape(PautaDimens.Radius20))
                .background(colors.surfaceElevated)
                .padding(PautaDimens.Space16),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = PautaDimens.TouchTarget)
                    .clickable(role = Role.Button) { onToggleTerm(termCode) },
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = termCode,
                        style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                    )
                    Text(
                        text = buildList {
                            add("${items.size} disciplina${if (items.size == 1) "" else "s"}")
                            if (newInTerm > 0) add("$newInTerm novo${if (newInTerm == 1) "" else "s"}")
                            if (sameInTerm > 0) add("$sameInTerm iguai${if (sameInTerm == 1) "" else "s"}")
                            if (divInTerm > 0) add("$divInTerm divergente${if (divInTerm == 1) "" else "s"}")
                        }.joinToString(" · "),
                        style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                    )
                }
                Text(
                    text = if (isExpanded) "Recolher" else "Expandir",
                    style = PautaTextStyles.Label14.copy(color = colors.actionAccent),
                )
            }

            if (isExpanded) {
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                items.forEachIndexed { idx, item ->
                    if (idx > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colors.borderSubtle),
                        )
                    }
                    val statusDetail = when (item.status) {
                        ImportRecordStatus.NEW -> "Novo"
                        ImportRecordStatus.IDENTICAL -> "Já existente"
                        ImportRecordStatus.INVALID -> "Inválido · ignorado (${item.divergenceLabel ?: "formato"})"
                        ImportRecordStatus.DIVERGENT -> if (item.resolution == ImportResolution.USE_PDF) {
                            "Divergente · usar dado do PDF"
                        } else {
                            "Divergente · manter atual"
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = PautaDimens.Space12),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.parsed.name,
                                style = PautaTextStyles.Label14.copy(color = colors.textPrimary),
                            )
                            Text(
                                text = statusDetail,
                                style = PautaTextStyles.Caption13.copy(
                                    color = if (item.status == ImportRecordStatus.INVALID) colors.feedbackError else colors.textSecondary,
                                ),
                            )
                            if (item.status == ImportRecordStatus.DIVERGENT) {
                                Spacer(modifier = Modifier.height(4.dp))
                                PautaTextButton(
                                    text = if (item.resolution == ImportResolution.USE_PDF) "Manter atual" else "Usar dado do PDF",
                                    onClick = {
                                        val next = if (item.resolution == ImportResolution.USE_PDF) {
                                            ImportResolution.KEEP_EXISTING
                                        } else {
                                            ImportResolution.USE_PDF
                                        }
                                        onResolve(item.itemKey, next)
                                    },
                                    color = colors.actionAccent,
                                )
                            }
                        }
                        if (item.parsed.finalGrade != null) {
                            Spacer(modifier = Modifier.width(PautaDimens.Space12))
                            Text(
                                text = PautaFormatters.formatGrade(item.parsed.finalGrade),
                                style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DivergenceCard(
    item: PlannedCourseImport,
    onSelect: (ImportResolution) -> Unit,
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
            text = listOfNotNull(item.parsed.name, item.divergenceLabel).joinToString(" · "),
            style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))

        val keepSelected = item.resolution != ImportResolution.USE_PDF
        val usePdfSelected = item.resolution == ImportResolution.USE_PDF

        DivergenceOptionRow(
            label = item.existingSummary ?: "Manter registro atual",
            selected = keepSelected,
            onClick = { onSelect(ImportResolution.KEEP_EXISTING) },
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        DivergenceOptionRow(
            label = item.pdfSummary ?: "Usar dado do PDF",
            selected = usePdfSelected,
            onClick = { onSelect(ImportResolution.USE_PDF) },
        )
    }
}

@Composable
private fun DivergenceOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = PautaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PautaDimens.TouchTarget)
            .clip(RoundedCornerShape(PautaDimens.Radius16))
            .background(if (selected) colors.surfaceBackground else colors.surfaceElevated)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.actionPrimary else colors.borderControl.copy(alpha = 0.45f),
                shape = RoundedCornerShape(PautaDimens.Radius16),
            )
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = PautaDimens.Space12, vertical = PautaDimens.Space8),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.actionPrimary,
                unselectedColor = colors.textSecondary,
            ),
        )
        Spacer(modifier = Modifier.width(PautaDimens.Space8))
        Text(
            text = label,
            style = PautaTextStyles.Label14.copy(color = colors.textPrimary),
        )
    }
}

@Composable
private fun CompletedBody(state: ImportUiState.Completed) {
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
            text = "Dados importados",
            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        val s = state.summary
        val details = buildList {
            add("${s.importedCount} registro${if (s.importedCount == 1) "" else "s"} importado${if (s.importedCount == 1) "" else "s"}")
            if (s.updatedCount > 0) add("${s.updatedCount} atualizado${if (s.updatedCount == 1) "" else "s"}")
            if (s.ignoredCount > 0) add("${s.ignoredCount} ignorado${if (s.ignoredCount == 1) "" else "s"}")
            if (s.preservedDivergencesCount > 0) {
                add("${s.preservedDivergencesCount} divergência${if (s.preservedDivergencesCount == 1) "" else "s"} mantida${if (s.preservedDivergencesCount == 1) "" else "s"}")
            }
            if (s.indicatorsSavedCount > 0) {
                add("${s.indicatorsSavedCount} indicador${if (s.indicatorsSavedCount == 1) "" else "es"} oficia${if (s.indicatorsSavedCount == 1) "l" else "is"}")
            }
        }.joinToString(" · ")
        Text(
            text = details,
            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
        )
    }
}

@Composable
private fun ErrorBody(state: ImportUiState.Error) {
    val colors = PautaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PautaDimens.Radius24))
            .background(colors.surfaceElevated)
            .padding(PautaDimens.Space24),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.categoryAssessment),
        ) {
            Text(
                text = "!",
                style = PautaTextStyles.Label16.copy(color = colors.textOnPastel),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space16))
        Text(
            text = "Não foi possível ler o PDF",
            style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        Text(
            text = state.message,
            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
        )
    }
    Spacer(modifier = Modifier.height(PautaDimens.Space16))
    Text(
        text = "Nenhum dado foi alterado.",
        style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
    )
}
