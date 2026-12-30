package app.pauta.domain

import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.EventType
import app.pauta.domain.rules.AgendaResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class AgendaResolverTest {

    private val now = Instant.parse("2027-03-08T07:35:00Z")

    @Test
    fun home02_separatesNextClassWithoutDuplicatingInLaterToday() {
        val monday = LocalDate.of(2027, 3, 8)
        val c1 = CourseOffering(id = 1, termId = 1, name = "Direito Constitucional I", createdAt = now, updatedAt = now)
        val c2 = CourseOffering(id = 2, termId = 1, name = "Direito Civil I", createdAt = now, updatedAt = now)

        val s1 = ClassSchedule(id = 1, courseId = 1, dayOfWeek = DayOfWeek.MONDAY, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(9, 50), location = "Sala 06")
        val s2 = ClassSchedule(id = 2, courseId = 2, dayOfWeek = DayOfWeek.MONDAY, startTime = LocalTime.of(10, 0), endTime = LocalTime.of(11, 50), location = "Sala 12")
        val study = AcademicEvent(
            id = 1,
            type = EventType.STUDY,
            title = "Estudo · Constitucional",
            date = monday,
            startTime = LocalTime.of(14, 0),
            endTime = LocalTime.of(15, 30),
            location = "Biblioteca",
            createdAt = now,
            updatedAt = now,
        )

        val agenda = AgendaResolver.buildHomeAgenda(
            today = monday,
            currentTime = LocalTime.of(7, 35),
            activeTermCode = "2027.1",
            activeTermCourses = listOf(c1, c2),
            schedules = listOf(s1, s2),
            events = listOf(study),
        )

        assertNotNull(agenda.nextClass)
        assertEquals("Direito Constitucional I", agenda.nextClass!!.title)
        assertEquals(2, agenda.laterToday.size)
        assertTrue(agenda.laterToday.none { it.key == agenda.nextClass!!.key })
        assertEquals("Direito Civil I", agenda.laterToday[0].title)
        assertEquals("Estudo · Constitucional", agenda.laterToday[1].title)
    }

    @Test
    fun home03_freeDayShowsUpcomingAssessment() {
        val sunday = LocalDate.of(2027, 3, 7)
        val exam = AcademicEvent(
            id = 2,
            type = EventType.ASSESSMENT_EXAM,
            title = "Prova · Unidade 1",
            date = LocalDate.of(2027, 3, 11),
            startTime = LocalTime.of(8, 0),
            endTime = LocalTime.of(9, 50),
            createdAt = now,
            updatedAt = now,
        )
        val c1 = CourseOffering(id = 1, termId = 1, name = "Direito Penal I", createdAt = now, updatedAt = now)

        val agenda = AgendaResolver.buildHomeAgenda(
            today = sunday,
            currentTime = LocalTime.of(10, 0),
            activeTermCode = "2027.1",
            activeTermCourses = listOf(c1),
            schedules = emptyList(),
            events = listOf(exam),
        )

        assertNull(agenda.nextClass)
        assertTrue(agenda.laterToday.isEmpty())
        assertEquals(1, agenda.upcomingAssessments.size)
        assertEquals("Prova · Unidade 1", agenda.upcomingAssessments[0].title)
    }

    @Test
    fun cal01_02_monthGridStartsOnMondayAndPreservesAllDayEvents() {
        val december2026 = YearMonth.of(2026, 12)
        val allDay = AcademicEvent(
            id = 10,
            type = EventType.INSTITUTIONAL,
            title = "Recesso de fim de ano",
            date = LocalDate.of(2026, 12, 24),
            endDate = LocalDate.of(2026, 12, 26),
            isAllDay = true,
            createdAt = now,
            updatedAt = now,
        )

        val grid = AgendaResolver.buildMonthGrid(
            month = december2026,
            activeTermCourses = emptyList(),
            schedules = emptyList(),
            events = listOf(allDay),
        )

        assertEquals(DayOfWeek.MONDAY, grid.weeks.first().first().dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, grid.weeks.last().last().dayOfWeek)
        assertTrue(grid.markersByDate[LocalDate.of(2026, 12, 24)]?.contains(AgendaItemKind.INSTITUTIONAL) == true)
        assertTrue(grid.markersByDate[LocalDate.of(2026, 12, 25)]?.contains(AgendaItemKind.INSTITUTIONAL) == true)
        assertTrue(grid.markersByDate[LocalDate.of(2026, 12, 26)]?.contains(AgendaItemKind.INSTITUTIONAL) == true)
    }
}
