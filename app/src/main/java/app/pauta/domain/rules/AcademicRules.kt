package app.pauta.domain.rules

import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.AttendanceSummary
import app.pauta.domain.model.CalendarCategoryFilter
import app.pauta.domain.model.CalendarMonthGrid
import app.pauta.domain.model.CanceledClassSlot
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.DayScheduleItem
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.GradeSummary
import app.pauta.domain.model.GradeSimulationResult
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.model.HomeAgenda
import app.pauta.domain.model.IndicatorOverview
import app.pauta.domain.model.IndicatorPoint
import app.pauta.domain.model.IndicatorSnapshot
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalDisplayPolicy
import app.pauta.domain.model.InstitutionalEventCategory
import app.pauta.domain.model.InstitutionalMilestoneKind
import app.pauta.domain.model.MakeupSimulationResult
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.RequiredGradeGuidance
import app.pauta.domain.model.RequiredGradeStatus
import app.pauta.domain.model.SemesterAverageResult
import app.pauta.domain.model.SemesterHistorySummary
import app.pauta.domain.model.SimulatedUnitInput
import app.pauta.domain.model.WeeklyTimetableDay
import app.pauta.domain.model.WeeklyTimetableEntry
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

sealed class GradeParseResult {
    data class Valid(val score: BigDecimal?) : GradeParseResult()
    data class Invalid(val message: String) : GradeParseResult()
}

object GradeValidator {
    private val MIN_SCORE = BigDecimal.ZERO
    private val MAX_SCORE = BigDecimal("10")

    /**
     * Valida entrada textual de nota (UFRN art. 113: 0,0 a 10,0 com até uma casa decimal).
     * Aceita vírgula ou ponto. Vazio significa ausência (`null`), nunca zero.
     */
    fun parseAndValidate(raw: String, allowEmpty: Boolean = true): GradeParseResult {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty()) {
            return if (allowEmpty) {
                GradeParseResult.Valid(null)
            } else {
                GradeParseResult.Invalid("Informe uma nota de 0,0 a 10,0.")
            }
        }
        val parsed = cleaned.toBigDecimalOrNull()
            ?: return GradeParseResult.Invalid("Digite um número válido entre 0,0 e 10,0.")
        if (parsed.compareTo(MIN_SCORE) < 0 || parsed.compareTo(MAX_SCORE) > 0) {
            return GradeParseResult.Invalid("A nota deve estar entre 0,0 e 10,0.")
        }
        val normalizedScale = parsed.stripTrailingZeros().scale()
        if (normalizedScale > 1) {
            return GradeParseResult.Invalid("Use no máximo uma casa decimal (ex.: 8,7).")
        }
        return GradeParseResult.Valid(parsed.setScale(1, RoundingMode.UNNECESSARY))
    }

    /**
     * Valida peso opcional da unidade (vazio = `null`, positivo até 100).
     * Aceita vírgula ou ponto.
     */
    fun parseWeight(raw: String): GradeParseResult {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty()) return GradeParseResult.Valid(null)
        val parsed = cleaned.toBigDecimalOrNull()
            ?: return GradeParseResult.Invalid("Digite um peso válido (ex.: 1 ou 2,5).")
        if (parsed.compareTo(BigDecimal.ZERO) <= 0 || parsed.compareTo(BigDecimal("100")) > 0) {
            return GradeParseResult.Invalid("O peso deve ser maior que 0 e até 100.")
        }
        val normalized = parsed.stripTrailingZeros()
        val finalValue = if (normalized.scale() <= 0) normalized.setScale(0) else normalized
        return GradeParseResult.Valid(finalValue)
    }
}

object TermCodeValidator {
    private val PATTERN = Regex("""^\d{4}\.[12]$""")

    fun isValid(code: String): Boolean = PATTERN.matches(code.trim())

    fun normalize(code: String): String = code.trim()

    fun suggestedFor(date: LocalDate): String {
        val semester = if (date.monthValue <= 6) 1 else 2
        return "${date.year}.$semester"
    }
}

/**
 * Regras acadêmicas determinísticas baseadas na Resolução UFRN nº 016/2023-CONSEPE
 * (arts. 108, 113–121, 126 e Anexo II). Usa `BigDecimal` para evitar imprecisão binária.
 */
object AcademicCalculator {
    private val DIRECT_APPROVAL_AVERAGE = BigDecimal("6.0")
    private val MIN_UNIT_FOR_DIRECT_APPROVAL = BigDecimal("4.0")
    private val MAKEUP_ELIGIBILITY_AVERAGE = BigDecimal("3.0")
    private val POST_MAKEUP_MIN_AVERAGE = BigDecimal("5.0")
    private val POST_MAKEUP_MIN_SCORE = BigDecimal("4.0")

    /**
     * Art. 108 / 120: 75% de frequência mínima presencial.
     * Limite inteiro = piso(25% × carga horária elegível), ou limite customizado informado pelo usuário.
     */
    fun calculateAttendance(
        workloadHours: Int?,
        customLimit: Int?,
        absences: List<AbsenceRecord>,
    ): AttendanceSummary {
        val registered = absences.sumOf { it.hoursCount.coerceAtLeast(0) }
        val limit = customLimit?.takeIf { it >= 0 }
            ?: workloadHours?.takeIf { it > 0 }?.let { it / 4 }
        if (limit == null) {
            return AttendanceSummary(
                registeredHours = registered,
                limitHours = null,
                remainingHours = null,
                exceededHours = 0,
                isLimitKnown = false,
                isExceeded = false,
            )
        }
        val diff = limit - registered
        val isExceeded = diff < 0
        return AttendanceSummary(
            registeredHours = registered,
            limitHours = limit,
            remainingHours = diff.coerceAtLeast(0),
            exceededHours = if (isExceeded) -diff else 0,
            isLimitKnown = true,
            isExceeded = isExceeded,
        )
    }

