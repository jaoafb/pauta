package app.pauta.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.model.EventType
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class AbsenceAndAssessmentEditTest {

    private lateinit var db: PautaDatabase
    private lateinit var repository: RoomPautaRepository
    private lateinit var service: AcademicService
    private lateinit var prefsFile: File

    private val fakeTime = object : TimeProvider {
        override fun now(): Instant = Instant.parse("2027-03-08T10:00:00Z")
        override fun today(): LocalDate = LocalDate.of(2027, 3, 8)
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
        prefsFile = File.createTempFile("pauta_abs_edit", ".preferences_pb")
        val prefs = DataStorePreferencesRepository(PreferenceDataStoreFactory.create { prefsFile })
        service = AcademicService(repository, prefs, RoomTransactionRunner(db), fakeTime)
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    @Test
    fun editsAndDeletesAbsenceWithExactUndoSnapshot() = runTest {
        val courseId = service.createCourse("Direito Civil I", "2027.1", workloadHours = 60)
        val absId = service.registerAbsence(courseId, LocalDate.of(2027, 3, 8), 2, note = "Atraso")

        val previous = service.updateAbsence(absId, LocalDate.of(2027, 3, 10), 4, note = "Consulta")
        assertEquals(2, previous.hoursCount)
        val updated = repository.getAbsence(absId)!!
        assertEquals(LocalDate.of(2027, 3, 10), updated.date)
        assertEquals(4, updated.hoursCount)
        assertEquals("Consulta", updated.note)

        val att = AcademicCalculator.calculateAttendance(60, null, repository.observeAbsences(courseId).first())
        assertEquals(11, att.remainingHours)

        val deleted = service.deleteAbsenceReturningSnapshot(absId)!!
        assertNull(repository.getAbsence(absId))

        // Restaura exatamente o snapshot
        service.restoreAbsence(deleted)
        val restored = repository.getAbsence(absId)!!
        assertEquals(4, restored.hoursCount)
        assertEquals("Consulta", restored.note)
    }

    @Test
    fun editsAssessmentAndUpdatesWeightWithoutDroppingScore() = runTest {
        val courseId = service.createCourse("Direito Penal I", "2027.1", workloadHours = 60)
        val unit = repository.observeGradeUnits(courseId).first().first()
        service.updateGradeUnit(unit.id, "8,5", "2")
        val savedUnit = repository.getGradeUnit(unit.id)!!
        assertEquals(BigDecimal("8.5"), savedUnit.score)
        assertEquals(BigDecimal("2"), savedUnit.weight)

        val evId = service.createEvent(
            type = EventType.ASSESSMENT_EXAM,
            title = "Prova U1",
            date = LocalDate.of(2027, 3, 18),
            startTime = LocalTime.of(8, 0),
            endTime = LocalTime.of(9, 40),
            courseId = courseId,
            unitNumber = 1,
        )
        service.updateEvent(
            eventId = evId,
            type = EventType.ASSESSMENT_WORK,
            title = "Seminário U1",
            date = LocalDate.of(2027, 3, 25),
            isAllDay = false,
            startTime = LocalTime.of(10, 0),
            endTime = LocalTime.of(11, 40),
            location = "Sala 12",
            description = "Apresentação em dupla",
            courseId = courseId,
            unitNumber = 1,
        )
        val updated = repository.getEvent(evId)!!
        assertEquals(EventType.ASSESSMENT_WORK, updated.type)
        assertEquals("Seminário U1", updated.title)
        assertEquals(LocalDate.of(2027, 3, 25), updated.date)
        assertEquals(LocalTime.of(10, 0), updated.startTime)
        assertEquals("Sala 12", updated.location)

        val snapshot = service.deleteEventReturningSnapshot(evId)!!
        assertNull(repository.getEvent(evId))
        service.restoreEvent(snapshot)
        assertEquals("Seminário U1", repository.getEvent(evId)!!.title)
    }
}
