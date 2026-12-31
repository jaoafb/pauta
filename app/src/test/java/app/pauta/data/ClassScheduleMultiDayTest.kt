package app.pauta.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.error.DomainError
import app.pauta.domain.error.DomainException
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.EventType
import app.pauta.domain.rules.AgendaResolver
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class ClassScheduleMultiDayTest {

    private lateinit var db: PautaDatabase
    private lateinit var repository: RoomPautaRepository
    private lateinit var service: AcademicService
    private lateinit var dataStoreFile: File

    private val fakeTime = object : TimeProvider {
        override fun now(): Instant = Instant.parse("2027-03-08T10:00:00Z")
        override fun today(): LocalDate = LocalDate.of(2027, 3, 8) // Segunda-feira
        override fun currentTime(): LocalTime = LocalTime.of(7, 30)
        override fun zoneId(): ZoneId = ZoneId.of("America/Sao_Paulo")
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PautaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomPautaRepository(db)
        dataStoreFile = File.createTempFile("pauta_sched_prefs", ".preferences_pb")
        val prefs = DataStorePreferencesRepository(PreferenceDataStoreFactory.create { dataStoreFile })
        service = AcademicService(repository, prefs, RoomTransactionRunner(db), fakeTime)
    }

    @After
    fun tearDown() {
        db.close()
        dataStoreFile.delete()
    }

    @Test
    fun createsMultipleWeekdaysInSingleBatchAndDifferentSlotsForOtherDays() = runTest {
        val courseId = service.createCourse("Direito Constitucional I", "2027.1", workloadHours = 60)

        // Lote: Seg + Qua + Sex no mesmo horário e local
        val idsBatch = service.addClassSchedules(
            courseId = courseId,
            daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            startTime = LocalTime.of(8, 0),
            endTime = LocalTime.of(9, 50),
            location = "Setor I · Sala 06",
        )
        assertEquals(3, idsBatch.size)

        // Horário/local diferente para Terça e Quinta
        val idsOther = service.addClassSchedules(
            courseId = courseId,
            daysOfWeek = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
            startTime = LocalTime.of(10, 0),
            endTime = LocalTime.of(11, 50),
            location = "Setor I · Sala 12",
        )
        assertEquals(2, idsOther.size)

        val saved = repository.getSchedulesForCourse(courseId)
        assertEquals(5, saved.size)

        // Verifica reflexo imediato no Início e no Calendário
        val courses = repository.getAllCourses()
        val home = AgendaResolver.buildHomeAgenda(
            today = LocalDate.of(2027, 3, 8), // Seg
            currentTime = LocalTime.of(7, 30),
            activeTermCode = "2027.1",
            activeTermCourses = courses,
            schedules = saved,
            events = emptyList(),
        )
        assertEquals("Direito Constitucional I", home.nextClass?.title)
        assertEquals("Setor I · Sala 06", home.nextClass?.location)

        // Sábado e domingo continuam livres para compromissos pessoais/estudo
        service.createEvent(
            type = EventType.STUDY,
            title = "Revisão de sábado",
            date = LocalDate.of(2027, 3, 13), // Sáb
            startTime = LocalTime.of(10, 0),
            endTime = LocalTime.of(11, 30),
        )
        val grid = AgendaResolver.buildMonthGrid(
            month = YearMonth.of(2027, 3),
            activeTermCourses = courses,
            schedules = saved,
            events = repository.getAllEvents(),
        )
        assertTrue(grid.markersByDate[LocalDate.of(2027, 3, 8)]?.contains(AgendaItemKind.CLASS) == true)
        assertTrue(grid.markersByDate[LocalDate.of(2027, 3, 10)]?.contains(AgendaItemKind.CLASS) == true)
        assertTrue(grid.markersByDate[LocalDate.of(2027, 3, 13)]?.contains(AgendaItemKind.STUDY) == true)
    }

    @Test
    fun rejectsEmptyWeekendInvalidTimeAndOverlappingConflictAtomically() = runTest {
        val courseId = service.createCourse("Direito Civil I", "2027.1", workloadHours = 60)

        // Nenhum dia selecionado
        try {
            service.addClassSchedules(courseId, emptySet(), LocalTime.of(8, 0), LocalTime.of(9, 50), null)
            fail("Deveria exigir ao menos um dia")
        } catch (e: DomainException) {
            assertTrue(e.error is DomainError.Validation)
        }

        // Fim de semana proibido para aulas regulares
        try {
            service.addClassSchedules(courseId, setOf(DayOfWeek.SATURDAY), LocalTime.of(8, 0), LocalTime.of(9, 50), null)
            fail("Deveria bloquear sábado em aulas regulares")
        } catch (e: DomainException) {
            assertTrue(e.error is DomainError.Validation)
        }

        // Término <= início
        try {
            service.addClassSchedules(courseId, setOf(DayOfWeek.MONDAY), LocalTime.of(10, 0), LocalTime.of(10, 0), null)
            fail("Deveria exigir término depois do início")
        } catch (e: DomainException) {
            assertTrue(e.error is DomainError.Validation)
        }

        // Primeiro cadastro válido em Segunda
        service.addClassSchedules(courseId, setOf(DayOfWeek.MONDAY), LocalTime.of(8, 0), LocalTime.of(9, 50), "Sala 01")

        // Lote contendo Segunda (conflito) + Quarta (livre) deve falhar inteiro (rollback atômico)
        try {
            service.addClassSchedules(
                courseId,
                setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
                LocalTime.of(9, 0),
                LocalTime.of(10, 50),
                "Sala 02",
            )
            fail("Deveria rejeitar lote com conflito")
        } catch (e: DomainException) {
            assertTrue(e.error is DomainError.Duplicate)
        }

        // Apenas a aula original de Segunda deve existir (Quarta NÃO foi gravada)
        val saved = repository.getSchedulesForCourse(courseId)
        assertEquals(1, saved.size)
        assertEquals(DayOfWeek.MONDAY, saved.first().dayOfWeek)
    }
}
