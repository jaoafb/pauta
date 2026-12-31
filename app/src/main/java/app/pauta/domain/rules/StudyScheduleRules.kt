package app.pauta.domain.rules

import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.ScheduleConflict
import app.pauta.domain.model.UfrnCampus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * Regras puras para recorrência semanal de horários de estudo e detecção de conflitos.
 * Inclui fins de semana (segunda a domingo) e respeita limites oficiais/feriados do período letivo.
 */
object StudyScheduleRules {
    private const val MAX_SPAN_DAYS = 366L
    private const val DEFAULT_ASSESSMENT_MINUTES = 100L

    fun encodeDaysMask(days: Set<DayOfWeek>): String =
        days.sortedBy { it.value }.joinToString(",") { it.value.toString() }

    fun parseDaysMask(mask: String?): Set<DayOfWeek> {
        if (mask.isNullOrBlank()) return emptySet()
        return mask.split(',')
            .mapNotNull { token -> token.trim().toIntOrNull()?.takeIf { it in 1..7 }?.let(DayOfWeek::of) }
            .toSet()
    }

    /**
     * Expande ocorrências semanais entre `startDate` e `untilDate` (inclusivos) para os dias selecionados.
     * Aceita segunda a domingo; limita o intervalo a no máximo 366 dias.
     */
    fun expandWeeklyDates(
        startDate: LocalDate,
        untilDate: LocalDate,
        daysOfWeek: Set<DayOfWeek>,
    ): List<LocalDate> {
        if (daysOfWeek.isEmpty() || untilDate.isBefore(startDate)) return emptyList()
        val span = ChronoUnit.DAYS.between(startDate, untilDate)
        require(span <= MAX_SPAN_DAYS) { "O período de recorrência deve ter no máximo 1 ano." }
        val result = ArrayList<LocalDate>()
        var cursor = startDate
        while (!cursor.isAfter(untilDate)) {
            if (cursor.dayOfWeek in daysOfWeek) {
                result.add(cursor)
            }
            cursor = cursor.plusDays(1)
        }
        return result
    }

    fun filterInstitutionalEventsForCampus(
        events: List<InstitutionalCalendarEvent>,
        campus: UfrnCampus,
    ): List<InstitutionalCalendarEvent> =
        events.filter { it.campus == null || it.campus == campus }

    /**
     * Detecta conflitos de horário (`startTime < otherEnd && endTime > otherStart`) com:
     * 1. Aulas regulares (respeitando limites do período letivo e suspensão por feriado/recesso).
     * 2. Avaliações com horário marcado.
     * 3. Estudos e compromissos pessoais não cancelados e não dia inteiro.
     */
    fun detectConflicts(
        dates: List<LocalDate>,
        startTime: LocalTime,
        endTime: LocalTime,
        activeTerm: AcademicTerm?,
        activeTermCourses: List<CourseOffering>,
        classSchedules: List<ClassSchedule>,
        events: List<AcademicEvent>,
        institutionalEvents: List<InstitutionalCalendarEvent>,
        officialBounds: OfficialTermBounds? = null,
        ignoreEventIds: Set<Long> = emptySet(),
    ): List<ScheduleConflict> {
        if (dates.isEmpty() || !endTime.isAfter(startTime)) return emptyList()

        val courseById = activeTermCourses.associateBy { it.id }
        val schedulesByDay = classSchedules
            .filter { it.courseId in courseById }
            .groupBy { it.dayOfWeek }

        val suspendedDates = HashSet<LocalDate>()
        for (inst in institutionalEvents) {
            if (!inst.suspendsClasses) continue
            val instEnd = inst.endDate ?: inst.startDate
            var d = inst.startDate
            while (!d.isAfter(instEnd)) {
                suspendedDates.add(d)
                d = d.plusDays(1)
            }
        }

        val relevantEvents = events.filter { ev ->
            ev.id !in ignoreEventIds &&
                ev.status != EventStatus.CANCELED &&
                !ev.isAllDay &&
                ev.type != EventType.INSTITUTIONAL &&
                ev.startTime != null
        }

        val conflicts = ArrayList<ScheduleConflict>()
        for (date in dates.distinct().sorted()) {
            // 1. Aulas regulares (somente dentro do período letivo e sem suspensão oficial).
            if (date !in suspendedDates && AgendaResolver.isDateWithinTermBounds(date, activeTerm, officialBounds)) {
                val daySchedules = schedulesByDay[date.dayOfWeek].orEmpty()
                for (sched in daySchedules) {
                    if (overlaps(startTime, endTime, sched.startTime, sched.endTime)) {
                        val course = courseById[sched.courseId]
                        conflicts.add(
                            ScheduleConflict(
                                date = date,
                                kind = AgendaItemKind.CLASS,
                                title = course?.name ?: "Aula",
                                startTime = sched.startTime,
                                endTime = sched.endTime,
                            ),
                        )
                    }
                }
            }

            // 2. Avaliações, estudos e compromissos com horário.
            for (ev in relevantEvents) {
                val evEndDate = ev.endDate ?: ev.date
                if (date.isBefore(ev.date) || date.isAfter(evEndDate)) continue
                val evStart = ev.startTime ?: continue
                val evEnd = ev.endTime ?: if (
                    ev.type == EventType.ASSESSMENT_EXAM || ev.type == EventType.ASSESSMENT_WORK
                ) {
                    evStart.plusMinutes(DEFAULT_ASSESSMENT_MINUTES)
                } else {
                    continue
                }
                if (overlaps(startTime, endTime, evStart, evEnd)) {
                    conflicts.add(
                        ScheduleConflict(
                            date = date,
                            kind = when (ev.type) {
                                EventType.ASSESSMENT_EXAM -> AgendaItemKind.ASSESSMENT_EXAM
                                EventType.ASSESSMENT_WORK -> AgendaItemKind.ASSESSMENT_WORK
                                EventType.STUDY -> AgendaItemKind.STUDY
                                EventType.ACADEMIC_COMMITMENT -> AgendaItemKind.ACADEMIC_COMMITMENT
                                EventType.INSTITUTIONAL -> AgendaItemKind.INSTITUTIONAL
                            },
                            title = ev.title,
                            startTime = evStart,
                            endTime = evEnd,
                        ),
                    )
                }
            }
        }
        return conflicts.sortedWith(compareBy<ScheduleConflict>({ it.date }, { it.startTime }, { it.title }))
    }

    private fun overlaps(
        startA: LocalTime,
        endA: LocalTime,
        startB: LocalTime,
        endB: LocalTime,
    ): Boolean = startA < endB && endA > startB
}
