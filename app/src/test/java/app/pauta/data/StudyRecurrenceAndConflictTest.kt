package app.pauta.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.pauta.data.institutional.InstitutionalCalendarSync
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.error.DomainError
import app.pauta.domain.error.DomainException
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.EventType
import app.pauta.domain.model.RecurrenceEditScope
import app.pauta.domain.rules.StudyScheduleRules
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class StudyRecurrenceAndConflictTest {

    private lateinit var db: PautaDatabase
    private lateinit var repository: RoomPautaRepository
    private lateinit var service: AcademicService
    private lateinit var sync: InstitutionalCalendarSync
    private lateinit var prefsFile: File

    private val fakeTime = object : TimeProvider {
        override fun now(): Instant = Instant.parse("2027-03-01T08:00:00Z")
        override fun today(): LocalDate = LocalDate.of(2027, 3, 1)
        override fun currentTime(): LocalTime = LocalTime.of(8, 0)
        override fun zoneId(): ZoneId = ZoneId.of("America/Sao_Paulo")
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PautaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomPautaRepository(db)
        prefsFile = File.createTempFile("pauta_study_rec", ".preferences_pb")
        val prefs = DataStorePreferencesRepository(PreferenceDataStoreFactory.create { prefsFile })
        sync = InstitutionalCalendarSync(repository, fakeTime)
        service = AcademicService(
            repository = repository,
            preferencesRepository = prefs,
            transactions = RoomTransactionRunner(db),
            time = fakeTime,
            officialTermBoundsLookup = { sync.officialBounds(it) },
        )
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    @Test
    fun expandsWeeklyDatesIncludingWeekends() {
        val dates = StudyScheduleRules.expandWeeklyDates(
            startDate = LocalDate.of(2027, 3, 1), // segunda
            untilDate = LocalDate.of(2027, 3, 14), // domingo
            daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
        )
        assertEquals(
            listOf(
                LocalDate.of(2027, 3, 1),
                LocalDate.of(2027, 3, 6),
                LocalDate.of(2027, 3, 7),
                LocalDate.of(2027, 3, 8),
                LocalDate.of(2027, 3, 13),
                LocalDate.of(2027, 3, 14),
            ),
            dates,
        )
    }

    @Test
    fun createsSeriesDetectsClassAndAssessmentConflictsAndHandlesExceptions() = runTest {
        sync.ensureSynced()
        val courseId = service.createCourse("Direito Constitucional I", "2027.1", workloadHours = 60)
        // Aula toda segunda 08:00-09:50
        service.addClassSchedule(courseId, DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(9, 50), "Sala 06")
        // Prova dia 10/03 (quarta) 14:00-15:40
        service.createEvent(
            type = EventType.ASSESSMENT_EXAM,
            title = "Prova U1",
            date = LocalDate.of(2027, 3, 10),
            startTime = LocalTime.of(14, 0),
            endTime = LocalTime.of(15, 40),
            courseId = courseId,
        )

        // Conflito com aula em 08/03 09:00-10:30
        try {
            service.createStudySchedule(
                title = "Revisão",
                courseId = courseId,
                startDate = LocalDate.of(2027, 3, 8),
                startTime = LocalTime.of(9, 0),
                endTime = LocalTime.of(10, 30),
                location = "Biblioteca",
                repeatWeekly = false,
                daysOfWeek = emptySet(),
                untilDate = null,
            )
            fail("Deveria detectar conflito com aula")
        } catch (e: DomainException) {
            val conflict = e.error as DomainError.Conflict
            assertEquals(1, conflict.conflicts.size)
        }

        // Série nas quartas 14:00-15:00 de 03/03 a 17/03 conflita apenas em 10/03
        try {
            service.createStudySchedule(
                title = "Estudo Quarta",
                courseId = courseId,
                startDate = LocalDate.of(2027, 3, 3),
                startTime = LocalTime.of(14, 0),
                endTime = LocalTime.of(15, 0),
                location = null,
                repeatWeekly = true,
                daysOfWeek = setOf(DayOfWeek.WEDNESDAY),
                untilDate = LocalDate.of(2027, 3, 17),
                skipConflictingDates = false,
            )
            fail("Deveria sinalizar conflito em 10/03")
        } catch (e: DomainException) {
            val conflict = e.error as DomainError.Conflict
            assertEquals(listOf(LocalDate.of(2027, 3, 10)), conflict.conflicts.map { it.date })
        }

        // Com skipConflictingDates = true cria apenas 03/03 e 17/03
        val ids = service.createStudySchedule(
            title = "Estudo Quarta",
            courseId = courseId,
            startDate = LocalDate.of(2027, 3, 3),
            startTime = LocalTime.of(14, 0),
            endTime = LocalTime.of(15, 0),
            location = "Biblioteca",
            repeatWeekly = true,
            daysOfWeek = setOf(DayOfWeek.WEDNESDAY),
            untilDate = LocalDate.of(2027, 3, 17),
            skipConflictingDates = true,
        )
        assertEquals(2, ids.size)

        // Edita só a primeira ocorrência -> marca isRecurrenceException = true sem afetar a segunda
        service.updateStudyEvent(
            eventId = ids[0],
            scope = RecurrenceEditScope.SINGLE_OCCURRENCE,
            title = "Estudo Quarta (Remarcado)",
            courseId = courseId,
            date = LocalDate.of(2027, 3, 3),
            startTime = LocalTime.of(16, 0),
            endTime = LocalTime.of(17, 0),
            location = "Casa",
            status = EventStatus.DONE,
            repeatWeekly = false,
            daysOfWeek = emptySet(),
            untilDate = null,
        )
        val first = repository.getEvent(ids[0])!!
        val second = repository.getEvent(ids[1])!!
        assertTrue(first.isRecurrenceException)
        assertEquals(EventStatus.DONE, first.status)
        assertFalse(second.isRecurrenceException)
        assertEquals("Biblioteca", second.location)
    }

    @Test
    fun noClassConflictOnOfficialHolidayOrOutsideTermBounds() = runTest {
        sync.ensureSynced()
        val courseId = service.createCourse("Direito Civil I", "2027.1", workloadHours = 60)
        // Aula toda quarta 08:00-09:50
        service.addClassSchedule(courseId, DayOfWeek.WEDNESDAY, LocalTime.of(8, 0), LocalTime.of(9, 50), "Sala 12")

        // 21/04/2027 é Tiradentes (suspende aulas) -> deve permitir estudo às 08:00 sem conflito
        val holidayIds = service.createStudySchedule(
            title = "Estudo no feriado",
            courseId = courseId,
            startDate = LocalDate.of(2027, 4, 21),
            startTime = LocalTime.of(8, 0),
            endTime = LocalTime.of(9, 50),
            location = null,
            repeatWeekly = false,
            daysOfWeek = emptySet(),
            untilDate = null,
        )
        assertEquals(1, holidayIds.size)

        // 17/02/2027 é antes do início de 2027.1 (22/02/2027) -> também não deve conflitar com aula
        val preTermIds = service.createStudySchedule(
            title = "Pré-semestre",
            courseId = courseId,
            startDate = LocalDate.of(2027, 2, 17),
            startTime = LocalTime.of(8, 0),
            endTime = LocalTime.of(9, 50),
            location = null,
            repeatWeekly = false,
            daysOfWeek = emptySet(),
            untilDate = null,
        )
        assertEquals(1, preTermIds.size)
    }
}
