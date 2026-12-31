package app.pauta.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.pauta.data.institutional.InstitutionalCalendarSync
import app.pauta.data.institutional.UfrnCalendarCatalogLoader
import app.pauta.data.local.PautaDatabase
import app.pauta.data.preferences.DataStorePreferencesRepository
import app.pauta.data.repository.RoomPautaRepository
import app.pauta.data.repository.RoomTransactionRunner
import app.pauta.domain.model.AgendaItemKind
import app.pauta.domain.model.UfrnCampus
import app.pauta.domain.rules.AgendaResolver
import app.pauta.domain.rules.StudyScheduleRules
import app.pauta.domain.service.AcademicService
import app.pauta.domain.time.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
class InstitutionalCalendarTest {

    private lateinit var db: PautaDatabase
    private lateinit var repository: RoomPautaRepository
    private lateinit var service: AcademicService
    private lateinit var sync: InstitutionalCalendarSync
    private lateinit var prefsFile: File

    private val fakeTime = object : TimeProvider {
        override fun now(): Instant = Instant.parse("2027-01-10T12:00:00Z")
        override fun today(): LocalDate = LocalDate.of(2027, 1, 10)
        override fun currentTime(): LocalTime = LocalTime.of(9, 0)
        override fun zoneId(): ZoneId = ZoneId.of("America/Sao_Paulo")
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PautaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomPautaRepository(db)
        prefsFile = File.createTempFile("pauta_inst_cal", ".preferences_pb")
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
    fun loadsOfficial2027CatalogAndSyncsOfflineWithMetadata() = runTest {
        val catalog = UfrnCalendarCatalogLoader.loadBundledCatalog()
        assertEquals("2027.1-2027.2-r1", catalog.meta.calendarVersion)
        assertTrue(catalog.meta.sourceResolution.contains("110/2026-CONSEPE"))
        assertTrue(catalog.meta.sourcePublication.contains("209/2026"))

        val bounds20271 = catalog.termBoundsByCode["2027.1"]!!
        assertEquals(LocalDate.of(2027, 2, 22), bounds20271.startDate)
        assertEquals(LocalDate.of(2027, 7, 10), bounds20271.endDate)

        sync.ensureSynced()
        val storedMeta = repository.getInstitutionalMeta()
        assertNotNull(storedMeta)
        assertEquals(UfrnCampus.NATAL, storedMeta!!.campus)
        assertTrue(repository.getInstitutionalEvents().size >= 30)

        // Preserva campus ao sincronizar novamente
        service.updateInstitutionalCampus(UfrnCampus.CAICO)
        sync.ensureSynced()
        assertEquals(UfrnCampus.CAICO, repository.getInstitutionalMeta()!!.campus)
    }

    @Test
    fun filtersMunicipalHolidaysByCampusAndBoundsClassSchedules() = runTest {
        sync.ensureSynced()
        val courseId = service.createCourse("Direito Civil I", "2027.1", workloadHours = 60)
        service.addClassSchedule(courseId, DayOfWeek.WEDNESDAY, LocalTime.of(8, 0), LocalTime.of(9, 50), "Sala 12")

        val term = repository.getTermByCode("2027.1")!!
        assertEquals(LocalDate.of(2027, 2, 22), term.startDate)
        assertEquals(LocalDate.of(2027, 7, 10), term.endDate)

        val course = repository.getCourse(courseId)!!
        val schedules = repository.getAllSchedules()
        val allInst = repository.getInstitutionalEvents()

        val natalEvents = StudyScheduleRules.filterInstitutionalEventsForCampus(allInst, UfrnCampus.NATAL)
        val caicoEvents = StudyScheduleRules.filterInstitutionalEventsForCampus(allInst, UfrnCampus.CAICO)
        assertTrue(natalEvents.any { it.title.contains("Santos Reis") })
        assertFalse(caicoEvents.any { it.title.contains("Santos Reis") })

        // Antes do início (17/02) -> sem aula
        val preItems = AgendaResolver.buildDayItems(
            date = LocalDate.of(2027, 2, 17),
            activeTermCourses = listOf(course),
            schedules = schedules,
            events = emptyList(),
            activeTerm = term,
            institutionalEvents = natalEvents,
        )
        assertTrue(preItems.none { it.kind == AgendaItemKind.CLASS })

        // Dia de aula normal (24/02) -> com aula
        val normalItems = AgendaResolver.buildDayItems(
            date = LocalDate.of(2027, 2, 24),
            activeTermCourses = listOf(course),
            schedules = schedules,
            events = emptyList(),
            activeTerm = term,
            institutionalEvents = natalEvents,
        )
        assertTrue(normalItems.any { it.kind == AgendaItemKind.CLASS })

        // Feriado nacional Tiradentes (21/04, quarta) -> aula suspensa e evento institucional visível
        val holidayItems = AgendaResolver.buildDayItems(
            date = LocalDate.of(2027, 4, 21),
            activeTermCourses = listOf(course),
            schedules = schedules,
            events = emptyList(),
            activeTerm = term,
            institutionalEvents = natalEvents,
        )
        assertTrue(holidayItems.none { it.kind == AgendaItemKind.CLASS })
        assertTrue(holidayItems.any { it.kind == AgendaItemKind.INSTITUTIONAL && it.title.contains("Tiradentes") })

        // Recesso julho -> sem aulas a partir de 13/07
        val julyGrid = AgendaResolver.buildMonthGrid(
            month = YearMonth.of(2027, 7),
            activeTermCourses = listOf(course),
            schedules = schedules,
            events = emptyList(),
            activeTerm = term,
            institutionalEvents = natalEvents,
        )
        assertTrue(julyGrid.markersByDate[LocalDate.of(2027, 7, 7)]?.contains(AgendaItemKind.CLASS) == true)
        assertFalse(julyGrid.markersByDate[LocalDate.of(2027, 7, 14)]?.contains(AgendaItemKind.CLASS) == true)
        assertTrue(julyGrid.markersByDate[LocalDate.of(2027, 7, 14)]?.contains(AgendaItemKind.INSTITUTIONAL) == true)
    }
}
