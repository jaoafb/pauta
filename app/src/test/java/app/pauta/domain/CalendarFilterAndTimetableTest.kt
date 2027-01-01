package app.pauta.domain

import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.CalendarCategoryFilter
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.EventType
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalEventCategory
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

class CalendarFilterAndTimetableTest {

    private val now = Instant.parse("2027-03-08T10:00:00Z")
    private val monday = LocalDate.of(2027, 3, 8)
    private val tuesday = LocalDate.of(2027, 3, 9)
    private val saturday = LocalDate.of(2027, 3, 13)

    private val courseA = CourseOffering(
        id = 1L,
        termId = 1L,
        name = "Cálculo I",
        createdAt = now,
        updatedAt = now,
    )
    private val courseB = CourseOffering(
        id = 2L,
        termId = 1L,
        name = "Algoritmos",
        createdAt = now,
        updatedAt = now,
    )

    private val schedules = listOf(
        ClassSchedule(10L, 1L, DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(9, 40), "Sala 1"),
        ClassSchedule(11L, 2L, DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(11, 40), "Lab 2"),
        // Intervalo < 15 min não deve gerar FreeGap
        ClassSchedule(12L, 1L, DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(9, 40), "Sala 1"),
        ClassSchedule(13L, 2L, DayOfWeek.TUESDAY, LocalTime.of(9, 50), LocalTime.of(11, 30), "Lab 2"),
    )

    @Test
    fun allFiveCategoryFiltersIsolateDayItemsAndMonthMarkers() {
        val events = listOf(
            AcademicEvent(1L, 1L, 1, EventType.ASSESSMENT_EXAM, "Prova 1", monday, isAllDay = false, startTime = LocalTime.of(14, 0), endTime = LocalTime.of(16, 0), createdAt = now, updatedAt = now),
            AcademicEvent(2L, 1L, null, EventType.STUDY, "Revisão", monday, isAllDay = false, startTime = LocalTime.of(16, 0), endTime = LocalTime.of(17, 0), createdAt = now, updatedAt = now),
            AcademicEvent(3L, null, null, EventType.ACADEMIC_COMMITMENT, "Monitoria", monday, isAllDay = false, startTime = LocalTime.of(18, 0), endTime = LocalTime.of(19, 0), createdAt = now, updatedAt = now),
        )
        val institutional = listOf(
            InstitutionalCalendarEvent("ev1", "v1", "2027.1", InstitutionalEventCategory.ACADEMIC_DEADLINE, "Prazo", monday),
        )

        val allItems = AgendaResolver.buildDayItems(
            date = monday,
            activeTermCourses = listOf(courseA, courseB),
            schedules = schedules,
            events = events,
            institutionalEvents = institutional,
        )
        val grid = AgendaResolver.buildMonthGrid(
            month = YearMonth.of(2027, 3),
            activeTermCourses = listOf(courseA, courseB),
            schedules = schedules,
            events = events,
            institutionalEvents = institutional,
        )

        assertEquals(2, AgendaResolver.filterDayItems(allItems, setOf(CalendarCategoryFilter.CLASSES)).size)
        assertEquals(1, AgendaResolver.filterDayItems(allItems, setOf(CalendarCategoryFilter.ASSESSMENTS)).size)
        assertEquals(1, AgendaResolver.filterDayItems(allItems, setOf(CalendarCategoryFilter.STUDIES)).size)
        assertEquals(1, AgendaResolver.filterDayItems(allItems, setOf(CalendarCategoryFilter.COMMITMENTS)).size)
        assertEquals(1, AgendaResolver.filterDayItems(allItems, setOf(CalendarCategoryFilter.INSTITUTIONAL)).size)

        val onlyAssessmentsMarkers = AgendaResolver.filterMonthMarkers(
            grid.markersByDate,
            setOf(CalendarCategoryFilter.ASSESSMENTS),
        )
        assertEquals(setOf(AgendaItemKind.ASSESSMENT_EXAM), onlyAssessmentsMarkers[monday])
        assertFalse(onlyAssessmentsMarkers.containsKey(tuesday))
    }

    @Test
    fun weeklyTimetableComputesFreeGapsAndShowsWeekendOnlyWithClassesOrCanceled() {
        // Sem overrides no fim de semana -> apenas seg–sex (5 dias)
        val weekdayGrid = AgendaResolver.buildWeeklyClassGrid(
            weekAnchor = monday,
            activeTermCourses = listOf(courseA, courseB),
            schedules = schedules,
        )
        assertEquals(5, weekdayGrid.size)

        val mondayGaps = weekdayGrid.first { it.date == monday }.entries
            .filterIsInstance<app.pauta.domain.model.WeeklyTimetableEntry.FreeGap>()
        assertEquals(1, mondayGaps.size)
        assertEquals(20L, mondayGaps.single().durationMinutes)

        // Gap de 10 min na terça não gera card FreeGap
        val tuesdayGaps = weekdayGrid.first { it.date == tuesday }.entries
            .filterIsInstance<app.pauta.domain.model.WeeklyTimetableEntry.FreeGap>()
        assertTrue(tuesdayGaps.isEmpty())

        // Com cancelamento na segunda e reposição no sábado -> 6 dias e canceledClasses preenchida
        val overrides = listOf(
            ClassSessionOverride(
                id = 100L,
                courseId = 1L,
                scheduleId = 10L,
                type = ClassOverrideType.CANCELED,
                originalDate = monday,
                note = "Falta",
                createdAt = now,
                updatedAt = now,
            ),
            ClassSessionOverride(
                id = 101L,
                courseId = 2L,
                scheduleId = null,
                type = ClassOverrideType.MAKEUP,
                originalDate = null,
                newDate = saturday,
                startTime = LocalTime.of(9, 0),
                endTime = LocalTime.of(11, 0),
                location = "Lab 3",
                createdAt = now,
                updatedAt = now,
            ),
        )
        val fullGrid = AgendaResolver.buildWeeklyClassGrid(
            weekAnchor = monday,
            activeTermCourses = listOf(courseA, courseB),
            schedules = schedules,
            classOverrides = overrides,
        )
        assertEquals(6, fullGrid.size)
        val monRow = fullGrid.first { it.date == monday }
        assertEquals(1, monRow.canceledClasses.size)
        assertEquals(LocalTime.of(8, 0), monRow.canceledClasses.single().originalStartTime)
        assertEquals(saturday, fullGrid.last().date)
    }
}