    /**
     * Calcula média parcial apenas sobre unidades registradas (`score != null`).
     * Quando todas as unidades registradas possuem peso positivo, usa média ponderada;
     * caso contrário, usa média simples marcando `usesEqualWeightEstimate = true`.
     */
    fun calculateGradeSummary(units: List<GradeUnit>): GradeSummary {
        val graded = units.filter { it.score != null }
        if (graded.isEmpty()) {
            return GradeSummary(
                partialAverage = null,
                usesEqualWeightEstimate = true,
                gradedCount = 0,
                totalUnits = units.size,
                meetsDirectApproval = null,
                eligibleForMakeup = null,
            )
        }
        val allWeightsKnown = graded.all { it.weight != null && it.weight > BigDecimal.ZERO }
        val rawAverage = if (allWeightsKnown) {
            val weightedSum = graded.fold(BigDecimal.ZERO) { acc, unit ->
                acc.add(unit.score!!.multiply(unit.weight!!))
            }
            val totalWeight = graded.fold(BigDecimal.ZERO) { acc, unit ->
                acc.add(unit.weight!!)
            }
            weightedSum.divide(totalWeight, 6, RoundingMode.HALF_UP)
        } else {
            val sum = graded.fold(BigDecimal.ZERO) { acc, unit -> acc.add(unit.score!!) }
            sum.divide(BigDecimal.valueOf(graded.size.toLong()), 6, RoundingMode.HALF_UP)
        }

        val allUnitsGraded = units.isNotEmpty() && graded.size == units.size
        val meetsDirect = if (allUnitsGraded) {
            rawAverage.compareTo(DIRECT_APPROVAL_AVERAGE) >= 0 &&
                graded.all { it.score!!.compareTo(MIN_UNIT_FOR_DIRECT_APPROVAL) >= 0 }
        } else {
            null
        }
        val eligibleForMakeup = if (allUnitsGraded && meetsDirect == false) {
            rawAverage.compareTo(MAKEUP_ELIGIBILITY_AVERAGE) >= 0
        } else {
            null
        }

        return GradeSummary(
            partialAverage = rawAverage.setScale(1, RoundingMode.HALF_UP),
            usesEqualWeightEstimate = !allWeightsKnown,
            gradedCount = graded.size,
            totalUnits = units.size,
            meetsDirectApproval = meetsDirect,
            eligibleForMakeup = eligibleForMakeup,
        )
    }

    /**
     * Art. 116 / 117: reposição substitui apenas a menor nota de unidade.
     * Aprovação exige resultado final >= 5,0 e nota da reposição >= 4,0.
     * Não persiste nenhuma alteração.
     */
    fun simulateMakeup(
        units: List<GradeUnit>,
        makeupScore: BigDecimal,
    ): MakeupSimulationResult? {
        val graded = units.filter { it.score != null }
        if (graded.isEmpty()) return null
        val lowest = graded.minBy { it.score!! }
        val replacedUnits = graded.map { unit ->
            if (unit.id == lowest.id && unit.unitNumber == lowest.unitNumber) {
                unit.copy(score = if (makeupScore > unit.score!!) makeupScore else unit.score)
            } else {
                unit
            }
        }
        val simulatedSummary = calculateGradeSummary(replacedUnits)
        val finalAverage = simulatedSummary.partialAverage ?: return null
        val approved = finalAverage.compareTo(POST_MAKEUP_MIN_AVERAGE) >= 0 &&
            makeupScore.compareTo(POST_MAKEUP_MIN_SCORE) >= 0
        return MakeupSimulationResult(
            replacedUnitLabel = lowest.label,
            simulatedFinalAverage = finalAverage,
            meetsPostMakeupApproval = approved,
        )
    }

