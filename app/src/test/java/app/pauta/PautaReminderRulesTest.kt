package app.pauta

import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.EventType
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalEventCategory
import app.pauta.domain.model.TermStatus
import app.pauta.domain.model.UserPreferences
import app.pauta.domain.rules.PautaReminderKind
import app.pauta.domain.rules.PautaReminderRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class PautaReminderRulesTest {

    private val epoch = Instant.parse("2027-01-01T00:00:00Z")
    private val term = AcademicTerm(
        id = 1L,
        code = "2027.1",
        status = TermStatus.ACTIVE,
        createdAt = epoch,
        updatedAt = epoch,
    )
    private val course = CourseOffering(
        id = 10L,
        termId = 1L,
        name = "Direito Constitucional I",
        workloadHours = 60,
        createdAt = epoch,
        updatedAt = epoch,
    )
    private val mondaySchedule = ClassSchedule(
        id = 100L,
        courseId = 10L,
        dayOfWeek = DayOfWeek.MONDAY,
        startTime = LocalTime.of(8, 0),
        endTime = LocalTime.of(10, 0),
        location = "Setor V · Sala B3",
    )

    @Test
    fun returnsNullWhenAllTogglesAreDisabled() {
        val result = PautaReminderRules.computeNextReminder(
            now = LocalDateTime.of(2027, 3, 1, 7, 0),
            preferences = UserPreferences(),
            activeTerm = term,
            courses = listOf(course),
            schedules = listOf(mondaySchedule),
            overrides = emptyList(),
            events = emptyList(),
            institutionalEvents = emptyList(),
        )
        assertNull(result)
    }

    @Test
    fun triggersFifteenMinutesBeforeEffectiveClassAndRespectsCancellation() {
        val monday = LocalDate.of(2027, 3, 1) // segunda-feira
        val now = LocalDateTime.of(monday, LocalTime.of(7, 0))
        val prefs = UserPreferences(remindBeforeClass = true)

        val scheduled = PautaReminderRules.computeNextReminder(
            now = now,
            preferences = prefs,
            activeTerm = term,
            courses = listOf(course),
            schedules = listOf(mondaySchedule),
            overrides = emptyList(),
            events = emptyList(),
            institutionalEvents = emptyList(),
        )
        assertNotNull(scheduled)
        assertEquals(PautaReminderKind.CLASS_SOON, scheduled!!.kind)
        assertEquals(LocalDateTime.of(monday, LocalTime.of(7, 45)), scheduled.triggerAt)
        assertTrue(scheduled.body.contains("Setor V · Sala B3"))

        // Cancela a aula desta segunda -> deve pular para a próxima segunda (8 mar)
        val cancelled = ClassSessionOverride(
            id = 1L,
            courseId = 10L,
            scheduleId = 100L,
            originalDate = monday,
            type = ClassOverrideType.CANCELED,
            createdAt = epoch,
            updatedAt = epoch,
        )
        val nextWeek = PautaReminderRules.computeNextReminder(
            now = now,
            preferences = prefs,
            activeTerm = term,
            courses = listOf(course),
            schedules = listOf(mondaySchedule),
            overrides = listOf(cancelled),
            events = emptyList(),
            institutionalEvents = emptyList(),
        )
        assertNotNull(nextWeek)
        assertEquals(LocalDateTime.of(monday.plusDays(7), LocalTime.of(7, 45)), nextWeek!!.triggerAt)
    }

    @Test
    fun triggersEvaluationEveAt19h() {
        val examDate = LocalDate.of(2027, 3, 5)
        val exam = AcademicEvent(
            id = 20L,
            courseId = 10L,
            title = "Prova Unidade 1",
            type = EventType.ASSESSMENT_EXAM,
            date = examDate,
            startTime = LocalTime.of(9, 0),
            createdAt = epoch,
            updatedAt = epoch,
        )
        val result = PautaReminderRules.computeNextReminder(
            now = LocalDateTime.of(2027, 3, 4, 10, 0),
            preferences = UserPreferences(remindBeforeEvaluation = true),
            activeTerm = term,
            courses = listOf(course),
            schedules = emptyList(),
            overrides = emptyList(),
            events = listOf(exam),
            institutionalEvents = emptyList(),
        )
        assertNotNull(result)
        assertEquals(PautaReminderKind.EVALUATION_EVE, result!!.kind)
        assertEquals(LocalDateTime.of(2027, 3, 4, 19, 0), result.triggerAt)
        assertTrue(result.title.contains("Prova Unidade 1"))
    }

    @Test
    fun triggersInstitutionalMilestoneOpeningAndClosingEve() {
        val milestone = InstitutionalCalendarEvent(
            id = "rematricula",
            calendarVersion = "2027.1",
            termCode = "2027.1",
            category = InstitutionalEventCategory.ENROLLMENT,
            title = "Rematrícula",
            startDate = LocalDate.of(2027, 3, 10),
            endDate = LocalDate.of(2027, 3, 12),
        )
        val opening = PautaReminderRules.computeNextReminder(
            now = LocalDateTime.of(2027, 3, 10, 8, 0),
            preferences = UserPreferences(remindInstitutionalMilestones = true),
            activeTerm = term,
            courses = emptyList(),
            schedules = emptyList(),
            overrides = emptyList(),
            events = emptyList(),
            institutionalEvents = listOf(milestone),
        )
        assertNotNull(opening)
        assertEquals(LocalDateTime.of(2027, 3, 10, 9, 0), opening!!.triggerAt)

        val closingEve = PautaReminderRules.computeNextReminder(
            now = LocalDateTime.of(2027, 3, 11, 10, 0),
            preferences = UserPreferences(remindInstitutionalMilestones = true),
            activeTerm = term,
            courses = emptyList(),
            schedules = emptyList(),
            overrides = emptyList(),
            events = emptyList(),
            institutionalEvents = listOf(milestone),
        )
        assertNotNull(closingEve)
        assertEquals(LocalDateTime.of(2027, 3, 11, 19, 0), closingEve!!.triggerAt)
    }

    @Test
    fun sundayDigestTriggersOnlyWhenNextWeekHasNotableItems() {
        val sundayMorning = LocalDateTime.of(2027, 3, 7, 10, 0) // domingo
        val prefs = UserPreferences(remindSundayDigest = true)

        val emptyWeek = PautaReminderRules.computeNextReminder(
            now = sundayMorning,
            preferences = prefs,
            activeTerm = term,
            courses = emptyList(),
            schedules = emptyList(),
            overrides = emptyList(),
            events = emptyList(),
            institutionalEvents = emptyList(),
        )
        assertNull(emptyWeek)

        val examNextWeek = AcademicEvent(
            id = 30L,
            courseId = 10L,
            title = "Seminário",
            type = EventType.ASSESSMENT_WORK,
            date = LocalDate.of(2027, 3, 10),
            createdAt = epoch,
            updatedAt = epoch,
        )
        val digest = PautaReminderRules.computeNextReminder(
            now = sundayMorning,
            preferences = prefs,
            activeTerm = term,
            courses = listOf(course),
            schedules = emptyList(),
            overrides = emptyList(),
            events = listOf(examNextWeek),
            institutionalEvents = emptyList(),
        )
        assertNotNull(digest)
        assertEquals(PautaReminderKind.SUNDAY_DIGEST, digest!!.kind)
        assertEquals(LocalDateTime.of(2027, 3, 7, 19, 0), digest.triggerAt)
        assertTrue(digest.body.contains("1 avaliação"))
    }
}
