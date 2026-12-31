package app.pauta.motion

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.model.EventType
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class PautaMotionRegressionTest {

    private lateinit var db: PautaDatabase
    private lateinit var repository: RoomPautaRepository
    private lateinit var service: AcademicService
    private lateinit var dataStoreFile: File

    private val fakeTime = object : TimeProvider {
        override fun now(): Instant = Instant.parse("2027-03-08T10:00:00Z")
        override fun today(): LocalDate = LocalDate.of(2027, 3, 8)
        override fun currentTime(): LocalTime = LocalTime.of(7, 35)
        override fun zoneId(): ZoneId = ZoneId.of("America/Sao_Paulo")
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PautaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomPautaRepository(db)
        dataStoreFile = File.createTempFile("pauta_motion_prefs", ".preferences_pb")
        val prefs = DataStorePreferencesRepository(PreferenceDataStoreFactory.create { dataStoreFile })
        service = AcademicService(repository, prefs, RoomTransactionRunner(db), fakeTime)
    }

    @After
    fun tearDown() {
        db.close()
        dataStoreFile.delete()
    }

    @Test
    fun databaseVersionRemainsV1AndSingleWriteUndoIntegrityPreserved() = runTest {
        assertEquals(1, db.openHelper.readableDatabase.version)

        val courseId = service.createCourse("Direito Constitucional I", "2027.1", workloadHours = 60)
        val absenceId = service.registerAbsence(courseId, LocalDate.of(2027, 3, 8), 2)
        val eventId = service.createEvent(
            type = EventType.ASSESSMENT_EXAM,
            title = "Prova · Unidade 1",
            date = LocalDate.of(2027, 3, 18),
            courseId = courseId,
        )

        assertEquals(1, repository.getCounts().courses)
        assertEquals(1, repository.getCounts().absences)
        assertEquals(1, repository.getCounts().events)

        service.deleteAbsenceById(absenceId)
        assertEquals(0, repository.getCounts().absences)
        assertEquals(1, repository.getCounts().events)

        service.deleteEvent(eventId)
        assertEquals(0, repository.getCounts().events)
    }
}
