package app.pauta.ui.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pauta.R
import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.CourseDetails
import app.pauta.domain.model.EventType
import app.pauta.domain.model.RequiredGradeStatus
import app.pauta.domain.model.SimulatedUnitInput
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.domain.rules.GradeParseResult
import app.pauta.domain.rules.GradeValidator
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
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Sheet efêmero de simulação de médias (UFRN · Resolução nº 016/2023-CONSEPE).
 * Nenhuma alteração feita aqui é persistida no banco ou modifica notas reais.
 */
@Composable
fun GradeSimulatorSheet(
    details: CourseDetails,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    val simScoreInputs = remember(details.course.id) {
        mutableStateMapOf<Int, String>()
    }
    val hasRealWeights = remember(details.units) {
        details.units.all { it.weight != null && it.weight > BigDecimal.ZERO }
    }
    var useCustomWeights by remember(details.course.id) { mutableStateOf(hasRealWeights) }
    val weightInputs = remember(details.course.id) {
        mutableStateMapOf<Int, String>().apply {
            details.units.forEach { u ->
                put(u.unitNumber, u.weight?.stripTrailingZeros()?.toPlainString()?.replace('.', ',') ?: "1")
            }
        }
    }
    var desiredAverage by remember(details.course.id) { mutableStateOf(BigDecimal("6.0")) }
    var makeupRaw by remember(details.course.id) { mutableStateOf("") }

    val parsedInputs = details.units.map { unit ->
        val simScore = if (unit.score == null) {
            val raw = simScoreInputs[unit.unitNumber].orEmpty()
            (GradeValidator.parseAndValidate(raw, allowEmpty = true) as? GradeParseResult.Valid)?.score
        } else {
            null
        }
        val weight = if (useCustomWeights) {
            val rawW = weightInputs[unit.unitNumber].orEmpty()
            (GradeValidator.parseWeight(rawW) as? GradeParseResult.Valid)?.score
        } else {
            null
        }
        SimulatedUnitInput(
            unitNumber = unit.unitNumber,
            label = unit.label,
            realScore = unit.score,
            simulatedScore = simScore,
            weight = weight,
        )
    }

    val makeupValidation = GradeValidator.parseAndValidate(makeupRaw, allowEmpty = true)
    val parsedMakeupScore = (makeupValidation as? GradeParseResult.Valid)?.score

    val result = AcademicCalculator.simulateGrades(
        units = parsedInputs,
        desiredAverage = desiredAverage,
        makeupScore = parsedMakeupScore,
        attendanceExceeded = details.attendance.isExceeded,
    )

    PautaModalSheet(
        title = "Simular média",
        subtitle = details.course.name,
        onDismiss = onDismiss,
    ) { sheetController ->
        // Banner de transparência: simulação nunca altera dados reais.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PautaDimens.Radius16))
                .background(colors.categoryStudy)
                .padding(horizontal = PautaDimens.Space16, vertical = PautaDimens.Space12),
        ) {
            Text(
                text = "Simulação local · nenhuma nota registrada será alterada.",
                style = PautaTextStyles.Caption13.copy(color = colors.textPrimary),
            )
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space16))

        // Meta desejada
        Text(
            text = "Média desejada",
            style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            listOf(
                BigDecimal("6.0") to "6,0",
                BigDecimal("7.0") to "7,0",
                BigDecimal("8.0") to "8,0",
                BigDecimal("9.0") to "9,0",
            ).forEach { (value, label) ->
                val isSelected = desiredAverage.compareTo(value) == 0
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = PautaDimens.TouchTarget)
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .background(if (isSelected) colors.actionPrimary else colors.surfaceElevated)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.RadioButton) { desiredAverage = value },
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

        // Toggle pesos diferentes
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = PautaDimens.TouchTarget),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Usar pesos diferentes",
                    style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                )
                Text(
                    text = if (useCustomWeights) "Média ponderada pelos pesos abaixo" else "Pesos iguais (regra padrão UFRN)",
                    style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                )
            }
            Switch(checked = useCustomWeights, onCheckedChange = { useCustomWeights = it })
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space12))

        // Unidades (reais travadas vs simuladas editáveis)
        details.units.forEach { unit ->
            val isReal = unit.score != null
            val rawSim = simScoreInputs[unit.unitNumber].orEmpty()
            val simError = if (!isReal) {
                (GradeValidator.parseAndValidate(rawSim, allowEmpty = true) as? GradeParseResult.Invalid)?.message
            } else null

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = PautaDimens.Space12)
                    .clip(RoundedCornerShape(PautaDimens.Radius20))
                    .background(if (isReal) colors.categoryClass else colors.surfaceElevated)
                    .padding(PautaDimens.Space16),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = unit.label,
                            style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                        )
                        Text(
                            text = if (isReal) "Nota registrada" else "Valor simulado",
                            style = PautaTextStyles.Caption13.copy(color = colors.textSecondary),
                        )
                    }
                    if (isReal) {
                        Text(
                            text = PautaFormatters.formatGrade(unit.score),
                            style = PautaTextStyles.TitleCard24.copy(color = colors.textPrimary),
                        )
                    }
                }
                if (!isReal) {
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                    PautaTextField(
                        label = "${unit.label} · simulação",
                        value = rawSim,
                        onValueChange = { simScoreInputs[unit.unitNumber] = it },
                        placeholder = "Ex.: 8,0",
                        errorMessage = simError,
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    )
                }
                if (useCustomWeights) {
                    val rawW = weightInputs[unit.unitNumber].orEmpty()
                    val wErr = (GradeValidator.parseWeight(rawW) as? GradeParseResult.Invalid)?.message
                    Spacer(modifier = Modifier.height(PautaDimens.Space8))
                    PautaTextField(
                        label = "Peso (${unit.label})",
                        value = rawW,
                        onValueChange = { weightInputs[unit.unitNumber] = it },
                        placeholder = "Ex.: 2",
                        errorMessage = wErr,
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    )
                }
            }
        }

        // Resultado projetado
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PautaDimens.Radius24))
                .background(colors.highlightPeach)
                .padding(PautaDimens.Space20Or16()),
        ) {
            Text(
                text = "Média projetada (simulação)",
                style = PautaTextStyles.Label14.copy(color = colors.textOnPastel.copy(alpha = 0.8f)),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = PautaFormatters.formatGrade(result.projectedAverage),
                style = PautaTextStyles.NumberHighlight45.copy(color = colors.textOnPastel),
            )
            Spacer(modifier = Modifier.height(4.dp))
            val weightNote = if (result.usesEqualWeights) {
                "Cálculo com pesos iguais (${result.filledUnitsCount}/${result.totalUnitsCount} unidades)."
            } else {
                "Cálculo ponderado (${result.filledUnitsCount}/${result.totalUnitsCount} unidades)."
            }
            Text(
                text = weightNote,
                style = PautaTextStyles.Caption13.copy(color = colors.textOnPastel.copy(alpha = 0.85f)),
            )

            // Orientação de nota necessária
            result.guidance?.let { guidance ->
                Spacer(modifier = Modifier.height(PautaDimens.Space12))
                val guidanceText = when (guidance.status) {
                    RequiredGradeStatus.ALREADY_MET ->
                        "Meta de ${PautaFormatters.formatGrade(guidance.desiredAverage)} atingida."
                    RequiredGradeStatus.ACHIEVABLE -> {
                        val req = PautaFormatters.formatGrade(guidance.requiredPerUnit)
                        val unitWord = if (guidance.remainingUnitsCount == 1) "na unidade restante" else "em cada uma das ${guidance.remainingUnitsCount} unidades restantes"
                        val minNote = if (guidance.minUnitConstraintApplied) " (mínimo 4,0 por unidade · UFRN Art. 114)" else ""
                        "Precisa de pelo menos $req $unitWord para alcançar ${PautaFormatters.formatGrade(guidance.desiredAverage)}$minNote."
                    }
                    RequiredGradeStatus.BLOCKED_BY_MIN_UNIT ->
                        "${guidance.blockingUnitLabel} está com ${PautaFormatters.formatGrade(guidance.blockingUnitScore)} (< 4,0). Pela Resolução UFRN nº 016/2023 (Art. 114), a aprovação direta exige nota ≥ 4,0 em todas as unidades."
                    RequiredGradeStatus.IMPOSSIBLE ->
                        if (guidance.remainingUnitsCount == 0) {
                            "A média projetada não atinge ${PautaFormatters.formatGrade(guidance.desiredAverage)}."
                        } else {
                            "Não é possível atingir ${PautaFormatters.formatGrade(guidance.desiredAverage)} apenas com as unidades restantes (precisaria de ${PautaFormatters.formatGrade(guidance.requiredPerUnit)})."
                        }
                }
                Text(
                    text = guidanceText,
                    style = PautaTextStyles.Body14.copy(color = colors.textOnPastel),
                )
            }

            if (result.blockedByAttendance) {
                Spacer(modifier = Modifier.height(PautaDimens.Space8))
                Text(
                    text = "Atenção: o limite de faltas está excedido (frequência < 75% · Art. 120).",
                    style = PautaTextStyles.Caption13.copy(color = colors.textOnPastel),
                )
            }
        }

        // Bloco de Reposição (Arts. 115–117)
        if (result.filledUnitsCount == result.totalUnitsCount && result.meetsDirectApproval == false) {
            Spacer(modifier = Modifier.height(PautaDimens.Space16))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PautaDimens.Radius20))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(PautaDimens.Radius20))
                    .padding(PautaDimens.Space16),
            ) {
                Text(
                    text = "Avaliação de reposição (UFRN)",
                    style = PautaTextStyles.Label16.copy(color = colors.textPrimary),
                )
                Spacer(modifier = Modifier.height(6.dp))
                when {
                    result.blockedByAttendance -> {
                        Text(
                            text = "Reposição indisponível com frequência abaixo de 75% (Art. 115, I).",
                            style = PautaTextStyles.Body14.copy(color = colors.feedbackError),
                        )
                    }
                    result.eligibleForMakeup != true -> {
                        Text(
                            text = "Média parcial abaixo de 3,0: sem direito à reposição (Art. 115, II).",
                            style = PautaTextStyles.Body14.copy(color = colors.feedbackError),
                        )
                    }
                    else -> {
                        val reqText = if (result.makeupPossible) {
                            "Mínimo necessário na reposição: ${PautaFormatters.formatGrade(result.makeupRequiredScore)} (exige nota ≥ 4,0 e média final ≥ 5,0 · Art. 117)."
                        } else {
                            "Mesmo com 10,0 na reposição, a média final ficaria abaixo de 5,0."
                        }
                        Text(
                            text = reqText,
                            style = PautaTextStyles.Body14.copy(color = colors.textSecondary),
                        )
                        Spacer(modifier = Modifier.height(PautaDimens.Space12))
                        PautaTextField(
                            label = "Nota simulada da reposição",
                            value = makeupRaw,
                            onValueChange = { makeupRaw = it },
                            placeholder = "Ex.: 6,0",
                            errorMessage = (makeupValidation as? GradeParseResult.Invalid)?.message,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        )
                        result.makeupSimulation?.let { mk ->
                            Spacer(modifier = Modifier.height(PautaDimens.Space12))
                            val outcome = if (mk.meetsPostMakeupApproval) {
                                "Aprovação atingida na simulação"
                            } else {
                                "Insuficiente na simulação"
                            }
                            Text(
                                text = "Substitui ${mk.replacedUnitLabel} → Média final ${PautaFormatters.formatGrade(mk.simulatedFinalAverage)} ($outcome).",
                                style = PautaTextStyles.Label14.copy(
                                    color = if (mk.meetsPostMakeupApproval) colors.actionAccent else colors.feedbackError,
                                ),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(PautaDimens.Space24))
        PautaPrimaryButton(
            text = "Fechar simulação",
            onClick = { sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A, onDismiss) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun PautaDimens.Space20Or16() = PautaDimens.Space24

/**
 * Sheet para editar uma falta registrada (data, horas-aula e observação) com prévia de saldo.
 */
@Composable
fun EditAbsenceSheet(
    record: AbsenceRecord,
    details: CourseDetails,
    isSaving: Boolean,
    onSave: (date: LocalDate, hoursCount: Int, note: String?, onDone: () -> Unit, onErr: (String) -> Unit) -> Unit,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    var selectedDate by remember(record.id) { mutableStateOf(record.date) }
    var hoursCount by remember(record.id) { mutableIntStateOf(record.hoursCount) }
    var note by remember(record.id) { mutableStateOf(record.note.orEmpty()) }
    var error by remember(record.id) { mutableStateOf<String?>(null) }

    val previewAttendance = AcademicCalculator.calculateAttendance(
        workloadHours = details.course.workloadHours,
        customLimit = details.course.customAbsenceLimit,
        absences = details.absences.map {
            if (it.id == record.id) {
                it.copy(date = selectedDate, hoursCount = hoursCount, note = note)
            } else {
                it
            }
        },
    )

    PautaModalSheet(
        title = "Editar falta",
        subtitle = details.course.name,
        onDismiss = onDismiss,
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
        Spacer(modifier = Modifier.height(PautaDimens.Space16))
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
        PautaTextField(
            label = "Observação (opcional)",
            value = note,
            onValueChange = { note = it; error = null },
            placeholder = "Ex.: Consulta médica",
            errorMessage = error,
            imeAction = ImeAction.Done,
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        val previewText = when {
            !previewAttendance.isLimitKnown -> "Após salvar: ${previewAttendance.registeredHours} horas-aula registradas."
            previewAttendance.isExceeded -> "Atenção: o limite será excedido em ${previewAttendance.exceededHours} horas-aula."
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
            text = "Salvar alterações",
            onClick = {
                onSave(
                    selectedDate,
                    hoursCount,
                    note,
                    { sheetController.dismissWith(PautaSheetExitMode.RELEASE_07A, onDismiss) },
                    { error = it },
                )
            },
            isLoading = isSaving,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space8))
        PautaTextButton(
            text = "Excluir falta",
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

/**
 * Sheet reutilizável para criar ou editar uma avaliação (Prova ou Trabalho).
 */
@Composable
fun AssessmentFormSheet(
    titleLabel: String,
    subtitle: String,
    initialEvent: AcademicEvent?,
    defaultDate: LocalDate,
    isSaving: Boolean,
    submitLabel: String,
    exitMode: PautaSheetExitMode,
    onSubmit: (
        type: EventType,
        title: String,
        date: LocalDate,
        startTime: LocalTime?,
        endTime: LocalTime?,
        location: String?,
        unitNumber: Int?,
        description: String?,
        onDone: () -> Unit,
        onErr: (String) -> Unit,
    ) -> Unit,
    onRequestDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = PautaTheme.colors
    var type by remember(initialEvent?.id) {
        mutableStateOf(
            if (initialEvent?.type == EventType.ASSESSMENT_WORK) EventType.ASSESSMENT_WORK
            else EventType.ASSESSMENT_EXAM,
        )
    }
    var title by remember(initialEvent?.id) { mutableStateOf(initialEvent?.title.orEmpty()) }
    var unitNumber by remember(initialEvent?.id) { mutableStateOf(initialEvent?.unitNumber) }
    var date by remember(initialEvent?.id) { mutableStateOf(initialEvent?.date ?: defaultDate) }
    var startRaw by remember(initialEvent?.id) {
        mutableStateOf(initialEvent?.startTime?.let(PautaFormatters::formatTime).orEmpty())
    }
    var endRaw by remember(initialEvent?.id) {
        mutableStateOf(initialEvent?.endTime?.let(PautaFormatters::formatTime).orEmpty())
    }
    var location by remember(initialEvent?.id) { mutableStateOf(initialEvent?.location.orEmpty()) }
    var description by remember(initialEvent?.id) { mutableStateOf(initialEvent?.description.orEmpty()) }
    var error by remember(initialEvent?.id) { mutableStateOf<String?>(null) }

    PautaModalSheet(
        title = titleLabel,
        subtitle = subtitle,
        onDismiss = onDismiss,
    ) { sheetController ->
        Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space8)) {
            listOf(EventType.ASSESSMENT_EXAM to "Prova", EventType.ASSESSMENT_WORK to "Trabalho").forEach { (itemType, label) ->
                val isSelected = type == itemType
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = PautaDimens.TouchTarget)
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .background(if (isSelected) colors.categoryAssessment else colors.surfaceElevated)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.RadioButton) { type = itemType },
                ) {
                    Text(
                        text = label,
                        style = PautaTextStyles.Label14.copy(
                            color = if (isSelected) colors.textOnPastel else colors.textPrimary,
                        ),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Text(
            text = "Unidade (opcional)",
            style = PautaTextStyles.Label14.copy(color = colors.textSecondary),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            listOf(null to "Nenhuma", 1 to "U1", 2 to "U2", 3 to "U3").forEach { (u, label) ->
                val isSelected = unitNumber == u
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = PautaDimens.TouchTarget)
                        .clip(RoundedCornerShape(PautaDimens.Radius16))
                        .background(if (isSelected) colors.actionPrimary else colors.surfaceElevated)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.RadioButton) { unitNumber = u }
                        .padding(horizontal = 4.dp),
                ) {
                    Text(
                        text = label,
                        style = PautaTextStyles.Caption13.copy(
                            color = if (isSelected) colors.actionOnPrimary else colors.textPrimary,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        Row(horizontalArrangement = Arrangement.spacedBy(PautaDimens.Space12)) {
            PautaTextField(
                label = "Início (opcional)",
                value = startRaw,
                onValueChange = { startRaw = it; error = null },
                placeholder = "08:00",
                modifier = Modifier.weight(1f),
            )
            PautaTextField(
                label = "Fim (opcional)",
                value = endRaw,
                onValueChange = { endRaw = it; error = null },
                placeholder = "09:40",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        PautaTextField(
            label = "Local (opcional)",
            value = location,
            onValueChange = { location = it },
            placeholder = "Ex.: Setor I · Sala 06",
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space12))
        PautaTextField(
            label = "Descrição (opcional)",
            value = description,
            onValueChange = { description = it },
            placeholder = "Ex.: Capítulos 1 a 3",
            imeAction = ImeAction.Done,
        )
        Spacer(modifier = Modifier.height(PautaDimens.Space24))
        PautaPrimaryButton(
            text = submitLabel,
            onClick = {
                val parsedStart = startRaw.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                    runCatching { LocalTime.parse(raw) }.getOrNull() ?: run {
                        error = "Use o formato HH:mm no início (ex.: 08:00)."
                        return@PautaPrimaryButton
                    }
                }
                val parsedEnd = endRaw.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                    runCatching { LocalTime.parse(raw) }.getOrNull() ?: run {
                        error = "Use o formato HH:mm no término (ex.: 09:40)."
                        return@PautaPrimaryButton
                    }
                }
                if (parsedStart != null && parsedEnd != null && !parsedEnd.isAfter(parsedStart)) {
                    error = "O horário de término deve ser depois do início."
                    return@PautaPrimaryButton
                }
                onSubmit(
                    type,
                    title,
                    date,
                    parsedStart,
                    parsedEnd,
                    location,
                    unitNumber,
                    description,
                    { sheetController.dismissWith(exitMode, onDismiss) },
                    { error = it },
                )
            },
            isLoading = isSaving,
            modifier = Modifier.fillMaxWidth(),
        )
        if (onRequestDelete != null) {
            Spacer(modifier = Modifier.height(PautaDimens.Space8))
            PautaTextButton(
                text = "Excluir avaliação",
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
