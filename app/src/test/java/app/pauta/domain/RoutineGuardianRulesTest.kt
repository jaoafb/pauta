package app.pauta.domain

import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.EventType
import app.pauta.domain.model.OfficialTermBounds
import app.pauta.domain.model.TermStatus
import app.pauta.domain.rules.RoutineGuardianAlert
import app.pauta.domain.rules.RoutineGuardianRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class RoutineGuardianRulesTest {

    private val now = Instant.parse("2027-03-08T10:00:00Z")
    private val monday = LocalDate.of(2027, 3, 8)
    private val term = AcademicTerm(id = 1L, code = "2027.1", status = TermStatus.ACTIVE, createdAt = now, updatedAt = now)
    private val course = CourseOffering(id = 10L, termId = 1L, name = "Direito Penal I", workloadHours = 60, createdAt = now, updatedAt = now)

    @Test
    fun returnsNullWhenDisabledOrNoTriggerMatches() {
        val disabled = RoutineGuardianRules.evaluateTopAlert(
            enabled = false,
            today = monday,
            currentTime = LocalTime.of(7, 30),
            activeTerm = term,
            activeCourses = listOf(course),
            schedules = emptyList(),
            classOverrides = emptyList(),
            absences = listOf(AbsenceRecord(1L, 10L, monday, 14, createdAt = now)),
            events = emptyList(),
            institutionalEvents = emptyList(),
            officialBounds = null,
        )
        assertNull(disabled)

        val noTrigger = RoutineGuardianRules.evaluateTopAlert(
            enabled = true,
            today = monday,
            currentTime = LocalTime.of(7, 30),
            activeTerm = term,
            activeCourses = listOf(course),
            schedules = emptyList(),
            classOverrides = emptyList(),
            absences = listOf(AbsenceRecord(1L, 10L, monday, 2, createdAt = now)),
            events = emptyList(),
            institutionalEvents = emptyList(),
            officialBounds = null,
        )
        assertNull(noTrigger)
    }

    @Test
    fun attendanceRiskTakesPriorityOverStudyWindowAndTermEnding() {
        val alert = RoutineGuardianRules.evaluateTopAlert(
            enabled = true,
            today = monday,
            currentTime = LocalTime.of(7, 30),
            activeTerm = term,
            activeCourses = listOf(course),
            schedules = emptyList(),
            classOverrides = emptyList(),
            absences = listOf(AbsenceRecord(1L, 10L, monday, 12, createdAt = now)), // 12/15 = 80%
            events = emptyList(),
            institutionalEvents = emptyList(),
            officialBounds = OfficialTermBounds("2027.1", LocalDate.of(2027, 2, 22), monday.plusDays(2), monday.plusDays(4), monday.plusDays(5), monday.plusDays(15)),
        )
        assertTrue(alert is RoutineGuardianAlert.AttendanceRisk)
        val risk = alert as RoutineGuardianAlert.AttendanceRisk
        assertEquals(3, risk.remainingHours)
        assertEquals(15, risk.limitHours)
    }

    @Test
    fun detectsFreeStudyWindowBeforeUpcomingAssessment() {
        val schedules = listOf(
            ClassSchedule(1L, 10L, DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(9, 40), "Sala 1"),
            ClassSchedule(2L, 10L, DayOfWeek.MONDAY, LocalTime.of(11, 0), LocalTime.of(12, 40), "Sala 2"), // gap 09:40–11:00 = 80 min
        )
        val exam = AcademicEvent(
            id = 50L,
            courseId = 10L,
            type = EventType.ASSESSMENT_EXAM,
            title = "Prova 1",
            date = monday.plusDays(3),
            createdAt = now,
            updatedAt = now,
        )
        val alert = RoutineGuardianRules.evaluateTopAlert(
            enabled = true,
            today = monday,
            currentTime = LocalTime.of(7, 30),
            activeTerm = term,
            activeCourses = listOf(course),
            schedules = schedules,
            classOverrides = emptyList(),
            absences = emptyList(),
            events = listOf(exam),
            institutionalEvents = emptyList(),
            officialBounds = null,
        )
        assertTrue(alert is RoutineGuardianAlert.StudyWindowForAssessment)
        val study = alert as RoutineGuardianAlert.StudyWindowForAssessment
        assertEquals(LocalTime.of(9, 40), study.startTime)
        assertEquals(LocalTime.of(11, 0), study.endTime)
        assertEquals(80L, study.durationMinutes)
    }

    @Test
    fun detectsTermEndingSoonWhenNoHigherPriorityAlertExists() {
        val end = monday.plusDays(4)
        val alert = RoutineGuardianRules.evaluateTopAlert(
            enabled = true,
            today = monday,
            currentTime = LocalTime.of(7, 30),
            activeTerm = term,
            activeCourses = listOf(course),
            schedules = emptyList(),
            classOverrides = emptyList(),
            absences = emptyList(),
            events = emptyList(),
            institutionalEvents = emptyList(),
            officialBounds = OfficialTermBounds("2027.1", LocalDate.of(2027, 2, 22), end, end.plusDays(2), end.plusDays(3), end.plusDays(15)),
        )
        assertTrue(alert is RoutineGuardianAlert.TermEndingSoon)
        assertEquals(4L, (alert as RoutineGuardianAlert.TermEndingSoon).daysRemaining)
    }
}