    /**
     * Simulador completo de médias conforme Resolução UFRN nº 016/2023-CONSEPE
     * (arts. 100, 102, 103, 113–117 e 120). Não persiste nenhuma alteração.
     */
    fun simulateGrades(
        units: List<SimulatedUnitInput>,
        desiredAverage: BigDecimal = DIRECT_APPROVAL_AVERAGE,
        makeupScore: BigDecimal? = null,
        attendanceExceeded: Boolean = false,
    ): GradeSimulationResult {
        if (units.isEmpty()) {
            return GradeSimulationResult(
                projectedAverage = null,
                usesEqualWeights = true,
                filledUnitsCount = 0,
                totalUnitsCount = 0,
                meetsDirectApproval = null,
                eligibleForMakeup = null,
                blockedByAttendance = attendanceExceeded,
                guidance = null,
                makeupRequiredScore = null,
                makeupPossible = false,
                makeupSimulation = null,
            )
        }

        val allWeightsValid = units.all { it.weight != null && it.weight > BigDecimal.ZERO }
        val usesEqualWeights = !allWeightsValid
        fun weightOf(u: SimulatedUnitInput): BigDecimal =
            if (allWeightsValid) u.weight!! else BigDecimal.ONE

        val effectiveScores = units.map { u -> u to (u.realScore ?: u.simulatedScore) }
        val filled = effectiveScores.filter { it.second != null }
        val remaining = effectiveScores.filter { it.second == null }

        val rawProjected = if (filled.isNotEmpty()) {
            val weightedSum = filled.fold(BigDecimal.ZERO) { acc, (u, score) ->
                acc.add(score!!.multiply(weightOf(u)))
            }
            val totalWeight = filled.fold(BigDecimal.ZERO) { acc, (u, _) ->
                acc.add(weightOf(u))
            }
            weightedSum.divide(totalWeight, 6, RoundingMode.HALF_UP)
        } else {
            null
        }
        val projectedAverage = rawProjected?.setScale(1, RoundingMode.HALF_UP)

        val allFilled = remaining.isEmpty()
        val meetsDirect = if (allFilled && rawProjected != null) {
            !attendanceExceeded &&
                rawProjected.compareTo(DIRECT_APPROVAL_AVERAGE) >= 0 &&
                filled.all { it.second!!.compareTo(MIN_UNIT_FOR_DIRECT_APPROVAL) >= 0 }
        } else {
            null
        }

        val isSingleUnit = units.size == 1
        val eligibleForMakeup = if (allFilled && rawProjected != null && meetsDirect == false) {
            !attendanceExceeded && (isSingleUnit || rawProjected.compareTo(MAKEUP_ELIGIBILITY_AVERAGE) >= 0)
        } else {
            null
        }

        // Cálculo da nota necessária nas unidades restantes para atingir `desiredAverage`.
        val target = desiredAverage.coerceIn(BigDecimal.ZERO, BigDecimal("10.0"))
        val requiresMinUnitRule = target.compareTo(DIRECT_APPROVAL_AVERAGE) >= 0
        val blockingLowUnit = if (requiresMinUnitRule) {
            filled.firstOrNull { it.second!!.compareTo(MIN_UNIT_FOR_DIRECT_APPROVAL) < 0 }
        } else {
            null
        }

        val guidance = when {
            blockingLowUnit != null -> RequiredGradeGuidance(
                desiredAverage = target.setScale(1, RoundingMode.HALF_UP),
                status = RequiredGradeStatus.BLOCKED_BY_MIN_UNIT,
                requiredPerUnit = null,
                minUnitConstraintApplied = true,
                blockingUnitLabel = blockingLowUnit.first.label,
                blockingUnitScore = blockingLowUnit.second,
                remainingUnitsCount = remaining.size,
            )
            remaining.isEmpty() -> RequiredGradeGuidance(
                desiredAverage = target.setScale(1, RoundingMode.HALF_UP),
                status = if (rawProjected != null && rawProjected.compareTo(target) >= 0) {
                    RequiredGradeStatus.ALREADY_MET
                } else {
                    RequiredGradeStatus.IMPOSSIBLE
                },
                requiredPerUnit = null,
                minUnitConstraintApplied = requiresMinUnitRule,
                blockingUnitLabel = null,
                blockingUnitScore = null,
                remainingUnitsCount = 0,
            )
            else -> {
                val totalWeightAll = units.fold(BigDecimal.ZERO) { acc, u -> acc.add(weightOf(u)) }
                val filledWeightedSum = filled.fold(BigDecimal.ZERO) { acc, (u, score) ->
                    acc.add(score!!.multiply(weightOf(u)))
                }
                val remainingWeight = remaining.fold(BigDecimal.ZERO) { acc, (u, _) ->
                    acc.add(weightOf(u))
                }
                val neededSum = target.multiply(totalWeightAll).subtract(filledWeightedSum)
                val rawNeeded = neededSum.divide(remainingWeight, 6, RoundingMode.CEILING)
                val roundedNeeded = rawNeeded.setScale(1, RoundingMode.CEILING)
                val minConstraintApplied = requiresMinUnitRule &&
                    roundedNeeded.compareTo(MIN_UNIT_FOR_DIRECT_APPROVAL) < 0
                val finalNeeded = if (minConstraintApplied) {
                    MIN_UNIT_FOR_DIRECT_APPROVAL
                } else {
                    roundedNeeded.coerceAtLeast(BigDecimal.ZERO)
                }
                when {
                    !minConstraintApplied && neededSum.compareTo(BigDecimal.ZERO) <= 0 ->
                        RequiredGradeGuidance(
                            desiredAverage = target.setScale(1, RoundingMode.HALF_UP),
                            status = RequiredGradeStatus.ALREADY_MET,
                            requiredPerUnit = BigDecimal("0.0"),
                            minUnitConstraintApplied = false,
                            blockingUnitLabel = null,
                            blockingUnitScore = null,
                            remainingUnitsCount = remaining.size,
                        )
                    finalNeeded.compareTo(BigDecimal("10.0")) > 0 ->
                        RequiredGradeGuidance(
                            desiredAverage = target.setScale(1, RoundingMode.HALF_UP),
                            status = RequiredGradeStatus.IMPOSSIBLE,
                            requiredPerUnit = finalNeeded,
                            minUnitConstraintApplied = minConstraintApplied,
                            blockingUnitLabel = null,
                            blockingUnitScore = null,
                            remainingUnitsCount = remaining.size,
                        )
                    else ->
                        RequiredGradeGuidance(
                            desiredAverage = target.setScale(1, RoundingMode.HALF_UP),
                            status = RequiredGradeStatus.ACHIEVABLE,
                            requiredPerUnit = finalNeeded.setScale(1, RoundingMode.HALF_UP),
                            minUnitConstraintApplied = minConstraintApplied,
                            blockingUnitLabel = null,
                            blockingUnitScore = null,
                            remainingUnitsCount = remaining.size,
                        )
                }
            }
        }

        // Cálculo da nota mínima necessária na reposição (Arts. 116–117: substitui menor unidade;
        // exige média final >= 5,0 e nota da reposição >= 4,0).
        var makeupRequired: BigDecimal? = null
        var makeupPossible = false
        var makeupResult: MakeupSimulationResult? = null

        if (allFilled && filled.isNotEmpty() && !attendanceExceeded && eligibleForMakeup == true) {
            val lowestPair = filled.minBy { it.second!! }
            val lowestUnit = lowestPair.first
            val lowestWeight = weightOf(lowestUnit)
            val totalWeightAll = units.fold(BigDecimal.ZERO) { acc, u -> acc.add(weightOf(u)) }
            val otherSum = filled
                .filterNot { it.first.unitNumber == lowestUnit.unitNumber }
                .fold(BigDecimal.ZERO) { acc, (u, score) -> acc.add(score!!.multiply(weightOf(u))) }

            val rawMakeupNeed = POST_MAKEUP_MIN_AVERAGE
                .multiply(totalWeightAll)
                .subtract(otherSum)
                .divide(lowestWeight, 6, RoundingMode.CEILING)
            val roundedMakeupNeed = rawMakeupNeed.setScale(1, RoundingMode.CEILING)
                .coerceAtLeast(POST_MAKEUP_MIN_SCORE)
            makeupRequired = roundedMakeupNeed
            makeupPossible = roundedMakeupNeed.compareTo(BigDecimal("10.0")) <= 0

            if (makeupScore != null) {
                val replacedWeightedSum = filled.fold(BigDecimal.ZERO) { acc, (u, score) ->
                    val effective = if (u.unitNumber == lowestUnit.unitNumber) {
                        if (makeupScore > score!!) makeupScore else score
                    } else {
                        score!!
                    }
                    acc.add(effective.multiply(weightOf(u)))
                }
                val finalRaw = replacedWeightedSum.divide(totalWeightAll, 6, RoundingMode.HALF_UP)
                val finalAvg = finalRaw.setScale(1, RoundingMode.HALF_UP)
                val approvedAfterMakeup = !attendanceExceeded &&
                    finalRaw.compareTo(POST_MAKEUP_MIN_AVERAGE) >= 0 &&
                    makeupScore.compareTo(POST_MAKEUP_MIN_SCORE) >= 0
                makeupResult = MakeupSimulationResult(
                    replacedUnitLabel = lowestUnit.label,
                    simulatedFinalAverage = finalAvg,
                    meetsPostMakeupApproval = approvedAfterMakeup,
                )
            }
        }

        return GradeSimulationResult(
            projectedAverage = projectedAverage,
            usesEqualWeights = usesEqualWeights,
            filledUnitsCount = filled.size,
            totalUnitsCount = units.size,
            meetsDirectApproval = meetsDirect,
            eligibleForMakeup = eligibleForMakeup,
            blockedByAttendance = attendanceExceeded,
            guidance = guidance,
            makeupRequiredScore = makeupRequired,
            makeupPossible = makeupPossible,
            makeupSimulation = makeupResult,
        )
    }

