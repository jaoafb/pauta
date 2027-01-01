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
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.WeeklyTimetableEntry
import app.pauta.domain.rules.AgendaResolver
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class ClassSessionOverrideTest {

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
        dataStoreFile = File.createTempFile("pauta_override_prefs", ".preferences_pb")
        val prefs = DataStorePreferencesRepository(PreferenceDataStoreFactory.create { dataStoreFile })
        service = AcademicService(repository, prefs, RoomTransactionRunner(db), fakeTime)
    }

    @After
    fun tearDown() {
        db.close()
        dataStoreFile.delete()
    }

    @Test
    fun cancelModifyRescheduleAndMakeupPreserveRecurringScheduleAndUpdateAgendaAndConflicts() = runTest {
        val courseId = service.createCourse("Direito Administrativo", "2027.1", workloadHours = 60)
        val scheduleIds = service.addClassSchedules(
            courseId = courseId,
            daysOfWeek = setOf(DayOfWeek.MONDAY),
            startTime = LocalTime.of(8, 0),
            endTime = LocalTime.of(9, 40),
            location = "Sala 04",
        )
        val monScheduleId = scheduleIds.single()
        val monday1 = LocalDate.of(2027, 3, 8)
        val monday2 = LocalDate.of(2027, 3, 15)
        val tuesday = LocalDate.of(2027, 3, 9)
        val saturday = LocalDate.of(2027, 3, 13)

        // 1. Cancela apenas 08/03
        val cancelId = service.cancelClassOccurrence(courseId, monScheduleId, monday1, "Falta do docente")
        val recurring = repository.getAllSchedules()
        assertEquals(1, recurring.size)
        assertEquals(DayOfWeek.MONDAY, recurring.single().dayOfWeek)
        assertEquals(LocalTime.of(8, 0), recurring.single().startTime)

        val homeCanceled = AgendaResolver.buildHomeAgenda(
            today = monday1,
            currentTime = LocalTime.of(7, 30),
            activeTermCode = "2027.1",
            activeTermCourses = repository.getAllCourses(),
            schedules = recurring,
            events = repository.getAllEvents(),
            classOverrides = repository.getAllClassOverrides(),
        )
        assertNull(homeCanceled.nextClass)

        // Semana seguinte (15/03) permanece intacta
        val nextWeekItems = AgendaResolver.buildDayItems(
            date = monday2,
            activeTermCourses = repository.getAllCourses(),
            schedules = recurring,
            events = repository.getAllEvents(),
            classOverrides = repository.getAllClassOverrides(),
        )
        assertEquals(1, nextWeekItems.count { it.kind == AgendaItemKind.CLASS })

        // Estudo no horário da aula cancelada em 08/03 NÃO deve gerar conflito
        val studyOnCanceled = service.createStudySchedule(
            title = "Revisão livre",
            courseId = courseId,
            startDate = monday1,
            startTime = LocalTime.of(8, 30),
            endTime = LocalTime.of(9, 30),
            location = null,
            repeatWeekly = false,
            daysOfWeek = emptySet(),
            untilDate = null,
        )
        assertEquals(1, studyOnCanceled.size)

        // 2. Desfazer cancelamento (delete + restore snapshot)
        val snapshot = service.deleteClassOverrideReturningSnapshot(cancelId)
        assertNotNull(snapshot)
        service.restoreClassOverride(snapshot!!)
        assertEquals(1, repository.getAllClassOverrides().count { it.type == ClassOverrideType.CANCELED })

        // 3. Modifica horário/local em 15/03 sem mexer no recorrente
        val modId = service.modifyClassOccurrence(
            courseId = courseId,
            scheduleId = monScheduleId,
            originalDate = monday2,
            newDate = monday2,
            startTime = LocalTime.of(10, 0),
            endTime = LocalTime.of(11, 40),
            location = "Auditório",
            note = "Troca de sala",
        )
        val modDay = AgendaResolver.buildDayItems(
            date = monday2,
            activeTermCourses = repository.getAllCourses(),
            schedules = recurring,
            events = repository.getAllEvents(),
            classOverrides = repository.getAllClassOverrides(),
        ).single { it.kind == AgendaItemKind.CLASS }
        assertEquals(LocalTime.of(10, 0), modDay.startTime)
        assertEquals("Auditório", modDay.location)
        assertEquals(ClassOverrideType.MODIFIED, modDay.classOverrideType)

        // 4. Remarca de segunda (15/03) para terça (09/03) via updateClassOverride
        service.updateClassOverride(
            overrideId = modId,
            newDate = tuesday,
            startTime = LocalTime.of(14, 0),
            endTime = LocalTime.of(15, 40),
            location = "Sala 09",
            note = "Remarcada",
        )
        assertTrue(
            AgendaResolver.buildDayItems(
                date = monday2,
                activeTermCourses = repository.getAllCourses(),
                schedules = recurring,
                events = repository.getAllEvents(),
                classOverrides = repository.getAllClassOverrides(),
            ).none { it.kind == AgendaItemKind.CLASS },
        )
        val tuesdayClass = AgendaResolver.buildDayItems(
            date = tuesday,
            activeTermCourses = repository.getAllCourses(),
            schedules = recurring,
            events = repository.getAllEvents(),
            classOverrides = repository.getAllClassOverrides(),
        ).single { it.kind == AgendaItemKind.CLASS }
        assertEquals(ClassOverrideType.RESCHEDULED, tuesdayClass.classOverrideType)
        assertEquals(LocalTime.of(14, 0), tuesdayClass.startTime)

        // 5. Reposição no sábado (fim de semana) aparece na Grade e dispara conflito com estudo
        service.createMakeupClass(
            courseId = courseId,
            date = saturday,
            startTime = LocalTime.of(9, 0),
            endTime = LocalTime.of(11, 0),
            location = "Laboratório",
            note = "Reposição de feriado",
        )
        val weekGrid = AgendaResolver.buildWeeklyClassGrid(
            weekAnchor = monday1,
            activeTermCourses = repository.getAllCourses(),
            schedules = recurring,
            classOverrides = repository.getAllClassOverrides(),
        )
        val satDay = weekGrid.firstOrNull { it.date == saturday }
        assertNotNull(satDay)
        val satSlot = satDay!!.entries.filterIsInstance<WeeklyTimetableEntry.ClassSlot>().single()
        assertEquals(ClassOverrideType.MAKEUP, satSlot.overrideType)

        try {
            service.createStudySchedule(
                title = "Estudo conflitante sábado",
                courseId = courseId,
                startDate = saturday,
                startTime = LocalTime.of(9, 30),
                endTime = LocalTime.of(10, 30),
                location = null,
                repeatWeekly = false,
                daysOfWeek = emptySet(),
                untilDate = null,
            )
            fail("Deveria detectar conflito com aula de reposição no sábado")
        } catch (e: DomainException) {
            assertTrue(e.error is DomainError.Conflict)
        }

        // Horário recorrente permanece intacto após todas as operações
        val finalRecurring = repository.getAllSchedules().single()
        assertEquals(DayOfWeek.MONDAY, finalRecurring.dayOfWeek)
        assertEquals(LocalTime.of(8, 0), finalRecurring.startTime)
        assertEquals("Sala 04", finalRecurring.location)
    }
}
