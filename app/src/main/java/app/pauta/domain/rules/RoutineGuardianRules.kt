package app.pauta.domain.rules

import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.WeeklyTimetableEntry
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

sealed class RoutineGuardianAlert(val key: String) {
    data class AttendanceRisk(
        val courseId: Long,
        val courseName: String,
        val remainingHours: Int,
        val limitHours: Int,
        val exceededHours: Int,
        val isExceeded: Boolean,
    ) : RoutineGuardianAlert("att_${courseId}_${remainingHours}_${exceededHours}")

    data class StudyWindowForAssessment(
        val courseId: Long?,
        val courseName: String?,
        val assessmentTitle: String,
        val assessmentDate: LocalDate,
        val daysUntil: Long,
        val suggestedDate: LocalDate,
        val startTime: LocalTime,
        val endTime: LocalTime,
        val durationMinutes: Long,
    ) : RoutineGuardianAlert("study_${assessmentTitle}_${suggestedDate}_${startTime}")

    data class TermEndingSoon(
        val termCode: String,
        val endDate: LocalDate,
        val daysRemaining: Long,
    ) : RoutineGuardianAlert("term_end_${termCode}_$endDate")
}

/**
 * Motor determinístico 100% local do **Guardião silencioso de rotina** (Etapa A · v2.3.0).
 * Produz no máximo 1 alerta/sugestão contextual por vez, respeitando o toggle
 * `studySuggestionsEnabled` das Preferências e nunca inventando dados.
 */
object RoutineGuardianRules {
    private const val ATTENDANCE_WARNING_RATIO = 0.75f
    private const val ASSESSMENT_LOOKAHEAD_DAYS = 7L
    private const val MIN_STUDY_GAP_MINUTES = 45L
    private const val TERM_END_LOOKAHEAD_DAYS = 7L
    private const val TERM_END_GRACE_AFTER_DAYS = -3L

    fun evaluateTopAlert(
        enabled: Boolean,
        today: LocalDate,
        currentTime: LocalTime,
        activeTerm: AcademicTerm?,
        activeCourses: List<CourseOffering>,
        schedules: List<ClassSchedule>,
        classOverrides: List<ClassSessionOverride>,
        absences: List<AbsenceRecord>,
        events: List<AcademicEvent>,
        institutionalEvents: List<InstitutionalCalendarEvent>,
        officialBounds: OfficialTermBounds?,
    ): RoutineGuardianAlert? {
        if (!enabled || activeTerm == null) return null

        // Prioridade 1: Risco real de frequência (>= 75% do limite ou excedido)
        findAttendanceRisk(activeCourses, absences)?.let { return it }

        // Prioridade 2: Prova/trabalho nos próximos 7 dias + janela livre real (>= 45 min) hoje ou amanhã
        findStudyWindowForUpcomingAssessment(
            today = today,
            currentTime = currentTime,
            activeTerm = activeTerm,
            activeCourses = activeCourses,
            schedules = schedules,
            classOverrides = classOverrides,
            events = events,
            institutionalEvents = institutionalEvents,
            officialBounds = officialBounds,
        )?.let { return it }

        // Prioridade 3: Semestre oficial encerrando nos próximos 7 dias (ou encerrado há até 3 dias)
        val termEnd = activeTerm.endDate ?: officialBounds?.endDate
        if (termEnd != null) {
            val daysRemaining = ChronoUnit.DAYS.between(today, termEnd)
            if (daysRemaining in TERM_END_GRACE_AFTER_DAYS..TERM_END_LOOKAHEAD_DAYS) {
                return RoutineGuardianAlert.TermEndingSoon(
                    termCode = activeTerm.code,
                    endDate = termEnd,
                    daysRemaining = daysRemaining,
                )
            }
        }

        return null
    }