    /**
     * Art. 126 / Anexo II: MC = média ponderada pela carga horária apenas dos componentes
     * concluídos com êxito (`APPROVED`), nota numérica e carga horária > 0.
     * Retorna precisão alta (4 casas) ou `null` se não houver denominador elegível.
     */
    fun calculateMc(courses: List<CourseOffering>): BigDecimal? {
        val eligible = courses.filter { course ->
            course.status == CourseStatus.APPROVED &&
                course.finalGrade != null &&
                course.workloadHours != null &&
                course.workloadHours > 0
        }
        if (eligible.isEmpty()) return null
        val weightedSum = eligible.fold(BigDecimal.ZERO) { acc, course ->
            acc.add(course.finalGrade!!.multiply(BigDecimal.valueOf(course.workloadHours!!.toLong())))
        }
        val totalHours = eligible.fold(BigDecimal.ZERO) { acc, course ->
            acc.add(BigDecimal.valueOf(course.workloadHours!!.toLong()))
        }
        return weightedSum.divide(totalHours, 4, RoundingMode.HALF_UP)
    }

    fun calculateSemesterAverage(courses: List<CourseOffering>): SemesterAverageResult {
        val withGrades = courses.filter {
            it.finalGrade != null &&
                it.status != CourseStatus.WITHDRAWN &&
                it.status != CourseStatus.CANCELED
        }
        if (withGrades.isEmpty()) {
            return SemesterAverageResult(average = null, isWeightedByWorkload = false, includedCount = 0)
        }
        val allHaveWorkload = withGrades.all { it.workloadHours != null && it.workloadHours > 0 }
        val raw = if (allHaveWorkload) {
            val weightedSum = withGrades.fold(BigDecimal.ZERO) { acc, course ->
                acc.add(course.finalGrade!!.multiply(BigDecimal.valueOf(course.workloadHours!!.toLong())))
            }
            val totalHours = withGrades.fold(BigDecimal.ZERO) { acc, course ->
                acc.add(BigDecimal.valueOf(course.workloadHours!!.toLong()))
            }
            weightedSum.divide(totalHours, 2, RoundingMode.HALF_UP)
        } else {
            val sum = withGrades.fold(BigDecimal.ZERO) { acc, course -> acc.add(course.finalGrade!!) }
            sum.divide(BigDecimal.valueOf(withGrades.size.toLong()), 2, RoundingMode.HALF_UP)
        }
        return SemesterAverageResult(
            average = raw,
            isWeightedByWorkload = allHaveWorkload,
            includedCount = withGrades.size,
        )
    }

    fun buildIndicatorOverview(
        type: AcademicIndicatorType,
        completedSummaries: List<SemesterHistorySummary>,
        snapshots: List<IndicatorSnapshot>,
    ): IndicatorOverview {
        val matchingSnapshots = snapshots
            .filter { it.type == type }
            .sortedBy { it.termCode }

        if (matchingSnapshots.isNotEmpty()) {
            val latest = matchingSnapshots.last()
            return IndicatorOverview(
                type = type,
                currentValue = latest.value,
                referenceLabel = "Até ${latest.termCode}",
                isOfficial = latest.isOfficial,
                points = matchingSnapshots.map {
                    IndicatorPoint(termCode = it.termCode, value = it.value, isOfficial = it.isOfficial)
                },
                unavailableReason = null,
            )
        }

        if (type == AcademicIndicatorType.MC) {
            val ascending = completedSummaries.sortedBy { it.term.code }
            val accumulated = mutableListOf<CourseOffering>()
            val points = mutableListOf<IndicatorPoint>()
            for (semester in ascending) {
                accumulated.addAll(semester.courses)
                val mc = calculateMc(accumulated)
                if (mc != null) {
                    points.add(
                        IndicatorPoint(
                            termCode = semester.term.code,
                            value = mc.setScale(2, RoundingMode.HALF_UP),
                            isOfficial = false,
                        ),
                    )
                }
            }
            val latest = points.lastOrNull()
            return IndicatorOverview(
                type = type,
                currentValue = latest?.value,
                referenceLabel = latest?.let { "Até ${it.termCode}" },
                isOfficial = false,
                points = points,
                unavailableReason = if (latest == null) {
                    "Sem semestres concluídos com notas e carga horária para calcular a MC."
                } else {
                    null
                },
            )
        }

        return IndicatorOverview(
            type = type,
            currentValue = null,
            referenceLabel = null,
            isOfficial = false,
            points = emptyList(),
            unavailableReason = "Indisponível localmente: requer dados oficiais da UFRN (${type.code}).",
        )
    }
}

object AgendaResolver {
    private const val MIN_FREE_GAP_MINUTES = 15L

    data class ResolvedClassSlot(
        val key: String,
        val course: CourseOffering,
        val scheduleId: Long?,
        val overrideId: Long?,
        val overrideType: ClassOverrideType?,
        val date: LocalDate,
        val startTime: LocalTime,
        val endTime: LocalTime,
        val location: String?,
        val note: String?,
    )

