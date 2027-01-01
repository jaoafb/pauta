package app.pauta.data.repository

import androidx.room.withTransaction
import app.pauta.data.backup.StartupRecoveryGate
import app.pauta.data.local.PautaDatabase
import app.pauta.data.local.toDomain
import app.pauta.data.local.toEntity
import app.pauta.domain.model.AbsenceRecord
import app.pauta.domain.model.AcademicEvent
import app.pauta.domain.model.AcademicTerm
import app.pauta.domain.model.ClassSchedule
import app.pauta.domain.model.ClassSessionOverride
import app.pauta.domain.model.CourseOffering
import java.time.LocalDate
import app.pauta.domain.model.GradeUnit
import app.pauta.domain.model.IndicatorSnapshot
import app.pauta.domain.model.InstitutionalCalendarEvent
import app.pauta.domain.model.InstitutionalCalendarMeta
import app.pauta.domain.model.PautaCounts
import app.pauta.domain.model.UfrnCampus
import app.pauta.domain.repository.PautaRepository
import app.pauta.domain.repository.TransactionRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn

class RoomTransactionRunner(private val db: PautaDatabase) : TransactionRunner {
    override suspend fun <T> runInTransaction(block: suspend () -> T): T =
        db.withTransaction { block() }
}

/**
 * Repositório Room com barreira de recuperação `StartupRecoveryGate` (padrão Miolo 1.0.0).
 */
