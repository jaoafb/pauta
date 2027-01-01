package app.pauta.domain

import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.CalendarCategoryFilter
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.EventType
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalDisplayPolicy
import app.pauta.domain.model.InstitutionalEventCategory
import app.pauta.domain.model.InstitutionalMilestoneKind
import app.pauta.domain.rules.AgendaResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class InstitutionalBoundaryPolicyTest {

    private val now = Instant.parse("2027-01-10T10:00:00Z")

    @Test
    fun multiDayEnrollmentGeneratesOnlyOpeningAndClosingMarkersPreservingOtherEvents() {
        val enrollment = InstitutionalCalendarEvent(
            id = "ufrn_2027_1_matricula_regular",
            calendarVersion = "2027.1-2027.2-r1",
            termCode = "2027.1",
            category = InstitutionalEventCategory.ENROLLMENT,
            title = "Solicitação de matrícula regular (2027.1)",
            startDate = LocalDate.of(2027, 1, 11),
            endDate = LocalDate.of(2027, 1, 18),
            suspendsClasses = false,
        )
        val personalOnDay14 = AcademicEvent(
            id = 5L,
            type = EventType.ACADEMIC_COMMITMENT,
            title = "Reunião de orientação",
            date = LocalDate.of(2027, 1, 14),
            isAllDay = false,
            startTime = LocalTime.of(10, 0),
            endTime = LocalTime.of(11, 0),
            createdAt = now,
            updatedAt = now,
        )
        val course = CourseOffering(id = 1L, termId = 1L, name = "Direito Civil I", createdAt = now, updatedAt = now)
        val monClass = ClassSchedule(10L, 1L, DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(9, 40), "Sala 06")

        assertEquals(InstitutionalDisplayPolicy.DEADLINE_BOUNDARIES, AgendaResolver.institutionalDisplayPolicy(enrollment))

        val grid = AgendaResolver.buildMonthGrid(
            month = YearMonth.of(2027, 1),
            activeTermCourses = listOf(course),
            schedules = listOf(monClass),
            events = listOf(personalOnDay14),
            institutionalEvents = listOf(enrollment),
        )

        // Dias 11 e 18 têm marcador institucional; 12..17 NÃO têm marcador institucional
        assertTrue(AgendaItemKind.INSTITUTIONAL in grid.markersByDate[LocalDate.of(2027, 1, 11)].orEmpty())
        assertTrue(AgendaItemKind.INSTITUTIONAL in grid.markersByDate[LocalDate.of(2027, 1, 18)].orEmpty())
        for (day in 12..17) {
            val date = LocalDate.of(2027, 1, day)
            assertFalse(
                "Dia $date não deve ter marcador intermediário de matrícula",
                AgendaItemKind.INSTITUTIONAL in grid.markersByDate[date].orEmpty(),
            )
        }
        // Outro evento legítimo no dia 14 continua presente
        assertTrue(AgendaItemKind.ACADEMIC_COMMITMENT in grid.markersByDate[LocalDate.of(2027, 1, 14)].orEmpty())

        // Matrícula NÃO suspende aula regular no dia 11 (segunda-feira)
        val day11Items = AgendaResolver.buildDayItems(
            date = LocalDate.of(2027, 1, 11),
            activeTermCourses = listOf(course),
            schedules = listOf(monClass),
            events = emptyList(),
            institutionalEvents = listOf(enrollment),
        )
        assertTrue(day11Items.any { it.kind == AgendaItemKind.CLASS })
        val openingItem = day11Items.single { it.kind == AgendaItemKind.INSTITUTIONAL }
        assertEquals(InstitutionalMilestoneKind.OPENING, openingItem.institutionalMilestone)
        assertTrue(openingItem.title.startsWith("Início"))
        assertEquals(LocalDate.of(2027, 1, 11), openingItem.institutionalStartDate)
        assertEquals(LocalDate.of(2027, 1, 18), openingItem.institutionalEndDate)

        // Dia 18 exibe marco de encerramento apontando para o mesmo evento de domínio
        val day18Items = AgendaResolver.buildDayItems(
            date = LocalDate.of(2027, 1, 18),
            activeTermCourses = emptyList(),
            schedules = emptyList(),
            events = emptyList(),
            institutionalEvents = listOf(enrollment),
        )
        val closingItem = day18Items.single { it.kind == AgendaItemKind.INSTITUTIONAL }
        assertEquals(InstitutionalMilestoneKind.CLOSING, closingItem.institutionalMilestone)
        assertEquals(openingItem.institutionalEventId, closingItem.institutionalEventId)
        assertTrue(closingItem.title.startsWith("Encerramento"))

        // Filtro institucional respeita a política de marcos
        val onlyInstMarkers = AgendaResolver.filterMonthMarkers(grid.markersByDate, setOf(CalendarCategoryFilter.INSTITUTIONAL))
        assertEquals(setOf(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 18)), onlyInstMarkers.keys)
    }

    @Test
    fun punctualTwoDayCrossMonthAndContinuousRecessPoliciesAreConsistent() {
        val singleDay = InstitutionalCalendarEvent(
            id = "single",
            calendarVersion = "v1",
            termCode = "2027.1",
            category = InstitutionalEventCategory.ACADEMIC_DEADLINE,
            title = "Prazo único",
            startDate = LocalDate.of(2027, 2, 10),
            endDate = null,
            suspendsClasses = false,
        )
        val twoDay = InstitutionalCalendarEvent(
            id = "two_day",
            calendarVersion = "v1",
            termCode = "2027.1",
            category = InstitutionalEventCategory.ENROLLMENT,
            title = "Rematrícula",
            startDate = LocalDate.of(2027, 2, 23),
            endDate = LocalDate.of(2027, 2, 24),
            suspendsClasses = false,
        )
        val crossMonth = InstitutionalCalendarEvent(
            id = "cross_month",
            calendarVersion = "v1",
            termCode = "2027.1",
            category = InstitutionalEventCategory.ENROLLMENT,
            title = "Turmas específicas",
            startDate = LocalDate.of(2027, 2, 26),
            endDate = LocalDate.of(2027, 3, 2),
            suspendsClasses = false,
        )
        val crossYearRecess = InstitutionalCalendarEvent(
            id = "recess",
            calendarVersion = "v1",
            termCode = "2027.2",
            category = InstitutionalEventCategory.RECESS,
            title = "Recesso",
            startDate = LocalDate.of(2027, 12, 29),
            endDate = LocalDate.of(2028, 1, 3),
            suspendsClasses = true,
        )

        assertEquals(InstitutionalDisplayPolicy.PUNCTUAL, AgendaResolver.institutionalDisplayPolicy(singleDay))
        assertEquals(InstitutionalDisplayPolicy.DEADLINE_BOUNDARIES, AgendaResolver.institutionalDisplayPolicy(twoDay))
        assertEquals(InstitutionalDisplayPolicy.DEADLINE_BOUNDARIES, AgendaResolver.institutionalDisplayPolicy(crossMonth))
        assertEquals(InstitutionalDisplayPolicy.CONTINUOUS, AgendaResolver.institutionalDisplayPolicy(crossYearRecess))

        // Cross-month enrollment: apenas 26/02 e 02/03
        val crossDates = AgendaResolver.institutionalDisplayDatesInRange(
            crossMonth,
            LocalDate.of(2027, 2, 1),
            LocalDate.of(2027, 3, 31),
        )
        assertEquals(listOf(LocalDate.of(2027, 2, 26), LocalDate.of(2027, 3, 2)), crossDates)

        // Cross-year recess: contínuo em todos os 6 dias (29/12..03/01)
        val recessDates = AgendaResolver.institutionalDisplayDatesInRange(
            crossYearRecess,
            LocalDate.of(2027, 12, 28),
            LocalDate.of(2028, 1, 5),
        )
        assertEquals(6, recessDates.size)
        assertEquals(LocalDate.of(2027, 12, 29), recessDates.first())
        assertEquals(LocalDate.of(2028, 1, 3), recessDates.last())
    }
}