    /**
     * Resolve aulas efetivas em `date`, aplicando alterações pontuais (`CANCELED`, `MODIFIED`,
     * `RESCHEDULED` e `MAKEUP`) sem alterar a grade semanal recorrente.
     */
    fun resolveEffectiveClassesForDate(
        date: LocalDate,
        activeTermCourses: List<CourseOffering>,
        schedules: List<ClassSchedule>,
        classOverrides: List<ClassSessionOverride> = emptyList(),
        activeTerm: AcademicTerm? = null,
        officialTermBounds: OfficialTermBounds? = null,
        institutionalEvents: List<InstitutionalCalendarEvent> = emptyList(),
    ): List<ResolvedClassSlot> {
        val courseById = activeTermCourses.associateBy { it.id }
        val activeInstitutionalOnDate = institutionalEvents.filter { isInstitutionalOnDate(it, date) }
        val classesSuspended = activeInstitutionalOnDate.any { it.suspendsClasses }
        val withinTermBounds = isDateWithinTermBounds(date, activeTerm, officialTermBounds)

        val overriddenScheduleIdsOnDate = HashSet<Long>()
        for (ov in classOverrides) {
            if (ov.scheduleId != null && ov.originalDate == date) {
                overriddenScheduleIdsOnDate.add(ov.scheduleId)
            }
        }

        val result = ArrayList<ResolvedClassSlot>()

        if (withinTermBounds && !classesSuspended) {
            for (schedule in schedules) {
                if (schedule.dayOfWeek != date.dayOfWeek) continue
                if (schedule.id in overriddenScheduleIdsOnDate) continue
                val course = courseById[schedule.courseId] ?: continue
                result.add(
                    ResolvedClassSlot(
                        key = "class_${schedule.id}_$date",
                        course = course,
                        scheduleId = schedule.id,
                        overrideId = null,
                        overrideType = null,
                        date = date,
                        startTime = schedule.startTime,
                        endTime = schedule.endTime,
                        location = schedule.location,
                        note = null,
                    ),
                )
            }
        }

        for (ov in classOverrides) {
            if (ov.type == ClassOverrideType.CANCELED) continue
            if (ov.newDate != date) continue
            val start = ov.startTime ?: continue
            val end = ov.endTime ?: continue
            val course = courseById[ov.courseId] ?: continue
            result.add(
                ResolvedClassSlot(
                    key = "class_ov_${ov.id}_$date",
                    course = course,
                    scheduleId = ov.scheduleId,
                    overrideId = ov.id,
                    overrideType = ov.type,
                    date = date,
                    startTime = start,
                    endTime = end,
                    location = ov.location,
                    note = ov.note,
                ),
            )
        }

        return result.sortedWith(compareBy<ResolvedClassSlot>({ it.startTime }, { it.course.name.lowercase() }))
    }

    fun buildDayItems(
        date: LocalDate,
        activeTermCourses: List<CourseOffering>,
        schedules: List<ClassSchedule>,
        events: List<AcademicEvent>,
        activeTerm: AcademicTerm? = null,
        officialTermBounds: OfficialTermBounds? = null,
        institutionalEvents: List<InstitutionalCalendarEvent> = emptyList(),
        classOverrides: List<ClassSessionOverride> = emptyList(),
    ): List<DayScheduleItem> {
        val courseById = activeTermCourses.associateBy { it.id }
        val activeInstitutionalOnDate = institutionalEvents.filter { isInstitutionalOnDate(it, date) }

        val classItems = resolveEffectiveClassesForDate(
            date = date,
            activeTermCourses = activeTermCourses,
            schedules = schedules,
            classOverrides = classOverrides,
            activeTerm = activeTerm,
            officialTermBounds = officialTermBounds,
            institutionalEvents = institutionalEvents,
        ).map { slot ->
            DayScheduleItem(
                key = slot.key,
                kind = AgendaItemKind.CLASS,
                title = slot.course.name,
                subtitle = slot.course.code,
                date = date,
                startTime = slot.startTime,
                endTime = slot.endTime,
                isAllDay = false,
                location = slot.location,
                courseId = slot.course.id,
                eventId = null,
                scheduleId = slot.scheduleId,
                classOverrideId = slot.overrideId,
                classOverrideType = slot.overrideType,
            )
        }

        val eventItems = events
            .filter { event ->
                event.status != EventStatus.CANCELED && isEventOnDate(event, date)
            }
            .map { event ->
                val courseName = event.courseId?.let { courseById[it]?.name }
                DayScheduleItem(
                    key = "event_${event.id}_$date",
                    kind = event.type.toAgendaKind(),
                    title = event.title,
                    subtitle = courseName,
                    date = date,
                    startTime = if (event.isAllDay) null else event.startTime,
                    endTime = if (event.isAllDay) null else event.endTime,
                    isAllDay = event.isAllDay,
                    location = event.location,
                    courseId = event.courseId,
                    eventId = event.id,
                    recurrenceGroupId = event.recurrenceGroupId,
                    isRecurrenceException = event.isRecurrenceException,
                )
            }

        val institutionalItems = institutionalEvents.mapNotNull { inst ->
            val milestone = institutionalMilestoneOnDate(inst, date) ?: return@mapNotNull null
            DayScheduleItem(
                key = "inst_${inst.id}_${milestone.name}_$date",
                kind = AgendaItemKind.INSTITUTIONAL,
                title = formatInstitutionalMilestoneTitle(inst, milestone),
                subtitle = inst.description,
                date = date,
                startTime = null,
                endTime = null,
                isAllDay = true,
                location = inst.campus?.label,
                courseId = null,
                eventId = null,
                institutionalCategory = inst.category,
                institutionalEventId = inst.id,
                institutionalStartDate = inst.startDate,
                institutionalEndDate = inst.endDate,
                institutionalMilestone = milestone,
            )
        }

        return (institutionalItems + classItems + eventItems).sortedWith(
            compareBy<DayScheduleItem>(
                { !it.isAllDay },
                { it.startTime ?: LocalTime.MIN },
                { it.kind != AgendaItemKind.INSTITUTIONAL },
                { it.title.lowercase() },
            ),
        )
    }

