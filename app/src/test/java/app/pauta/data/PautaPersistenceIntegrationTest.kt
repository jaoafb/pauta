package app.pauta.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.model.ThemeMode
import app.pauta.domain.rules.AcademicCalculator
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
class PautaPersistenceIntegrationTest {

    private lateinit var db: PautaDatabase
    private lateinit var repository: RoomPautaRepository
    private lateinit var prefsRepository: DataStorePreferencesRepository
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
        dataStoreFile = File.createTempFile("pauta_test_prefs", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create { dataStoreFile }
        prefsRepository = DataStorePreferencesRepository(dataStore)
        service = AcademicService(repository, prefsRepository, RoomTransactionRunner(db), fakeTime)
    }

    @After
    fun tearDown() {
        db.close()
        dataStoreFile.delete()
    }

    @Test
    fun disc01_02_gradesAndAbsenceUndoPersistAccurately() = runTest {
        // DISC-01: cadastro sem carga horária
        val courseId = service.createCourse(name = "Direito Constitucional I", termCode = "2027.1", workloadHours = null)
        val created = repository.getCourse(courseId)!!
        assertNull(created.workloadHours)
        assertEquals(3, repository.observeGradeUnits(courseId).first().size)

        // Atualiza carga horária e registra notas
        service.updateCourseMetadata(courseId, created.name, workloadHours = 60, customAbsenceLimit = null, professorName = "Prof.ª Ana", professorEmail = "ana@exemplo.edu.br")
        val units = repository.observeGradeUnits(courseId).first()
        service.updateGradeUnit(units[0].id, "8,7")
        service.updateGradeUnit(units[1].id, "0")
        val afterGrades = repository.observeGradeUnits(courseId).first()
        assertEquals(BigDecimal("8.7"), afterGrades[0].score)
        assertEquals(BigDecimal("0.0"), afterGrades[1].score)
        assertNull(afterGrades[2].score)

        // Remove nota (volta para null, diferente de 0)
        service.clearGradeUnit(units[1].id)
        assertNull(repository.getGradeUnit(units[1].id)!!.score)

        // Registra falta e desfaz por ID exato
        val absId1 = service.registerAbsence(courseId, LocalDate.of(2027, 3, 8), 2)
        val absId2 = service.registerAbsence(courseId, LocalDate.of(2027, 3, 9), 1)
        val beforeUndo = AcademicCalculator.calculateAttendance(60, null, repository.observeAbsences(courseId).first())
        assertEquals(12, beforeUndo.remainingHours)

        service.deleteAbsenceById(absId2)
        val afterUndo = AcademicCalculator.calculateAttendance(60, null, repository.observeAbsences(courseId).first())
        assertEquals(13, afterUndo.remainingHours)
        assertTrue(repository.getAbsence(absId1) != null)
        assertNull(repository.getAbsence(absId2))

        // DISC-02: reoferta em outro semestre não mescla notas
        val secondOfferingId = service.createCourse(name = "Direito Constitucional I", termCode = "2027.2", workloadHours = 60)
        assertTrue(secondOfferingId != courseId)
        assertTrue(repository.observeGradeUnits(secondOfferingId).first().all { it.score == null })
    }

    @Test
    fun nav02_persistsThemeModePreference() = runTest {
        prefsRepository.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, prefsRepository.getPreferences().themeMode)

        prefsRepository.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, prefsRepository.getPreferences().themeMode)
    }
}
