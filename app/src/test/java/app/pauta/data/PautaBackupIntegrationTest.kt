package app.pauta.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.pauta.data.backup.BackupWorkPaths
import app.pauta.data.backup.PautaBackupService
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.backup.BackupError
import app.pauta.domain.backup.BackupException
import app.pauta.domain.model.ThemeMode
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class PautaBackupIntegrationTest {

    private lateinit var tempRoot: File
    private lateinit var db: PautaDatabase
    private lateinit var repository: RoomPautaRepository
    private lateinit var prefsRepository: DataStorePreferencesRepository
    private lateinit var service: AcademicService
    private lateinit var backupService: PautaBackupService

    private val fakeTime = object : TimeProvider {
        override fun now(): Instant = Instant.parse("2027-03-08T12:00:00Z")
        override fun today(): LocalDate = LocalDate.of(2027, 3, 8)
        override fun currentTime(): LocalTime = LocalTime.of(9, 0)
        override fun zoneId(): ZoneId = ZoneId.of("America/Sao_Paulo")
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        tempRoot = Files.createTempDirectory("pauta_backup_test").toFile()
        db = Room.inMemoryDatabaseBuilder(context, PautaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomPautaRepository(db)
        val dsFile = File(tempRoot, "prefs.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create { dsFile }
        prefsRepository = DataStorePreferencesRepository(dataStore)
        val tx = RoomTransactionRunner(db)
        service = AcademicService(repository, prefsRepository, tx, fakeTime)
        backupService = PautaBackupService(
            context = null,
            paths = BackupWorkPaths(tempRoot),
            repository = repository,
            preferencesRepository = prefsRepository,
            transactions = tx,
            time = fakeTime,
            appVersion = "2.0.0",
        )
    }

    @After
    fun tearDown() {
        db.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun bak01_02_exportsValidBackupAndRestoresWithSafetySnapshot() = runTest {
        val cId = service.createCourse("Direito Civil I", "2027.1", workloadHours = 60)
        service.registerAbsence(cId, LocalDate.of(2027, 3, 8), 2)
        prefsRepository.setThemeMode(ThemeMode.DARK)

        val backupFile = File(tempRoot, "pauta-backup.json")
        backupService.exportToFile(backupFile)
        assertTrue(backupFile.isFile)
        assertNotNull(prefsRepository.getPreferences().lastBackupAt)

        // Altera estado local depois do backup
        service.deleteCourse(cId)
        prefsRepository.setThemeMode(ThemeMode.LIGHT)
        assertEquals(0, repository.getCounts().courses)

        // Inspeciona e restaura com backup de segurança
        val prepared = backupService.inspectFromFile(backupFile)
        assertEquals(1, prepared.preview.courseCount)
        assertEquals(1, prepared.preview.absenceCount)

        val outcome = backupService.restorePrepared(prepared.token, createSafetyBackupFirst = true)
        assertTrue(outcome.safetyBackupPreserved)
        assertEquals(1, repository.getCounts().courses)
        assertEquals(1, repository.getCounts().absences)
        assertEquals(ThemeMode.DARK, prefsRepository.getPreferences().themeMode)
    }

    @Test
    fun bak03_rejectsCorruptedOrWrongAppBackupWithoutChangingData() = runTest {
        service.createCourse("Direito Penal I", "2027.1", workloadHours = 60)

        val invalidFile = File(tempRoot, "miolo-backup.json")
        invalidFile.writeText("""{"format":"miolo-backup","appId":"app.miolo"}""", Charsets.UTF_8)

        try {
            backupService.inspectFromFile(invalidFile)
            fail("Deveria rejeitar backup incompatível")
        } catch (e: BackupException) {
            assertEquals(BackupError.InvalidFormat, e.error)
        }
        assertEquals(1, repository.getCounts().courses)

        // Corrupção após exportação -> falha de SHA-256
        val realBackup = File(tempRoot, "real.json")
        backupService.exportToFile(realBackup)
        val tampered = realBackup.readText(Charsets.UTF_8).replace("Direito Penal I", "Alterado")
        realBackup.writeText(tampered, Charsets.UTF_8)

        try {
            backupService.inspectFromFile(realBackup)
            fail("Deveria rejeitar checksum corrompido")
        } catch (e: BackupException) {
            assertEquals(BackupError.CorruptedChecksum, e.error)
        }
        assertEquals(1, repository.getCounts().courses)
    }
}