class RoomPautaRepository(
    private val db: PautaDatabase,
    private val recoveryGate: StartupRecoveryGate? = null,
    private val sharingScope: CoroutineScope? = null,
) : PautaRepository {
    private val termDao = db.termDao()
    private val courseDao = db.courseDao()
    private val unitDao = db.gradeUnitDao()
    private val scheduleDao = db.scheduleDao()
    private val classOverrideDao = db.classOverrideDao()
    private val absenceDao = db.absenceDao()
    private val eventDao = db.eventDao()
    private val indicatorDao = db.indicatorDao()
    private val institutionalDao = db.institutionalCalendarDao()

    private val sharedTermsFlow: Flow<List<AcademicTerm>> = share(
        gatedFlow { termDao.observeAll().map { list -> list.map { it.toDomain() } }.distinctUntilChanged() },
    )
    private val sharedCoursesFlow: Flow<List<CourseOffering>> = share(
        gatedFlow { courseDao.observeAll().map { list -> list.map { it.toDomain() } }.distinctUntilChanged() },
    )
    private val sharedAllUnitsFlow: Flow<List<GradeUnit>> = share(
        gatedFlow { unitDao.observeAll().map { list -> list.map { it.toDomain() } }.distinctUntilChanged() },
    )
    private val sharedAllSchedulesFlow: Flow<List<ClassSchedule>> = share(
        gatedFlow { scheduleDao.observeAll().map { list -> list.map { it.toDomain() } }.distinctUntilChanged() },
    )
    private val sharedAllClassOverridesFlow: Flow<List<ClassSessionOverride>> = share(
        gatedFlow { classOverrideDao.observeAll().map { list -> list.map { it.toDomain() } }.distinctUntilChanged() },
    )
    private val sharedAllAbsencesFlow: Flow<List<AbsenceRecord>> = share(
        gatedFlow { absenceDao.observeAll().map { list -> list.map { it.toDomain() } }.distinctUntilChanged() },
    )
    private val sharedAllEventsFlow: Flow<List<AcademicEvent>> = share(
        gatedFlow { eventDao.observeAll().map { list -> list.map { it.toDomain() } }.distinctUntilChanged() },
    )
    private val sharedIndicatorsFlow: Flow<List<IndicatorSnapshot>> = share(
        gatedFlow { indicatorDao.observeAll().map { list -> list.map { it.toDomain() } }.distinctUntilChanged() },
    )
    private val sharedInstitutionalMetaFlow: Flow<InstitutionalCalendarMeta?> = share(
        gatedFlow { institutionalDao.observeMeta().map { it?.toDomain() }.distinctUntilChanged() },
    )
    private val sharedInstitutionalEventsFlow: Flow<List<InstitutionalCalendarEvent>> = share(
        gatedFlow { institutionalDao.observeEvents().map { list -> list.map { it.toDomain() } }.distinctUntilChanged() },
    )

    override fun observeTerms(): Flow<List<AcademicTerm>> = sharedTermsFlow

    override fun observeCourses(): Flow<List<CourseOffering>> = sharedCoursesFlow

    override fun observeCourse(courseId: Long): Flow<CourseOffering?> = gatedFlow {
        courseDao.observeById(courseId).map { it?.toDomain() }.distinctUntilChanged()
    }

    override fun observeGradeUnits(courseId: Long): Flow<List<GradeUnit>> = gatedFlow {
        unitDao.observeForCourse(courseId).map { list -> list.map { it.toDomain() } }.distinctUntilChanged()
    }

    override fun observeAllGradeUnits(): Flow<List<GradeUnit>> = sharedAllUnitsFlow

    override fun observeSchedules(courseId: Long): Flow<List<ClassSchedule>> = gatedFlow {
        scheduleDao.observeForCourse(courseId).map { list -> list.map { it.toDomain() } }.distinctUntilChanged()
    }

    override fun observeAllSchedules(): Flow<List<ClassSchedule>> = sharedAllSchedulesFlow

    override fun observeAllClassOverrides(): Flow<List<ClassSessionOverride>> = sharedAllClassOverridesFlow

    override fun observeAbsences(courseId: Long): Flow<List<AbsenceRecord>> = gatedFlow {
        absenceDao.observeForCourse(courseId).map { list -> list.map { it.toDomain() } }.distinctUntilChanged()
    }

    override fun observeAllAbsences(): Flow<List<AbsenceRecord>> = sharedAllAbsencesFlow

    override fun observeEventsForCourse(courseId: Long): Flow<List<AcademicEvent>> = gatedFlow {
        eventDao.observeForCourse(courseId).map { list -> list.map { it.toDomain() } }.distinctUntilChanged()
    }

    override fun observeAllEvents(): Flow<List<AcademicEvent>> = sharedAllEventsFlow

    override fun observeIndicatorSnapshots(): Flow<List<IndicatorSnapshot>> = sharedIndicatorsFlow

    override fun observeInstitutionalMeta(): Flow<InstitutionalCalendarMeta?> = sharedInstitutionalMetaFlow

    override fun observeInstitutionalEvents(): Flow<List<InstitutionalCalendarEvent>> = sharedInstitutionalEventsFlow

    override suspend fun getCounts(): PautaCounts {
        recoveryGate?.awaitReady()
        return PautaCounts(
            terms = termDao.count(),
            courses = courseDao.count(),
            gradeUnits = unitDao.count(),
            schedules = scheduleDao.count(),
            absences = absenceDao.count(),
            events = eventDao.count(),
            indicators = indicatorDao.count(),
        )
    }

    override suspend fun getTermByCode(code: String): AcademicTerm? {
        recoveryGate?.awaitReady()
        return termDao.getByCode(code)?.toDomain()
    }

    override suspend fun getTerm(id: Long): AcademicTerm? {
        recoveryGate?.awaitReady()
        return termDao.getById(id)?.toDomain()
    }

    override suspend fun getCourse(id: Long): CourseOffering? {
        recoveryGate?.awaitReady()
        return courseDao.getById(id)?.toDomain()
    }

    override suspend fun getGradeUnit(id: Long): GradeUnit? {
        recoveryGate?.awaitReady()
        return unitDao.getById(id)?.toDomain()
    }

    override suspend fun getAbsence(id: Long): AbsenceRecord? {
        recoveryGate?.awaitReady()
        return absenceDao.getById(id)?.toDomain()
    }

    override suspend fun getEvent(id: Long): AcademicEvent? {
        recoveryGate?.awaitReady()
        return eventDao.getById(id)?.toDomain()
    }

    override suspend fun getEventsByRecurrenceGroup(groupId: String): List<AcademicEvent> {
        recoveryGate?.awaitReady()
        return eventDao.getByRecurrenceGroup(groupId).map { it.toDomain() }
    }

    override suspend fun getCoursesInTerm(termId: Long): List<CourseOffering> {
        recoveryGate?.awaitReady()
        return courseDao.getByTerm(termId).map { it.toDomain() }
    }

    override suspend fun getSchedulesForCourse(courseId: Long): List<ClassSchedule> {
        recoveryGate?.awaitReady()
        return scheduleDao.getForCourse(courseId).map { it.toDomain() }
    }

    override suspend fun getAllClassOverrides(): List<ClassSessionOverride> {
        recoveryGate?.awaitReady()
        return classOverrideDao.getAll().map { it.toDomain() }
    }

    override suspend fun getClassOverride(id: Long): ClassSessionOverride? {
        recoveryGate?.awaitReady()
        return classOverrideDao.getById(id)?.toDomain()
    }

    override suspend fun getClassOverrideForOccurrence(scheduleId: Long, originalDate: LocalDate): ClassSessionOverride? {
        recoveryGate?.awaitReady()
        return classOverrideDao.getByScheduleAndOriginalDate(scheduleId, originalDate)?.toDomain()
    }

    override suspend fun getInstitutionalMeta(): InstitutionalCalendarMeta? {
        recoveryGate?.awaitReady()
        return institutionalDao.getMeta()?.toDomain()
    }

    override suspend fun getInstitutionalEvents(): List<InstitutionalCalendarEvent> {
        recoveryGate?.awaitReady()
        return institutionalDao.getEvents().map { it.toDomain() }
    }

    override suspend fun insertTerm(term: AcademicTerm): Long = termDao.insert(term.toEntity())
    override suspend fun updateTerm(term: AcademicTerm) = termDao.update(term.toEntity())
    override suspend fun insertCourse(course: CourseOffering): Long = courseDao.insert(course.toEntity())
    override suspend fun updateCourse(course: CourseOffering) = courseDao.update(course.toEntity())
    override suspend fun deleteCourse(courseId: Long) = courseDao.deleteById(courseId)
    override suspend fun insertGradeUnits(units: List<GradeUnit>) = unitDao.insertAll(units.map { it.toEntity() })
    override suspend fun updateGradeUnit(unit: GradeUnit) = unitDao.update(unit.toEntity())
    override suspend fun insertSchedule(schedule: ClassSchedule): Long = scheduleDao.insert(schedule.toEntity())
    override suspend fun deleteSchedule(scheduleId: Long) = scheduleDao.deleteById(scheduleId)
    override suspend fun insertClassOverride(override: ClassSessionOverride): Long =
        classOverrideDao.insert(override.toEntity())
    override suspend fun updateClassOverride(override: ClassSessionOverride) =
        classOverrideDao.update(override.toEntity())
    override suspend fun deleteClassOverride(overrideId: Long) =
        classOverrideDao.deleteById(overrideId)
    override suspend fun insertAbsence(absence: AbsenceRecord): Long = absenceDao.insert(absence.toEntity())
    override suspend fun updateAbsence(absence: AbsenceRecord) = absenceDao.update(absence.toEntity())
    override suspend fun deleteAbsence(absenceId: Long) = absenceDao.deleteById(absenceId)
    override suspend fun insertEvent(event: AcademicEvent): Long = eventDao.insert(event.toEntity())
    override suspend fun updateEvent(event: AcademicEvent) = eventDao.update(event.toEntity())
    override suspend fun deleteEvent(eventId: Long) = eventDao.deleteById(eventId)
    override suspend fun deleteEventsByRecurrenceGroup(groupId: String) =
        eventDao.deleteByRecurrenceGroup(groupId)

    override suspend fun upsertOfficialIndicatorSnapshot(snapshot: IndicatorSnapshot): Long {
        indicatorDao.deleteOfficialByTypeAndTerm(snapshot.type, snapshot.termCode)
        return indicatorDao.insert(snapshot.toEntity())
    }

    override suspend fun replaceInstitutionalCalendar(
        meta: InstitutionalCalendarMeta,
        events: List<InstitutionalCalendarEvent>,
    ) {
        db.withTransaction {
            institutionalDao.deleteAllEvents()
            if (events.isNotEmpty()) {
                institutionalDao.insertEvents(events.map { it.toEntity() })
            }
            institutionalDao.upsertMeta(meta.toEntity())
        }
    }

    override suspend fun updateInstitutionalCampus(campus: UfrnCampus) {
        institutionalDao.updateCampus(campus)
    }

    override suspend fun getAllTerms(): List<AcademicTerm> {
        recoveryGate?.awaitReady()
        return termDao.getAll().map { it.toDomain() }
    }

    override suspend fun getAllCourses(): List<CourseOffering> {
        recoveryGate?.awaitReady()
        return courseDao.getAll().map { it.toDomain() }
    }

    override suspend fun getAllGradeUnits(): List<GradeUnit> {
        recoveryGate?.awaitReady()
        return unitDao.getAll().map { it.toDomain() }
    }

    override suspend fun getAllSchedules(): List<ClassSchedule> {
        recoveryGate?.awaitReady()
        return scheduleDao.getAll().map { it.toDomain() }
    }

    override suspend fun getAllAbsences(): List<AbsenceRecord> {
        recoveryGate?.awaitReady()
        return absenceDao.getAll().map { it.toDomain() }
    }

    override suspend fun getAllEvents(): List<AcademicEvent> {
        recoveryGate?.awaitReady()
        return eventDao.getAll().map { it.toDomain() }
    }

    override suspend fun getAllIndicatorSnapshots(): List<IndicatorSnapshot> {
        recoveryGate?.awaitReady()
        return indicatorDao.getAll().map { it.toDomain() }
    }

    override suspend fun replaceAllData(
        terms: List<AcademicTerm>,
        courses: List<CourseOffering>,
        gradeUnits: List<GradeUnit>,
        schedules: List<ClassSchedule>,
        absences: List<AbsenceRecord>,
        events: List<AcademicEvent>,
        indicators: List<IndicatorSnapshot>,
        classOverrides: List<ClassSessionOverride>,
    ) {
        db.withTransaction {
            classOverrideDao.deleteAll()
            eventDao.deleteAll()
            absenceDao.deleteAll()
            scheduleDao.deleteAll()
            unitDao.deleteAll()
            courseDao.deleteAll()
            termDao.deleteAll()
            indicatorDao.deleteAll()

            if (terms.isNotEmpty()) termDao.insertAll(terms.map { it.toEntity() })
            if (courses.isNotEmpty()) courseDao.insertAll(courses.map { it.toEntity() })
            if (gradeUnits.isNotEmpty()) unitDao.insertAll(gradeUnits.map { it.toEntity() })
            if (schedules.isNotEmpty()) scheduleDao.insertAll(schedules.map { it.toEntity() })
            if (classOverrides.isNotEmpty()) classOverrideDao.insertAll(classOverrides.map { it.toEntity() })
            if (absences.isNotEmpty()) absenceDao.insertAll(absences.map { it.toEntity() })
            if (events.isNotEmpty()) eventDao.insertAll(events.map { it.toEntity() })
            if (indicators.isNotEmpty()) indicatorDao.insertAll(indicators.map { it.toEntity() })
        }
    }

    private fun <T> share(source: Flow<T>): Flow<T> = sharingScope?.let { scope ->
        source.shareIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 30_000L, replayExpirationMillis = 30_000L),
            replay = 1,
        )
    } ?: source

    private fun <T> gatedFlow(source: () -> Flow<T>): Flow<T> {
        val gate = recoveryGate ?: return source()
        return flow {
            gate.awaitReady()
            emitAll(source())
        }
    }
}
