package app.pauta.ui.history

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pauta.R
import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.CourseStatus
import app.pauta.ui.common.PautaFormatters
import app.pauta.ui.components.LocalPautaBottomBarPadding
import app.pauta.ui.components.PautaConfirmDialog
import app.pauta.ui.components.PautaDetailHeader
import app.pauta.ui.components.PautaFichaCard
import app.pauta.ui.components.PautaFichasMark
import app.pauta.ui.components.PautaModalSheet
import app.pauta.ui.components.PautaPrimaryButton
import app.pauta.ui.components.PautaRootHeader
import app.pauta.ui.components.PautaRuleDivider
import app.pauta.ui.components.PautaTextButton
import app.pauta.ui.motion.LocalPautaMotionPolicy
import app.pauta.ui.motion.PautaMotionMath
import app.pauta.ui.motion.PautaMotionTokens
import app.pauta.ui.motion.PautaOriginExpandContainer
import app.pauta.ui.motion.capturePautaOrigin
import app.pauta.ui.motion.pautaMotionClock
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTextStyles
import app.pauta.ui.theme.PautaTheme
import java.math.BigDecimal

@Composable
fun HistoryRoute(
    viewModel: HistoryViewModel,
    onOpenTerm: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = PautaTheme.colors
    val policyState = rememberUpdatedState(LocalPautaMotionPolicy.current)
    val bottomPadding = LocalPautaBottomBarPadding.current
    var showIndicatorSheet by remember { mutableStateOf(false) }

    val overview = state.overview

    // Cena 16A · Evolução (360 ms, [0.2, 0, 0, 1]): anima apenas quando indicador ou valor mudam.
    val indicatorAnimKey = remember(state.selectedIndicator, overview?.currentValue, overview?.points?.size) {
        Triple(state.selectedIndicator, overview?.currentValue, overview?.points?.size ?: 0)
    }
    var lastAnimKey by remember { mutableStateOf<Triple<AcademicIndicatorType, BigDecimal?, Int>?>(null) }
    var evoElapsed by remember { mutableFloatStateOf(PautaMotionTokens.S16_INDICATORS_MS.toFloat()) }

    LaunchedEffect(indicatorAnimKey) {
        if (lastAnimKey == null || lastAnimKey == indicatorAnimKey || policyState.value.reduced) {
            lastAnimKey = indicatorAnimKey
            evoElapsed = PautaMotionTokens.S16_INDICATORS_MS.toFloat()
            return@LaunchedEffect
        }
        lastAnimKey = indicatorAnimKey
        pautaMotionClock(PautaMotionTokens.S16_INDICATORS_MS, { policyState.value }) { t ->
            evoElapsed = t
        }
    }

    val valueProgress = PautaMotionMath.trackProgress(
        evoElapsed,
        PautaMotionTokens.S16_VALUE_START,
        PautaMotionTokens.S16_VALUE_END,
        PautaMotionTokens.EmphasizedDecelerate,
    )
    val linesProgress = PautaMotionMath.trackProgress(
        evoElapsed,
        0,
        PautaMotionTokens.S16_LINES_END,
        PautaMotionTokens.EmphasizedDecelerate,
    )
    val barProgress = PautaMotionMath.trackProgress(
        evoElapsed,
        0,
        PautaMotionTokens.S16_BAR_END,
        PautaMotionTokens.EmphasizedDecelerate,
    )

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
                title = "Histórico",
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
        }

        // Cartão de indicador acadêmico com seletor MC/MCN/IEA/IEAN em formato Ficha
        item {
            val indicatorTab = when {
                overview?.currentValue != null && overview.isOfficial -> "Oficial · UFRN"
                overview?.currentValue != null -> "Cálculo local"
                else -> state.selectedIndicator.code
            }
            PautaFichaCard(
                modifier = Modifier.padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                containerColor = colors.surfaceElevated,
                cornerRadius = PautaDimens.Radius28,
                contentPadding = PaddingValues(PautaDimens.Space24),
                tabLabel = indicatorTab,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = PautaDimens.TouchTarget)
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .clickable(role = Role.Button) { showIndicatorSheet = true }
                        .padding(horizontal = PautaDimens.Space4),
                ) {
                    Text(
                        text = "${state.selectedIndicator.officialName} (${state.selectedIndicator.code})",
                        style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_expand_more),
                        contentDescription = "Selecionar indicador acadêmico",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                Text(
                    text = PautaFormatters.formatIndicator(overview?.currentValue),
                    style = PautaTextStyles.NumberHighlight45.copy(color = colors.textPrimary),
                    modifier = Modifier.graphicsLayer {
                        alpha = valueProgress
                        translationY = PautaMotionMath.lerp(
                            PautaMotionTokens.IndicatorValueShiftY.toPx(),
                            0f,
                            valueProgress,
                        )
                    },
                )
                Spacer(modifier = Modifier.height(PautaDimens.Space4))
                val refLabel = when {
                    overview?.currentValue != null && overview.referenceLabel != null -> {
                        val originLabel = if (overview.isOfficial) "Snapshot oficial" else "Estimado localmente"
                        "${overview.referenceLabel} · $originLabel"
                    }
                    overview?.unavailableReason != null -> overview.unavailableReason
                    else -> "Sem dados disponíveis"
                }
                Text(
                    text = refLabel,
                    style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                )
                if (overview != null && overview.points.isNotEmpty() && state.selectedIndicator == AcademicIndicatorType.MC) {
                    Spacer(modifier = Modifier.height(PautaDimens.Space16))
                    PautaRuleDivider()
                    Spacer(modifier = Modifier.height(PautaDimens.Space16))
                    Text(
                        text = "Evolução (${overview.type.code}) · escala de 0 a 10",
                        style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                    overview.points.forEach { point ->
                        val ratio = (point.value.toFloat() / 10f).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .graphicsLayer { alpha = linesProgress },
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = point.termCode,
                                    style = PautaTextStyles.Body14.copy(color = colors.textPrimary),
                                )
                                Text(
                                    text = PautaFormatters.formatIndicator(point.value),
                                    style = PautaTextStyles.Label14.copy(color = colors.textPrimary),
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.borderSubtle),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio)
                                        .fillMaxHeight()
                                        .graphicsLayer {
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                            scaleX = barProgress
                                        }
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.actionAccent),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space24))
        }

        item {
            Text(
                text = "Semestres concluídos",
                style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                modifier = Modifier
                    .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                    .semantics { heading() },
            )
            Spacer(modifier = Modifier.height(PautaDimens.Space12))
        }

        if (state.completedTerms.isEmpty()) {
            item {
                PautaFichaCard(
                    modifier = Modifier.padding(horizontal = PautaDimens.ScreenHorizontalPadding),
                    containerColor = colors.surfaceElevated,
                    cornerRadius = PautaDimens.Radius24,
                    contentPadding = PaddingValues(PautaDimens.Space24),
                ) {
                    PautaFichasMark(
                        size = 30.dp,
                        cardColor = colors.textPrimary,
                        tabColor = colors.navSelection,
                        gapColor = colors.surfaceElevated,
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space12))
                    Text(
                        text = "Nenhum semestre concluído registrado",
                        style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                    Text(
                        text = "Os indicadores acumulados (MC, MCN, IEA e IEAN) só aparecem quando há dados reais concluídos ou snapshots oficiais.",
                        style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                    )
                }
            }
        } else {
            items(state.completedTerms, key = { it.term.id }) { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PautaDimens.ScreenHorizontalPadding)
                        .padding(bottom = PautaDimens.Space12)
                        .capturePautaOrigin("term_${item.term.id}")
                        .clip(RoundedCornerShape(PautaDimens.Radius24))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle.copy(alpha = 0.55f), RoundedCornerShape(PautaDimens.Radius24))
                        .clickable(role = Role.Button) { onOpenTerm(item.term.id) }
                        .padding(PautaDimens.Space24),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.term.code,
                            style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                        )
                        Text(
                            text = "${item.courseCount} disciplinas concluídas",
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = PautaFormatters.formatIndicator(item.average.average),
                            style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                        )
                        Text(
                            text = "Média do semestre",
                            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                        )
                    }
                }
            }
        }
    }

    if (showIndicatorSheet) {
        var pending by remember { mutableStateOf(state.selectedIndicator) }
        PautaModalSheet(
            title = "Indicador acadêmico",
            subtitle = "Escolha o indicador oficial (Resolução UFRN nº 016/2023).",
            onDismiss = { showIndicatorSheet = false },
        ) { sheetController ->
            AcademicIndicatorType.entries.forEach { type ->
                val isSelected = pending == type
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = PautaDimens.Space8)
                        .clip(RoundedCornerShape(PautaDimens.Radius18))
                        .background(if (isSelected) colors.navSelection else colors.surfaceElevated)
                        .clickable(role = Role.RadioButton) { pending = type }
                        .padding(PautaDimens.Space16),
                ) {
                    Text(
                        text = "${type.code} · ${type.officialName}",
                        style = PautaTextStyles.Label16.copy(
                            color = if (isSelected) colors.textOnPastel else colors.textPrimary,
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = type.description,
                        style = PautaTextStyles.Caption13.copy(
                            color = if (isSelected) colors.textOnPastel.copy(alpha = 0.85f) else colors.textSecondary,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            PautaPrimaryButton(
                text = "Aplicar",
                onClick = {
                    viewModel.selectIndicator(pending)
                    sheetController.dismissWith(app.pauta.ui.components.PautaSheetExitMode.RELEASE_07A) {
                        showIndicatorSheet = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Detalhe de semestre concluído com **Cena 15A · Da linha** (`290 ms`, `[0.2, 0, 0, 1]`).
 */
@Composable
fun TermDetailRoute(
    termId: Long,
    viewModel: HistoryViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val summary = state.completedTerms.firstOrNull { it.term.id == termId }
    val colors = PautaTheme.colors
    var showReopenDialog by remember { mutableStateOf(false) }

    PautaOriginExpandContainer(
        originKey = "term_$termId",
        openDurationMs = PautaMotionTokens.S15_TERM_OPEN_MS,
        openFadeEndMs = PautaMotionTokens.S15_FADE_END,
        closeDurationMs = PautaMotionTokens.S05_COLLAPSE_COURSE_MS,
        closeFadeStartMs = PautaMotionTokens.S05_FADE_START,
        originCornerRadius = PautaDimens.Radius24,
        onDismissComplete = onBack,
    ) { originController, titleOffsetYPx ->
        val handleBack = { originController.close(onBack) }
        BackHandler(onBack = handleBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surfaceBackground),
        ) {
            PautaDetailHeader(
                contextLabel = "Histórico",
                onBack = handleBack,
                trailing = if (summary != null) {
                    {
                        PautaTextButton(
                            text = "Reabrir",
                            onClick = { showReopenDialog = true },
                            color = colors.actionAccent,
                        )
                    }
                } else null,
            )
            if (summary == null) {
                Text(
                    text = "Semestre não encontrado.",
                    style = PautaTextStyles.Body16.copy(color = colors.textSecondary),
                    modifier = Modifier.padding(PautaDimens.ScreenHorizontalPadding),
                )
                return@PautaOriginExpandContainer
            }
            LazyColumn(
                contentPadding = PaddingValues(
                    horizontal = PautaDimens.ScreenHorizontalPadding,
                    vertical = PautaDimens.Space16,
                ),
                verticalArrangement = Arrangement.spacedBy(PautaDimens.Space12),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
            ) {
                item {
                    Text(
                        text = summary.term.code,
                        style = PautaTextStyles.TitleDetail40.copy(color = colors.textPrimary),
                        modifier = Modifier.graphicsLayer { translationY = titleOffsetYPx },
                    )
                    Spacer(modifier = Modifier.height(PautaDimens.Space12))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PautaDimens.Radius24))
                            .background(colors.surfaceElevated)
                            .padding(PautaDimens.Space24),
                    ) {
                        Text(
                            text = "Média das notas do semestre",
                            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                        )
                        Text(
                            text = PautaFormatters.formatIndicator(summary.average.average),
                            style = PautaTextStyles.NumberHighlight45.copy(color = colors.textPrimary),
                        )
                        Text(
                            text = if (summary.average.isWeightedByWorkload) {
                                "Ponderada pela carga horária"
                            } else {
                                "Média simples das disciplinas com nota"
                            },
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                    }
                    Spacer(modifier = Modifier.height(PautaDimens.Space12))
                    Text(
                        text = "Disciplinas",
                        style = PautaTextStyles.Section20.copy(color = colors.textPrimary),
                    )
                }
                items(summary.courses, key = { it.id }) { course ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PautaDimens.Radius20))
                            .background(colors.surfaceElevated)
                            .padding(PautaDimens.Space16),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = course.name,
                                style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                            )
                            val statusLabel = when (course.status) {
                                CourseStatus.APPROVED -> "Aprovada"
                                CourseStatus.FAILED -> "Reprovada"
                                CourseStatus.WITHDRAWN -> "Trancada"
                                CourseStatus.CANCELED -> "Cancelada"
                                CourseStatus.EXEMPT -> "Dispensada"
                                CourseStatus.IN_PROGRESS -> "Em curso"
                            }
                            Text(
                                text = statusLabel,
                                style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                            )
                        }
                        Text(
                            text = if (course.finalGrade != null) {
                                PautaFormatters.formatIndicator(course.finalGrade)
                            } else {
                                "—"
                            },
                            style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                        )
                    }
                }
            }
        }
    }

    if (showReopenDialog && summary != null) {
        PautaConfirmDialog(
            title = "Reabrir ${summary.term.code}?",
            message = "O semestre voltará a aparecer como ativo na aba Disciplinas, preservando todas as notas e registros.",
            confirmLabel = "Reabrir",
            onConfirm = {
                showReopenDialog = false
                viewModel.reopenSemester(summary.term.id, onDone = onBack)
            },
            onDismiss = { showReopenDialog = false },
        )
    }
}