    fun buildHomeAgenda(
        today: LocalDate,
        currentTime: LocalTime,
        activeTermCode: String?,
        activeTermCourses: List<CourseOffering>,
        schedules: List<ClassSchedule>,
        events: List<AcademicEvent>,
        activeTerm: AcademicTerm? = null,
        officialTermBounds: OfficialTermBounds? = null,
        institutionalEvents: List<InstitutionalCalendarEvent> = emptyList(),
        classOverrides: List<ClassSessionOverride> = emptyList(),
    ): HomeAgenda {
        val todayItems = buildDayItems(
            date = today,
            activeTermCourses = activeTermCourses,
            schedules = schedules,
            events = events,
            activeTerm = activeTerm,
            officialTermBounds = officialTermBounds,
            institutionalEvents = institutionalEvents,
            classOverrides = classOverrides,
        )
        val todayClasses = todayItems.filter { it.kind == AgendaItemKind.CLASS }
        // Seleciona a aula atual (não encerrada) ou a próxima aula do dia.
        val nextClass = todayClasses.firstOrNull { item ->
            val end = item.endTime
            val start = item.startTime
            when {
                end != null -> !currentTime.isAfter(end)
                start != null -> !currentTime.isAfter(start)
                else -> true
            }
        }
        val laterToday = todayItems.filter { item ->
            if (nextClass != null && item.key == nextClass.key) {
                false
            } else if (item.isAllDay) {
                true
            } else {
                val end = item.endTime
                val start = item.startTime
                when {
                    end != null -> !currentTime.isAfter(end)
                    start != null -> !currentTime.isAfter(start)
                    else -> true
                }
            }
        }

        val courseById = activeTermCourses.associateBy { it.id }
        val upcomingAssessments = events
            .filter { event ->
                event.status != EventStatus.CANCELED &&
                    (event.type == EventType.ASSESSMENT_EXAM || event.type == EventType.ASSESSMENT_WORK) &&
                    !event.date.isBefore(today)
            }
            .sortedWith(compareBy<AcademicEvent>({ it.date }, { it.startTime ?: LocalTime.MIN }))
            .take(5)
            .map { event ->
                DayScheduleItem(
                    key = "upcoming_${event.id}",
                    kind = event.type.toAgendaKind(),
                    title = event.title,
                    subtitle = event.courseId?.let { courseById[it]?.name },
                    date = event.date,
                    startTime = if (event.isAllDay) null else event.startTime,
                    endTime = if (event.isAllDay) null else event.endTime,
                    isAllDay = event.isAllDay,
                    location = event.location,
                    courseId = event.courseId,
                    eventId = event.id,
                    recurrenceGroupId = event.recurrenceGroupId,
                    isRecurrenceException = event.isRecurrenceException,
                )
            }

        return HomeAgenda(
            date = today,
            activeTermCode = activeTermCode,
            hasAnyCourses = activeTermCourses.isNotEmpty(),
            nextClass = nextClass,
            laterToday = laterToday,
            upcomingAssessments = upcomingAssessments,
        )
    }

    /**
     * Grade mensal Segunda a Domingo (`DayOfWeek.MONDAY`).
     * Pré-indexa horários por `DayOfWeek`, limites do período, alterações pontuais e eventos.
     */
    fun buildMonthGrid(
        month: YearMonth,
        activeTermCourses: List<CourseOffering>,
        schedules: List<ClassSchedule>,
        events: List<AcademicEvent>,
        activeTerm: AcademicTerm? = null,
        officialTermBounds: OfficialTermBounds? = null,
        institutionalEvents: List<InstitutionalCalendarEvent> = emptyList(),
        classOverrides: List<ClassSessionOverride> = emptyList(),
    ): CalendarMonthGrid {
        val firstOfMonth = month.atDay(1)
        val lastOfMonth = month.atEndOfMonth()
        val gridStart = firstOfMonth.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val gridEnd = lastOfMonth.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

        val activeCourseIds = activeTermCourses.mapTo(HashSet(activeTermCourses.size)) { it.id }
        val activeSchedules = schedules.filter { it.courseId in activeCourseIds }
        val schedulesByDay = activeSchedules.groupBy { it.dayOfWeek }

        val overridesByOriginalDate = HashMap<LocalDate, MutableSet<Long>>()
        val activeOverrideDates = HashSet<LocalDate>()
        for (ov in classOverrides) {
            if (ov.courseId !in activeCourseIds) continue
            if (ov.scheduleId != null && ov.originalDate != null &&
                !ov.originalDate.isBefore(gridStart) && !ov.originalDate.isAfter(gridEnd)
            ) {
                overridesByOriginalDate.getOrPut(ov.originalDate) { HashSet() }.add(ov.scheduleId)
            }
            if (ov.type != ClassOverrideType.CANCELED && ov.newDate != null &&
                !ov.newDate.isBefore(gridStart) && !ov.newDate.isAfter(gridEnd)
            ) {
                activeOverrideDates.add(ov.newDate)
            }
        }

        val suspendedDates = HashSet<LocalDate>()
        val markers = mutableMapOf<LocalDate, MutableSet<AgendaItemKind>>()

        for (inst in institutionalEvents) {
            val instEnd = inst.endDate ?: inst.startDate
            val rangeStart = if (inst.startDate.isBefore(gridStart)) gridStart else inst.startDate
            val rangeEnd = if (instEnd.isAfter(gridEnd)) gridEnd else instEnd
            if (rangeStart.isAfter(rangeEnd)) continue
            if (inst.suspendsClasses) {
                var s = rangeStart
                while (!s.isAfter(rangeEnd)) {
                    suspendedDates.add(s)
                    s = s.plusDays(1)
                }
            }
            for (d in institutionalDisplayDatesInRange(inst, gridStart, gridEnd)) {
                markers.getOrPut(d) { mutableSetOf() }.add(AgendaItemKind.INSTITUTIONAL)
            }
        }

        val weeks = mutableListOf<List<LocalDate>>()
        var cursor = gridStart
        while (!cursor.isAfter(gridEnd)) {
            val week = ArrayList<LocalDate>(7)
            for (i in 0 until 7) {
                week.add(cursor)
                val hasRecurringClass = cursor !in suspendedDates &&
                    isDateWithinTermBounds(cursor, activeTerm, officialTermBounds) &&
                    schedulesByDay[cursor.dayOfWeek].orEmpty().any { sched ->
                        sched.id !in overridesByOriginalDate[cursor].orEmpty()
                    }
                if (hasRecurringClass || cursor in activeOverrideDates) {
                    markers.getOrPut(cursor) { mutableSetOf() }.add(AgendaItemKind.CLASS)
                }
                cursor = cursor.plusDays(1)
            }
            weeks.add(week)
        }

        for (event in events) {
            if (event.status == EventStatus.CANCELED) continue
            val eventEnd = event.endDate ?: event.date
            val rangeStart = if (event.date.isBefore(gridStart)) gridStart else event.date
            val rangeEnd = if (eventEnd.isAfter(gridEnd)) gridEnd else eventEnd
            if (rangeStart.isAfter(rangeEnd)) continue
            val kind = event.type.toAgendaKind()
            var d = rangeStart
            while (!d.isAfter(rangeEnd)) {
                markers.getOrPut(d) { mutableSetOf() }.add(kind)
                d = d.plusDays(1)
            }
        }
        return CalendarMonthGrid(month = month, weeks = weeks, markersByDate = markers)
    }

