package app.pauta.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.error.DomainException
import app.pauta.domain.model.CourseStatus
import app.pauta.domain.model.TermStatus
import app.pauta.domain.rules.CourseClosingDecision
import app.pauta.domain.rules.SemesterClosingRules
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
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class SemesterClosingTest {

    private lateinit var db: PautaDatabase
    private lateinit var repository: RoomPautaRepository
    private lateinit var prefs: DataStorePreferencesRepository
    private lateinit var service: AcademicService
    private lateinit var dataStoreFile: File

    private val fakeTime = object : TimeProvider {
        override fun now(): Instant = Instant.parse("2027-01-02T03:00:00Z")
        override fun today(): LocalDate = LocalDate.of(2027, 1, 2)
        override fun currentTime(): LocalTime = LocalTime.of(0, 0)
        override fun zoneId(): ZoneId = ZoneId.of("America/Sao_Paulo")
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PautaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomPautaRepository(db)
        dataStoreFile = File.createTempFile("pauta_close_prefs", ".preferences_pb")
        prefs = DataStorePreferencesRepository(PreferenceDataStoreFactory.create { dataStoreFile })
        service = AcademicService(repository, prefs, RoomTransactionRunner(db), fakeTime)
    }

    @After
    fun tearDown() {
        db.close()
        dataStoreFile.delete()
    }

    @Test
    fun suggestNextTermCodeHandlesSemestersCorrectly() {
        assertEquals("2027.1", SemesterClosingRules.suggestNextTermCode("2026.2"))
        assertEquals("2027.2", SemesterClosingRules.suggestNextTermCode("2027.1"))
        assertEquals("2028.1", SemesterClosingRules.suggestNextTermCode("2027.2"))
    }

    @Test
    fun closeSemesterConsolidatesGradesUpdatesMcOpensNextTermAndSupportsReopen() = runTest {
        val c1 = service.createCourse("Direito Constitucional I", "2026.2", workloadHours = 60)
        val c2 = service.createCourse("Direito Penal I", "2026.2", workloadHours = 60)
        val term2026_2 = repository.getTermByCode("2026.2")!!

        val summary = service.closeSemester(
            termId = term2026_2.id,
            decisions = listOf(
                CourseClosingDecision(c1, CourseStatus.APPROVED, BigDecimal("10.0")),
                CourseClosingDecision(c2, CourseStatus.APPROVED, BigDecimal("8.0")),
            ),
            openNextTerm = true,
            nextTermCode = "2027.1",
        )

        assertEquals("2026.2", summary.closedTermCode)
        assertEquals("2027.1", summary.nextTermCode)
        assertEquals(2, summary.approvedCount)
        assertEquals(0, summary.failedCount)
        assertEquals(BigDecimal("9.00"), summary.semesterAverage)
        assertEquals(BigDecimal("9.0000"), summary.updatedMc)

        val closedTerm = repository.getTermByCode("2026.2")!!
        assertEquals(TermStatus.COMPLETED, closedTerm.status)

        val nextTerm = repository.getTermByCode("2027.1")
        assertNotNull(nextTerm)
        assertEquals(TermStatus.ACTIVE, nextTerm!!.status)
        assertEquals(nextTerm.id, prefs.getPreferences().activeTermId)

        // Reabrir 2026.2 preserva notas e devolve status ACTIVE
        service.reopenSemester(closedTerm.id)
        assertEquals(TermStatus.ACTIVE, repository.getTerm(closedTerm.id)!!.status)
        assertEquals(closedTerm.id, prefs.getPreferences().activeTermId)
        assertEquals(BigDecimal("10.0"), repository.getCourse(c1)!!.finalGrade)
    }

    @Test
    fun closeSemesterRejectsInProgressStatusAndSameNextTermCode() = runTest {
        val c1 = service.createCourse("História do Direito", "2026.2", workloadHours = 60)
        val term = repository.getTermByCode("2026.2")!!

        try {
            service.closeSemester(
                termId = term.id,
                decisions = listOf(CourseClosingDecision(c1, CourseStatus.IN_PROGRESS, BigDecimal("8.0"))),
                openNextTerm = true,
                nextTermCode = "2027.1",
            )
            fail("Deveria rejeitar disciplina ainda IN_PROGRESS")
        } catch (_: DomainException) {
            assertEquals(TermStatus.ACTIVE, repository.getTerm(term.id)!!.status)
        }

        try {
            service.closeSemester(
                termId = term.id,
                decisions = listOf(CourseClosingDecision(c1, CourseStatus.APPROVED, BigDecimal("8.0"))),
                openNextTerm = true,
                nextTermCode = "2026.2",
            )
            fail("Deveria rejeitar próximo semestre igual ao atual")
        } catch (_: DomainException) {
            assertTrue(repository.getTerm(term.id)!!.status == TermStatus.ACTIVE)
        }
    }
}
