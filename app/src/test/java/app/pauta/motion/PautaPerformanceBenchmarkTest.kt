package app.pauta.motion

import androidx.compose.ui.geometry.Rect
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.CourseOffering
import app.pauta.domain.model.EventType
import app.pauta.domain.rules.AgendaResolver
import app.pauta.ui.motion.PautaOriginBoundsRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlin.system.measureNanoTime

class PautaPerformanceBenchmarkTest {

    @Test
    fun preIndexedMonthGridAndHomeAgendaStayWellBelow120HzFrameBudget() {
        val now = Instant.parse("2027-03-08T10:00:00Z")
        val courses = (1..8).map {
            CourseOffering(id = it.toLong(), termId = 1L, name = "Disciplina $it", createdAt = now, updatedAt = now)
        }
        val schedules = (1..20).map { i ->
            ClassSchedule(
                id = i.toLong(),
                courseId = ((i % 8) + 1).toLong(),
                dayOfWeek = DayOfWeek.of((i % 5) + 1),
                startTime = LocalTime.of(8 + (i % 4) * 2, 0),
                endTime = LocalTime.of(9 + (i % 4) * 2, 50),
                location = "Sala $i",
            )
        }
        val events = (1..60).map { i ->
            AcademicEvent(
                id = i.toLong(),
                courseId = ((i % 8) + 1).toLong(),
                type = if (i % 3 == 0) EventType.ASSESSMENT_EXAM else EventType.STUDY,
                title = "Evento $i",
                date = LocalDate.of(2027, 3, (i % 28) + 1),
                startTime = LocalTime.of(14, 0),
                endTime = LocalTime.of(15, 0),
                createdAt = now,
                updatedAt = now,
            )
        }

        // Warm-up JIT
        repeat(10) {
            AgendaResolver.buildMonthGrid(YearMonth.of(2027, 3), courses, schedules, events)
            AgendaResolver.buildHomeAgenda(LocalDate.of(2027, 3, 8), LocalTime.of(7, 30), "2027.1", courses, schedules, events)
        }

        val iterations = 50
        val monthNanos = measureNanoTime {
            repeat(iterations) {
                val grid = AgendaResolver.buildMonthGrid(YearMonth.of(2027, 3), courses, schedules, events)
                assertEquals(5, grid.weeks.size)
            }
        }
        val avgMonthMs = monthNanos / iterations / 1_000_000.0
        assertTrue("buildMonthGrid avg too slow: ${avgMonthMs}ms", avgMonthMs < 8.33)
        println("BENCHMARK buildMonthGrid avg=${"%.3f".format(avgMonthMs)}ms (120Hz budget=8.33ms)")

        val homeNanos = measureNanoTime {
            repeat(iterations) {
                AgendaResolver.buildHomeAgenda(LocalDate.of(2027, 3, 8), LocalTime.of(7, 30), "2027.1", courses, schedules, events)
            }
        }
        val avgHomeMs = homeNanos / iterations / 1_000_000.0
        assertTrue("buildHomeAgenda avg too slow: ${avgHomeMs}ms", avgHomeMs < 8.33)
        println("BENCHMARK buildHomeAgenda avg=${"%.3f".format(avgHomeMs)}ms (120Hz budget=8.33ms)")
    }

    @Test
    fun originBoundsRegistryStoresOnlyValidRects() {
        val registry = PautaOriginBoundsRegistry()
        registry.record("empty", Rect(0f, 0f, 0f, 0f))
        assertNull(registry.get("empty"))

        val valid = Rect(24f, 200f, 388f, 336f)
        registry.record("course_1", valid)
        assertEquals(valid, registry.get("course_1"))
    }
}
