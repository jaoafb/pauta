package app.pauta.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.pauta.data.backup.BackupWorkPaths
import app.pauta.data.backup.PautaBackupService
import app.pauta.data.institutional.InstitutionalCalendarSync
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.backup.Sha256
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.EventStatus
import app.pauta.domain.model.RecurrenceEditScope
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class DatabaseMigrationAndBackupCompatTest {

    private lateinit var tempRoot: File
    private lateinit var dbFile: File
    private lateinit var db: PautaDatabase
    private lateinit var repository: RoomPautaRepository
    private lateinit var backupService: PautaBackupService
    private lateinit var service: AcademicService
    private lateinit var sync: InstitutionalCalendarSync

    private val fakeTime = object : TimeProvider {
        override fun now(): Instant = Instant.parse("2027-03-01T12:00:00Z")
        override fun today(): LocalDate = LocalDate.of(2027, 3, 1)
        override fun currentTime(): LocalTime = LocalTime.of(9, 0)
        override fun zoneId(): ZoneId = ZoneId.of("America/Sao_Paulo")
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        tempRoot = Files.createTempDirectory("pauta_mig_test").toFile()
        dbFile = File(tempRoot, "migration_test.db")
        db = Room.inMemoryDatabaseBuilder(context, PautaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomPautaRepository(db)
        val ds = PreferenceDataStoreFactory.create { File(tempRoot, "prefs.preferences_pb") }
        val prefs = DataStorePreferencesRepository(ds)
        val tx = RoomTransactionRunner(db)
        sync = InstitutionalCalendarSync(repository, fakeTime)
        service = AcademicService(repository, prefs, tx, fakeTime) { sync.officialBounds(it) }
        backupService = PautaBackupService(
            context = null,
            paths = BackupWorkPaths(tempRoot),
            repository = repository,
            preferencesRepository = prefs,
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
    fun migratesV1SqliteToV3PreservingAllRows() = runTest {
        // Cria um banco SQLite exatamente no schema v1 com dados reais
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            "CREATE TABLE academic_terms (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, code TEXT NOT NULL, start_date TEXT, end_date TEXT, status TEXT NOT NULL, origin TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)",
        )
        sqlite.execSQL("CREATE UNIQUE INDEX index_academic_terms_code ON academic_terms (code)")
        sqlite.execSQL(
            "CREATE TABLE course_offerings (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, term_id INTEGER NOT NULL, name TEXT NOT NULL, code TEXT, class_group TEXT, workload_hours INTEGER, custom_absence_limit INTEGER, professor_name TEXT, professor_email TEXT, perceived_difficulty INTEGER, status TEXT NOT NULL, final_grade TEXT, origin TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, FOREIGN KEY(term_id) REFERENCES academic_terms(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        sqlite.execSQL("CREATE INDEX index_course_offerings_term_id ON course_offerings (term_id)")
        sqlite.execSQL(
            "CREATE TABLE grade_units (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, course_id INTEGER NOT NULL, unit_number INTEGER NOT NULL, label TEXT NOT NULL, weight TEXT, score TEXT, origin TEXT NOT NULL, updated_at INTEGER NOT NULL, FOREIGN KEY(course_id) REFERENCES course_offerings(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        sqlite.execSQL("CREATE INDEX index_grade_units_course_id ON grade_units (course_id)")
        sqlite.execSQL("CREATE UNIQUE INDEX index_grade_units_course_id_unit_number ON grade_units (course_id, unit_number)")
        sqlite.execSQL(
            "CREATE TABLE class_schedules (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, course_id INTEGER NOT NULL, day_of_week INTEGER NOT NULL, start_time TEXT NOT NULL, end_time TEXT NOT NULL, location TEXT, origin TEXT NOT NULL, FOREIGN KEY(course_id) REFERENCES course_offerings(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        sqlite.execSQL("CREATE INDEX index_class_schedules_course_id ON class_schedules (course_id)")
        sqlite.execSQL(
            "CREATE TABLE absence_records (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, course_id INTEGER NOT NULL, date TEXT NOT NULL, hours_count INTEGER NOT NULL, unit_label TEXT NOT NULL, note TEXT, origin TEXT NOT NULL, created_at INTEGER NOT NULL, FOREIGN KEY(course_id) REFERENCES course_offerings(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        sqlite.execSQL("CREATE INDEX index_absence_records_course_id ON absence_records (course_id)")
        sqlite.execSQL("CREATE INDEX index_absence_records_date ON absence_records (date)")
        sqlite.execSQL(
            "CREATE TABLE academic_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, course_id INTEGER, unit_number INTEGER, type TEXT NOT NULL, title TEXT NOT NULL, date TEXT NOT NULL, end_date TEXT, is_all_day INTEGER NOT NULL, start_time TEXT, end_time TEXT, location TEXT, description TEXT, status TEXT NOT NULL, origin TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, FOREIGN KEY(course_id) REFERENCES course_offerings(id) ON UPDATE NO ACTION ON DELETE SET NULL)",
        )
        sqlite.execSQL("CREATE INDEX index_academic_events_course_id ON academic_events (course_id)")
        sqlite.execSQL("CREATE INDEX index_academic_events_date ON academic_events (date)")
        sqlite.execSQL(
            "CREATE TABLE indicator_snapshots (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, term_code TEXT NOT NULL, reference_date TEXT NOT NULL, type TEXT NOT NULL, value TEXT NOT NULL, is_official INTEGER NOT NULL, origin TEXT NOT NULL)",
        )
        sqlite.execSQL("CREATE INDEX index_indicator_snapshots_type_term_code ON indicator_snapshots (type, term_code)")

        sqlite.execSQL("INSERT INTO academic_terms VALUES (1,'2027.1',NULL,NULL,'ACTIVE','MANUAL',1700000000000,1700000000000)")
        sqlite.execSQL("INSERT INTO course_offerings VALUES (1,1,'Direito Civil I',NULL,NULL,60,NULL,NULL,NULL,NULL,'IN_PROGRESS',NULL,'MANUAL',1700000000000,1700000000000)")
        sqlite.execSQL("INSERT INTO academic_events VALUES (1,1,1,'ASSESSMENT_EXAM','Prova 1','2027-03-18',NULL,0,'08:00','09:40','Sala 06',NULL,'PLANNED','MANUAL',1700000000000,1700000000000)")
        sqlite.version = 1
        sqlite.close()

        // Abre pelo Room v3 com MIGRATION_1_2 + MIGRATION_2_3 (valida schema automaticamente)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val migrated = Room.databaseBuilder(context, PautaDatabase::class.java, dbFile.absolutePath)
            .addMigrations(PautaDatabase.MIGRATION_1_2, PautaDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(3, migrated.openHelper.readableDatabase.version)
            assertEquals(1, migrated.termDao().count())
            assertEquals(1, migrated.courseDao().count())
            assertEquals(0, migrated.classOverrideDao().getAll().size)
            val ev = migrated.eventDao().getById(1L)!!
            assertEquals("Prova 1", ev.title)
            assertFalse(ev.isRecurrenceException)
            assertEquals(null, ev.recurrenceGroupId)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun restoresLegacyV1AndV2BackupsAndRoundTripsV3ClassOverrides() = runTest {
        sync.ensureSynced()

        // 1. Payload canônico v1 (sem recurrence* nem classOverrides)
        val v1PayloadCanonical = """{"terms":[{"id":1,"code":"2027.1","startDate":null,"endDate":null,"status":"ACTIVE","origin":"MANUAL","createdAtEpochMs":1700000000000,"updatedAtEpochMs":1700000000000}],"courses":[{"id":1,"termId":1,"name":"Direito Penal I","code":null,"classGroup":null,"workloadHours":60,"customAbsenceLimit":null,"professorName":null,"professorEmail":null,"perceivedDifficulty":null,"status":"IN_PROGRESS","finalGrade":null,"origin":"MANUAL","createdAtEpochMs":1700000000000,"updatedAtEpochMs":1700000000000}],"gradeUnits":[],"schedules":[],"absences":[],"events":[{"id":1,"courseId":1,"unitNumber":1,"type":"ASSESSMENT_EXAM","title":"Prova Legada","date":"2027-03-18","endDate":null,"isAllDay":false,"startTime":"08:00","endTime":"09:40","location":"Sala 02","description":null,"status":"PLANNED","origin":"MANUAL","createdAtEpochMs":1700000000000,"updatedAtEpochMs":1700000000000}],"indicators":[],"preferences":{"themeMode":"DARK","studySuggestionsEnabled":true,"activeTermId":1}}"""
        val v1Hash = Sha256.hex(v1PayloadCanonical.toByteArray(Charsets.UTF_8))
        val v1File = File(tempRoot, "legacy-v1.json")
        v1File.writeText(
            """{"format":"pauta-backup","appId":"app.pauta","schemaVersion":1,"appVersion":"2.0.0","createdAtIso":"2027-03-01T12:00:00Z","counts":{"terms":1,"courses":1,"gradeUnits":0,"schedules":0,"absences":0,"events":1,"indicators":0},"payloadSha256":"$v1Hash","payload":$v1PayloadCanonical}""",
            Charsets.UTF_8,
        )

        val prepV1 = backupService.inspectFromFile(v1File)
        assertEquals(1, prepV1.preview.schemaVersion)
        backupService.restorePrepared(prepV1.token, createSafetyBackupFirst = false)
        assertEquals("Direito Penal I", repository.getCourse(1L)!!.name)
        assertEquals("Prova Legada", repository.getEvent(1L)!!.title)
        assertTrue(repository.getInstitutionalEvents().isNotEmpty())

        // 2. Payload canônico v2 (com recurrence*, sem classOverrides)
        val v2PayloadCanonical = """{"terms":[{"id":1,"code":"2027.1","startDate":null,"endDate":null,"status":"ACTIVE","origin":"MANUAL","createdAtEpochMs":1700000000000,"updatedAtEpochMs":1700000000000}],"courses":[{"id":1,"termId":1,"name":"Direito Penal I","code":null,"classGroup":null,"workloadHours":60,"customAbsenceLimit":null,"professorName":null,"professorEmail":null,"perceivedDifficulty":null,"status":"IN_PROGRESS","finalGrade":null,"origin":"MANUAL","createdAtEpochMs":1700000000000,"updatedAtEpochMs":1700000000000}],"gradeUnits":[],"schedules":[],"absences":[],"events":[{"id":1,"courseId":1,"unitNumber":null,"type":"STUDY","title":"Revisão V2","date":"2027-03-02","endDate":null,"isAllDay":false,"startTime":"16:00","endTime":"17:00","location":"Biblioteca","description":null,"status":"PLANNED","origin":"MANUAL","createdAtEpochMs":1700000000000,"updatedAtEpochMs":1700000000000,"recurrenceGroupId":"grp-1","recurrenceDaysMask":"2","recurrenceUntil":"2027-03-16","isRecurrenceException":true}],"indicators":[],"preferences":{"themeMode":"LIGHT","studySuggestionsEnabled":true,"activeTermId":1}}"""
        val v2Hash = Sha256.hex(v2PayloadCanonical.toByteArray(Charsets.UTF_8))
        val v2File = File(tempRoot, "legacy-v2.json")
        v2File.writeText(
            """{"format":"pauta-backup","appId":"app.pauta","schemaVersion":2,"appVersion":"2.0.0","createdAtIso":"2027-03-01T12:00:00Z","counts":{"terms":1,"courses":1,"gradeUnits":0,"schedules":0,"absences":0,"events":1,"indicators":0},"payloadSha256":"$v2Hash","payload":$v2PayloadCanonical}""",
            Charsets.UTF_8,
        )

        val prepV2 = backupService.inspectFromFile(v2File)
        assertEquals(2, prepV2.preview.schemaVersion)
        backupService.restorePrepared(prepV2.token, createSafetyBackupFirst = false)
        assertEquals("Revisão V2", repository.getEvent(1L)!!.title)
        assertTrue(repository.getEvent(1L)!!.isRecurrenceException)
        assertTrue(repository.getAllClassOverrides().isEmpty())
        assertTrue(repository.getInstitutionalEvents().isNotEmpty())

        // 3. Adiciona série recorrente + aula de reposição (override) e valida round-trip v3
        val ids = service.createStudySchedule(
            title = "Revisão Penal",
            courseId = 1L,
            startDate = LocalDate.of(2027, 3, 2),
            startTime = LocalTime.of(18, 0),
            endTime = LocalTime.of(19, 0),
            location = "Biblioteca",
            repeatWeekly = true,
            daysOfWeek = setOf(DayOfWeek.TUESDAY),
            untilDate = LocalDate.of(2027, 3, 16),
        )
        service.updateStudyEvent(
            eventId = ids[0],
            scope = RecurrenceEditScope.SINGLE_OCCURRENCE,
            title = "Revisão Penal (Exceção)",
            courseId = 1L,
            date = LocalDate.of(2027, 3, 2),
            startTime = LocalTime.of(19, 0),
            endTime = LocalTime.of(20, 0),
            location = "Casa",
            status = EventStatus.DONE,
            repeatWeekly = false,
            daysOfWeek = emptySet(),
            untilDate = null,
        )
        val makeupId = service.createMakeupClass(
            courseId = 1L,
            date = LocalDate.of(2027, 3, 13),
            startTime = LocalTime.of(9, 0),
            endTime = LocalTime.of(11, 0),
            location = "Auditório",
            note = "Reposição de sábado",
        )

        val v3File = File(tempRoot, "backup-v3.json")
        backupService.exportToFile(v3File)
        service.deleteStudyEvent(ids[0], RecurrenceEditScope.ENTIRE_SERIES)
        service.deleteClassOverrideReturningSnapshot(makeupId)
        assertTrue(repository.getAllClassOverrides().isEmpty())

        val prepV3 = backupService.inspectFromFile(v3File)
        assertEquals(3, prepV3.preview.schemaVersion)
        backupService.restorePrepared(prepV3.token, createSafetyBackupFirst = true)

        val restoredExc = repository.getEvent(ids[0])!!
        assertTrue(restoredExc.isRecurrenceException)
        assertEquals("Revisão Penal (Exceção)", restoredExc.title)
        assertEquals(EventStatus.DONE, restoredExc.status)

        val restoredOverrides = repository.getAllClassOverrides()
        assertEquals(1, restoredOverrides.size)
        assertEquals(ClassOverrideType.MAKEUP, restoredOverrides.single().type)
        assertEquals("Auditório", restoredOverrides.single().location)
        assertTrue(repository.getInstitutionalEvents().isNotEmpty())
    }
}
