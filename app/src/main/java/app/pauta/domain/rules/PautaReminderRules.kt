package app.pauta.domain.rules

import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalEventCategory
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.UserPreferences
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

enum class PautaReminderKind {
    CLASS_SOON,
    EVALUATION_EVE,
    INSTITUTIONAL_MILESTONE,
    SUNDAY_DIGEST,
}

data class ScheduledPautaReminder(
    val id: Int,
    val kind: PautaReminderKind,
    val triggerAt: LocalDateTime,
    val title: String,
    val body: String,
    val courseId: Long? = null,
    val openCalendar: Boolean = false,
)

/**
 * Motor determinístico local de lembretes (Etapa C · 2.5.0).
 * 100% offline, estritamente opt-in via [UserPreferences], respeitando feriados UFRN,
 * cancelamentos, remarcações e aulas de reposição via [AgendaResolver].
 */
object PautaReminderRules {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val eveTime = LocalTime.of(19, 0)
    private val morningTime = LocalTime.of(9, 0)

    fun computeNextReminder(
        now: LocalDateTime,
        preferences: UserPreferences,
        activeTerm: AcademicTerm?,
        courses: List<CourseOffering>,
        schedules: List<ClassSchedule>,
        overrides: List<ClassSessionOverride>,
        events: List<AcademicEvent>,
        institutionalEvents: List<InstitutionalCalendarEvent>,
        officialBounds: OfficialTermBounds? = null,
    ): ScheduledPautaReminder? {
        if (!preferences.anyReminderEnabled) return null

        val candidates = mutableListOf<ScheduledPautaReminder>()
        val today = now.toLocalDate()
        val courseById = courses.associateBy { it.id }

        // 1. Antes da aula (15 min) — janela dos próximos 8 dias
        if (preferences.remindBeforeClass && courses.isNotEmpty()) {
            for (offset in 0L..7L) {
                val date = today.plusDays(offset)
                val dayItems = AgendaResolver.buildDayItems(
                    date = date,
                    activeTermCourses = courses,
                    schedules = schedules,
                    events = events,
                    activeTerm = activeTerm,
                    officialTermBounds = officialBounds,
                    institutionalEvents = institutionalEvents,
                    classOverrides = overrides,
                ).filter { it.kind == AgendaItemKind.CLASS && it.classOverrideType != ClassOverrideType.CANCELED }

                for (session in dayItems) {
                    val startTime = session.startTime ?: continue
                    val trigger = LocalDateTime.of(date, startTime).minusMinutes(15)
                    if (trigger.isAfter(now)) {
                        val location = session.location?.takeIf { it.isNotBlank() }
                        val body = if (location != null) {
                            "Começa às ${startTime.format(timeFormatter)} · $location"
                        } else {
                            "Começa às ${startTime.format(timeFormatter)}"
                        }
                        candidates += ScheduledPautaReminder(
                            id = 1001,
                            kind = PautaReminderKind.CLASS_SOON,
                            triggerAt = trigger,
                            title = session.title,
                            body = body,
                            courseId = session.courseId,
                        )
                    }
                }
            }
        }

        // 2. Véspera de avaliação (19:00) — provas e trabalhos nos próximos 8 dias
        if (preferences.remindBeforeEvaluation) {
            val evaluations = events.filter {
                it.status != EventStatus.CANCELED &&
                    (it.type == EventType.ASSESSMENT_EXAM || it.type == EventType.ASSESSMENT_WORK)
            }
            for (event in evaluations) {
                val trigger = LocalDateTime.of(event.date.minusDays(1), eveTime)
                if (trigger.isAfter(now) && !event.date.isAfter(today.plusDays(8))) {
                    val courseName = event.courseId?.let { courseById[it]?.name }
                    val timePart = event.startTime?.let { " às ${it.format(timeFormatter)}" }.orEmpty()
                    val body = when {
                        courseName != null -> "$courseName$timePart"
                        timePart.isNotEmpty() -> "Prevista$timePart"
                        else -> "Confira os detalhes no Calendário"
                    }
                    candidates += ScheduledPautaReminder(
                        id = 1002,
                        kind = PautaReminderKind.EVALUATION_EVE,
                        triggerAt = trigger,
                        title = "Amanhã · ${event.title}",
                        body = body,
                        courseId = event.courseId,
                        openCalendar = event.courseId == null,
                    )
                }
            }
        }

        // 3. Marcos institucionais da UFRN (abertura 09:00 e véspera do encerramento 19:00)
        if (preferences.remindInstitutionalMilestones) {
            val milestones = institutionalEvents.filter {
                it.category == InstitutionalEventCategory.ENROLLMENT ||
                    it.category == InstitutionalEventCategory.ACADEMIC_DEADLINE ||
                    it.category == InstitutionalEventCategory.TERM_BOUNDARY
            }
            for (item in milestones) {
                val openTrigger = LocalDateTime.of(item.startDate, morningTime)
                if (openTrigger.isAfter(now) && !item.startDate.isAfter(today.plusDays(8))) {
                    candidates += ScheduledPautaReminder(
                        id = 1003,
                        kind = PautaReminderKind.INSTITUTIONAL_MILESTONE,
                        triggerAt = openTrigger,
                        title = "UFRN · ${item.title}",
                        body = "Inicia hoje no calendário acadêmico.",
                        openCalendar = true,
                    )
                }
                val endDate = item.endDate
                if (endDate != null && endDate.isAfter(item.startDate)) {
                    val closeEveTrigger = LocalDateTime.of(endDate.minusDays(1), eveTime)
                    if (closeEveTrigger.isAfter(now) && !endDate.isAfter(today.plusDays(9))) {
                        candidates += ScheduledPautaReminder(
                            id = 1004,
                            kind = PautaReminderKind.INSTITUTIONAL_MILESTONE,
                            triggerAt = closeEveTrigger,
                            title = "UFRN · ${item.title}",
                            body = "Encerra amanhã no calendário acadêmico.",
                            openCalendar = true,
                        )
                    }
                }
            }
        }

        // 4. Resumo de domingo (19:00) — apenas quando há algo relevante na semana seguinte
        if (preferences.remindSundayDigest) {
            val nextSunday = nextSundayAt19(now)
            val weekStart = nextSunday.toLocalDate().plusDays(1) // segunda
            val weekEnd = weekStart.plusDays(6) // domingo

            val evalCount = events.count {
                it.status != EventStatus.CANCELED &&
                    (it.type == EventType.ASSESSMENT_EXAM || it.type == EventType.ASSESSMENT_WORK) &&
                    !it.date.isBefore(weekStart) &&
                    !it.date.isAfter(weekEnd)
            }
            val holidayCount = institutionalEvents.count {
                it.suspendsClasses &&
                    !it.startDate.isAfter(weekEnd) &&
                    !(it.endDate ?: it.startDate).isBefore(weekStart)
            }
            val weekOverrides = overrides.count { ov ->
                val d = ov.newDate ?: ov.originalDate
                d != null && !d.isBefore(weekStart) && !d.isAfter(weekEnd)
            }

            val parts = buildList {
                if (evalCount > 0) add(if (evalCount == 1) "1 avaliação" else "$evalCount avaliações")
                if (holidayCount > 0) add(if (holidayCount == 1) "1 feriado/recesso" else "$holidayCount feriados/recessos")
                if (weekOverrides > 0) add(if (weekOverrides == 1) "1 alteração de aula" else "$weekOverrides alterações de aula")
            }

            if (parts.isNotEmpty()) {
                candidates += ScheduledPautaReminder(
                    id = 1005,
                    kind = PautaReminderKind.SUNDAY_DIGEST,
                    triggerAt = nextSunday,
                    title = "Semana no pauta",
                    body = "Próximos 7 dias: ${parts.joinToString(" · ")}.",
                    openCalendar = true,
                )
            }
        }

        return candidates.minByOrNull { it.triggerAt }
    }

    private fun nextSundayAt19(now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate()
        val candidateSunday = if (today.dayOfWeek == DayOfWeek.SUNDAY && now.toLocalTime().isBefore(eveTime)) {
            today
        } else {
            today.with(TemporalAdjusters.next(DayOfWeek.SUNDAY))
        }
        return LocalDateTime.of(candidateSunday, eveTime)
    }
}