    /**
     * Grade semanal compacta de aulas com intervalos livres (`>= 15 min`).
     * Exibe sempre Segunda a Sexta e inclui Sábado/Domingo quando houver aula efetiva ou cancelada.
     */
    fun buildWeeklyClassGrid(
        weekAnchor: LocalDate,
        activeTermCourses: List<CourseOffering>,
        schedules: List<ClassSchedule>,
        classOverrides: List<ClassSessionOverride> = emptyList(),
        activeTerm: AcademicTerm? = null,
        officialTermBounds: OfficialTermBounds? = null,
        institutionalEvents: List<InstitutionalCalendarEvent> = emptyList(),
    ): List<WeeklyTimetableDay> {
        val courseById = activeTermCourses.associateBy { it.id }
        val scheduleById = schedules.associateBy { it.id }
        val weekDates = weekDatesFor(weekAnchor)
        val result = ArrayList<WeeklyTimetableDay>(7)

        for (date in weekDates) {
            val holidayLabel = institutionalEvents
                .firstOrNull { it.suspendsClasses && isInstitutionalOnDate(it, date) }
                ?.title
            val resolvedClasses = resolveEffectiveClassesForDate(
                date = date,
                activeTermCourses = activeTermCourses,
                schedules = schedules,
                classOverrides = classOverrides,
                activeTerm = activeTerm,
                officialTermBounds = officialTermBounds,
                institutionalEvents = institutionalEvents,
            )
            val canceled = classOverrides
                .filter { it.type == ClassOverrideType.CANCELED && it.originalDate == date && it.courseId in courseById }
                .mapNotNull { ov ->
                    val course = courseById[ov.courseId] ?: return@mapNotNull null
                    val sched = ov.scheduleId?.let { scheduleById[it] }
                    CanceledClassSlot(
                        overrideId = ov.id,
                        courseId = course.id,
                        courseName = course.name,
                        scheduleId = ov.scheduleId,
                        date = date,
                        originalStartTime = sched?.startTime ?: ov.startTime,
                        originalEndTime = sched?.endTime ?: ov.endTime,
                        note = ov.note,
                    )
                }

            val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
            if (isWeekend && resolvedClasses.isEmpty() && canceled.isEmpty()) {
                continue
            }

            val entries = ArrayList<WeeklyTimetableEntry>()
            var previousEnd: LocalTime? = null
            for (slot in resolvedClasses) {
                if (previousEnd != null && slot.startTime.isAfter(previousEnd)) {
                    val gapMinutes = ChronoUnit.MINUTES.between(previousEnd, slot.startTime)
                    if (gapMinutes >= MIN_FREE_GAP_MINUTES) {
                        entries.add(
                            WeeklyTimetableEntry.FreeGap(
                                key = "gap_${date}_${previousEnd}_${slot.startTime}",
                                startTime = previousEnd,
                                endTime = slot.startTime,
                                durationMinutes = gapMinutes,
                            ),
                        )
                    }
                }
                entries.add(
                    WeeklyTimetableEntry.ClassSlot(
                        key = slot.key,
                        courseId = slot.course.id,
                        courseName = slot.course.name,
                        scheduleId = slot.scheduleId,
                        overrideId = slot.overrideId,
                        overrideType = slot.overrideType,
                        date = date,
                        startTime = slot.startTime,
                        endTime = slot.endTime,
                        location = slot.location,
                        note = slot.note,
                    ),
                )
                previousEnd = if (previousEnd == null || slot.endTime.isAfter(previousEnd)) {
                    slot.endTime
                } else {
                    previousEnd
                }
            }
            result.add(
                WeeklyTimetableDay(
                    date = date,
                    holidayLabel = holidayLabel,
                    entries = entries,
                    canceledClasses = canceled,
                ),
            )
        }
        return result
    }

    fun filterDayItems(
        items: List<DayScheduleItem>,
        activeFilters: Set<CalendarCategoryFilter>,
    ): List<DayScheduleItem> {
        if (activeFilters.size == CalendarCategoryFilter.entries.size) return items
        return items.filter { it.kind.toFilterCategory() in activeFilters }
    }

    fun filterMonthMarkers(
        markersByDate: Map<LocalDate, Set<AgendaItemKind>>,
        activeFilters: Set<CalendarCategoryFilter>,
    ): Map<LocalDate, Set<AgendaItemKind>> {
        if (activeFilters.size == CalendarCategoryFilter.entries.size) return markersByDate
        return markersByDate.mapValues { (_, kinds) ->
            kinds.filterTo(LinkedHashSet()) { it.toFilterCategory() in activeFilters }
        }.filterValues { it.isNotEmpty() }
    }

    /**
     * Política explícita de exibição de eventos institucionais (Fase 02.2):
     * - Eventos de 1 dia -> PUNCTUAL (uma única ocorrência).
     * - Feriados, recessos e suspensões de aula multi-dia -> CONTINUOUS (todos os dias do intervalo).
     * - Prazos multi-dia de matrícula e solicitações acadêmicas (sem suspensão de aulas) ->
     *   DEADLINE_BOUNDARIES (apenas marco de abertura em startDate e encerramento em endDate).
     */
    fun institutionalDisplayPolicy(event: InstitutionalCalendarEvent): app.pauta.domain.model.InstitutionalDisplayPolicy {
        val end = event.endDate
        if (end == null || !end.isAfter(event.startDate)) {
            return app.pauta.domain.model.InstitutionalDisplayPolicy.PUNCTUAL
        }
        if (event.suspendsClasses ||
            event.category == InstitutionalEventCategory.RECESS ||
            event.category == InstitutionalEventCategory.HOLIDAY
        ) {
            return app.pauta.domain.model.InstitutionalDisplayPolicy.CONTINUOUS
        }
        return when (event.category) {
            InstitutionalEventCategory.ENROLLMENT,
            InstitutionalEventCategory.ACADEMIC_DEADLINE ->
                app.pauta.domain.model.InstitutionalDisplayPolicy.DEADLINE_BOUNDARIES
            InstitutionalEventCategory.TERM_BOUNDARY ->
                app.pauta.domain.model.InstitutionalDisplayPolicy.DEADLINE_BOUNDARIES
            else -> app.pauta.domain.model.InstitutionalDisplayPolicy.CONTINUOUS
        }
    }