    private fun findAttendanceRisk(
        courses: List<CourseOffering>,
        absences: List<AbsenceRecord>,
    ): RoutineGuardianAlert.AttendanceRisk? {
        val absencesByCourse = absences.groupBy { it.courseId }
        var worst: Pair<Float, RoutineGuardianAlert.AttendanceRisk>? = null

        for (course in courses) {
            val summary = AcademicCalculator.calculateAttendance(
                workloadHours = course.workloadHours,
                customLimit = course.customAbsenceLimit,
                absences = absencesByCourse[course.id].orEmpty(),
            )
            val limit = summary.limitHours ?: continue
            if (!summary.isLimitKnown || limit <= 0) continue
            val ratio = summary.registeredHours.toFloat() / limit.toFloat()
            if (summary.isExceeded || ratio >= ATTENDANCE_WARNING_RATIO) {
                val alert = RoutineGuardianAlert.AttendanceRisk(
                    courseId = course.id,
                    courseName = course.name,
                    remainingHours = summary.remainingHours ?: 0,
                    limitHours = limit,
                    exceededHours = summary.exceededHours,
                    isExceeded = summary.isExceeded,
                )
                if (worst == null || ratio > worst.first) {
                    worst = ratio to alert
                }
            }
        }
        return worst?.second
    }

    private fun findStudyWindowForUpcomingAssessment(
        today: LocalDate,
        currentTime: LocalTime,
        activeTerm: AcademicTerm,
        activeCourses: List<CourseOffering>,
        schedules: List<ClassSchedule>,
        classOverrides: List<ClassSessionOverride>,
        events: List<AcademicEvent>,
        institutionalEvents: List<InstitutionalCalendarEvent>,
        officialBounds: OfficialTermBounds?,
    ): RoutineGuardianAlert.StudyWindowForAssessment? {
        val maxDate = today.plusDays(ASSESSMENT_LOOKAHEAD_DAYS)
        val nextAssessment = events
            .filter { ev ->
                ev.status != EventStatus.CANCELED &&
                    (ev.type == EventType.ASSESSMENT_EXAM || ev.type == EventType.ASSESSMENT_WORK) &&
                    !ev.date.isBefore(today) &&
                    !ev.date.isAfter(maxDate)
            }
            .minWithOrNull(compareBy({ it.date }, { it.startTime ?: LocalTime.MIN }))
            ?: return null

        val courseById = activeCourses.associateBy { it.id }
        val candidateDates = listOf(today, today.plusDays(1)).filter { !it.isAfter(nextAssessment.date) }

        for (candidateDate in candidateDates) {
            val weekGrid = AgendaResolver.buildWeeklyClassGrid(
                weekAnchor = candidateDate,
                activeTermCourses = activeCourses,
                schedules = schedules,
                classOverrides = classOverrides,
                activeTerm = activeTerm,
                officialTermBounds = officialBounds,
                institutionalEvents = institutionalEvents,
            )
            val dayGrid = weekGrid.firstOrNull { it.date == candidateDate } ?: continue
            val gaps = dayGrid.entries.filterIsInstance<WeeklyTimetableEntry.FreeGap>()
                .filter { gap ->
                    gap.durationMinutes >= MIN_STUDY_GAP_MINUTES &&
                        (candidateDate != today || gap.startTime.isAfter(currentTime))
                }
            for (gap in gaps) {
                val suggestedEnd = minOf(gap.endTime, gap.startTime.plusMinutes(90))
                val conflicts = StudyScheduleRules.detectConflicts(
                    dates = listOf(candidateDate),
                    startTime = gap.startTime,
                    endTime = suggestedEnd,
                    activeTerm = activeTerm,
                    activeTermCourses = activeCourses,
                    classSchedules = schedules,
                    events = events,
                    institutionalEvents = institutionalEvents,
                    officialBounds = officialBounds,
                    classOverrides = classOverrides,
                )
                if (conflicts.isEmpty()) {
                    return RoutineGuardianAlert.StudyWindowForAssessment(
                        courseId = nextAssessment.courseId,
                        courseName = nextAssessment.courseId?.let { courseById[it]?.name },
                        assessmentTitle = nextAssessment.title,
                        assessmentDate = nextAssessment.date,
                        daysUntil = ChronoUnit.DAYS.between(today, nextAssessment.date),
                        suggestedDate = candidateDate,
                        startTime = gap.startTime,
                        endTime = suggestedEnd,
                        durationMinutes = ChronoUnit.MINUTES.between(gap.startTime, suggestedEnd),
                    )
                }
            }
        }
        return null
    }
}
