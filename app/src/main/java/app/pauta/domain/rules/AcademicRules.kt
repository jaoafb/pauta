package app.pauta.domain.rules

import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicIndicatorType
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.AttendanceSummary
import app.pauta.domain.model.CalendarMonthGrid
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.DayScheduleItem
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.GradeSummary
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.model.HomeAgenda
import app.pauta.domain.model.IndicatorOverview
import app.pauta.domain.model.IndicatorPoint
import app.pauta.domain.model.IndicatorSnapshot
import app.pauta.domain.model.MakeupSimulationResult
import app.pauta.domain.model.SemesterAverageResult
import app.pauta.domain.model.SemesterHistorySummary
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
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
    fun buildDayItems(
        date: LocalDate,
        activeTermCourses: List<CourseOffering>,
        schedules: List<ClassSchedule>,
        events: List<AcademicEvent>,
    ): List<DayScheduleItem> {
        val courseById = activeTermCourses.associateBy { it.id }
        val classItems = schedules
            .filter { it.dayOfWeek == date.dayOfWeek }
            .mapNotNull { schedule ->
                val course = courseById[schedule.courseId] ?: return@mapNotNull null
                DayScheduleItem(
                    key = "class_${schedule.id}_$date",
                    kind = AgendaItemKind.CLASS,
                    title = course.name,
                    subtitle = course.code,
                    date = date,
                    startTime = schedule.startTime,
                    endTime = schedule.endTime,
                    isAllDay = false,
                    location = schedule.location,
                    courseId = course.id,
                    eventId = null,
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
                )
            }

        return (classItems + eventItems).sortedWith(
            compareBy<DayScheduleItem>(
                { !it.isAllDay },
                { it.startTime ?: LocalTime.MIN },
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
    ): HomeAgenda {
        val todayItems = buildDayItems(today, activeTermCourses, schedules, events)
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
     * Pré-indexa horários por `DayOfWeek` e eventos no intervalo para evitar O(dias × (horários + eventos)).
     */
    fun buildMonthGrid(
        month: YearMonth,
        activeTermCourses: List<CourseOffering>,
        schedules: List<ClassSchedule>,
        events: List<AcademicEvent>,
    ): CalendarMonthGrid {
        val firstOfMonth = month.atDay(1)
        val lastOfMonth = month.atEndOfMonth()
        val gridStart = firstOfMonth.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val gridEnd = lastOfMonth.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

        val activeCourseIds = activeTermCourses.mapTo(HashSet(activeTermCourses.size)) { it.id }
        val classDays = HashSet<DayOfWeek>(7)
        for (schedule in schedules) {
            if (schedule.courseId in activeCourseIds) {
                classDays.add(schedule.dayOfWeek)
            }
        }

        val weeks = mutableListOf<List<LocalDate>>()
        val markers = mutableMapOf<LocalDate, MutableSet<AgendaItemKind>>()

        var cursor = gridStart
        while (!cursor.isAfter(gridEnd)) {
            val week = ArrayList<LocalDate>(7)
            for (i in 0 until 7) {
                week.add(cursor)
                if (cursor.dayOfWeek in classDays) {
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

    /** Semana Segunda a Domingo contendo `anchor`. */
    fun weekDatesFor(anchor: LocalDate): List<LocalDate> {
        val monday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0 until 7).map { monday.plusDays(it.toLong()) }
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