    fun institutionalMilestoneOnDate(
        event: InstitutionalCalendarEvent,
        date: LocalDate,
    ): app.pauta.domain.model.InstitutionalMilestoneKind? {
        return when (institutionalDisplayPolicy(event)) {
            app.pauta.domain.model.InstitutionalDisplayPolicy.PUNCTUAL ->
                if (date == event.startDate) app.pauta.domain.model.InstitutionalMilestoneKind.SINGLE else null
            app.pauta.domain.model.InstitutionalDisplayPolicy.DEADLINE_BOUNDARIES -> when (date) {
                event.startDate -> app.pauta.domain.model.InstitutionalMilestoneKind.OPENING
                event.endDate -> app.pauta.domain.model.InstitutionalMilestoneKind.CLOSING
                else -> null
            }
            app.pauta.domain.model.InstitutionalDisplayPolicy.CONTINUOUS ->
                if (isInstitutionalOnDate(event, date)) app.pauta.domain.model.InstitutionalMilestoneKind.CONTINUOUS else null
        }
    }

    fun institutionalDisplayDatesInRange(
        event: InstitutionalCalendarEvent,
        rangeStart: LocalDate,
        rangeEnd: LocalDate,
    ): List<LocalDate> {
        return when (institutionalDisplayPolicy(event)) {
            app.pauta.domain.model.InstitutionalDisplayPolicy.PUNCTUAL -> {
                if (!event.startDate.isBefore(rangeStart) && !event.startDate.isAfter(rangeEnd)) {
                    listOf(event.startDate)
                } else {
                    emptyList()
                }
            }
            app.pauta.domain.model.InstitutionalDisplayPolicy.DEADLINE_BOUNDARIES -> buildList {
                if (!event.startDate.isBefore(rangeStart) && !event.startDate.isAfter(rangeEnd)) {
                    add(event.startDate)
                }
                val end = event.endDate
                if (end != null && end != event.startDate && !end.isBefore(rangeStart) && !end.isAfter(rangeEnd)) {
                    add(end)
                }
            }
            app.pauta.domain.model.InstitutionalDisplayPolicy.CONTINUOUS -> {
                val evEnd = event.endDate ?: event.startDate
                val start = if (event.startDate.isBefore(rangeStart)) rangeStart else event.startDate
                val end = if (evEnd.isAfter(rangeEnd)) rangeEnd else evEnd
                if (start.isAfter(end)) return emptyList()
                val dates = ArrayList<LocalDate>()
                var cursor = start
                while (!cursor.isAfter(end)) {
                    dates.add(cursor)
                    cursor = cursor.plusDays(1)
                }
                dates
            }
        }
    }

    fun formatInstitutionalMilestoneTitle(
        event: InstitutionalCalendarEvent,
        milestone: app.pauta.domain.model.InstitutionalMilestoneKind,
    ): String = when (milestone) {
        app.pauta.domain.model.InstitutionalMilestoneKind.OPENING -> "Início · ${event.title}"
        app.pauta.domain.model.InstitutionalMilestoneKind.CLOSING -> "Encerramento · ${event.title}"
        app.pauta.domain.model.InstitutionalMilestoneKind.SINGLE,
        app.pauta.domain.model.InstitutionalMilestoneKind.CONTINUOUS -> event.title
    }

    fun AgendaItemKind.toFilterCategory(): CalendarCategoryFilter = when (this) {
        AgendaItemKind.CLASS -> CalendarCategoryFilter.CLASSES
        AgendaItemKind.ASSESSMENT_EXAM, AgendaItemKind.ASSESSMENT_WORK -> CalendarCategoryFilter.ASSESSMENTS
        AgendaItemKind.STUDY -> CalendarCategoryFilter.STUDIES
        AgendaItemKind.ACADEMIC_COMMITMENT -> CalendarCategoryFilter.COMMITMENTS
        AgendaItemKind.INSTITUTIONAL -> CalendarCategoryFilter.INSTITUTIONAL
    }

    /** Semana Segunda a Domingo contendo `anchor`. */
    fun weekDatesFor(anchor: LocalDate): List<LocalDate> {
        val monday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0 until 7).map { monday.plusDays(it.toLong()) }
    }

    fun isDateWithinTermBounds(
        date: LocalDate,
        activeTerm: AcademicTerm?,
        officialTermBounds: OfficialTermBounds?,
    ): Boolean {
        val effectiveStart = activeTerm?.startDate ?: officialTermBounds?.startDate
        val effectiveEnd = activeTerm?.endDate ?: officialTermBounds?.endDate
        if (effectiveStart != null && date.isBefore(effectiveStart)) return false
        if (effectiveEnd != null && date.isAfter(effectiveEnd)) return false
        return true
    }

    private fun isInstitutionalOnDate(event: InstitutionalCalendarEvent, date: LocalDate): Boolean {
        val end = event.endDate ?: event.startDate
        return !date.isBefore(event.startDate) && !date.isAfter(end)
    }

    private fun isEventOnDate(event: AcademicEvent, date: LocalDate): Boolean {
        val end = event.endDate ?: event.date
        return !date.isBefore(event.date) && !date.isAfter(end)
    }

    private fun EventType.toAgendaKind(): AgendaItemKind = when (this) {
        EventType.ASSESSMENT_EXAM -> AgendaItemKind.ASSESSMENT_EXAM
        EventType.ASSESSMENT_WORK -> AgendaItemKind.ASSESSMENT_WORK
        EventType.STUDY -> AgendaItemKind.STUDY
        EventType.ACADEMIC_COMMITMENT -> AgendaItemKind.ACADEMIC_COMMITMENT
        EventType.INSTITUTIONAL -> AgendaItemKind.INSTITUTIONAL
    }
}
